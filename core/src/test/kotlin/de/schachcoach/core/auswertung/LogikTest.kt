package de.schachcoach.core.auswertung

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Variante
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.*
import org.junit.Assert.*
import org.junit.Test

private fun zug(
    nr: Int, verlust: Double = 0.0, seite: Side = Side.WHITE, keys: List<String> = emptyList(),
    idee: List<String> = emptyList(), matt: Int? = null, einzig: Boolean = false,
): ZugBewertung {
    val e = Bewertung.einstufung(verlust, verlust == 0.0)
    return ZugBewertung(
        "", "e2e4", "Nf3", seite, nr, e, verlust, 60.0, 60.0 - verlust, Bewertung.genauigkeit(verlust),
        Wertung.Cp(0), Wertung.Cp(0), keys.map { Aussage(it) },
        if (verlust > 0) Alternative("d2d4", "d4", idee.map { Aussage(it) }) else null, matt, einzig,
        taktischerGewinn = true,
    )
}

class LogikTest {
    private fun werte(z: List<ZugBewertung>, frueher: List<PartieKennzahlen> = emptyList(), farbe: Nutzerfarbe = Nutzerfarbe.WEISS) =
        Auswertungslogik.erstelle(z, farbe, frueher)

    private fun staerken(vararg z: ZugBewertung) = werte(z.toList()).staerken.map { it.schluessel }

    private fun texteOk(a: Auswertung) {
        val alle = a.staerken + a.fortschritt + a.schwerpunkte.flatMap { listOf(it.problem, it.uebung) }
        // Argumente für gut./idee.-Schlüssel fehlen in den Attrappen; hier nur Auswertungstexte.
        alle.forEach { assertFalse(DeutscheTexte.text(it).contains('{')) }
    }

    @Test fun staerkeMattUndTaktik() {
        val l = staerken(zug(1, keys = listOf("gut.gabel")), zug(2, keys = listOf("matt.gegeben")))
        assertEquals(listOf("staerke.matt", "staerke.taktik"), l)
        val ohne = staerken(zug(1, verlust = 20.0, keys = listOf("gabel.erlaubt")), zug(2))
        assertFalse("staerke.matt" in ohne || "staerke.taktik" in ohne)
    }

    @Test fun staerkeEntwicklungUndRochade() {
        val l = staerken(
            zug(1, keys = listOf("gut.entwicklung")), zug(2, keys = listOf("gut.entwicklung")),
            zug(3, keys = listOf("gut.entwicklung")), zug(4, keys = listOf("gut.rochade")),
        )
        assertTrue("staerke.entwicklung" in l && "staerke.rochade" in l)
        val ohne = staerken(zug(1, keys = listOf("gut.entwicklung")), zug(14, keys = listOf("gut.rochade")))
        assertFalse("staerke.entwicklung" in ohne || "staerke.rochade" in ohne)
    }

    @Test fun staerkeSerieBesteEroeffnung() {
        val a = werte((1..10).map { zug(it) })
        assertEquals(listOf("staerke.serie", "staerke.beste_zuege", "staerke.eroeffnung"), a.staerken.map { it.schluessel })
        texteOk(a)
        val b = werte((1..10).map { zug(it, verlust = if (it % 3 == 0) 8.0 else 2.0) })
        assertEquals(listOf("staerke.keine"), b.staerken.map { it.schluessel })
        texteOk(b)
    }

    @Test fun staerkeKeinePatzerUndEinzelnerZug() {
        val a = werte((1..15).map { zug(it, verlust = 6.0) })
        assertEquals(listOf("staerke.keine_patzer"), a.staerken.map { it.schluessel })
        val b = werte((1..15).map { zug(it, verlust = if (it == 4) 30.0 else 6.0) })
        assertEquals(listOf("staerke.keine"), b.staerken.map { it.schluessel })
        val c = werte(listOf(zug(1, verlust = 30.0), zug(2), zug(3, verlust = 30.0)))
        assertEquals(listOf("staerke.einzelner_zug"), c.staerken.map { it.schluessel })
        assertEquals("In Zug 2 hast du mit Sf3 den besten Zug gefunden.", DeutscheTexte.text(c.staerken[0]))
        // Ein erzwungener Zug ist keine Leistung.
        assertEquals(listOf("staerke.keine"), werte(listOf(zug(1, einzig = true))).staerken.map { it.schluessel })
    }

    @Test fun jederSchwerpunktPositivUndNegativ() {
        val faelle = mapOf(
            Schwerpunktart.MATT_VERPASST to zug(20, verlust = 2.0, matt = 3),
            Schwerpunktart.MATT_ZUGELASSEN to zug(20, 40.0, keys = listOf("matt.zugelassen")),
            Schwerpunktart.GABELN to zug(20, 20.0, keys = listOf("gabel.erlaubt")),
            Schwerpunktart.HAENGENDE_FIGUREN to zug(20, 20.0, keys = listOf("figur.entbloesst")),
            Schwerpunktart.CHANCEN to zug(20, 12.0, idee = listOf("idee.gabel")),
            Schwerpunktart.MATERIAL to zug(20, 12.0, keys = listOf("material.verlust")),
            Schwerpunktart.KOENIG to zug(20, 7.0, keys = listOf("koenig.schild")),
            Schwerpunktart.EROEFFNUNG to zug(4, 7.0, idee = listOf("idee.entwicklung")),
            Schwerpunktart.RECHNEN to zug(20, 25.0),
        )
        assertEquals(Schwerpunktart.values().toSet(), faelle.keys)
        for ((art, z) in faelle) {
            val a = werte(listOf(z))
            assertEquals(listOf(art), a.schwerpunkte.map { it.art })
            texteOk(a)
            // Negativ: dieselbe Lage beim Gegner zählt nicht.
            assertTrue(werte(listOf(z.copy(seite = Side.BLACK))).schwerpunkte.isEmpty())
        }
        val sauber = werte(listOf(zug(1), zug(2, verlust = 3.0, keys = listOf("gabel.erlaubt")), zug(3, verlust = 6.0)))
        assertTrue(sauber.schwerpunkte.isEmpty())
        assertTrue(sauber.zusammenfassung().contains("kein klarer Trainingsschwerpunkt"))
    }

    @Test fun hoechstensDreiSchwerpunkte() {
        val a = werte(listOf(
            zug(20, 40.0, keys = listOf("matt.zugelassen")), zug(21, 30.0, keys = listOf("gabel.erlaubt")),
            zug(22, 20.0, keys = listOf("figur.schlagbar")), zug(23, 11.0, keys = listOf("material.verlust")),
        ))
        assertEquals(listOf(Schwerpunktart.MATT_ZUGELASSEN, Schwerpunktart.GABELN, Schwerpunktart.HAENGENDE_FIGUREN),
            a.schwerpunkte.map { it.art })
    }

    @Test fun wendepunkteUndGegnerperspektive() {
        val z = listOf(zug(1, 12.0), zug(1, 50.0, Side.BLACK, listOf("matt.zugelassen")), zug(2, 3.0), zug(3, 30.0), zug(4, 11.0))
        val a = werte(z)
        assertEquals(listOf(1, 3, 0), a.wendepunkte.sortedByDescending { it.bewertung.verlust }.map { it.index })
        val gegner = a.wendepunkte.first { it.index == 1 }
        assertFalse(gegner.vonNutzer)
        assertEquals("Zug 1: Dein Gegner spielte Sf3. Deine Gewinnchance stieg dadurch von 40 % auf 90 %.",
            DeutscheTexte.text(gegner.erklaerung.single()))
        assertEquals(listOf("gegner.zug"), a.zuege[1].aussagen.map { it.schluessel })
        assertEquals("Dein Gegner spielte Sf3.", DeutscheTexte.text(a.zuege[1].aussagen[0]))
        assertTrue(werte(listOf(zug(1, 9.0))).wendepunkte.isEmpty())
        assertTrue(werte(z, farbe = Nutzerfarbe.BEIDE).wendepunkte.all { it.vonNutzer })
    }

    @Test fun fortschritt() {
        val z = (1..20).map { zug(it) }
        assertTrue(werte(z).fortschritt.isEmpty())
        assertTrue(werte(z, listOf(PartieKennzahlen(0.0, 0, 0, 0, 0))).fortschritt.isEmpty())
        fun k(g: Double, patzer: Int) = listOf(PartieKennzahlen(g, 20, patzer, 0, 0))
        fun keys(zz: List<ZugBewertung>, f: List<PartieKennzahlen>) = werte(zz, f).fortschritt.map { it.schluessel }
        assertEquals(listOf("fortschritt.genauigkeit_besser", "fortschritt.patzer_weniger"), keys(z, k(70.0, 3)))
        assertEquals(listOf("fortschritt.genauigkeit_gleich"), keys(z, k(99.0, 0)))
        val schwach = (1..20).map { zug(it, 20.0) }
        assertEquals(listOf("fortschritt.genauigkeit_schlechter", "fortschritt.patzer_mehr"), keys(schwach, k(90.0, 1)))
        texteOk(werte(schwach, k(90.0, 1)))
        texteOk(werte(z, k(70.0, 3)))
        assertTrue(werte(z, k(70.0, 3)).zusammenfassung().contains("Fortschritt:"))
        assertFalse(werte(z).zusammenfassung().contains("Fortschritt:"))
    }

    @Test fun farbwahlBestimmtKennzahlen() {
        val z = listOf(zug(1), zug(1, 40.0, Side.BLACK))
        assertEquals(1, werte(z).kennzahlen!!.zuege)
        assertEquals(1, werte(z, farbe = Nutzerfarbe.SCHWARZ).kennzahlen!!.patzer)
        assertEquals(2, werte(z, farbe = Nutzerfarbe.BEIDE).kennzahlen!!.zuege)
        val leer = werte(emptyList())
        assertNull(leer.kennzahlen)
        assertEquals(listOf("staerke.keine"), leer.staerken.map { it.schluessel })
    }

    @Test fun hinweisAussagenPositivUndNegativ() {
        val geber = Hinweisgeber(object : de.schachcoach.core.engine.Engine {
            override suspend fun analysiere(fen: String, optionen: de.schachcoach.core.engine.Suchoptionen, fortschritt: (Suchergebnis) -> Unit) = error("unbenutzt")
            override suspend fun besterZug(fen: String, staerke: de.schachcoach.core.engine.Spielstaerke, zeitMs: Long) = null
            override suspend fun neuesSpiel() {}
            override fun stopp() {}
            override fun beenden() {}
        })
        fun h(fen: String, w: Wertung, u: String) =
            geber.ausAnalyse(Suchergebnis(fen, listOf(Variante(1, w, 1, listOf(u))), u, false))!!
        fun keys(x: Hinweis) = x.begruendung.map { it.schluessel }
        val einzig = h("7k/8/8/8/8/8/6q1/7K w - - 0 1", Wertung.Cp(0), "h1g2")
        assertTrue("hinweis.einzig" in keys(einzig))
        val droht = h("kbK5/pp6/RP6/8/8/8/8/8 b - - 1 1", Wertung.Matt(-1), "b7a6")
        assertTrue("hinweis.matt_droht" in keys(droht))
        val still = h("4k3/8/8/8/8/8/P7/4K3 w - - 0 1", Wertung.Cp(100), "a2a3")
        assertEquals(listOf("hinweis.engine"), keys(still))
        assertFalse("hinweis.einzig" in keys(still) || "hinweis.matt_droht" in keys(still))
        val matt = h("kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1", Wertung.Matt(2), "a1a6")
        assertTrue("idee.matt" in keys(matt))
        (einzig.begruendung + droht.begruendung + still.begruendung + matt.begruendung)
            .forEach { assertFalse(DeutscheTexte.text(it).contains('{')) }
        assertNull(geber.ausAnalyse(Suchergebnis("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1", emptyList(), null, false)))
    }
}
