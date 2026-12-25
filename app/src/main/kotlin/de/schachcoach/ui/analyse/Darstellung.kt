package de.schachcoach.ui.analyse

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.Bewertung
import de.schachcoach.core.feedback.deutscheSan
import de.schachcoach.core.schach.ZugbaumStand
import java.util.Locale
import kotlin.math.abs

/** Englische SAN in der gewählten Schreibweise: K D T L S oder Figurensymbole. */
fun anzeigeSan(san: String, symbole: Boolean): String {
    if (!symbole) return deutscheSan(san)
    return san.map {
        when (it) {
            'K' -> '♔'
            'Q' -> '♕'
            'R' -> '♖'
            'B' -> '♗'
            'N' -> '♘'
            else -> it
        }
    }.joinToString("")
}

val String.fenSeite: Side get() = if (split(' ').getOrNull(1) == "b") Side.BLACK else Side.WHITE
val String.fenZugnummer: Int get() = split(' ').getOrNull(5)?.toIntOrNull() ?: 1

/** „12.“ oder „12…“ für den Zug, der in [fenVor] gespielt wird. */
fun zugNummerText(fenVor: String): String = "${fenVor.fenZugnummer}" + if (fenVor.fenSeite == Side.WHITE) "." else "…"

/** Folge von Zügen mit Nummern, z. B. „1. e4 e5 2. Sf3“. */
fun zugFolge(startFen: String, sans: List<String>, symbole: Boolean): String {
    var nummer = startFen.fenZugnummer
    var weiss = startFen.fenSeite == Side.WHITE
    return sans.mapIndexed { i, san ->
        val vor = if (weiss) "$nummer. " else if (i == 0) "$nummer… " else ""
        if (!weiss) nummer++
        weiss = !weiss
        vor + anzeigeSan(san, symbole)
    }.joinToString(" ")
}

/** Eintrag der Zugliste. */
sealed interface Zeichen {
    data class Zug(val id: Int, val nummer: String?, val san: String, val haupt: Boolean) : Zeichen
    data class Klammer(val auf: Boolean) : Zeichen
}

/** Zugbaum als flache Folge mit Klammern um Varianten (wie in PGN). */
fun zugListe(stand: ZugbaumStand): List<Zeichen> {
    val liste = mutableListOf<Zeichen>()

    fun zug(id: Int, nummerNoetig: Boolean, haupt: Boolean) {
        val k = stand.knoten.getValue(id)
        val vor = stand.knoten.getValue(k.elternId!!).fen
        val nummer = if (nummerNoetig || vor.fenSeite == Side.WHITE) zugNummerText(vor) else null
        liste += Zeichen.Zug(id, nummer, k.san, haupt)
    }

    fun linie(vonId: Int, haupt: Boolean, anfang: Boolean) {
        var knoten = stand.knoten.getValue(vonId)
        var nummerNoetig = anfang
        while (knoten.kinder.isNotEmpty()) {
            val erstes = knoten.kinder.first()
            zug(erstes, nummerNoetig, haupt)
            nummerNoetig = false
            for (neben in knoten.kinder.drop(1)) {
                liste += Zeichen.Klammer(true)
                zug(neben, true, false)
                linie(neben, false, false)
                liste += Zeichen.Klammer(false)
                nummerNoetig = true
            }
            knoten = stand.knoten.getValue(erstes)
        }
    }

    linie(0, true, true)
    return liste
}

/** Wertung aus Sicht von Weiß. */
fun ausWeissSicht(w: Wertung, amZug: Side): Wertung = if (amZug == Side.WHITE) w else when (w) {
    is Wertung.Cp -> Wertung.Cp(-w.cp)
    is Wertung.Matt -> Wertung.Matt(-w.in_)
}

/** Zahl mit Vorzeichen in der Schreibweise von [sprache], z. B. „+1,25“. */
fun bauernZahl(cp: Int, sprache: Locale = Locale.GERMANY): String = (if (cp > 0) "+" else if (cp < 0) "−" else "") + String.format(sprache, "%.2f", abs(cp) / 100.0)

/** Anteil des Balkens für Weiß (0..1) zu einer Wertung aus Sicht von Weiß. */
fun weissAnteil(w: Wertung): Float = when (w) {
    is Wertung.Cp -> (Bewertung.gewinnProzent(w) / 100).toFloat()
    is Wertung.Matt -> if (w.in_ > 0) 1f else 0f
}
