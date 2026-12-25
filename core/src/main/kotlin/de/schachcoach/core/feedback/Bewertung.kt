package de.schachcoach.core.feedback

import de.schachcoach.core.engine.Wertung
import kotlin.math.exp

enum class Einstufung(val schluessel: String) {
    BESTER("einstufung.bester"), GUT("einstufung.gut"), UNGENAUIGKEIT("einstufung.ungenauigkeit"),
    FEHLER("einstufung.fehler"), PATZER("einstufung.patzer")
}

/** Formeln aus AUFTRAG.md Teil A §4. */
object Bewertung {
    fun gewinnProzent(cp: Int): Double = 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)

    /** Aus Sicht der Seite am Zug. Matt(0) bedeutet: sie ist matt. */
    fun gewinnProzent(w: Wertung): Double = when (w) {
        is Wertung.Cp -> gewinnProzent(w.cp)
        is Wertung.Matt -> if (w.in_ > 0) 100.0 else 0.0
    }

    fun verlust(vorher: Double, nachher: Double): Double = maxOf(0.0, vorher - nachher)

    fun einstufung(verlust: Double, ersterEngineZug: Boolean): Einstufung = when {
        ersterEngineZug || verlust < 0.5 -> Einstufung.BESTER
        verlust < 5 -> Einstufung.GUT
        verlust < 10 -> Einstufung.UNGENAUIGKEIT
        verlust < 15 -> Einstufung.FEHLER
        else -> Einstufung.PATZER
    }

    fun genauigkeit(verlust: Double): Double = (103.1668 * exp(-0.04354 * verlust) - 3.1669).coerceIn(0.0, 100.0)
}
