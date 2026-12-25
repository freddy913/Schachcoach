package de.schachcoach.core.schach

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import com.github.bhlangonijr.chesslib.move.MoveList
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZuegeTest {

    private val kiwi = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"

    private fun zug(fen: String, uci: String) = assertNotNull(Zuege.vonUci(fen, uci), "$uci in $fen")

    private fun perft(b: Board, d: Int): Long {
        val z = MoveGenerator.generateLegalMoves(b)
        if (d == 1) return z.size.toLong()
        var s = 0L
        for (m in z) { b.doMove(m); s += perft(b, d - 1); b.undoMove() }
        return s
    }

    @Test fun perftBekannteWerte() {
        assertEquals(197281, perft(brett(GRUNDSTELLUNG_FEN), 4))
        assertEquals(97862, perft(brett(kiwi), 3))
        assertEquals(43238, perft(brett("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"), 4))
        assertEquals(9467, perft(brett("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"), 3))
        assertEquals(62379, perft(brett("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"), 3))
        // über die eigene Schnittstelle (FEN-Rundlauf je Zug)
        assertEquals(2039, Zuege.legaleZuege(kiwi).sumOf { Zuege.legaleZuege(Zuege.anwenden(kiwi, it)).size })
    }

    @Test fun rochadeBeideSeiten() {
        val fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        for ((uci, san) in listOf("e1g1" to "O-O", "e1c1" to "O-O-O")) {
            val z = zug(fen, uci)
            assertEquals(san, Zuege.san(fen, z))
            assertTrue(Zugart.ROCHADE in Zuege.art(fen, z))
        }
        val nach = Zuege.anwenden(fen, zug(fen, "e1c1"))
        assertEquals("r3k2r/8/8/8/8/8/8/2KR3R b kq - 1 1", nach)
        assertEquals("r4rk1/8/8/8/8/8/8/2KR3R w - - 2 2", Zuege.anwenden(nach, zug(nach, "e8g8")))
        assertNull(Zuege.vonUci(nach, "e8c8")) // Turm d1 bedroht d8
    }

    @Test fun verboteneRochade() {
        fun rochaden(fen: String) = Zuege.legaleZuege(fen, Square.E1).map { it.toString() }.filter { it == "e1g1" || it == "e1c1" }
        assertEquals(emptyList(), rochaden("4k3/8/8/8/8/8/4r3/R3K2R w KQ - 0 1")) // im Schach
        assertEquals(listOf("e1c1"), rochaden("4k3/8/8/8/8/8/5r2/R3K2R w KQ - 0 1")) // f1 bedroht
        assertEquals(listOf("e1g1"), rochaden("4k3/8/8/8/8/8/8/RN2K2R w KQ - 0 1")) // b1 besetzt
        assertEquals(listOf("e1c1", "e1g1"), rochaden("1r2k3/8/8/8/8/8/8/R3K2R w KQ - 0 1").sorted()) // b1 bedroht ist erlaubt
        assertEquals(emptyList(), rochaden("4k3/8/8/8/8/8/8/R3K2R w - - 0 1")) // kein Recht
    }

    @Test fun enPassant() {
        val fen = "4k3/8/8/3Pp3/8/8/8/4K3 w - e6 0 1"
        val z = zug(fen, "d5e6")
        assertEquals("dxe6", Zuege.san(fen, z))
        assertEquals(setOf(Zugart.SCHLAG, Zugart.EN_PASSANT), Zuege.art(fen, z))
        assertEquals("4k3/8/4P3/8/8/8/8/4K3 b - - 0 1", Zuege.anwenden(fen, z))
        // gefesselt: Schlag würde den König freilegen
        assertNull(Zuege.vonUci("8/8/8/K2Pp2r/8/8/8/4k3 w - e6 0 1", "d5e6"))
    }

    @Test fun umwandlung() {
        val fen = "3r3k/4P3/8/8/8/8/8/4K3 w - - 0 1"
        assertEquals(8, Zuege.legaleZuege(fen, Square.E7).size)
        assertEquals("e8=Q+", Zuege.san(fen, zug(fen, "e7e8q")))
        assertEquals("e8=N", Zuege.san(fen, zug(fen, "e7e8n")))
        assertEquals("exd8=R+", Zuege.san(fen, zug(fen, "e7d8r")))
        assertEquals("exd8=D+", Zuege.sanDeutsch(Zuege.san(fen, zug(fen, "e7d8q"))))
        assertEquals("exd8=B", Zuege.san(fen, zug(fen, "e7d8b")))
        assertTrue(Zugart.UMWANDLUNG in Zuege.art(fen, zug(fen, "e7e8b")))
        val schwarz = "4k3/8/8/8/8/8/p7/4K3 b - - 0 1"
        assertEquals("a1=Q+", Zuege.san(schwarz, zug(schwarz, "a2a1q")))
        assertEquals("K D T L S", Zuege.sanDeutsch("K Q R B N"))
    }

    @Test fun schachMattPatt() {
        val matt = "6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1"
        assertEquals("Ra8#", Zuege.san(matt, zug(matt, "a1a8")))
        assertEquals(setOf(Zugart.SCHACH, Zugart.MATT), Zuege.art(matt, zug(matt, "a1a8")))
        val st = Zuege.status(Zuege.anwenden(matt, zug(matt, "a1a8")))
        assertEquals(Spielzustand.MATT, st.zustand)
        assertEquals("1-0", st.ergebnis)
        val schach = "4k3/8/8/8/8/8/8/R3K3 w - - 0 1"
        assertEquals(setOf(Zugart.SCHACH), Zuege.art(schach, zug(schach, "a1a8")))
        assertTrue(Zuege.status(Zuege.anwenden(schach, zug(schach, "a1a8"))).imSchach)
        val patt = "7k/8/5QK1/8/8/8/8/8 w - - 0 1"
        assertEquals(setOf(Zugart.PATT), Zuege.art(patt, zug(patt, "f6f7")))
        assertEquals(Spielzustand.PATT, Zuege.status(Zuege.anwenden(patt, zug(patt, "f6f7"))).zustand)
    }

    @Test fun remis() {
        fun z(fen: String) = Zuege.status(fen).zustand
        assertEquals(Spielzustand.REMIS_MATERIAL, z("4k3/8/8/8/8/8/8/4K3 w - - 0 1"))
        assertEquals(Spielzustand.REMIS_MATERIAL, z("4k3/8/8/8/8/8/8/2B1K3 w - - 0 1"))
        assertEquals(Spielzustand.REMIS_MATERIAL, z("4kb2/8/8/8/8/8/8/2B1K3 w - - 0 1")) // gleiche Feldfarbe
        assertEquals(Spielzustand.LAEUFT, z("2b1k3/8/8/8/8/8/8/2B1K3 w - - 0 1"))
        assertEquals(Spielzustand.LAEUFT, z("4k3/8/8/8/8/8/8/1NN1K3 w - - 0 1"))
        assertEquals(Spielzustand.REMIS_50_ZUEGE, z("4k3/8/8/8/8/8/8/R3K3 w - - 100 80"))
        val baum = Zugbaum()
        for (s in "Nf3 Nf6 Ng1 Ng8 Nf3 Nf6 Ng1".split(" ")) baum.ziehSan(s)!!
        assertEquals(Spielzustand.LAEUFT, baum.stand.status().zustand)
        baum.ziehSan("Ng8")!!
        assertEquals(Spielzustand.REMIS_WIEDERHOLUNG, baum.stand.status().zustand)
    }

    @Test fun eindeutigkeit() {
        val fen = "4k3/8/8/8/R6R/8/8/R3K3 w - - 0 1"
        assertEquals("R1a2", Zuege.san(fen, zug(fen, "a1a2")))
        assertEquals("Rab4", Zuege.san(fen, zug(fen, "a4b4")))
        val damen = "7k/8/8/8/4Q2Q/8/8/1K5Q w - - 0 1"
        assertEquals("Qh4e1+", Zuege.san(damen, zug(damen, "h4e1")))
        // gefesselter Konkurrent zählt nicht
        val fessel = "4k3/4r3/8/8/8/2N5/4N3/4K3 w - - 0 1"
        assertEquals("Nd5", Zuege.san(fessel, zug(fessel, "c3d5")))
        assertEquals("c3d5", Zuege.vonSan(fessel, "Ncd5").toString())
        assertNull(Zuege.vonSan("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1", "Nd2"))
    }

    /** Eigene SAN gegen chesslib auf vielen Zufallsstellungen, dazu vonSan als Umkehrung. */
    @Test fun sanGegenChesslib() {
        val zufall = Random(1)
        var geprueft = 0
        for (spiel in 0 until 60) {
            var fen = if (spiel % 2 == 0) GRUNDSTELLUNG_FEN else kiwi
            for (ply in 0 until 80) {
                val zuege = Zuege.legaleZuege(fen)
                if (zuege.isEmpty()) break
                val z = zuege.random(zufall)
                val san = Zuege.san(fen, z)
                val liste = MoveList(fen).apply { add(z) }
                assertEquals(liste.toSanArray()[0], san, "$fen $z")
                assertEquals(z, Zuege.vonSan(fen, san), "$fen $san")
                fen = Zuege.anwenden(fen, z)
                geprueft++
            }
        }
        assertTrue(geprueft > 3000)
        assertFalse(Zuege.legaleZuege(kiwi).isEmpty())
    }
}
