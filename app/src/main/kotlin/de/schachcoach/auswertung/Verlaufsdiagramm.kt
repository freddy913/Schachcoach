package de.schachcoach.auswertung

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Gewinnchance für Weiß nach jedem Halbzug. [werte] beginnt mit der Ausgangsstellung,
 * [auswahl] ist der Index eines Halbzugs (Wert [auswahl]+1) oder -1.
 */
@Composable
fun Verlaufsdiagramm(
    werte: List<Double>,
    auswahl: Int,
    punkte: Map<Int, Color>,
    beschreibung: String,
    auswahlText: String,
    vorText: String,
    zurueckText: String,
    onAuswahl: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val linie = MaterialTheme.colorScheme.primary
    val flaecheWeiss = MaterialTheme.colorScheme.primaryContainer
    val grund = MaterialTheme.colorScheme.surfaceContainerHigh
    val mitte = MaterialTheme.colorScheme.outline
    val marke = MaterialTheme.colorScheme.onSurface
    val waehle by rememberUpdatedState(onAuswahl)
    val anzahl = werte.size - 1

    Canvas(
        modifier.fillMaxWidth().height(160.dp).testTag("diagramm")
            .semantics {
                contentDescription = beschreibung
                stateDescription = auswahlText
                customActions = listOf(
                    CustomAccessibilityAction(vorText) { waehle((auswahl + 1).coerceIn(0, anzahl - 1)); true },
                    CustomAccessibilityAction(zurueckText) { waehle((auswahl - 1).coerceIn(0, anzahl - 1)); true },
                )
            }
            .pointerInput(anzahl) {
                detectTapGestures { waehle((it.x / size.width * anzahl - 1).roundToInt().coerceIn(0, anzahl - 1)) }
            }
            .pointerInput(anzahl) {
                detectHorizontalDragGestures { a, _ ->
                    waehle((a.position.x / size.width * anzahl - 1).roundToInt().coerceIn(0, anzahl - 1))
                }
            }
    ) {
        if (anzahl < 1) return@Canvas
        fun x(i: Int) = size.width * i / anzahl
        fun y(w: Double) = (size.height * (1 - w / 100)).toFloat()
        drawRect(grund)
        val pfad = Path().apply {
            moveTo(0f, y(werte[0]))
            for (i in 1..anzahl) lineTo(x(i), y(werte[i]))
        }
        val gefuellt = Path().apply {
            addPath(pfad)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(gefuellt, flaecheWeiss)
        drawLine(mitte, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        drawPath(pfad, linie, style = Stroke(2.dp.toPx()))
        punkte.forEach { (i, farbe) ->
            val p = Offset(x(i + 1), y(werte[i + 1]))
            drawCircle(farbe, 5.dp.toPx(), p)
            drawCircle(grund, 5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        if (auswahl in 0 until anzahl) {
            val px = x(auswahl + 1)
            drawRect(marke, Offset(px - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
            drawCircle(marke, 4.dp.toPx(), Offset(px, y(werte[auswahl + 1])))
        }
    }
}
