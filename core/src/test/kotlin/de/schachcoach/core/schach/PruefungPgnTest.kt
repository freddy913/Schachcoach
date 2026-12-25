package de.schachcoach.core.schach

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Regressionstests zu den Prüfbefunden A4, A5, A7, A8, A9. */
class PruefungPgnTest {

    private fun lies(text: String) = Pgn.import(text).single().also { assertEquals(emptyList(), it.fehler, text) }.baum!!
    private fun sans(b: Zugbaum) = b.stand.hauptvariante().drop(1).joinToString(" ") { it.san }
    private fun ergebnis(b: Zugbaum) = Pgn.import(Pgn.export(b)).single().baum!!.tags["Result"]

    @Test fun ergebnisNachWeiterspielen() {
        val b = lies("1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 *")
        b.zumEnde()
        assertNotNull(b.ziehSan("Qxf7#"))
        assertEquals("1-0", ergebnis(b))
        b.loesche(b.aktuell.id)
        assertNotNull(b.ziehSan("d3"))
        assertEquals("*", ergebnis(b))
    }

    @Test fun aufgabeBleibtBisHauptvarianteSichAendert() {
        val b = lies("1. e4 e5 2. Nf3 1-0")
        assertEquals("1-0", ergebnis(b))
        b.gehZu(b.stand.hauptvariante()[1].id)
        assertNotNull(b.ziehSan("c5")) // Nebenvariante
        assertEquals("1-0", ergebnis(b))
        val variante = b.aktuell.id
        b.zumAnfang(); b.zumEnde()
        assertNotNull(b.ziehSan("Nc6"))
        assertEquals("*", ergebnis(b))
        val c = lies("1. e4 e5 (1... c5) 2. Nf3 0-1")
        c.befoerdere(c.stand.knoten.getValue(c.stand.wurzel.kinder[0]).kinder[1])
        assertEquals("e4 c5", sans(c))
        assertEquals("*", ergebnis(c))
        val d = lies("1. e4 e5 (1... c5) 2. Nf3 0-1")
        d.loesche(d.stand.hauptvariante().last().id)
        assertEquals("*", ergebnis(d))
    }

    private fun fremd(text: String, erwartet: String, fehlerZahl: Int = 0): Zugbaum {
        val p = Pgn.import(text)
        assertEquals(1, p.size, "$text -> $p")
        assertEquals(erwartet, sans(p[0].baum!!), text)
        assertEquals(fehlerZahl, p[0].fehler.size, "$text ${p[0].fehler}")
        return p[0].baum!!
    }

    @Test fun nullzugVerwirftNurDieVariante() {
        val b = fremd("1. e4 e5 (1... -- 2. d4 (2. c4 {x} \$1)) 2. Nf3 Nc6 3. Bb5 a6 *", "e4 e5 Nf3 Nc6 Bb5 a6", 1)
        assertEquals(6, b.stand.hauptvariante().size - 1)
        fremd("1. e4 (1. Ke2 Ke7 (1... d5) 2. d4) e5 (1... c5) 2. Nf3 *", "e4 e5 Nf3", 1)
        fremd("(1. d4) 1. e4 e5 *", "e4 e5", 1)
    }

    @Test fun zugnummerOhnePunkt() {
        fremd("1 e4 e5 2 Nf3 *", "e4 e5 Nf3")
    }

    @Test fun neuerungUndBewertungszeichen() {
        for (z in listOf("N", "=", "+=", "=+", "+/-", "-/+", "+-", "-+"))
            fremd("1. e4 e5 2. Nf3 $z Nc6 *", "e4 e5 Nf3 Nc6")
        fremd("1. e4 e5 = 2. Nf3 *", "e4 e5 Nf3")
    }

    @Test fun seltsameTags() {
        assertEquals("2000", fremd("[White-Elo \"2000\"]\n\n1. e4 *", "e4").tags["White-Elo"])
        val b = fremd("[White \"Anna \"Blitz\" B\"]\r\n[Black \"C\"]\r\n\r\n1. e4 *", "e4")
        assertEquals("Anna \"Blitz\" B", b.tags["White"])
        assertEquals("C", b.tags["Black"])
        fremd("[Event \"x\"]\n[Kaputt ohne Wert]\n[Auch \"offen]\n[Black \"C\"]\n\n1. e4 *", "e4")
    }

    @Test fun kommentarVorErsterPartie() {
        val b = fremd("{Meine Sammlung}\n\n[Event \"A\"]\n\n1. e4 *", "e4")
        assertEquals("Meine Sammlung", b.stand.wurzel.kommentar)
        assertEquals("A", b.tags["Event"])
    }

    @Test fun zweiPartienInEinerDatei() {
        val p = Pgn.import("{eins}\n[Event \"A\"]\n\n1 e4 (1. -- ) e5 N 1-0\n\n{zwei}\n[Event \"B\"]\n\n1. d4 *\n")
        assertEquals(listOf("A", "B"), p.map { it.baum!!.tags["Event"] })
        assertEquals(listOf("eins", "zwei"), p.map { it.baum!!.stand.wurzel.kommentar })
        assertEquals(listOf("e4 e5", "d4"), p.map { sans(it.baum!!) })
        assertEquals(listOf("1-0", "*"), p.map { it.baum!!.tags["Result"] })
        assertEquals(listOf(1, 0), p.map { it.fehler.size })
    }

    @Test fun beendeteStellungWirdNormiert() {
        for (fen in listOf("7k/5Q2/6K1/8/8/8/8/8 b", "  7k/5Q2/6K1/8/8/8/8/8 b")) {
            val b = Zugbaum(fen)
            assertEquals("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1", b.startFen)
            assertTrue("[FEN \"7k/5Q2/6K1/8/8/8/8/8 b - - 0 1\"]" in Pgn.export(b))
        }
        assertEquals("7k/5Q2/6K1/8/8/8/8/8 b - - 7 40", Zugbaum("7k/5Q2/6K1/8/8/8/8/8 b - - 7 40").startFen)
    }

    @Test fun vorkommentarNachBefoerdernUndLoeschen() {
        val text = "1. e4 {gut} e5 ({Sizilianisch} 1... c5 2. Nf3) 2. d4 *"
        for (aendern in listOf<(Zugbaum, Int, Int) -> Unit>(
            { b, c5, _ -> b.befoerdere(c5) },
            { b, c5, _ -> b.macheZurHauptvariante(c5) },
            { b, _, e5 -> b.loesche(e5) })) {
            val b = lies(text)
            val (e5, c5) = b.stand.knoten.getValue(b.stand.wurzel.kinder[0]).kinder
            aendern(b, c5, e5)
            val k = b.stand.knoten.getValue(c5)
            assertEquals("Sizilianisch" to "", k.kommentar to k.vorKommentar)
            val neu = lies(Pgn.export(b))
            assertEquals(b.stand.hauptvariante().map { Triple(it.san, it.kommentar, it.vorKommentar) },
                neu.stand.hauptvariante().map { Triple(it.san, it.kommentar, it.vorKommentar) })
        }
    }

    @Test fun nagListeWirdKopiert() {
        val b = Zugbaum()
        assertNotNull(b.ziehSan("e4"))
        val liste = mutableListOf(1, 2)
        b.setzeNags(b.aktuell.id, liste)
        val stand = b.stand
        liste += 4
        assertEquals(listOf(1, 2), stand.aktuell.nags)
    }
}
