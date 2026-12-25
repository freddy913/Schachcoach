package de.schachcoach.core.schach

import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZugbaumPgnTest {

    private fun Zugbaum.spiele(s: String) = s.split(" ").forEach { assertNotNull(ziehSan(it), it) }
    private fun ZugbaumStand.sans() = hauptvariante().drop(1).joinToString(" ") { it.san }

    /** Struktureller Inhalt ohne IDs. */
    private fun bild(s: ZugbaumStand, id: Int = 0): String {
        val k = s.knoten.getValue(id)
        return "${k.san}|${k.fen}|${k.kommentar}|${k.vorKommentar}|${k.nags}[${k.kinder.joinToString { bild(s, it) }}]"
    }

    private fun rundlauf(b: Zugbaum): Zugbaum {
        val text = Pgn.export(b)
        val p = Pgn.import(text).single()
        assertEquals(emptyList(), p.fehler, text)
        assertEquals(bild(b.stand), bild(p.baum!!.stand), text)
        assertEquals(text, Pgn.export(p.baum!!))
        return p.baum!!
    }

    @Test fun variantenUndNavigation() {
        val b = Zugbaum()
        b.spiele("e4 e5 Nf3")
        val nf3 = b.aktuell.id
        b.zurueck(); b.zurueck()
        b.spiele("c5 Nf3 d6")
        val d6 = b.aktuell.id
        assertEquals("e4 e5 Nf3", b.stand.sans())
        assertFalse(b.stand.istHauptvariante(d6))
        val alt = b.stand
        b.zurHauptvariante()
        assertEquals("e4", b.aktuell.san)
        assertTrue(b.vor()); assertEquals("e5", b.aktuell.san)
        b.zumAnfang(); assertFalse(b.zurueck())
        b.zumEnde(); assertEquals(nf3, b.aktuell.id)
        assertNull(b.ziehSan("Ke3"))
        b.gehZu(d6); b.befoerdere(d6)
        assertEquals("e4 c5 Nf3 d6", b.stand.sans())
        b.loesche(b.stand.pfad(d6)[2].id) // c5 samt Nachfolgern; aktuell fällt auf e4
        assertEquals("e4", b.aktuell.san)
        assertEquals("e4 e5 Nf3", b.stand.sans())
        assertEquals("e4 e5 Nf3", alt.sans()) // alter Schnappschuss unverändert
        assertEquals(d6, alt.aktuellId)
        b.zumAnfang(); b.spiele("e4") // vorhandenes Kind wird wiederverwendet
        assertEquals(4, b.stand.knoten.size)
    }

    @Test fun macheZurHauptvariante() {
        val b = Zugbaum()
        b.spiele("e4"); b.zurueck(); b.spiele("d4 d5"); b.zurueck(); b.spiele("Nf6")
        b.macheZurHauptvariante(b.aktuell.id)
        assertEquals("d4 Nf6", b.stand.sans())
    }

    @Test fun pgnMitVariantenKommentarenEscapes() {
        val b = Zugbaum()
        b.setzeTag("White", "Anna \"die Erste\" \\ Müller")
        b.setzeTag("Black", "Ben")
        b.setzeTag("Annotator", "x]y")
        b.setzeKommentar(0, "Vorab {mit} Klammern (und 1-0)")
        b.spiele("e4 e5 Qh5 Nc6 Bc4 Nf6 Qxf7#")
        b.setzeNags(b.aktuell.id, listOf(1))
        b.setzeKommentar(b.aktuell.id, "Matt!   " + "sehr lang ".repeat(30))
        b.gehZu(b.stand.hauptvariante()[1].id)
        b.spiele("c5 Nf3")
        b.zurueck(); b.spiele("Nc3 Nc6"); b.zurueck(); b.spiele("d6")
        val c5 = b.stand.pfad()[2].id
        b.setzeVorKommentar(c5, "Sizilianisch")
        b.setzeKommentar(c5, "scharf")
        val text = Pgn.export(b)
        assertTrue("[Result \"1-0\"]" in text, text)
        assertTrue("""[White "Anna \"die Erste\" \\ Müller"]""" in text, text)
        assertTrue(text.lines().filter { !it.startsWith("[") }.all { it.length <= 80 }, text)
        val neu = rundlauf(b)
        assertEquals("Anna \"die Erste\" \\ Müller", neu.tags["White"])
        assertEquals("x]y", neu.tags["Annotator"])
    }

    @Test fun pgnSetUpFenUndSchwarzBeginnt() {
        val fen = "4k3/8/8/8/8/8/4p3/R3K3 b Q - 3 40"
        val b = Zugbaum("4k3/8/8/8/8/8/p7/4K2R b K - 3 40")
        b.spiele("a1=Q+ Kd2")
        val text = Pgn.export(b)
        assertTrue("[SetUp \"1\"]" in text && "40... a1=Q+" in text && "41. Kd2" in text, text)
        assertEquals(b.startFen, rundlauf(b).startFen)
        assertNotNull(Zugbaum(fen))
    }

    @Test fun pgnMehrerePartienUndFremdformat() {
        val text = """
            %Kommentarzeile
            [Event "A"]
            [Result "1/2-1/2"]

            1.e4 {erster
            Zug} e5 2.Nf3! (2.f4 ${'$'}6 exf4 {Königsgambit}) 2...Nc6 ; bis Zeilenende
            3. Bb5 a6 1/2-1/2
            [Event "B"]

            1. d4 d5 2. c4 *
            [Event "C"]

            1. e4 e4 2. d4 *

            [Event "D"]
            [FEN "quatsch"]

            1. e4 *
        """.trimIndent()
        val p = Pgn.import(text)
        assertEquals(4, p.size)
        assertEquals("e4 e5 Nf3 Nc6 Bb5 a6", p[0].baum!!.stand.sans())
        assertEquals("erster Zug", p[0].baum!!.stand.hauptvariante()[1].kommentar)
        assertEquals(listOf(1), p[0].baum!!.stand.hauptvariante()[3].nags)
        assertEquals("d4 d5 c4", p[1].baum!!.stand.sans())
        assertEquals(emptyList(), p[1].fehler)
        assertEquals("e4", p[2].baum!!.stand.sans())
        assertEquals(1, p[2].fehler.size)
        assertNull(p[3].baum)
        val zwei = Pgn.import(Pgn.export(listOf(p[0].baum!!, p[1].baum!!)))
        assertEquals(listOf("A", "B"), zwei.map { it.baum!!.tags["Event"] })
        assertEquals("O-O", Pgn.import("1.e4 e5 2.Nf3 Nc6 3.Bc4 Bc5 4.0-0 *").single().baum!!.stand.hauptvariante().last().san)
    }

    @Test fun zufaelligeBaeumeVerlustfrei() {
        val zufall = Random(7)
        repeat(25) {
            val b = Zugbaum()
            repeat(150) {
                when (zufall.nextInt(10)) {
                    0, 1 -> b.zurueck()
                    2 -> b.gehZu(b.stand.knoten.keys.random(zufall))
                    3 -> b.setzeKommentar(b.aktuell.id, listOf("gut", "% a ; b ( ) 1-0 *", "").random(zufall))
                    else -> Zuege.legaleZuege(b.aktuell.fen).randomOrNull(zufall)?.let { z -> b.zieh(z) }
                }
            }
            rundlauf(b)
        }
    }
}
