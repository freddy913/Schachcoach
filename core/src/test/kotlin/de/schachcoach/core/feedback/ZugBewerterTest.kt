package de.schachcoach.core.feedback

import de.schachcoach.core.engine.*
import de.schachcoach.core.engine.intern.*
import org.junit.Assert.*
import org.junit.Test

/** Bewertung mit vorgegebenen Engine-Werten (ohne Prozess). */
class ZugBewerterTest {
    private val turm = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1"

    private fun suche(fen: String, w: Wertung, vararg pv: String) =
        Suchergebnis(fen, listOf(Variante(1, w, 10, pv.toList())), pv.first(), false)

    private fun danach(fen: String, u: String) = brett(fen).let { it.nach(it.zugVonUci(u)!!).fen }

    private fun bewerte(fen: String, zug: String, vor: Wertung, bester: String, nach: Wertung?, antwort: String = "g8h8") =
        ZugBewerter.bewerte(fen, zug, suche(fen, vor, bester), nach?.let { suche(danach(fen, zug), it, antwort) })

    private fun ZugBewertung.hat(k: String) = aussagen.any { it.schluessel == k }
    private fun ZugBewertung.warum(k: String) = alternative?.warum.orEmpty().any { it.schluessel == k }
    private fun ZugBewertung.allesUebersetzbar() {
        (aussagen + alternative?.warum.orEmpty()).forEach { assertFalse(DeutscheTexte.text(it).contains('{')) }
    }

    @Test fun mattzug() {
        val b = bewerte(turm, "d1d8", Wertung.Matt(1), "d1d8", null)
        assertEquals(Einstufung.BESTER, b.einstufung)
        assertTrue(b.hat("matt.gegeben"))
        assertNull(b.alternative)
        assertNull(b.mattVerpasst)
        assertEquals("Rd8#", b.san)
        b.allesUebersetzbar()
        assertFalse(bewerte(turm, "d1d2", Wertung.Cp(0), "d1d2", Wertung.Cp(0)).hat("matt.gegeben"))
    }

    @Test fun verpasstesMattWirdAuchBeiGewinnstellungErwaehnt() {
        val b = bewerte(turm, "d1d7", Wertung.Matt(1), "d1d8", Wertung.Cp(-900))
        assertEquals(1, b.mattVerpasst)
        assertTrue(b.hat("matt.verpasst"))
        assertTrue(b.hat("matt.trotzdem_gewonnen"))
        assertTrue(b.warum("idee.matt_gegeben"))
        assertEquals("d1d8", b.alternative!!.zugUci)
        assertEquals("Td8# hätte ein erzwungenes Matt in 1 Zug eingeleitet.",
            DeutscheTexte.text(b.aussagen.first()))
        b.allesUebersetzbar()
        val ohne = bewerte(turm, "d1d7", Wertung.Cp(500), "d1d8", Wertung.Cp(-500))
        assertNull(ohne.mattVerpasst)
        assertFalse(ohne.hat("matt.verpasst") || ohne.hat("matt.trotzdem_gewonnen"))
        // Gewinnstellung weg: kein Trost.
        assertFalse(bewerte(turm, "d1d7", Wertung.Matt(1), "d1d8", Wertung.Cp(0)).hat("matt.trotzdem_gewonnen"))
    }

    @Test fun laengeresMatt() {
        val b = bewerte(turm, "d1d7", Wertung.Matt(1), "d1d8", Wertung.Matt(-3)) // drei Züge später
        assertTrue(b.hat("matt.eingeleitet"))
        assertTrue(b.hat("matt.laenger"))
        assertNull(b.mattVerpasst)
        b.allesUebersetzbar()
        // Normales Fortschreiten von Matt in 3 zu Matt in 2.
        val n = bewerte(turm, "d1d7", Wertung.Matt(3), "d1d8", Wertung.Matt(-2))
        assertFalse(n.hat("matt.laenger"))
    }

    @Test fun mattZugelassenOderUnvermeidbar() {
        val b = bewerte(turm, "d1d7", Wertung.Cp(0), "d1e1", Wertung.Matt(2))
        assertTrue(b.hat("matt.zugelassen"))
        assertFalse(b.hat("matt.unvermeidbar") || b.hat("matt.eingeleitet"))
        assertEquals(Einstufung.PATZER, b.einstufung)
        b.allesUebersetzbar()
        val u = bewerte(turm, "d1d7", Wertung.Matt(-2), "d1e1", Wertung.Matt(1))
        assertTrue(u.hat("matt.unvermeidbar"))
        assertFalse(u.hat("matt.zugelassen"))
        u.allesUebersetzbar()
    }

    @Test fun patt() {
        val fen = "7k/8/6K1/8/8/8/5Q2/8 w - - 0 1"
        val b = ZugBewerter.bewerte(fen, "f2f7", suche(fen, Wertung.Matt(1), "f2f8"), null)
        assertTrue(b.hat("patt.gegeben"))
        assertEquals(50.0, b.gewinnNachher, 0.0)
        assertTrue(b.hat("matt.verpasst"))
        b.allesUebersetzbar()
        assertFalse(bewerte(fen, "f2f3", Wertung.Matt(1), "f2f8", Wertung.Matt(-2), "h8g8").hat("patt.gegeben"))
    }

    @Test fun alternativeBesserEtwasBesserSicher() {
        val fen = "4k3/8/8/4p3/8/5N2/8/4K3 w - - 0 1"
        val schlecht = bewerte(fen, "f3d4", Wertung.Cp(300), "f3e5", Wertung.Cp(300), "e5d4")
        assertEquals(Einstufung.PATZER, schlecht.einstufung)
        assertTrue(schlecht.warum("alternative.besser"))
        assertTrue(schlecht.warum("alternative.sicher"))
        assertFalse(schlecht.warum("alternative.etwas_besser"))
        schlecht.allesUebersetzbar()
        val knapp = bewerte(fen, "f3h4", Wertung.Cp(20), "f3e5", Wertung.Cp(0), "e8e7")
        assertEquals(Einstufung.GUT, knapp.einstufung)
        assertTrue(knapp.warum("alternative.etwas_besser"))
        assertFalse(knapp.warum("alternative.besser") || knapp.warum("alternative.sicher"))
        knapp.allesUebersetzbar()
    }

    @Test fun ersterEngineZugHatKeinenVerlust() {
        val b = bewerte(turm, "d1e1", Wertung.Cp(200), "d1e1", Wertung.Cp(0))
        assertEquals(Einstufung.BESTER, b.einstufung)
        assertEquals(0.0, b.verlust, 0.0)
        assertNull(b.alternative)
    }

    @Test fun schlechteZuegeBekommenKeinLob() {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val b = bewerte(start, "g1f3", Wertung.Cp(300), "e2e4", Wertung.Cp(300), "e7e5")
        assertTrue(b.aussagen.none { it.schluessel.startsWith("gut.") })
    }

    @Test fun deutscheNotation() {
        assertEquals("Sf3 Lb5+ Txd8=D O-O-O Dh5#",
            listOf("Nf3", "Bb5+", "Rxd8=Q", "O-O-O", "Qh5#").joinToString(" ") { deutscheSan(it) })
    }
}
