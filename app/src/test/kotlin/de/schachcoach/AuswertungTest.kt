package de.schachcoach

import androidx.lifecycle.SavedStateHandle
import de.schachcoach.auswertung.AuswertungViewModel
import de.schachcoach.auswertung.AuswertungZustand
import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.daten.AuswertungsSpeicher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Narrenmatt: enthält Patzer, Matt und Argumente mit Figuren und Zügen. */
const val NARRENMATT = "1. f3 e5 2. g4 Qh4# 0-1"

fun narrenmattEngine(engine: FakeEngine) {
    engine.gib(GRUNDSTELLUNG_FEN, Wertung.Cp(30) to "e2e4", Wertung.Cp(20) to "d2d4")
    engine.gib("rnbqkbnr/pppp1ppp/8/4p3/8/5P2/PPPPP1PP/RNBQKBNR w", Wertung.Cp(-80) to "d2d4")
    engine.gib("rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b", Wertung.Matt(1) to "d8h4")
}

@RunWith(RobolectricTestRunner::class)
class AuswertungTest {
    private val engine = FakeEngine().also(::narrenmattEngine)
    private val container = testContainer(engine)
    private val id = block { container.partien.fuegeGespeicherteEin("Narrenmatt", NARRENMATT) }

    private fun vm(partie: Long = id) = AuswertungViewModel(container, partie, SavedStateHandle())

    private fun AuswertungViewModel.fertig(): AuswertungZustand.Fertig {
        warte("Auswertung") { zustand.value is AuswertungZustand.Fertig }
        return zustand.value as AuswertungZustand.Fertig
    }

    @Test
    fun fragtFarbeEinmalUndOeffnetDanachOhneEngine() {
        val vm = vm()
        warte("Frage") { vm.zustand.value == AuswertungZustand.Farbfrage }
        vm.waehle(Nutzerfarbe.WEISS)
        val a = vm.fertig().auswertung
        assertEquals(4, a.zuege.size)
        assertTrue(a.wendepunkte.isNotEmpty())
        var partie = block { container.partien.lade(id) }!!
        warte("Kennzahlen") { partie = block { container.partien.lade(id) }!!; partie.ausgewertet != null }
        assertEquals("WEISS", partie.nutzerfarbe)
        assertEquals(2, partie.bewerteteZuege)

        val aufrufe = engine.analysiert.size
        val wieder = vm().fertig().auswertung
        assertEquals(aufrufe, engine.analysiert.size)
        // Auch Begründungen und Argumente überstehen das Speichern unverändert.
        assertEquals(a, wieder)
        assertEquals(a.zusammenfassung(container.textquelle), wieder.zusammenfassung(container.textquelle))
    }

    @Test
    fun fortschrittNurMitFrueherenPartien() {
        val erste = vm().also { v -> warte { v.zustand.value == AuswertungZustand.Farbfrage }; v.waehle(Nutzerfarbe.BEIDE) }.fertig()
        assertTrue(erste.auswertung.fortschritt.isEmpty())
        warte("Kennzahlen") { block { container.partien.lade(id) }!!.ausgewertet != null }
        val zweite = block { container.partien.fuegeGespeicherteEin("Zweite", NARRENMATT) }
        val v = vm(zweite)
        warte { v.zustand.value == AuswertungZustand.Farbfrage }
        v.waehle(Nutzerfarbe.BEIDE)
        assertTrue(v.fertig().auswertung.fortschritt.isNotEmpty())
    }

    @Test
    fun abbrechenUndNeuStarten() {
        engine.haengt = true
        val vm = vm()
        warte { vm.zustand.value == AuswertungZustand.Farbfrage }
        vm.waehle(Nutzerfarbe.SCHWARZ)
        warte("Engine läuft") { engine.laufend == 1 }
        vm.abbrechen()
        warte("Abbruch") { engine.laufend == 0 }
        assertEquals(AuswertungZustand.Abgebrochen, vm.zustand.value)
        assertEquals(null, AuswertungsSpeicher(container.context).lade(id))
        engine.haengt = false
        vm.starte()
        vm.fertig()
        assertNotNull(AuswertungsSpeicher(container.context).lade(id))
    }

    @Test
    fun imHintergrundHaeltDieEngineAn() {
        engine.haengt = true
        val vm = vm()
        warte { vm.zustand.value == AuswertungZustand.Farbfrage }
        vm.waehle(Nutzerfarbe.WEISS)
        warte { engine.laufend == 1 }
        vm.setzeSichtbar(false)
        warte { engine.laufend == 0 }
        assertIs<AuswertungZustand.Laeuft>(vm.zustand.value)
        engine.haengt = false
        vm.setzeSichtbar(true)
        vm.fertig()
    }

    @Test
    fun geaendertePartieWirdNeuAusgewertet() {
        val vm = vm()
        warte { vm.zustand.value == AuswertungZustand.Farbfrage }
        vm.waehle(Nutzerfarbe.WEISS)
        vm.fertig()
        warte { block { container.partien.lade(id) }!!.ausgewertet != null }
        block { container.partien.sichere(id, "1. e4 e5 *", "", null, false) }
        val a = vm().fertig().auswertung
        assertEquals(2, a.zuege.size)
    }

    @Test
    fun partieOhneZuege() {
        val leer = block { container.partien.neueStellung(GRUNDSTELLUNG_FEN) }
        val vm = vm(leer)
        warte { vm.zustand.value == AuswertungZustand.Leer }
    }
}
