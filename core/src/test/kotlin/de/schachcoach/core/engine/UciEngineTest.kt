package de.schachcoach.core.engine

import java.util.concurrent.LinkedBlockingQueue
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

class UciEngineTest {
    private val starter = TestStarter()
    private val engine = UciEngine(starter)

    @After fun ende() = engine.beenden()

    @Test fun dreiVariantenMitFortschritt() = runBlocking {
        var meldungen = 0
        val r = engine.analysiere(START, KURZ) { meldungen++ }
        assertEquals(listOf(1, 2, 3), r.varianten.map { it.rang })
        assertEquals(r.besterZug, r.varianten[0].zuegeUci.first())
        assertFalse(r.abgebrochen)
        assertTrue(meldungen > 0)
        assertTrue("uci" in starter.befehle && "isready" in starter.befehle)
        assertTrue("setoption name Hash value 32" in starter.befehle)
        assertTrue("setoption name MultiPV value 3" in starter.befehle)
        assertTrue("go movetime 300" in starter.befehle)
    }

    @Test fun tiefeUndMattsuche() = runBlocking {
        val r = engine.analysiere(START, KURZ.copy(multiPv = 1, zeitMs = null, tiefe = 6))
        assertEquals(6, r.varianten.single().tiefe)
        assertTrue("go depth 6" in starter.befehle)
        val m = engine.analysiere("kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1", KURZ.copy(multiPv = 1, zeitMs = null, mattIn = 2))
        assertEquals(Wertung.Matt(2), m.varianten[0].wertung)
        assertTrue("go mate 2" in starter.befehle)
    }

    @Test fun abbruchSendetStopUndEngineBleibtNutzbar() = runBlocking {
        engine.analysiere(START, KURZ)
        val job = launch { engine.analysiere(START, KURZ.copy(zeitMs = 30_000)) }
        delay(500)
        val dauer = measureTimeMillis { job.cancelAndJoin() }
        assertTrue("Abbruch dauerte $dauer ms", dauer < 3_000)
        assertTrue("stop" in starter.befehle)
        val naechste = measureTimeMillis { assertEquals(3, engine.analysiere(START, KURZ).varianten.size) }
        assertTrue("Folgesuche dauerte $naechste ms", naechste < 3_000)
        assertEquals("kein Neustart nötig", 1, starter.starts)
    }

    @Test fun vielfacherSofortigerAbbruch() = runBlocking {
        repeat(20) { i ->
            val job = launch(Dispatchers.Default) { engine.analysiere(START, KURZ.copy(zeitMs = 20_000)) }
            delay(i * 7L)
            job.cancelAndJoin()
        }
        assertEquals(3, engine.analysiere(START, KURZ).varianten.size)
    }

    @Test fun stoppLiefertZwischenergebnis() = runBlocking {
        engine.analysiere(START, KURZ)
        val lauf = async { engine.analysiere(START, KURZ.copy(zeitMs = 30_000)) }
        delay(500)
        engine.stopp()
        val r = withTimeout(3_000) { lauf.await() }
        assertTrue(r.abgebrochen)
        assertNotNull(r.besterZug)
        assertFalse(engine.analysiere(START, KURZ).abgebrochen)
    }

    @Test fun parallelAufrufeLaufenNacheinander() = runBlocking {
        val alle = (1..3).map { async(Dispatchers.Default) { engine.analysiere(START, KURZ.copy(zeitMs = 100)) } }.awaitAll()
        assertTrue(alle.all { it.varianten.size == 3 })
        val suchbefehle = starter.befehle.toList().filter { it.startsWith("go") || it.startsWith("position") }
        assertEquals(List(3) { listOf("position", "go") }.flatten(), suchbefehle.map { it.substringBefore(' ') })
    }

    @Test fun absturzWaehrendDerSucheUndNeustart() = runBlocking {
        engine.analysiere(START, KURZ)
        val lauf = async(Dispatchers.Default) { runCatching { engine.analysiere(START, KURZ.copy(zeitMs = 30_000)) } }
        delay(500)
        starter.letzter!!.zerstoere()
        val fehler = withTimeout(5_000) { lauf.await() }.exceptionOrNull()
        assertTrue("$fehler", fehler is EngineFehler)
        assertEquals(3, engine.analysiere(START, KURZ).varianten.size)
        assertEquals(2, starter.starts)
    }

    @Test fun absturzImLeerlaufWirdUnbemerktBehoben() = runBlocking {
        engine.analysiere(START, KURZ)
        starter.letzter!!.zerstoere()
        delay(200)
        assertNotNull(engine.besterZug(START, zeitMs = 100))
        assertEquals(2, starter.starts)
    }

    @Test fun beendenUndErneutNutzen() = runBlocking {
        engine.analysiere(START, KURZ)
        engine.beenden()
        assertNotNull(engine.besterZug(START, zeitMs = 100))
    }

    @Test fun spielstaerkeUndNeuesSpiel() = runBlocking {
        engine.neuesSpiel()
        assertTrue("ucinewgame" in starter.befehle)
        assertNotNull(engine.besterZug(START, Spielstaerke.SkillLevel(0), 100))
        assertTrue("setoption name Skill Level value 0" in starter.befehle)
        assertNotNull(engine.besterZug(START, Spielstaerke.Elo(1320), 100))
        assertTrue("setoption name UCI_Elo value 1320" in starter.befehle)
        assertNotNull(engine.besterZug(START, Spielstaerke.Elo(3190), 100))
        // Analyse danach wieder in voller Stärke.
        starter.befehle.clear()
        engine.analysiere(START, KURZ)
        assertTrue("setoption name UCI_LimitStrength value false" in starter.befehle)
    }

    @Test fun grenzenDerStaerkeStimmenMitStockfishUeberein() {
        val p = BinaerStarter(starter.pfad).starte()
        p.sende("uci")
        val zeilen = generateSequence { p.liesZeile() }.takeWhile { it != "uciok" }.toList()
        p.zerstoere()
        assertTrue(zeilen.any { it == "option name Skill Level type spin default 20 min 0 max 20" })
        assertTrue(zeilen.any { it == "option name UCI_Elo type spin default 1320 min 1320 max 3190" })
        assertThrows(IllegalArgumentException::class.java) { Spielstaerke.Elo(1319) }
        assertThrows(IllegalArgumentException::class.java) { Spielstaerke.Elo(3191) }
        assertThrows(IllegalArgumentException::class.java) { Spielstaerke.SkillLevel(21) }
    }

    @Test fun beendeteStellungUndUngueltigeFen() = runBlocking {
        assertNull(engine.besterZug("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"))
        assertTrue(engine.analysiere("6rk/5Npp/8/8/8/8/8/6K1 b - - 0 1").varianten.isEmpty())
        for (fen in listOf("", "unsinn", "8/8/8/8/8/8/8/8 w - - 0 1", "4k3/4R3/8/8/8/8/8/4K3 w - - 0 1")) {
            assertThrows(fen, IllegalArgumentException::class.java) { runBlocking { engine.analysiere(fen) } }
        }
        assertEquals(0, starter.starts)
    }

    /** Attrappe: antwortet auf uci/isready, bei `go` je nach [haengt] gar nicht. */
    private class Attrappe(val haengt: Boolean) : UciProzess {
        private val ausgang = LinkedBlockingQueue<String>()
        @Volatile override var lebt = true
        override fun sende(zeile: String) {
            when {
                zeile == "uci" -> ausgang.put("uciok")
                zeile == "isready" -> ausgang.put("readyok")
                zeile.startsWith("go") && !haengt -> {
                    ausgang.put("info depth 1 score cp 5 pv e2e4")
                    ausgang.put("bestmove e2e4")
                }
            }
        }
        override fun liesZeile(): String? = ausgang.take().takeIf { it != "EOF" }
        override fun zerstoere() { lebt = false; ausgang.put("EOF") }
    }

    @Test fun doppelterZugNachZeitabbruchKostetKeineVariante() = runBlocking {
        val zeilen = listOf(
            "info depth 5 multipv 1 score cp 30 pv e2e4",
            "info depth 5 multipv 2 score cp 20 pv d2d4",
            "info depth 5 multipv 3 score cp 10 pv g1f3",
            // Nächste Tiefe: d2d4 rückt vor, Rang 2 wird nicht mehr gemeldet.
            "info depth 6 multipv 1 score cp 35 pv d2d4",
            "bestmove d2d4",
        )
        val ausgang = LinkedBlockingQueue<String>()
        val prozess = object : UciProzess {
            override fun sende(zeile: String) {
                if (zeile == "uci") ausgang.put("uciok")
                if (zeile == "isready") ausgang.put("readyok")
                if (zeile.startsWith("go")) zeilen.forEach { ausgang.put(it) }
            }
            override fun liesZeile(): String? = ausgang.take().takeIf { it != "EOF" }
            override val lebt = true
            override fun zerstoere() { ausgang.put("EOF") }
        }
        val e = UciEngine({ prozess })
        val r = e.analysiere(START)
        assertEquals(listOf("d2d4", "e2e4", "g1f3"), r.varianten.map { it.zuegeUci.first() })
        assertEquals(listOf(1, 2, 3), r.varianten.map { it.rang })
        e.beenden()
    }

    @Test fun zeitlimitBeendetHaengendeEngineUndStartetNeu() = runBlocking {
        var n = 0
        val prozesse = mutableListOf<Attrappe>()
        val e = UciEngine({ Attrappe(haengt = n++ == 0).also { prozesse += it } }, UciZeiten(start = 1_000, stopp = 200, puffer = 200))
        assertThrows(EngineFehler::class.java) { runBlocking { e.analysiere(START, Suchoptionen(zeitMs = 100)) } }
        assertFalse(prozesse[0].lebt)
        assertEquals("e2e4", e.analysiere(START, Suchoptionen(zeitMs = 100)).besterZug)
        e.beenden()
    }

    @Test fun fehlendeEngineDateiMeldetEngineFehler() {
        val e = UciEngine(BinaerStarter("/gibt/es/nicht"))
        assertThrows(EngineFehler::class.java) { runBlocking { e.analysiere(START) } }
    }
}
