package de.schachcoach.bild

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Lädt ein gespeichertes Bild im Hintergrund, verkleinert auf [kante]. */
@Composable
fun rememberBild(datei: File, kante: Int): Bitmap? {
    val bild by produceState<Bitmap?>(null, datei, kante) {
        value = withContext(Dispatchers.IO) { Bildspeicher.lade(datei, kante) }
    }
    return bild
}

/** Homographie vom Einheitsraster (0..8) auf vier Ecken. */
fun rasterMatrix(ecken: List<Float>): android.graphics.Matrix = android.graphics.Matrix().apply {
    setPolyToPoly(floatArrayOf(0f, 0f, 8f, 0f, 8f, 8f, 0f, 8f), 0, ecken.toFloatArray(), 0, 4)
}

/** Zeichnet die 9+9 Rasterlinien; [ecken] in den Koordinaten der Zeichenfläche. */
fun zeichneRaster(leinwand: android.graphics.Canvas, ecken: List<Float>, strich: Float) {
    val m = rasterMatrix(ecken)
    val linien = FloatArray(72)
    for (i in 0..8) {
        floatArrayOf(i.toFloat(), 0f, i.toFloat(), 8f).copyInto(linien, i * 4)
        floatArrayOf(0f, i.toFloat(), 8f, i.toFloat()).copyInto(linien, 36 + i * 4)
    }
    m.mapPoints(linien)
    val stift = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    stift.color = 0xCC000000.toInt()
    stift.strokeWidth = strich * 2
    leinwand.drawLines(linien, stift)
    stift.color = 0xFF2EE6C5.toInt()
    stift.strokeWidth = strich
    leinwand.drawLines(linien, stift)
}

/** Ausschnitt des Originals um das erkannte Brett mit eingeblendetem Raster. */
@Composable
fun Originalausschnitt(datei: File, eintrag: BildEintrag, beschreibung: String, modifier: Modifier = Modifier) {
    val bild = rememberBild(datei, MAX_KANTE / 2) ?: return
    val bildBitmap = bild.asImageBitmap()
    val e = eintrag.ecken.ifEmpty { eintrag.vorgabeEcken() }
    val xs = e.filterIndexed { i, _ -> i % 2 == 0 }
    val ys = e.filterIndexed { i, _ -> i % 2 == 1 }
    val rand = (xs.max() - xs.min()) * 0.08f
    val links = maxOf(0f, xs.min() - rand)
    val oben = maxOf(0f, ys.min() - rand)
    val rechts = minOf(eintrag.breite.toFloat(), xs.max() + rand)
    val unten = minOf(eintrag.hoehe.toFloat(), ys.max() + rand)
    val verhaeltnis = ((rechts - links) / maxOf(1f, unten - oben)).coerceIn(0.4f, 2.5f)

    Canvas(modifier.aspectRatio(verhaeltnis).semantics { contentDescription = beschreibung }) {
        val f = minOf(size.width / (rechts - links), size.height / (unten - oben))
        val dx = (size.width - (rechts - links) * f) / 2 - links * f
        val dy = (size.height - (unten - oben) * f) / 2 - oben * f
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save()
            n.clipRect(links * f + dx, oben * f + dy, rechts * f + dx, unten * f + dy)
            val ziel = android.graphics.RectF(dx, dy, eintrag.breite * f + dx, eintrag.hoehe * f + dy)
            n.drawBitmap(bild, null, ziel, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            zeichneRaster(n, e.mapIndexed { i, w -> w * f + if (i % 2 == 0) dx else dy }, 0.6f * density)
            n.restore()
        }
    }
}
