package de.schachcoach.bild

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.schachcoach.R
import de.schachcoach.vision.Brettfinder
import org.opencv.core.Point
import java.io.File
import kotlin.math.hypot

/**
 * Vier Ecken auf dem Bild setzen. Gezogen wird die nächstgelegene Ecke um den Fingerweg, der Finger
 * muss sie also nicht verdecken; während des Ziehens zeigt eine Lupe die Stelle vergrößert.
 */
@Composable
fun EckenAnsicht(
    datei: File,
    eintrag: BildEintrag,
    onFertig: (List<Float>) -> Unit,
    onAbbrechen: () -> Unit,
    modifier: Modifier = Modifier,
    fertigText: Int = R.string.ecken_lesen,
) {
    var ecken by rememberSaveable(eintrag.datei) {
        mutableStateOf(eintrag.ecken.ifEmpty { eintrag.vorgabeEcken() }.toFloatArray())
    }
    var ungueltig by rememberSaveable(eintrag.datei) { mutableStateOf(false) }
    var aktiv by remember { mutableIntStateOf(-1) }
    var flaeche by remember { mutableStateOf(IntSize.Zero) }
    val bild = rememberBild(datei, MAX_KANTE)
    val griff = with(LocalDensity.current) { 24.dp.toPx() }

    // Abbildung Bildpixel -> Zeichenfläche
    fun massstab() = if (flaeche.width == 0) 1f
    else minOf((flaeche.width - 2 * griff) / eintrag.breite, (flaeche.height - 2 * griff) / eintrag.hoehe)
    fun versatz() = Offset((flaeche.width - eintrag.breite * massstab()) / 2, (flaeche.height - eintrag.hoehe * massstab()) / 2)

    fun schiebe(i: Int, dx: Float, dy: Float) {
        ungueltig = false
        ecken = ecken.copyOf().also {
            it[2 * i] = (it[2 * i] + dx).coerceIn(0f, eintrag.breite.toFloat())
            it[2 * i + 1] = (it[2 * i + 1] + dy).coerceIn(0f, eintrag.hoehe.toFloat())
        }
    }
    val zieh by rememberUpdatedState { i: Int, d: Offset -> schiebe(i, d.x / massstab(), d.y / massstab()) }
    val naechste by rememberUpdatedState { p: Offset ->
        (0..3).minBy {
            val o = versatz() + Offset(ecken[2 * it], ecken[2 * it + 1]) * massstab()
            hypot(o.x - p.x, o.y - p.y)
        }
    }

    val namen = listOf(R.string.ecke_ol, R.string.ecke_or, R.string.ecke_ur, R.string.ecke_ul).map { stringResource(it) }
    val richtungen = listOf(
        stringResource(R.string.ecke_links) to Offset(-1f, 0f), stringResource(R.string.ecke_rechts) to Offset(1f, 0f),
        stringResource(R.string.ecke_hoch) to Offset(0f, -1f), stringResource(R.string.ecke_runter) to Offset(0f, 1f),
    )
    val beschreibung = stringResource(R.string.ecken_beschreibung)
    val schritt = maxOf(eintrag.breite, eintrag.hoehe) / 100f

    Column(modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.ecken_anleitung), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Canvas(
                Modifier.fillMaxSize().onSizeChanged { flaeche = it }.testTag("ecken")
                    .semantics {
                        contentDescription = beschreibung
                        customActions = (0..3).flatMap { i ->
                            richtungen.map { (name, r) ->
                                CustomAccessibilityAction("${namen[i]} $name") {
                                    schiebe(i, r.x * schritt, r.y * schritt)
                                    true
                                }
                            }
                        }
                    }
                    .pointerInput(eintrag.datei) {
                        detectDragGestures(
                            onDragStart = { aktiv = naechste(it) },
                            onDragEnd = { aktiv = -1 },
                            onDragCancel = { aktiv = -1 },
                        ) { aenderung, d ->
                            aenderung.consume()
                            if (aktiv >= 0) zieh(aktiv, d)
                        }
                    }
            ) {
                val b = bild ?: return@Canvas
                val f = massstab()
                val v = versatz()
                val punkte = FloatArray(8) { ecken[it] * f + if (it % 2 == 0) v.x else v.y }
                val farbe = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                drawIntoCanvas { c ->
                    val n = c.nativeCanvas
                    n.drawBitmap(b, null, android.graphics.RectF(v.x, v.y, v.x + eintrag.breite * f, v.y + eintrag.hoehe * f), farbe)
                    zeichneRaster(n, punkte.toList(), 1.dp.toPx())
                }
                for (i in 0..3) {
                    val p = Offset(punkte[2 * i], punkte[2 * i + 1])
                    drawCircle(Color.Black, griff / 2, p, style = Stroke(5.dp.toPx()))
                    drawCircle(Color.White, griff / 2, p, style = Stroke(2.5.dp.toPx()))
                }
                if (aktiv >= 0) {
                    // Lupe in der oberen Ecke, die der gezogenen Ecke gegenüberliegt
                    val r = minOf(size.width, size.height) * 0.2f
                    val mitte = Offset(if (punkte[2 * aktiv] < size.width / 2) size.width - r - 8 else r + 8, r + 8)
                    val zoom = maxOf(f * 3, 2f)
                    val ex = ecken[2 * aktiv]
                    val ey = ecken[2 * aktiv + 1]
                    drawCircle(Color.Black, r, mitte)
                    drawIntoCanvas { c ->
                        val n = c.nativeCanvas
                        n.save()
                        n.clipPath(android.graphics.Path().apply { addCircle(mitte.x, mitte.y, r, android.graphics.Path.Direction.CW) })
                        val l = mitte.x - ex * zoom
                        val o = mitte.y - ey * zoom
                        n.drawBitmap(b, null, android.graphics.RectF(l, o, l + eintrag.breite * zoom, o + eintrag.hoehe * zoom), farbe)
                        zeichneRaster(n, ecken.mapIndexed { j, w -> w * zoom + if (j % 2 == 0) l else o }, 1.dp.toPx())
                        n.restore()
                    }
                    drawCircle(Color.White, r, mitte, style = Stroke(2.dp.toPx()))
                }
            }
        }
        if (ungueltig) {
            Text(
                stringResource(R.string.ecken_ungueltig),
                Modifier.padding(horizontal = 16.dp).testTag("ecken_ungueltig").semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onAbbrechen, Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.abbrechen)) }
            Button({
                val punkte = ecken.toList().chunked(2).map { Point(it[0].toDouble(), it[1].toDouble()) }
                if (Brettfinder.eckenGueltig(punkte)) onFertig(ecken.toList()) else ungueltig = true
            }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("ecken_ok")) {
                Text(stringResource(fertigText))
            }
        }
    }
}
