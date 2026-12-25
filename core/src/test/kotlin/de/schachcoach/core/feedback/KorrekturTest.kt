package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.auswertung.*
import de.schachcoach.core.engine.*
import de.schachcoach.core.engine.intern.*
import org.junit.Assert.*
import org.junit.Test

/** Tests zu den Befunden aus berichte/pruefung_B.md (Nummern wie dort). */
class KorrekturTest {

    private fun gut(fen: String, u: String, voriger: Pair<Square, PieceType>? = null, praefix: String = "gut"): List<Aussage> {
        val b = brett(fen)
        return ZugMerkmale.vorzuege(b, b.zugVonUci(u)!!, praefix, voriger)
    }

    private fun keys(l: List<Aussage>) = l.map { it.schluessel }
    private fun texte(l: List<Aussage>) = DeutscheTexte.texte(l).joinToString(" | ")

    private fun suche(fen: String, vararg v: Pair<Wertung, String>) = Suchergebnis(
        fen, v.mapIndexed { i, (w, pv) -> Variante(i + 1, w, 10, pv.split(" ")) }, v[0].second.substringBefore(' '), false,
    )

    private fun danach(fen: String, u: String) = brett(fen).let { it.nach(it.zugVonUci(u)!!).fen }

    private fun bewerte(
        fen: String, zug: String, vor: List<Pair<Wertung, String>>, nach: Pair<Wertung, String>?,
        voriger: Pair<Square, PieceType>? = null,
    ) = ZugBewerter.bewerte(fen, zug, suche(fen, *vor.toTypedArray()), nach?.let { suche(danach(fen, zug), it) }, voriger)

    private fun cp(x: Int) = Wertung.Cp(x)
    private fun matt(n: Int) = Wertung.Matt(n)

    private fun alle(b: ZugBewertung) = b.aussagen + b.alternative?.warum.orEmpty()
    private fun staerken(vararg b: ZugBewertung) = keys(Auswertungslogik.erstelle(b.toList(), Nutzerfarbe.BEIDE).staerken)

    // 1: Schachgebote
    @Test fun b1_keinRettetBeiSchachgebot() {
        val byrne = gut("r4rk1/pp3pbp/1qp3p1/2B5/2BP2b1/Q1n2N2/P4PPP/3RK2R b K - 1 16", "f8e8")
        assertFalse(texte(byrne), "gut.rettet" in keys(byrne))
        val napoleon = gut("r3k2r/ppp2ppp/3p4/2b1p3/3nP2q/PB4Pn/1PPP1P1K/RNB1QR2 b kq - 0 13", "d4f3")
        assertFalse(texte(napoleon), "gut.rettet" in keys(napoleon))
    }

    @Test fun b1_keinSicherBeiSchachgebot() {
        val fen = "r2qr1k1/p1p2pp1/Ppbb1n1p/2n1p3/2B1P3/1QP2N1P/1P1N1PP1/R1B2RK1 w - - 3 15"
        val b = bewerte(fen, "h3h4", listOf(cp(300) to "c4f7"), cp(300) to "c5b3")
        assertTrue(keys(b.aussagen).any { it.startsWith("figur.") })
        assertFalse(texte(alle(b)), "alternative.sicher" in keys(b.alternative!!.warum))
    }

    @Test fun b1_abzugsschachOhneSchlag() {
        val l = gut("4k3/8/8/2r5/4N3/8/8/4R1K1 w - - 0 1", "e4c5")
        assertFalse(texte(l), keys(l).any { it == "gut.schlag" })
        // Gegenprobe ohne Turm auf e1: der Schlag wird genannt.
        assertTrue("gut.schlag" in keys(gut("4k3/8/8/2r5/4N3/8/8/6K1 w - - 0 1", "e4c5")))
    }

    // 2: Zurückschlagen
    @Test fun b2_damengewinnIstSchlag() {
        val l = gut("rnb1kbnr/ppp1pppp/8/8/8/2N5/PPPP1PqP/R1BQKBNR w KQkq - 0 4", "f1g2", Square.G2 to PieceType.PAWN)
        assertTrue(texte(l), "gut.schlag" in keys(l))
        assertFalse(texte(l), keys(l).any { it.startsWith("gut.zurueckschlagen") })
    }

    @Test fun b2_wiederHerNurBeiAusgleich() {
        val l = gut("r3k2r/ppp2ppp/3p4/4p3/4P3/PBbP4/1PP3q1/R1B1K1n1 w kq - 0 24", "b2c3", Square.C3 to PieceType.KNIGHT)
        assertTrue(texte(l), "gut.zurueckschlagen" in keys(l))
        assertFalse(texte(l), texte(l).contains("wieder her"))
        val aus = gut("1n2k3/8/8/8/3n4/2B5/8/4K3 w - - 0 1", "c3d4", Square.D4 to PieceType.BISHOP)
        assertTrue(texte(aus), texte(aus).contains("zurück und stellst damit das Material wieder her"))
    }

    // 3: falsches Feld
    @Test fun b3_umwandlungRochadeEnPassant() {
        val um = gut("8/r3P1k1/8/8/8/8/6K1/8 w - - 0 40", "e7e8q")
        assertFalse(texte(um), "gut.rettet" in keys(um))
        val ro = gut("4k3/pb3p2/5p2/8/8/8/PPP2P1P/4K2R w K - 0 10", "e1g1")
        assertTrue(texte(ro), texte(ro).contains("deinen Turm auf f1 in Sicherheit"))
        val ep = gut("4k3/6pp/8/8/2pPp3/8/8/4K3 b - d3 0 20", "e4d3")
        assertTrue(texte(ep), texte(ep).contains("den Bauern auf d4"))
    }

    // 4: Taktiklob
    @Test fun b4_keinTaktiklobFuerAlltagszuege() {
        val dxc4 = bewerte("rnbqkbnr/ppp1pppp/8/3p4/2PP4/8/PP2PPPP/RNBQKBNR b KQkq - 0 2", "d5c4",
            listOf(cp(-20) to "d5c4", cp(-25) to "e7e6"), cp(20) to "e2e3 e7e6")
        val lxc4 = bewerte("rnbqkbnr/ppp2ppp/4p3/8/2pP4/4P3/PP3PPP/RNBQKBNR w KQkq - 0 4", "f1c4",
            listOf(cp(30) to "f1c4", cp(-80) to "g1f3"), cp(-30) to "g8f6 g1f3")
        val dxe5 = bewerte("rn1qkbnr/ppp2ppp/3p4/4P3/4P3/5Q2/PPP2PPP/RNB1KB1R b KQkq - 0 5", "d6e5",
            listOf(cp(-160) to "d6e5", cp(-400) to "b8d7"), cp(160) to "f1c4 g8f6")
        for (b in listOf(dxc4, lxc4, dxe5)) assertFalse("${b.san}: ${staerken(b)}", "staerke.taktik" in staerken(b))
    }

    @Test fun b4_damengewinnDurchGabelIstStaerke() {
        val fen = "q3k3/8/8/3N4/8/8/8/4K3 w - - 0 1"
        val b = bewerte(fen, "d5c7", listOf(cp(600) to "d5c7", cp(-700) to "d5b4"), cp(-600) to "e8d7 c7a8")
        assertTrue("staerke.taktik" in staerken(b))
    }

    // 5: Dame früh
    @Test fun b5_keineDameFruehOhneLeichtfiguren() {
        val b = brett("3rk3/ppp3pp/8/8/8/8/PPP3PP/3QK3 w - - 0 1")
        val l = ZugMerkmale.schwaechen(b, b.zugVonUci("d1d3")!!, emptyList())
        assertFalse(texte(l), "entwicklung.dame_frueh" in keys(l))
    }

    private val turm = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1"

    // 6, 7, 8: Matt
    @Test fun b6_gespielterZugMitMattInMultipv() {
        val b = bewerte(turm, "d1d7", listOf(matt(1) to "d1d8", matt(3) to "d1d7"), cp(-900) to "g8f8")
        assertNull(b.mattVerpasst)
        assertFalse(texte(b.aussagen), "matt.verpasst" in keys(b.aussagen))
        assertTrue("matt.laenger" in keys(b.aussagen))
    }

    @Test fun b6_neutralerText() {
        val b = bewerte(turm, "d1d7", listOf(matt(1) to "d1d8"), cp(0) to "g8f8")
        assertEquals("Td8# hätte ein erzwungenes Matt in 1 Zug eingeleitet.", DeutscheTexte.text(b.aussagen.first()))
    }

    @Test fun b7_pfeilAuchBeiBesterEinstufung() {
        val fen = "4r3/1p1nbQ1p/2pk4/P3p1p1/2P3P1/4PP2/P2P1R2/BR4K1 w - - 0 31"
        val b = bewerte(fen, "f7e8", listOf(matt(7) to "b1b7"), cp(-2323) to "d6c5")
        assertEquals(Einstufung.BESTER, b.einstufung)
        assertEquals(7, b.mattVerpasst)
        assertEquals("b1b7", b.alternative?.zugUci)
        assertEquals(listOf("idee.matt"), keys(b.alternative!!.warum))
        assertFalse("staerke.einzelner_zug" in staerken(b))
    }

    @Test fun b8_schnelleresMattErstAbZweiZuegen() {
        fun l(nachher: Int) = bewerte(turm, "d1d7", listOf(matt(3) to "d1d8"), matt(-nachher) to "g8f8").aussagen
        assertFalse("matt.laenger" in keys(l(2))) // d = 0
        assertFalse("matt.laenger" in keys(l(3))) // d = 1
        assertEquals("Mit Td8# wäre das Matt 2 Züge früher gekommen.",
            DeutscheTexte.text(l(4).first { it.schluessel == "matt.laenger" }))
    }

    // 11: Entwicklungszug ist keine Vernachlässigung
    @Test fun b11_entwicklungszugOhneEroeffnungsschwerpunkt() {
        val fen = "r1bqkbnr/pppp3p/2n3p1/4pp2/2P5/1PN1P2P/P2P1PP1/R1BQKBNR b KQkq - 0 5"
        val b = bewerte(fen, "f8e7", listOf(cp(100) to "f8g7"), cp(0) to "d2d4")
        assertEquals(Einstufung.UNGENAUIGKEIT, b.einstufung)
        assertNotEquals(Schwerpunktart.EROEFFNUNG, Auswertungslogik.art(b))
    }

    // 16, 17
    @Test fun b16_umwandlungIstKeinMaterialverlust() {
        val b = brett("8/8/8/8/1k6/8/1B4p1/4K3 w - - 0 1")
        val l = ZugMerkmale.schwaechen(b, b.zugVonUci("b2c3")!!, listOf("b4c3", "e1e2", "g2g1q", "e2f3"))
        assertFalse(texte(l), "material.verlust" in keys(l))
    }

    @Test fun b17_keinSicherNachMatt() {
        val b = bewerte("6k1/5ppp/8/7q/8/8/5PPP/3R2K1 w - - 0 1", "d1d5", listOf(matt(1) to "d1d8"), cp(900) to "h5d5")
        assertTrue(keys(b.aussagen).any { it.startsWith("figur.") })
        assertFalse(texte(alle(b)), "alternative.sicher" in keys(b.alternative!!.warum))
    }
}
