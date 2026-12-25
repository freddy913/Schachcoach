package de.schachcoach.core.feedback

import de.schachcoach.core.auswertung.*
import de.schachcoach.core.engine.*
import de.schachcoach.core.engine.intern.*
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Befund 6: Nachprüfung mit vorgegebenen Engine-Antworten. */
class NachpruefungTest {
    private val turm = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1"
    private val nachher = brett(turm).let { it.nach(it.zugVonUci("d1d7")!!).fen }

    private fun suche(fen: String, w: Wertung, u: String, abgebrochen: Boolean = false) =
        Suchergebnis(fen, listOf(Variante(1, w, 1, listOf(u))), u, abgebrochen)

    /** Liefert für jede Suche [antwort] und merkt sich die Optionen. */
    private class Fake(val antwort: (String, Suchoptionen) -> Suchergebnis) : Engine {
        val aufrufe = mutableListOf<Pair<String, Suchoptionen>>()
        override suspend fun analysiere(fen: String, optionen: Suchoptionen, fortschritt: (Suchergebnis) -> Unit) =
            antwort(fen, optionen).also { aufrufe += fen to optionen }
        override suspend fun besterZug(fen: String, staerke: Spielstaerke, zeitMs: Long) = null
        override suspend fun neuesSpiel() {}
        override fun stopp() {}
        override fun beenden() {}
    }

    private val vor = suche(turm, Wertung.Matt(1), "d1d8")
    private val kurz = suche(nachher, Wertung.Cp(-900), "g8f8")

    private fun pruefe(engine: Engine, ms: Long = 700) = runBlocking {
        Nachpruefung.bewerte(engine, turm, "d1d7", vor, kurz, optionen = Suchoptionen(zeitMs = ms))
    }

    @Test fun mattErstInLangerSuche() {
        val fake = Fake { fen, _ -> suche(fen, Wertung.Matt(-1), "g8f8") }
        val b = pruefe(fake)
        assertNull(b.mattVerpasst)
        assertFalse(b.aussagen.any { it.schluessel.startsWith("matt.verpasst") })
        assertNotEquals(Schwerpunktart.MATT_VERPASST, Auswertungslogik.art(b))
        val (fen, o) = fake.aufrufe.single()
        assertEquals(nachher, fen)
        assertEquals(1, o.multiPv)
        assertEquals(3_000L, o.zeitMs)
        pruefe(fake, ms = 1_000)
        assertEquals(4_000L, fake.aufrufe.last().second.zeitMs)
    }

    @Test fun auchLangOhneMatt() {
        val b = pruefe(Fake { fen, _ -> suche(fen, Wertung.Cp(-900), "g8f8") })
        assertEquals(1, b.mattVerpasst)
        assertTrue(b.aussagen.any { it.schluessel == "matt.verpasst" })
    }

    @Test fun ohneVorwurfKeineZweiteSuche() {
        val fake = Fake { _, _ -> error("unnötig") }
        runBlocking { Nachpruefung.bewerte(fake, turm, "d1d8", vor, null) }
        assertTrue(fake.aufrufe.isEmpty())
    }

    @Test fun hinweisNenntWiedernehmenNichtGewinn() {
        val geber = Hinweisgeber(Fake { _, _ -> error("unbenutzt") })
        fun keys(fen: String, u: String, voriger: Pair<com.github.bhlangonijr.chesslib.Square, com.github.bhlangonijr.chesslib.PieceType>?) =
            geber.ausAnalyse(suche(fen, Wertung.Cp(0), u), voriger)!!.begruendung.map { it.schluessel }
        val gleich = "1n2k3/8/8/8/3n4/2B5/8/4K3 w - - 0 1"
        val d4 = com.github.bhlangonijr.chesslib.Square.D4 to com.github.bhlangonijr.chesslib.PieceType.BISHOP
        assertTrue("idee.zurueckschlagen_ausgleich" in keys(gleich, "c3d4", d4))
        assertFalse("idee.schlag" in keys(gleich, "c3d4", d4))
        // Ohne Vorgänger und im Rückstand: keine Gewinnbehauptung.
        assertFalse("idee.schlag" in keys("1n2k3/8/8/8/3n4/2B5/8/4K3 w - - 0 1", "c3d4", null))
        assertTrue("idee.schlag" in keys("4k3/8/8/3r4/8/8/8/3QK3 w - - 0 1", "d1d5", null))
    }

    @Test fun angehalteneNachsucheBrichtAb() {
        val fake = Fake { fen, _ -> suche(fen, Wertung.Cp(0), "g8f8", abgebrochen = true) }
        assertThrows(CancellationException::class.java) { pruefe(fake) }
    }

    @Test fun auswerterNutztDieLangeSucheUndVerwechseltSieNicht() = runBlocking {
        val fake = Fake { fen, o ->
            when {
                fen == turm -> vor
                (o.zeitMs ?: 0) >= 3_000 -> suche(fen, Wertung.Matt(-1), "g8f8")
                else -> suche(fen, Wertung.Cp(-900), "g8f8")
            }
        }
        val a = PartieAuswerter(fake).auswerte(listOf(PartieZug(turm, "d1d7")), Nutzerfarbe.WEISS)
        assertNull(a.zuege[0].mattVerpasst)
        assertTrue(a.schwerpunkte.isEmpty())
        assertEquals(listOf(700L, 700L, 3_000L), fake.aufrufe.map { it.second.zeitMs })
    }
}
