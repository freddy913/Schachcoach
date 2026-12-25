package de.schachcoach.core.engine

import java.util.concurrent.LinkedBlockingQueue
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

class KorrekturEngineTest {
    /** Antwortet auf `uci` nur, wenn [antwortet]. */
    private class Attrappe(val antwortet: Boolean) : UciProzess {
        private val ausgang = LinkedBlockingQueue<String>()
        @Volatile override var lebt = true
        override fun sende(zeile: String) {
            if (!antwortet) return
            if (zeile == "uci") ausgang.put("uciok")
            if (zeile == "isready") ausgang.put("readyok")
            if (zeile.startsWith("go")) { ausgang.put("info depth 1 score cp 5 pv e2e4"); ausgang.put("bestmove e2e4") }
        }
        override fun liesZeile(): String? = ausgang.take().takeIf { it != "EOF" }
        override fun zerstoere() { lebt = false; ausgang.put("EOF") }
    }

    private fun pruefe(vorDemMerken: Boolean) = runBlocking {
        val prozesse = java.util.Collections.synchronizedList(mutableListOf<Attrappe>())
        val imStart = CompletableDeferred<Unit>()
        val weiter = java.util.concurrent.CountDownLatch(if (vorDemMerken) 1 else 0)
        val e = UciEngine({
            val a = Attrappe(antwortet = prozesse.isNotEmpty())
            prozesse += a
            imStart.complete(Unit)
            weiter.await()
            a
        }, UciZeiten(start = 3_000, stopp = 200, puffer = 200))
        val lauf = async(Dispatchers.Default) { runCatching { e.analysiere(START, Suchoptionen(zeitMs = 100)) } }
        imStart.await()
        delay(100)
        e.beenden()
        weiter.countDown()
        val fehler = withTimeout(2_000) { lauf.await() }.exceptionOrNull()
        assertTrue("$fehler", fehler is EngineFehler)
        assertFalse(prozesse[0].lebt)
        assertEquals("e2e4", e.analysiere(START, Suchoptionen(zeitMs = 100)).besterZug)
        e.beenden()
        assertTrue(prozesse.none { it.lebt })
    }

    @Test fun b12_beendenWaehrendDesHandshakes() { pruefe(vorDemMerken = false) }
    @Test fun b12_beendenWaehrendStarte() { pruefe(vorDemMerken = true) }
}
