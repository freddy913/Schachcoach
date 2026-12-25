package de.schachcoach.core.auswertung

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.engine.*
import de.schachcoach.core.engine.intern.*
import de.schachcoach.core.feedback.DeutscheTexte
import de.schachcoach.core.feedback.Einstufung
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

private fun partie(zuege: String): List<PartieZug> {
    var b = brett(START)
    return zuege.split(" ").map { u -> PartieZug(b.fen, u).also { b = b.nach(b.zugVonUci(u)!!) } }
}

class PartieTest {
    private val engine = UciEngine(TestStarter())
    private val optionen = KURZ.copy(zeitMs = 250)
    private val schaefermatt = partie("e2e4 e7e5 f1c4 b8c6 d1h5 g8f6 h5f7")

    @After fun ende() = engine.beenden()

    @Test fun schaefermattAuswerten() = runBlocking {
        val schritte = mutableListOf<Pair<Int, Int>>()
        val a = PartieAuswerter(engine).auswerte(schaefermatt, Nutzerfarbe.WEISS, optionen) { i, n -> schritte += i to n }
        assertEquals((0..7).map { it to 7 }, schritte)
        assertEquals(7, a.zuege.size)
        assertTrue(a.zuege.last().aussagen.any { it.schluessel == "matt.gegeben" })
        assertEquals("staerke.matt", a.staerken.first().schluessel)
        assertTrue(a.genauigkeitWeiss!! > a.genauigkeitSchwarz!!)
        assertEquals(Einstufung.PATZER, a.zuege[5].einstufung)
        assertEquals(1, a.anzahl.getValue(Side.BLACK).getValue(Einstufung.PATZER))
        assertTrue(a.wendepunkte.any { it.index == 5 && !it.vonNutzer })
        val text = a.zusammenfassung()
        assertTrue(text.contains("Meine Partieauswertung") && text.contains("eigene Berechnung"))
        println("--- Zusammenfassung Weiß ---\n$text")

        val s = PartieAuswerter(engine).auswerte(schaefermatt, Nutzerfarbe.SCHWARZ, optionen,
            frueher = listOf(a.kennzahlen!!))
        assertTrue(s.schwerpunkte.any { it.art == Schwerpunktart.MATT_ZUGELASSEN })
        assertTrue(s.schwerpunkte.size <= 3)
        assertTrue(s.fortschritt.isNotEmpty())
        println("--- Zusammenfassung Schwarz ---\n${s.zusammenfassung()}")
        println("--- Züge (beide) ---")
        PartieAuswerter(engine).auswerte(schaefermatt, Nutzerfarbe.BEIDE, optionen).zuege.forEach { z ->
            println("${z.zugNummer}. ${z.san} ${z.einstufung} " +
                DeutscheTexte.texte(z.aussagen + z.alternative?.warum.orEmpty()).joinToString(" "))
        }
    }

    @Test fun laengerePartieOhneFehlerInDenTexten() = runBlocking {
        // Légals Matt und eine Eröffnung mit Schlagabtausch und Rochaden.
        for (folge in listOf(
            "e2e4 e7e5 g1f3 d7d6 f1c4 c8g4 b1c3 g7g6 f3e5 g4d1 c4f7 e8e7 c3d5",
            "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 f6d5 g5f7 e8f7 d1f3 f7e6 b1c3 c6b4 e1g1 c7c6",
        )) {
            val a = PartieAuswerter(engine).auswerte(partie(folge), Nutzerfarbe.BEIDE, optionen.copy(zeitMs = 150))
            for (z in a.zuege) {
                val t = DeutscheTexte.texte(z.aussagen + z.alternative?.warum.orEmpty())
                assertTrue(t.none { '{' in it })
                println("${z.zugNummer}. ${z.san} ${z.einstufung} ${t.joinToString(" ")}")
            }
            println(a.zusammenfassung())
        }
    }

    @Test fun abbruchUndWeiterverwendung() = runBlocking {
        val gestartet = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.Default) {
            PartieAuswerter(engine).auswerte(schaefermatt, Nutzerfarbe.WEISS, optionen.copy(zeitMs = 2_000)) { i, _ ->
                if (i == 1) gestartet.complete(Unit)
            }
            fail("hätte abgebrochen werden müssen")
        }
        gestartet.await()
        delay(200)
        withTimeout(4_000) { job.cancelAndJoin() }
        assertTrue(job.isCancelled)
        assertEquals(3, engine.analysiere(START, optionen).varianten.size)
    }

    @Test fun stoppBrichtAuswertungAb() = runBlocking {
        val lauf = async(Dispatchers.Default) {
            runCatching { PartieAuswerter(engine).auswerte(schaefermatt, Nutzerfarbe.WEISS, optionen.copy(zeitMs = 3_000)) }
        }
        delay(1_000)
        engine.stopp()
        assertTrue(withTimeout(5_000) { lauf.await() }.exceptionOrNull() is CancellationException)
    }

    @Test fun hinweisMitEchterEngine() = runBlocking {
        val h = Hinweisgeber(engine).hinweis("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", optionen)!!
        assertEquals("d1d8", h.zugUci)
        assertEquals("idee.matt_gegeben", h.begruendung.first().schluessel)
    }
}
