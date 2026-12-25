package de.schachcoach.core.engine

import com.github.bhlangonijr.chesslib.Board
import de.schachcoach.core.engine.intern.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

private const val MATT1 = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1"
private const val MATT2 = "kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1"
private const val MATT3 = "r5rk/5p1p/5R2/4B3/8/8/7P/7K w - - 0 1"
private const val VERLOREN = "kbK5/pp6/RP6/8/8/8/8/8 b - - 1 1"

class MattPfadTest {
    private val engine = UciEngine(TestStarter())
    private val pfad = MattPfad(engine)
    private val optionen = KURZ.copy(zeitMs = 800)

    @After fun ende() = engine.beenden()

    private fun endstellung(fen: String, zuege: List<String>): Board =
        zuege.fold(brett(fen)) { b, u -> b.nach(requireNotNull(b.zugVonUci(u)) { "illegal: $u in ${b.fen}" }) }

    private fun pruefeMatt(fen: String, n: Int, maschine: MattPfad = pfad) = runBlocking {
        val r = maschine.berechne(fen, optionen) as MattErgebnis.SetztMatt
        assertEquals(n, r.mattIn)
        assertTrue(r.varianten.isNotEmpty())
        for (v in r.varianten) {
            assertTrue("$v", v.vollstaendig)
            assertTrue(endstellung(fen, v.zuegeUci).istMatt())
        }
        assertEquals(2 * n - 1, r.varianten[0].zuegeUci.size)
        r
    }

    @Test fun mattInEins() { assertEquals(listOf("d1d8"), pruefeMatt(MATT1, 1).varianten[0].zuegeUci) }
    @Test fun mattInZwei() { pruefeMatt(MATT2, 2) }
    @Test fun mattInDrei() { pruefeMatt(MATT3, 3) }

    @Test fun keinMattMitBesterFortsetzung() = runBlocking {
        val r = pfad.berechne("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", optionen)
        r as MattErgebnis.KeinMatt
        assertEquals(3, r.varianten.size)
        assertTrue(r.varianten.all { it.wertung is Wertung.Cp })
    }

    @Test fun seiteAmZugWirdMattgesetzt() = runBlocking {
        val r = pfad.berechne(VERLOREN, optionen) as MattErgebnis.WirdMattgesetzt
        assertEquals(1, r.mattIn)
        assertTrue(r.varianten.all { it.vollstaendig && endstellung(VERLOREN, it.zuegeUci).istMatt() })
    }

    @Test fun beendetePartien() = runBlocking {
        assertEquals(MattErgebnis.Beendet(Spielende.MATT), pfad.berechne("6rk/5Npp/8/8/8/8/8/6K1 b - - 0 1"))
        assertEquals(MattErgebnis.Beendet(Spielende.PATT), pfad.berechne("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"))
    }

    /** Kürzt jede Hauptvariante auf einen Zug und hängt wahlweise einen illegalen an. */
    private class Gekuerzt(val echt: Engine, val anhang: List<String> = emptyList()) : Engine by echt {
        var suchen = 0
        override suspend fun analysiere(fen: String, optionen: Suchoptionen, fortschritt: (Suchergebnis) -> Unit): Suchergebnis {
            suchen++
            val r = echt.analysiere(fen, optionen, fortschritt)
            return r.copy(varianten = r.varianten.map { it.copy(zuegeUci = it.zuegeUci.take(1) + anhang) })
        }
    }

    @Test fun gekuerztePvWirdBisZumMattVerlaengert() {
        for ((fen, n) in listOf(MATT2 to 2, MATT3 to 3)) {
            val fake = Gekuerzt(engine)
            pruefeMatt(fen, n, MattPfad(fake))
            assertTrue("Es muss nachgerechnet werden", fake.suchen > 1)
        }
    }

    @Test fun illegaleZuegeInDerPvWerdenVerworfen() {
        pruefeMatt(MATT2, 2, MattPfad(Gekuerzt(engine, listOf("a1a1", "h2h4"))))
    }

    @Test fun nichtVerlaengerbarBleibtUnvollstaendig() = runBlocking {
        val fake = object : Engine by engine {
            var erste = true
            override suspend fun analysiere(fen: String, optionen: Suchoptionen, fortschritt: (Suchergebnis) -> Unit): Suchergebnis {
                val v = if (erste) listOf(Variante(1, Wertung.Matt(2), 1, listOf("a1a6"))) else emptyList()
                erste = false
                return Suchergebnis(fen, v, v.firstOrNull()?.zuegeUci?.first(), false)
            }
        }
        val r = MattPfad(fake).berechne(MATT2) as MattErgebnis.SetztMatt
        assertFalse(r.varianten[0].vollstaendig)
        assertEquals(listOf("a1a6"), r.varianten[0].zuegeUci)
    }
}
