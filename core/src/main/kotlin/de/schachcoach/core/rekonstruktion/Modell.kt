package de.schachcoach.core.rekonstruktion

import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import de.schachcoach.core.schach.Zugbaum

/** Ein erkanntes Bild: nur die Figurenstellung (erstes FEN-Feld), Zugrecht meist unbekannt. */
data class Bild(val id: Int, val platzierung: String, val amZug: Side? = null)

/** Zusammengefasste Stellung; bildIds enthält auch die Duplikate. */
data class Stellung(val platzierung: String, val bildIds: List<Int>, val amZug: Side?) {
    val id: Int get() = bildIds.first()
}

/** Identifiziert einen Übergang über die IDs der beiden Stellungen. */
data class Paar(val von: Int, val nach: Int)

/** Mögliche Zugfolge zwischen zwei Stellungen; uci dient zur Auswahl. */
data class Kandidat(val zuege: List<Move>, val san: List<String>) {
    val uci: List<String> get() = zuege.map { it.toString() }
}

sealed interface Uebergang {
    val paar: Paar

    /** Genau ein legaler Zug bzw. vom Nutzer bestätigt. */
    data class Klar(override val paar: Paar, val kandidat: Kandidat, val vomNutzer: Boolean) : Uebergang

    /** Mehrere Möglichkeiten oder mehr als ein Halbzug: Nutzer muss bestätigen. */
    data class Auswahl(override val paar: Paar, val kandidaten: List<Kandidat>, val gekuerzt: Boolean) : Uebergang

    /** Nichts innerhalb der Suchtiefe gefunden (oder Suche abgebrochen). */
    data class Luecke(override val paar: Paar, val abgebrochen: Boolean = false) : Uebergang
}

data class Ergebnis(
    val stellungen: List<Stellung>,
    val uebergaenge: List<Uebergang>,
    /** Zusammenhängende Teilpartien, getrennt an offenen Übergängen. */
    val abschnitte: List<Zugbaum>,
    /** Bilder, deren Platzierung nicht lesbar oder regelwidrig ist. */
    val verworfen: List<Int>,
    /** Nutzerwahlen, die zu keinem angebotenen Kandidaten passen (bitte neu wählen lassen). */
    val ignorierteAuswahl: List<Paar> = emptyList(),
    /** Die Reihenfolge weicht von der Eingabe ab; zur Kontrolle auffordern. */
    val umsortiert: Boolean = false,
    /** Nicht benachbarte gleiche Bilder wurden zu einer Stellung vereint (echte Wiederholung möglich). */
    val wiederholungZusammengefasst: Boolean = false,
    /** Parallel zu [abschnitte]: true = Abschnitt ohne Züge, Zugrecht nur angenommen (nachfragen). */
    val zugrechtAngenommen: List<Boolean> = emptyList()
) {
    val vollstaendig: Boolean get() = stellungen.isNotEmpty() && uebergaenge.all { it is Uebergang.Klar }

    /** Die ganze Partie, sobald alle Übergänge geklärt sind. */
    val partie: Zugbaum? get() = if (vollstaendig) abschnitte.single() else null

    /** Reihenfolge der Bild-IDs (für die manuelle Korrektur). */
    val reihenfolge: List<Int> get() = stellungen.flatMap { it.bildIds }
}
