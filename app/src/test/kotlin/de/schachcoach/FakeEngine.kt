package de.schachcoach

import de.schachcoach.core.engine.Engine
import de.schachcoach.core.engine.Spielstaerke
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Suchoptionen
import de.schachcoach.core.engine.Variante
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.schach.Zuege
import kotlinx.coroutines.CompletableDeferred

/**
 * Engine-Attrappe: liefert die legalen Züge der Reihe nach, außer für eine Stellung ist etwas
 * vorgegeben. Mit [haengt] wartet die Suche, bis [stopp] oder ein Abbruch kommt.
 */
class FakeEngine : Engine {
    /** Stellung (Platzierung und Zugrecht) -> Varianten als (Wertung, Züge). */
    val vorgaben = HashMap<String, List<Pair<Wertung, List<String>>>>()
    val antworten = HashMap<String, String>()
    @Volatile var haengt = false
    @Volatile var laufend = 0
    @Volatile var abgebrochen = 0
    @Volatile var stopps = 0
    val analysiert = mutableListOf<String>()
    /** Hält Analyse bzw. Engine-Zug an, bis das Ergebnis erfüllt wird. */
    @Volatile var haltAnalyse: CompletableDeferred<Unit>? = null
    @Volatile var haltZug: CompletableDeferred<Unit>? = null
    @Volatile var wirft = false
    private var halt: CompletableDeferred<Unit>? = null

    fun gib(fen: String, vararg zeilen: Pair<Wertung, String>) {
        vorgaben[schluessel(fen)] = zeilen.map { it.first to it.second.split(' ') }
    }

    fun antworte(fen: String, uci: String) {
        antworten[schluessel(fen)] = uci
    }

    private fun schluessel(fen: String) = fen.split(' ').take(2).joinToString(" ")

    override suspend fun analysiere(fen: String, optionen: Suchoptionen, fortschritt: (Suchergebnis) -> Unit): Suchergebnis {
        if (wirft) throw de.schachcoach.core.engine.EngineFehler("kaputt")
        synchronized(analysiert) { analysiert += fen }
        val zeilen = vorgaben[schluessel(fen)]
            ?: Zuege.legaleZuege(fen).map(Zuege::nachUci).sorted().mapIndexed { i, z -> Wertung.Cp(30 - i * 5) to listOf(z) }
        val varianten = zeilen.take(optionen.multiPv).mapIndexed { i, (w, z) -> Variante(i + 1, w, 12, z) }
        haltAnalyse?.let { h ->
            laufend++
            try { h.await() } finally { laufend-- }
        }
        var gestoppt = false
        if (haengt) {
            val warte = CompletableDeferred<Unit>()
            halt = warte
            laufend++
            try {
                warte.await()
                gestoppt = true
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                abgebrochen++
                throw e
            } finally {
                laufend--
            }
        }
        val e = Suchergebnis(fen, varianten, varianten.firstOrNull()?.zuegeUci?.first(), gestoppt)
        fortschritt(e)
        return e
    }

    override suspend fun besterZug(fen: String, staerke: Spielstaerke, zeitMs: Long): String? {
        if (wirft) throw de.schachcoach.core.engine.EngineFehler("kaputt")
        haltZug?.let { h ->
            laufend++
            try { h.await() } finally { laufend-- }
        }
        return antworten[schluessel(fen)] ?: Zuege.legaleZuege(fen).map(Zuege::nachUci).minOrNull()
    }

    override suspend fun neuesSpiel() {}
    override fun stopp() {
        stopps++
        halt?.complete(Unit)
    }

    override fun beenden() {}
}
