package de.schachcoach.core.auswertung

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
    /** Bester Zug mit kurzer Begründung; null, wenn die Partie zu Ende ist. */
    suspend fun hinweis(fen: String, optionen: Suchoptionen = Suchoptionen(multiPv = 1)): Hinweis? =
        ausAnalyse(engine.analysiere(fen, optionen))

    /** Wie [hinweis], aus einer schon vorhandenen Analyse. */
    fun ausAnalyse(suche: Suchergebnis): Hinweis? {
        val v = suche.varianten.firstOrNull() ?: return null
        val b = brett(suche.fen)
        val z = b.zugVonUci(v.zuegeUci.first()) ?: return null
        val gruende = mutableListOf<Aussage>()
        val matt = (v.wertung as? Wertung.Matt)?.in_
        if (b.legalMoves().size == 1) gruende += aussage("hinweis.einzig")
        if (matt != null && matt < 0) gruende += aussage("hinweis.matt_droht", "n" to zahl(abs(matt)))
        if (matt != null && matt > 0 && !b.nach(z).istMatt()) gruende += aussage("idee.matt", "n" to zahl(matt))
        gruende += ZugMerkmale.vorzuege(b, z, "idee")
        if (gruende.isEmpty()) {
            gruende += aussage("hinweis.engine", "prozent" to zahl(Bewertung.gewinnProzent(v.wertung).roundToInt()))
        }
        return Hinweis(z.uci(), san(b.fen, z), gruende.take(3))
    }
}
