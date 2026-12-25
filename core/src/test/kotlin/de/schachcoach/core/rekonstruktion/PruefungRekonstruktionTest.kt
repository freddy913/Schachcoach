package de.schachcoach.core.rekonstruktion

import de.schachcoach.core.schach.Zugbaum
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Regressionstests zu den Prüfbefunden A2, A3, A6, A10. */
class PruefungRekonstruktionTest {

    private val oper = "e4 e5 Nf3 d6 d4 Bg4 dxe5 Bxf3 Qxf3 dxe5 Bc4 Nf6 Qb3 Qe7 Nc3 c6 Bg5 b5 Nxb5 cxb5 " +
        "Bxb5+ Nbd7 O-O-O Rd8 Rxd7 Rxd7 Rd1 Qe6 Bxd7+ Nxd7 Qb8+ Nxb8 Rd8#"

    // D. Byrne - Fischer, New York 1956
    private val byrne = "Nf3 Nf6 c4 g6 Nc3 Bg7 d4 O-O Bf4 d5 Qb3 dxc4 Qxc4 c6 e4 Nbd7 Rd1 Nb6 Qc5 Bg4 Bg5 Na4 " +
        "Qa3 Nxc3 bxc3 Nxe4 Bxe7 Qb6 Bc4 Nxc3 Bc5 Rfe8+ Kf1 Be6 Bxb6 Bxc4+ Kg1 Ne2+ Kf1 Nxd4+ Kg1 Ne2+ Kf1 Nc3+ " +
        "Kg1 axb6 Qb4 Ra4 Qxb6 Nxd1 h3 Rxa2 Kh2 Nxf2 Re1 Rxe1 Qd8+ Bf8 Nxe1 Bd5 Nf3 Ne4 Qb8 b5 h4 h5 Ne5 Kg7 " +
        "Kg1 Bc5+ Kf1 Ng3+ Ke1 Bb4+ Kd1 Bb3+ Kc1 Ne2+ Kb1 Nc3+ Kc1 Rc2#"

    private fun partie(sans: String, start: String? = null): Zugbaum {
        val b = if (start == null) Zugbaum() else Zugbaum(start)
        for (s in sans.split(" ")) assertNotNull(b.ziehSan(s), s)
        return b
    }

    private fun bilder(b: Zugbaum) = b.stand.hauptvariante().mapIndexed { i, k -> Bild(i, k.fen.substringBefore(' ')) }
    private fun sans(b: Zugbaum) = b.stand.hauptvariante().drop(1).joinToString(" ") { it.san }
    private fun lauf(b: List<Bild>, o: Optionen = Optionen()) = Rekonstrukteur.rekonstruiere(b, o)

    @Test fun dreierLueckeFindetUmwegfreieFolge() {
        val s = "e4 e5 Bc4 Nf6 Bb5 a6 Ba4 b5"
        val b = bilder(partie(s)).filter { it.id != 3 && it.id != 4 }
        val e = lauf(b)
        val u = assertIs<Uebergang.Auswahl>(e.uebergaenge[2])
        val wahl = assertNotNull(u.kandidaten.firstOrNull { it.san == listOf("Bc4", "Nf6", "Bb5") },
            u.kandidaten.map { it.san }.toString())
        assertEquals(listOf("a6", "Ba4", "b5"),
            e.uebergaenge.drop(3).map { assertIs<Uebergang.Klar>(it).kandidat.san.single() })
        val e2 = lauf(b, Optionen(auswahl = mapOf(u.paar to wahl.uci)))
        assertEquals(s, sans(e2.partie!!))
        assertTrue(e2.ignorierteAuswahl.isEmpty())
        val e3 = lauf(b, Optionen(auswahl = mapOf(u.paar to listOf("a2a3"))))
        assertEquals(listOf(u.paar), e3.ignorierteAuswahl)
        assertIs<Uebergang.Auswahl>(e3.uebergaenge[2])
    }

    private fun unveraendert(sans: String, start: String? = null) {
        val p = partie(sans, start)
        val b = bilder(p)
        val e = lauf(b)
        assertEquals(b.map { it.id }, e.reihenfolge, "$sans")
        assertEquals(false, e.umsortiert)
        assertEquals(false, e.wiederholungZusammengefasst)
        assertEquals(sans, sans(assertNotNull(e.partie)))
    }

    @Test fun richtigeFolgeMitWiederholungBleibt() {
        unveraendert("e4 e5 Nf3 Nc6 Ng5 Rb8 Nf3 Ra8")
    }

    @Test fun ruhigesMittelspielBleibt() {
        unveraendert("Qf5 Na4 Nb8 Kh1 Nd5", "r1b2rk1/ppp2ppp/2n2n2/3q4/8/2N5/PPP2PPP/R1BQ1RK1 b - - 0 10")
    }

    @Test fun jedesZweiteUndDritteBildByrneFischer() {
        val alle = bilder(partie(byrne))
        val zuege = byrne.split(" ")
        for (schritt in listOf(2, 3)) {
            val b = alle.filter { it.id % schritt == 0 }
            val t = System.currentTimeMillis()
            val e = lauf(b)
            println("Byrne-Fischer jedes $schritt.: ${System.currentTimeMillis() - t} ms, " +
                "Klar ${e.uebergaenge.count { it is Uebergang.Klar }}, Auswahl ${e.uebergaenge.count { it is Uebergang.Auswahl }}, " +
                "Luecke ${e.uebergaenge.count { it is Uebergang.Luecke }}")
            assertEquals(b.map { it.id }, e.reihenfolge)
            assertTrue(e.uebergaenge.none { it is Uebergang.Luecke }, e.uebergaenge.filterIsInstance<Uebergang.Luecke>().toString())
            for (k in e.uebergaenge.filterIsInstance<Uebergang.Klar>())
                assertEquals(zuege.subList(k.paar.von, k.paar.nach), k.kandidat.san)
            // die echte Folge wird überall angeboten
            for (u in e.uebergaenge.filterIsInstance<Uebergang.Auswahl>())
                assertTrue(u.gekuerzt || u.kandidaten.any { it.san == zuege.subList(u.paar.von, u.paar.nach) },
                    "${u.paar}: ${u.kandidaten.map { it.san }}")
        }
    }

    @Test fun rueckwaertsUebergebenWirdSortiert() {
        val b = bilder(partie("Nf3 Nc6")).reversed()
        val e = lauf(b)
        assertEquals(listOf(0, 1, 2), e.reihenfolge)
        assertTrue(e.umsortiert)
        assertEquals("Nf3 Nc6", sans(e.partie!!))
    }

    @Test fun falschErkanntesBildLoeschtKeineRochade() {
        val b = bilder(partie(oper)).map {
            // Turm a1 in Bild 10 fälschlich als Dame
            if (it.id == 10) it.copy(platzierung = it.platzierung.dropLastWhile { c -> c != '/' } +
                it.platzierung.substringAfterLast('/').replaceFirst('R', 'Q')) else it
        }
        val e = lauf(b)
        val u = e.uebergaenge.single { it.paar == Paar(22, 23) }
        assertEquals(listOf("O-O-O"), assertIs<Uebergang.Klar>(u).kandidat.san)
    }

    @Test fun angenommenesZugrechtWirdGemeldet() {
        val platz = "4k3/8/8/3pP3/8/8/8/R3K3"
        assertEquals(listOf(true), lauf(listOf(Bild(0, platz))).zugrechtAngenommen)
        assertEquals(listOf(false), lauf(listOf(Bild(0, platz, com.github.bhlangonijr.chesslib.Side.WHITE))).zugrechtAngenommen)
        assertEquals(listOf(false), lauf(bilder(Zugbaum())).zugrechtAngenommen)
        assertEquals(listOf(false), lauf(bilder(partie("e4"))).zugrechtAngenommen)
    }
}
