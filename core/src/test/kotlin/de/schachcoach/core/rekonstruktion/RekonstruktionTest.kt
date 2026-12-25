package de.schachcoach.core.rekonstruktion

import de.schachcoach.core.schach.Pgn
import de.schachcoach.core.schach.Zugbaum
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RekonstruktionTest {

    // Morphy, Opernpartie: Schläge, lange Rochade, Matt
    private val oper = ("e4 e5 Nf3 d6 d4 Bg4 dxe5 Bxf3 Qxf3 dxe5 Bc4 Nf6 Qb3 Qe7 Nc3 c6 Bg5 b5 Nxb5 cxb5 " +
        "Bxb5+ Nbd7 O-O-O Rd8 Rxd7 Rxd7 Rd1 Qe6 Bxd7+ Nxd7 Qb8+ Nxb8 Rd8#")
    private val italienisch = "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4 exd4 cxd4 Bb4+ Nc3 Nxe4 O-O Bxc3 d5 Bf6 Re1 Ne7 Rxe4 d6 Bg5 Bxg5 Nxg5 O-O"
    private val ruhig = "d4 Nf6 c4 e6 Nc3 Bb4 e3 O-O Bd3 d5 Nf3 c5 O-O Nc6 a3 Bxc3 bxc3 dxc4 Bxc4 Qc7 Bd3 e5 Qc2 Re8"

    private fun partie(sans: String, start: String? = null): Zugbaum {
        val b = if (start == null) Zugbaum() else Zugbaum(start)
        for (s in sans.split(" ")) assertNotNull(b.ziehSan(s), s)
        return b
    }

    private fun bilder(b: Zugbaum) = b.stand.hauptvariante().mapIndexed { i, k -> Bild(i, k.fen.substringBefore(' ')) }

    private fun sans(b: Zugbaum) = b.stand.hauptvariante().drop(1).joinToString(" ") { it.san }

    private fun lauf(b: List<Bild>, o: Optionen = Optionen()) = Rekonstrukteur.rekonstruiere(b, o)

    @Test fun vollstaendigeFolge() {
        for (s in listOf(oper, italienisch, ruhig)) {
            val e = lauf(bilder(partie(s)))
            assertEquals(s, sans(assertNotNull(e.partie, e.uebergaenge.filter { it !is Uebergang.Klar }.toString())))
        }
    }

    @Test fun vertauscht() {
        for (s in listOf(oper, italienisch, ruhig)) for (seed in 0 until 10) {
            val e = lauf(bilder(partie(s)).shuffled(Random(seed)))
            assertEquals(s, sans(assertNotNull(e.partie, "seed $seed: ${e.reihenfolge}")), "seed $seed")
        }
    }

    @Test fun duplikate() {
        val alle = bilder(partie(italienisch))
        val doppelt = (alle + alle.take(8).map { it.copy(id = it.id + 100) }).shuffled(Random(3))
        val e = lauf(doppelt)
        assertEquals(italienisch, sans(e.partie!!))
        assertEquals(alle.size, e.stellungen.size)
        assertEquals(doppelt.size, e.reihenfolge.size)
    }

    @Test fun lueckeMitMehrerenMoeglichkeiten() {
        val voll = bilder(partie("e4 e5 Nf3 Nc6 Bc4"))
        // Bilder nach e4 e5 Nf3 fehlen bis auf den Anfang: 3 Halbzüge, mehrere Reihenfolgen
        val b = listOf(voll[0], voll[3], voll[4], voll[5])
        val e = lauf(b)
        val u = assertIs<Uebergang.Auswahl>(e.uebergaenge[0])
        val folgen = u.kandidaten.map { it.san.joinToString(" ") }
        assertTrue("e4 e5 Nf3" in folgen && "Nf3 e5 e4" in folgen, folgen.toString())
        assertNull(e.partie)
        assertEquals(2, e.abschnitte.size)
        assertEquals("Nc6 Bc4", sans(e.abschnitte[1]))

        val wahl = u.kandidaten.first { it.san == listOf("e4", "e5", "Nf3") }
        val e2 = lauf(b, Optionen(auswahl = mapOf(u.paar to wahl.uci)))
        assertEquals("e4 e5 Nf3 Nc6 Bc4", sans(e2.partie!!))
        assertTrue((e2.uebergaenge[0] as Uebergang.Klar).vomNutzer)
    }

    @Test fun einzigerKandidatUeberZweiHalbzuegeBrauchtBestaetigung() {
        val voll = bilder(partie("e4 e5 Nf3"))
        val e = lauf(listOf(voll[0], voll[2], voll[3]))
        val u = assertIs<Uebergang.Auswahl>(e.uebergaenge[0])
        assertEquals(listOf(listOf("e4", "e5")), u.kandidaten.map { it.san })
    }

    @Test fun grosseLueckeWirdNurAngezeigt() {
        val voll = bilder(partie(italienisch))
        val e = lauf(voll.filter { it.id <= 4 || it.id >= 10 })
        assertIs<Uebergang.Luecke>(e.uebergaenge.single { it !is Uebergang.Klar })
        assertNull(e.partie)
        assertFalse(e.vollstaendig)
        assertEquals(2, e.abschnitte.size)
        assertEquals("e4 e5 Nf3 Nc6", sans(e.abschnitte[0]))
        assertEquals(italienisch.split(" ").drop(10).joinToString(" "), sans(e.abschnitte[1]))
    }

    @Test fun startNichtAusGrundstellung() {
        val fen = "r3k2r/ppp2ppp/8/3pP3/8/8/PPP2PPP/R3K2R w KQkq d6 0 12"
        // en passant gleich beim ersten Übergang, danach beide Rochaden
        val p = partie("exd6 O-O-O O-O Rxd6", fen)
        val e = lauf(bilder(p).shuffled(Random(5)))
        val baum = assertNotNull(e.partie, e.uebergaenge.toString())
        assertEquals("exd6 O-O-O O-O Rxd6", sans(baum))
        val pgn = Pgn.export(baum)
        assertTrue("[SetUp \"1\"]" in pgn && "[FEN \"r3k2r/ppp2ppp/8/3pP3" in pgn, pgn)
        assertEquals(emptyList(), Pgn.import(pgn).single().fehler)
    }

    @Test fun schwarzAmZugWirdErkannt() {
        val p = partie("Kd7 Kd2 Ke6", "4k3/8/8/8/8/8/8/4K3 b - - 0 1")
        val e = lauf(bilder(p), Optionen(sortieren = false))
        assertEquals("Kd7 Kd2 Ke6", sans(e.partie!!))
        assertEquals("b", e.partie!!.startFen.split(' ')[1])
    }

    @Test fun rochadeNachKoenigszugNichtMehrErlaubt() {
        // König geht vor und zurück: die spätere "Rochade" darf kein Kandidat sein
        val p = partie("e4 e5 Bc4 Bc5 Nf3 Nf6 Kf1 a6 Ke1 a5")
        val b = bilder(p)
        val nachher = Zugbaum()
        for (s in "e4 e5 Bc4 Bc5 Nf3 Nf6 O-O".split(" ")) nachher.ziehSan(s)
        val falsch = Bild(99, nachher.aktuell.fen.substringBefore(' '))
        val e = lauf(b + falsch, Optionen(sortieren = false))
        assertIs<Uebergang.Luecke>(e.uebergaenge.last())
    }

    @Test fun manuelleReihenfolgeUndUnlesbareBilder() {
        val voll = bilder(partie("e4 e5 Nf3"))
        val e = lauf(voll.reversed() + Bild(50, "kaputt") + Bild(51, "8/8/8/8/8/8/8/8"), Optionen(sortieren = false))
        assertEquals(listOf(3, 2, 1, 0), e.reihenfolge)
        assertEquals(listOf(50, 51), e.verworfen)
        // rückwärts ist nur Sf3-g1 (als Weiß-Zug) legal, Bauern ziehen nicht zurück
        assertEquals("Ng1", (e.uebergaenge[0] as Uebergang.Klar).kandidat.san.single())
        assertTrue(e.uebergaenge.drop(1).all { it is Uebergang.Luecke })
        assertTrue(lauf(emptyList()).stellungen.isEmpty())
    }

    @Test fun abbruch() {
        val voll = bilder(partie(italienisch))
        val e = Rekonstrukteur.rekonstruiere(voll, Optionen(sortieren = false)) { true }
        assertTrue(e.uebergaenge.all { it is Uebergang.Luecke && it.abgebrochen })
    }

    @Test fun vieleBilderBleibenSchnell() {
        // lange Zufallspartie, gemischt, mit Lücken
        var b: Zugbaum
        val zufall = Random(11)
        do {
            b = Zugbaum()
            while (b.stand.pfad().size <= 90) {
                val z = de.schachcoach.core.schach.Zuege.legaleZuege(b.aktuell.fen).randomOrNull(zufall) ?: break
                b.zieh(z)
            }
        } while (b.stand.pfad().size <= 90)
        val alle = bilder(b).filter { it.id % 17 != 9 }.shuffled(zufall)
        val t = System.currentTimeMillis()
        val e = lauf(alle)
        val ms = System.currentTimeMillis() - t
        val klar = e.uebergaenge.count { it is Uebergang.Klar }
        println("Zufallspartie: ${alle.size} Bilder, ${ms} ms, klar $klar/${e.uebergaenge.size}, " +
            "Auswahl ${e.uebergaenge.count { it is Uebergang.Auswahl }}")
        assertTrue(ms < 20_000, "$ms ms")
    }
}
