package de.schachcoach.core.engine

import org.junit.Assert.*
import org.junit.Test

class UciParserTest {
    @Test fun centipawnMitMultipv() {
        val v = UciParser.info("info depth 12 seldepth 18 multipv 2 score cp -34 nodes 1 nps 1 time 1 pv e2e4 e7e5")!!
        assertEquals(Variante(2, Wertung.Cp(-34), 12, listOf("e2e4", "e7e5")), v)
    }

    @Test fun mattUndUmwandlungUndWdl() {
        assertEquals(Wertung.Matt(-3), UciParser.info("info depth 5 score mate -3 pv a7a8q b8a8")!!.wertung)
        assertEquals(1, UciParser.info("info depth 5 score cp 1 wdl 1 2 3 pv a2a3")!!.rang)
    }

    @Test fun schrankenUndUnvollstaendigesWerdenIgnoriert() {
        assertNull(UciParser.info("info depth 9 score cp 20 lowerbound pv e2e4"))
        assertNull(UciParser.info("info depth 9 score cp 20 upperbound pv e2e4"))
        assertNull(UciParser.info("info string score cp 1 pv e2e4"))
        assertNull(UciParser.info("info depth 9 currmove e2e4 currmovenumber 1"))
        assertNull(UciParser.info("info depth 0 score mate 0"))
        assertNull(UciParser.info("info depth x score cp 1 pv e2e4"))
        assertNull(UciParser.info("bestmove e2e4"))
    }

    @Test fun bestmove() {
        assertEquals("e2e4", UciParser.besterZug("bestmove e2e4 ponder e7e5"))
        assertEquals("a7a8n", UciParser.besterZug("bestmove a7a8n"))
        assertNull(UciParser.besterZug("bestmove (none)"))
    }
}
