package de.schachcoach.core.auswertung

import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.Engine
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Suchoptionen
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.engine.intern.*
import de.schachcoach.core.feedback.*
import kotlin.math.abs
import kotlin.math.roundToInt

data class Hinweis(val zugUci: String, val san: String, val begruendung: List<Aussage>)

class Hinweisgeber(private val engine: Engine) {
    /**
     * Bester Zug mit kurzer Begründung; null, wenn die Partie zu Ende ist oder die Suche durch
     * [Engine.stopp] ohne Ergebnis abgebrochen wurde. Null allein heißt also nicht „Partie zu Ende“.
     *
     * @param vorigerSchlag Feld und Art der Figur, die der Gegner direkt zuvor geschlagen hat
     * ([ZugBewerter.schlag]); die App muss ihn mitgeben, sonst wirkt Wiedernehmen wie ein Gewinn.
     */
    suspend fun hinweis(
        fen: String,
        optionen: Suchoptionen = Suchoptionen(multiPv = 1),
        vorigerSchlag: Pair<Square, PieceType>? = null,
    ): Hinweis? = ausAnalyse(engine.analysiere(fen, optionen), vorigerSchlag)

    /** Wie [hinweis], aus einer schon vorhandenen Analyse. */
    fun ausAnalyse(suche: Suchergebnis, vorigerSchlag: Pair<Square, PieceType>? = null): Hinweis? {
        val v = suche.varianten.firstOrNull() ?: return null
        val b = brett(suche.fen)
        val z = b.zugVonUci(v.zuegeUci.first()) ?: return null
        val gruende = mutableListOf<Aussage>()
        val matt = (v.wertung as? Wertung.Matt)?.in_
        if (b.legalMoves().size == 1) gruende += aussage("hinweis.einzig")
        if (matt != null && matt < 0) gruende += aussage("hinweis.matt_droht", "n" to zahl(abs(matt)))
        if (matt != null && matt > 0 && !b.nach(z).istMatt()) gruende += aussage("idee.matt", "n" to zahl(matt))
        // Ohne bekannten Vorgänger und bei Materialrückstand könnte der Schlag nur ein Wiedernehmen sein.
        gruende += ZugMerkmale.vorzuege(b, z, "idee", vorigerSchlag)
            .filterNot { it.schluessel == "idee.schlag" && vorigerSchlag == null && b.bilanz(b.sideToMove) < 0 }
        if (gruende.isEmpty()) {
            gruende += aussage("hinweis.engine", "prozent" to zahl(Bewertung.gewinnProzent(v.wertung).roundToInt()))
        }
        return Hinweis(z.uci(), san(b.fen, z), gruende.take(3))
    }
}
