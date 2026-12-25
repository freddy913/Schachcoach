package de.schachcoach.core.rekonstruktion

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.schach.FenPruefer
import de.schachcoach.core.schach.StellungsFehler
import de.schachcoach.core.schach.Stellungsentwurf
import de.schachcoach.core.schach.FenErgebnis

/**
 * Mögliche volle Stellungen zu einer bloßen Platzierung (Zugrecht, Rochade, en passant unbekannt).
 * Rochade wird angenommen, soweit König und Turm auf den Ausgangsfeldern stehen. Varianten ohne en passant stehen vorn.
 */
internal fun moeglicheZustaende(s: Stellung): List<String> {
    val basis = Stellungsentwurf.vonFen(s.platzierung)!!
    val seiten = when {
        s.amZug != null -> listOf(s.amZug)
        s.platzierung == Stellungsentwurf.grundstellung().platzierung() -> listOf(Side.WHITE)
        else -> listOf(Side.WHITE, Side.BLACK)
    }
    val ergebnis = mutableListOf<String>()
    for (seite in seiten) {
        val e = basis.copy(amZug = seite, rochade = basis.moeglicheRochaden())
        for (ep in listOf(null) + e.moeglicheEnPassant()) {
            val r = e.copy(enPassant = ep).pruefe()
            // Endstellungen (Matt/Patt) sind als Bild gültig
            if (r is FenErgebnis.Ok || (r as FenErgebnis.Fehler).gruende == listOf(StellungsFehler.SPIEL_BEENDET))
                ergebnis += e.copy(enPassant = ep).toFen()
        }
    }
    return ergebnis
}
