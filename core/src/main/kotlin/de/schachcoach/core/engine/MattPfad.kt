package de.schachcoach.core.engine

import de.schachcoach.core.engine.intern.brett
import de.schachcoach.core.engine.intern.istMatt
import de.schachcoach.core.engine.intern.nach
import de.schachcoach.core.engine.intern.zugVonUci
import com.github.bhlangonijr.chesslib.Board
import kotlin.math.abs

/**
 * Eine Mattvariante. [mattIn] ist die von der Engine gemeldete Distanz in Zügen (immer positiv).
 * [vollstaendig] heißt: am Ende von [zuegeUci] steht das Matt wirklich auf dem Brett.
 */
data class MattVariante(val zuegeUci: List<String>, val mattIn: Int, val vollstaendig: Boolean)

enum class Spielende { MATT, PATT }

sealed interface MattErgebnis {
    /** Die Seite am Zug setzt erzwungen matt. [weitere] sind Alternativen ohne Matt. */
    data class SetztMatt(val mattIn: Int, val varianten: List<MattVariante>, val weitere: List<Variante>, val abgebrochen: Boolean) : MattErgebnis
    /** Der Seite am Zug droht ein unvermeidbares Matt. */
    data class WirdMattgesetzt(val mattIn: Int, val varianten: List<MattVariante>, val abgebrochen: Boolean) : MattErgebnis
    /**
     * Kein erzwungenes Matt gefunden; [varianten] zeigen die beste Fortsetzung (Rang 1 zuerst).
     * Achtung: `varianten.isEmpty() && abgebrochen` heißt „abgebrochen“, nicht „kein Matt“.
     */
    data class KeinMatt(val varianten: List<Variante>, val abgebrochen: Boolean) : MattErgebnis
    data class Beendet(val art: Spielende) : MattErgebnis
}

class MattPfad(private val engine: Engine) {

    suspend fun berechne(
        fen: String,
        optionen: Suchoptionen = Suchoptionen(),
        fortschritt: (Suchergebnis) -> Unit = {},
    ): MattErgebnis {
        val start = brett(fen)
        if (start.legalMoves().isEmpty()) return MattErgebnis.Beendet(if (start.isKingAttacked) Spielende.MATT else Spielende.PATT)

        val suche = engine.analysiere(fen, optionen, fortschritt)
        val beste = suche.varianten.firstOrNull()
        val w = beste?.wertung as? Wertung.Matt
            ?: return MattErgebnis.KeinMatt(suche.varianten.mapNotNull { gekuerzt(start, it) }, suche.abgebrochen)

        val vorzeichen = if (w.in_ > 0) 1 else -1
        val (matt, rest) = suche.varianten.partition { v -> (v.wertung as? Wertung.Matt)?.let { it.in_ * vorzeichen > 0 } == true }
        var abgebrochen = suche.abgebrochen
        val pfade = matt.map { v ->
            val (pfad, stopp) = verlaengere(start, v, optionen, abgebrochen)
            abgebrochen = abgebrochen || stopp
            pfad
        }
        val distanz = abs(w.in_)
        return if (vorzeichen > 0) {
            MattErgebnis.SetztMatt(distanz, pfade, rest.mapNotNull { gekuerzt(start, it) }, abgebrochen)
        } else {
            MattErgebnis.WirdMattgesetzt(distanz, pfade, abgebrochen)
        }
    }

    /** Entfernt alles ab dem ersten illegalen Zug. */
    private fun gekuerzt(start: Board, v: Variante): Variante? {
        val legal = spiele(start, v.zuegeUci).second
        return if (legal.isEmpty()) null else v.copy(zuegeUci = legal)
    }

    /** Führt die legalen Züge aus; liefert Endstellung und die ausgeführten Züge. */
    private fun spiele(start: Board, zuege: List<String>): Pair<Board, List<String>> {
        var b = start
        val gespielt = mutableListOf<String>()
        for (u in zuege) {
            val z = b.zugVonUci(u) ?: break
            b = b.nach(z)
            gespielt += u
        }
        return b to gespielt
    }

    private suspend fun verlaengere(start: Board, v: Variante, optionen: Suchoptionen, abgebrochen: Boolean): Pair<MattVariante, Boolean> {
        var stopp = false
        val n = (v.wertung as Wertung.Matt).in_
        val distanz = abs(n)
        // Halbzüge bis zum Matt: Angreifer 2N-1, wird die Seite am Zug mattgesetzt 2N.
        val erwartet = if (n > 0) 2 * distanz - 1 else 2 * distanz
        var (b, zuege) = spiele(start, v.zuegeUci)
        val gewinner = if (n > 0) start.sideToMove else start.sideToMove.flip()
        while (!abgebrochen && !stopp && !b.istMatt() && zuege.size < erwartet + 6 && b.legalMoves().isNotEmpty()) {
            val angreiferAmZug = b.sideToMove == gewinner
            val offen = maxOf(1, (erwartet - zuege.size + 1) / 2)
            val zeit = optionen.zeitMs ?: Suchoptionen.STANDARD_ZEIT_MS
            var (weiter, angehalten) = suche(b, optionen.copy(multiPv = 1, mattIn = null), angreiferAmZug)
            if (weiter == null && !angehalten) {
                // Zweiter Versuch: gezielte Mattsuche mit mehr Zeit.
                val zweiter = suche(b, optionen.copy(multiPv = 1, tiefe = null, mattIn = offen, zeitMs = zeit * 4), angreiferAmZug)
                weiter = zweiter.first
                angehalten = zweiter.second
            }
            stopp = angehalten
            if (weiter == null) break
            val (neu, dazu) = spiele(b, weiter)
            if (dazu.isEmpty()) break
            b = neu
            zuege = zuege + dazu
        }
        // Matt muss von der richtigen Seite gegeben sein.
        val vollstaendig = b.istMatt() && b.sideToMove != gewinner
        return MattVariante(zuege, distanz, vollstaendig) to stopp
    }

    /** PV ab [b] (nur wenn auch von hier ein Matt für dieselbe Seite gemeldet wird) und ob angehalten wurde. */
    private suspend fun suche(b: Board, optionen: Suchoptionen, angreiferAmZug: Boolean): Pair<List<String>?, Boolean> {
        val ergebnis = engine.analysiere(b.fen, optionen)
        val v = ergebnis.varianten.firstOrNull()
        val w = v?.wertung as? Wertung.Matt
        val pv = if (w != null && (w.in_ > 0) == angreiferAmZug) v.zuegeUci else null
        return pv to ergebnis.abgebrochen
    }
}
