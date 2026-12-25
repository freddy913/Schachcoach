package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.intern.brett
import org.junit.Assert.*
import org.junit.Test

class MerkmaleTest {
    @Test fun tauschBeachtetRoentgenUndFesselung() {
        // Doppelturm gegen einfach gedeckten Bauern: 1 - 5 + 5 > 0.
        assertEquals(1, Merkmale.tauschwert(brett("3r2k1/8/8/3p4/8/8/3R4/3R2K1 w - - 0 1"), Square.D5))
        // Ein Turm gegen gedeckten Bauern lohnt nicht.
        assertEquals(0, Merkmale.tauschwert(brett("3r2k1/8/8/3p4/8/8/8/3R2K1 w - - 0 1"), Square.D5))
        // Der Verteidiger e6 ist gefesselt und zählt nicht.
        assertEquals(1, Merkmale.tauschwert(brett("4k3/8/4p3/3p4/8/8/8/3QR1K1 w - - 0 1"), Square.D5))
    }

    @Test fun angriffUndDeckung() {
        val b = brett("4k3/8/5b2/8/3N4/2P5/8/4K3 w - - 0 1")
        assertEquals(listOf(Square.D4), Merkmale.angegriffene(b, Side.WHITE))
        assertEquals(listOf(Square.C3), Merkmale.ungedeckte(b, Side.WHITE))
        assertTrue(Merkmale.haengende(b, Side.WHITE)!!.isEmpty())
    }

    @Test fun koenigEntwicklungZentrum() {
        val start = brett("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        val k = Merkmale.koenigssicherheit(start, Side.WHITE)
        assertEquals(Koenigssicherheit(0, 3, true), k)
        assertEquals(0, Merkmale.entwickelteLeichtfiguren(start, Side.WHITE))
        assertEquals(0, Merkmale.zentrumskontrolle(start, Side.WHITE))
    }

    @Test fun gefesselte() {
        assertEquals(listOf(Square.F2), Merkmale.gefesselte(brett("4k3/8/8/8/7b/8/5N2/4K3 w - - 0 1"), Side.WHITE))
        assertTrue(Merkmale.gefesselte(brett("4k3/8/8/8/7b/8/5N2/3K4 w - - 0 1"), Side.WHITE).isEmpty())
    }
}
