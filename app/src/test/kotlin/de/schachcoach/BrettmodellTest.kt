package de.schachcoach

import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.core.schach.Zuege
import de.schachcoach.core.schach.Zugbaum
import de.schachcoach.ui.analyse.Zeichen
import de.schachcoach.ui.analyse.anzeigeSan
import de.schachcoach.ui.analyse.zugFolge
import de.schachcoach.ui.analyse.zugListe
import de.schachcoach.ui.brett.bewegungen
import de.schachcoach.ui.brett.feldAnzeige
import de.schachcoach.ui.brett.anzeige
import de.schachcoach.ui.brett.figurenAus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrettmodellTest {
    private fun zuege(fen: String, uci: String): Set<Pair<Square, Square>> {
        val danach = Zuege.anwenden(fen, Zuege.vonUci(fen, uci)!!)
        return bewegungen(figurenAus(fen), figurenAus(danach)).map { it.von to it.nach }.toSet()
    }

    @Test
    fun animationFuerEinfachenZugUndRuecknahme() {
        assertEquals(setOf(Square.E2 to Square.E4), zuege(GRUNDSTELLUNG_FEN, "e2e4"))
        val danach = Zuege.anwenden(GRUNDSTELLUNG_FEN, Zuege.vonUci(GRUNDSTELLUNG_FEN, "e2e4")!!)
        assertEquals(
            listOf(Square.E4 to Square.E2),
            bewegungen(figurenAus(danach), figurenAus(GRUNDSTELLUNG_FEN)).map { it.von to it.nach },
        )
    }

    @Test
    fun animationFuerRochadeEnPassantUmwandlung() {
        assertEquals(
            setOf(Square.E1 to Square.G1, Square.H1 to Square.F1),
            zuege("4k3/8/8/8/8/8/8/4K2R w K - 0 1", "e1g1"),
        )
        assertEquals(setOf(Square.E5 to Square.D6), zuege("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6"))
        assertEquals(setOf(Square.A7 to Square.A8), zuege("7k/P7/8/8/8/8/8/4K3 w - - 0 1", "a7a8q"))
    }

    @Test
    fun grosseSpruengeWerdenNichtAnimiert() {
        assertTrue(bewegungen(figurenAus(GRUNDSTELLUNG_FEN), figurenAus("4k3/8/8/8/8/8/8/4K3")).isEmpty())
    }

    @Test
    fun reinePlatzierungOhneGueltigeStellungWirdGezeigt() {
        assertEquals(2, figurenAus("PP6/8/8/8/8/8/8/8").size)
    }

    @Test
    fun drehenSpiegeltBeideRichtungen() {
        assertEquals(0 to 7, Square.A1.anzeige(false))
        assertEquals(7 to 0, Square.A1.anzeige(true))
        for (s in Square.entries.filter { it != Square.NONE }) for (g in listOf(false, true)) {
            val (spalte, zeile) = s.anzeige(g)
            assertEquals(s, feldAnzeige(spalte, zeile, g))
        }
    }

    @Test
    fun zuglisteMitKlammernUndNummern() {
        val b = Zugbaum()
        b.ziehSan("e4")
        b.ziehSan("e5")
        b.ziehSan("Nf3")
        b.zurueck()
        b.ziehSan("Bc4")
        val text = zugListe(b.stand).joinToString(" ") {
            when (it) {
                is Zeichen.Klammer -> if (it.auf) "(" else ")"
                is Zeichen.Zug -> (it.nummer ?: "") + anzeigeSan(it.san, false) + if (it.haupt) "" else "*"
            }
        }
        assertEquals("1.e4 e5 2.Sf3 ( 2.Lc4* )", text)
    }

    @Test
    fun notation() {
        assertEquals("♘f3", anzeigeSan("Nf3", true))
        assertEquals("Txd8+", anzeigeSan("Rxd8+", false))
        assertEquals("1… e5 2. Sf3", zugFolge("4k3/8/8/8/8/8/8/4K3 b - - 0 1", listOf("e5", "Nf3"), false))
    }
}
