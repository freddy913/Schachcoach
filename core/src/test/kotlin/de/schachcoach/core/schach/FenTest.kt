package de.schachcoach.core.schach

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FenTest {

    private fun fehler(fen: String) = assertIs<FenErgebnis.Fehler>(FenPruefer.pruefe(fen), fen).gruende

    @Test fun gueltigUndFehlendeZaehler() {
        assertEquals(GRUNDSTELLUNG_FEN, (FenPruefer.pruefe(GRUNDSTELLUNG_FEN) as FenErgebnis.Ok).fen)
        assertEquals("4k3/8/8/8/8/8/8/4K2R w K - 0 1", (FenPruefer.pruefe(" 4k3/8/8/8/8/8/8/4K2R  w K ") as FenErgebnis.Ok).fen)
        assertEquals("4k3/8/8/8/8/8/8/4K3 b - - 0 1", (FenPruefer.pruefe("4k3/8/8/8/8/8/8/4K3 b") as FenErgebnis.Ok).fen)
    }

    @Test fun syntax() {
        for (s in listOf(
            "", "abc", "8/8/8 w - -", "9/8/8/8/8/8/8/8 w - -", "44/8/8/8/8/8/8/8 w", "4k3/8/8/8/8/8/8/4K2 w",
            "4k3/8/8/8/8/8/8/4KX2 w", "4k3/8/8/8/8/8/8/4K3 x", "4k3/8/8/8/8/8/8/4K3 w KK", "4k3/8/8/8/8/8/8/4K3 w AH",
            "4k3/8/8/8/8/8/8/4K3 w - e4", "4k3/8/8/8/8/8/8/4K3 w - - x 1", "4k3/8/8/8/8/8/8/4K3 w - - 0 -1",
            "4k3/8/8/8/8/8/8/4K3 w - - 0 1 7", "4k3/pppppppppp/8/8/8/8/8/4K3 w"
        )) assertEquals(listOf(StellungsFehler.SYNTAX), fehler(s), s)
    }

    @Test fun jedeFehlerart() {
        assertTrue(StellungsFehler.WEISSER_KOENIG_FEHLT in fehler("4k3/8/8/8/8/8/8/8 w - -"))
        assertTrue(StellungsFehler.SCHWARZER_KOENIG_FEHLT in fehler("8/8/8/8/8/8/8/4K3 w - -"))
        assertEquals(listOf(StellungsFehler.ZU_VIELE_KOENIGE), fehler("4k3/8/8/8/8/8/8/3KK3 w - -"))
        assertEquals(listOf(StellungsFehler.BAUER_AUF_GRUNDREIHE), fehler("P3k3/8/8/8/8/8/8/4K3 w - -"))
        assertEquals(listOf(StellungsFehler.ZU_VIELE_FIGUREN), fehler("4k3/8/8/8/8/P7/PPPPPPPP/4K3 w - -"))
        assertEquals(listOf(StellungsFehler.ZU_VIELE_FIGUREN), fehler("4k3/8/8/8/8/8/PPPPPPPP/QQ2K3 w - -"))
        assertEquals(listOf(StellungsFehler.GEGNER_STEHT_IM_SCHACH), fehler("4k3/8/8/8/8/8/8/4RK2 w - -"))
        assertEquals(listOf(StellungsFehler.GEGNER_STEHT_IM_SCHACH), fehler("8/8/8/8/8/8/4k3/4K3 w - -"))
        assertEquals(listOf(StellungsFehler.ROCHADE_UNMOEGLICH), fehler("4k3/8/8/8/8/8/8/3K3R w K -"))
        assertEquals(listOf(StellungsFehler.ROCHADE_UNMOEGLICH), fehler("4k3/8/8/8/8/8/8/4K3 w q -"))
        assertEquals(listOf(StellungsFehler.EN_PASSANT_UNMOEGLICH), fehler("4k3/8/8/8/8/8/8/4K3 w - e6"))
        assertEquals(listOf(StellungsFehler.EN_PASSANT_UNMOEGLICH), fehler("4k3/8/8/4p3/8/8/8/4K3 w - e3"))
        assertEquals(listOf(StellungsFehler.SPIEL_BEENDET), fehler("R5k1/5ppp/8/8/8/8/8/4K3 b - -")) // Matt
        assertEquals(listOf(StellungsFehler.SPIEL_BEENDET), fehler("7k/5Q2/6K1/8/8/8/8/8 b - -")) // Patt
    }

    @Test fun editor() {
        var e = Stellungsentwurf.leer()
            .setze(Square.E1, Piece.WHITE_KING).setze(Square.H1, Piece.WHITE_ROOK)
            .setze(Square.A1, Piece.WHITE_ROOK).setze(Square.E8, Piece.BLACK_KING)
        assertTrue(e.rochade.isEmpty())
        e = e.rochadeAusGrundstellung()
        assertEquals(setOf(Rochade.WEISS_KURZ, Rochade.WEISS_LANG), e.rochade)
        assertEquals("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1", e.toFen())
        e = e.entferne(Square.H1) // Recht verfällt mit dem Turm
        assertEquals(setOf(Rochade.WEISS_LANG), e.rochade)
        assertEquals(e, e.mitRochade(Rochade.SCHWARZ_KURZ, true))
        assertTrue(e.mitRochade(Rochade.WEISS_LANG, false).rochade.isEmpty())
        assertEquals(Side.BLACK, e.mitZugrecht(Side.BLACK).amZug)
        assertIs<FenErgebnis.Ok>(e.pruefe())
        assertIs<FenErgebnis.Fehler>(e.entferne(Square.E8).pruefe())
        assertEquals(GRUNDSTELLUNG_FEN, Stellungsentwurf.grundstellung().toFen())
        assertNull(Stellungsentwurf.vonFen("quatsch"))
        // Import behält auch unmögliche Rechte, damit der Fehler sichtbar wird
        assertIs<FenErgebnis.Fehler>(Stellungsentwurf.vonFen("4k3/8/8/8/8/8/8/4K3 w K -")!!.pruefe())
    }

    @Test fun editorEnPassant() {
        val e = Stellungsentwurf.vonFen("4k3/8/8/3Pp3/8/8/8/4K3 w - -")!!
        assertEquals(listOf(Square.E6), e.moeglicheEnPassant())
        assertEquals(Square.E6, e.mitEnPassant(Square.E6).enPassant)
        assertNull(e.mitEnPassant(Square.A6).enPassant)
        assertNull(e.mitEnPassant(Square.E6).mitZugrecht(Side.BLACK).enPassant)
    }
}
