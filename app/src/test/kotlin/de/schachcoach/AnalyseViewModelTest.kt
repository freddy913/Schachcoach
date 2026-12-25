package de.schachcoach

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.MattErgebnis
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.Einstufung
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.core.schach.Spielzustand
import de.schachcoach.ui.analyse.AnalyseViewModel
import de.schachcoach.ui.analyse.pfeile
import de.schachcoach.ui.analyse.Suchart
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MATT1 = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1"
private const val MATT2 = "7k/8/5K2/8/8/8/8/6Q1 w - - 0 1"

@RunWith(RobolectricTestRunner::class)
class AnalyseViewModelTest {
    private val engine = FakeEngine()
    private val container = testContainer(engine)

    private fun oeffne(fen: String = GRUNDSTELLUNG_FEN, seite: String? = null): Pair<AnalyseViewModel, Long> {
        val id = block { container.partien.neueStellung(fen, seite) }
        return oeffneId(id) to id
    }

    private fun oeffneId(id: Long): AnalyseViewModel {
        val vm = AnalyseViewModel(container, SavedStateHandle(mapOf("id" to id)))
        vm.setzeSichtbar(true)
        warte("geladen") { vm.zustand.value.stand != null }
        return vm
    }

    private fun AnalyseViewModel.ruhe() = warte("Engine fertig") { zustand.value.sucht == null }

    private fun AnalyseViewModel.zieh(von: Square, nach: Square) {
        tippe(von)
        tippe(nach)
        ruhe()
    }

    private val AnalyseViewModel.sans get() = zustand.value.stand!!.hauptvariante().drop(1).map { it.san }

    @Test
    fun antippenZeigtLegaleZiele() {
        val (vm) = oeffne()
        vm.ruhe()
        vm.tippe(Square.G1)
        assertEquals(setOf(Square.F3, Square.H3), vm.zustand.value.ziele)
        vm.tippe(Square.G1)
        assertNull(vm.zustand.value.auswahl)
    }

    @Test
    fun eigenerZugBekommtFeedbackUndAlternative() {
        engine.gib(GRUNDSTELLUNG_FEN, Wertung.Cp(40) to "e2e4", Wertung.Cp(30) to "d2d4")
        engine.gib("rnbqkbnr/pppppppp/8/8/8/6P1/PPPPPP1P/RNBQKBNR b", Wertung.Cp(250) to "e7e5")
        val (vm) = oeffne()
        vm.zieh(Square.G2, Square.G3)
        val b = assertNotNull(vm.zustand.value.feedback[vm.zustand.value.stand!!.aktuellId])
        assertEquals(Einstufung.PATZER, b.einstufung)
        assertEquals("e2e4", b.alternative?.zugUci)
        assertEquals(listOf(Square.E2 to Square.E4), pfeile(vm.zustand.value).map { it.von to it.nach })
    }

    @Test
    fun variantenBefoerdernLoeschenUndZurHauptvariante() {
        val (vm) = oeffne()
        vm.zieh(Square.E2, Square.E4)
        vm.zurueck()
        vm.zieh(Square.D2, Square.D4)
        assertEquals(listOf("e4"), vm.sans)
        vm.zurHauptvariante()
        assertEquals(0, vm.zustand.value.stand!!.aktuellId)
        vm.vor()
        vm.zurueck()
        val d4 = vm.zustand.value.stand!!.wurzel.kinder[1]
        vm.geheZu(d4)
        vm.befoerdere()
        assertEquals(listOf("d4"), vm.sans)
        vm.loesche()
        assertEquals(listOf("e4"), vm.sans)
    }

    @Test
    fun umwandlungFragtNachDerFigur() {
        val (vm) = oeffne("7k/P7/8/8/8/8/8/4K3 w - - 0 1")
        vm.ziehe(Square.A7, Square.A8)
        assertNotNull(vm.zustand.value.umwandlung)
        vm.waehleUmwandlung(PieceType.KNIGHT)
        vm.ruhe()
        assertEquals("N", vm.zustand.value.fen!!.substringBefore('/').take(1))
    }

    @Test
    fun rochadeEnPassantUndMattEnde() {
        val (vm) = oeffne("r3k2r/8/8/3pP3/8/8/8/R3K2R w KQkq d6 0 1")
        vm.zieh(Square.E5, Square.D6)
        vm.zurueck()
        vm.zieh(Square.E1, Square.G1)
        assertTrue(vm.zustand.value.fen!!.startsWith("r3k2r/8/8/3pP3/8/8/8/R4RK1"))
        val (matt) = oeffne(MATT1)
        matt.zieh(Square.D1, Square.D8)
        assertEquals(Spielzustand.MATT, matt.zustand.value.status!!.zustand)
    }

    @Test
    fun pattWirdErkannt() {
        val (vm) = oeffne("7k/8/5K2/8/8/8/8/6Q1 w - - 0 1")
        vm.zieh(Square.G1, Square.G6)
        assertEquals(Spielzustand.PATT, vm.zustand.value.status!!.zustand)
    }

    @Test
    fun engineAntwortetUndZugLaesstSichZuruecknehmen() {
        engine.antworte("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b", "e7e5")
        val (vm) = oeffne(seite = "BLACK")
        vm.zieh(Square.E2, Square.E4)
        warte("Engine-Zug") { vm.sans == listOf("e4", "e5") }
        vm.ruhe()
        vm.nimmZurueck()
        vm.ruhe()
        assertTrue(vm.sans.isEmpty())
    }

    @Test
    fun engineAlsWeissEroeffnet() {
        engine.antworte(GRUNDSTELLUNG_FEN, "d2d4")
        val (vm) = oeffne(seite = "WHITE")
        warte("Engine-Zug") { vm.sans == listOf("d4") }
    }

    @Test
    fun seiteWaehrendDerPartieWechseln() {
        engine.antworte(GRUNDSTELLUNG_FEN, "c2c4")
        val (vm) = oeffne()
        vm.ruhe()
        vm.setzeEngineSeite(Side.WHITE)
        warte("Engine-Zug") { vm.sans == listOf("c4") }
    }

    @Test
    fun mattInEinsWirdAbgespieltUndStoppKehrtZurueck() {
        engine.gib(MATT1, Wertung.Matt(1) to "d1d8")
        val (vm) = oeffne(MATT1)
        vm.ruhe()
        vm.zeigeMatt()
        warte("Matt") { vm.zustand.value.matt?.ergebnis != null }
        assertEquals(1, (vm.zustand.value.matt!!.ergebnis as MattErgebnis.SetztMatt).mattIn)
        assertEquals(listOf(Square.D1 to Square.D8), pfeile(vm.zustand.value).map { it.von to it.nach })
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertEquals(1, vm.zustand.value.matt!!.schritt)
        assertEquals(Spielzustand.MATT, vm.zustand.value.status!!.zustand)
        vm.mattStopp()
        assertNull(vm.zustand.value.matt)
        assertTrue(vm.zustand.value.fen!!.startsWith("6k1/5ppp/8/8/8/8/5PPP/3R2K1"))
    }

    @Test
    fun mattInZweiAnhaltenUndSelbstWeiterziehen() {
        engine.gib(MATT2, Wertung.Matt(2) to "f6f7 h8h7 g1g7")
        val (vm) = oeffne(MATT2)
        vm.zeigeMatt()
        warte("Matt") { vm.zustand.value.matt?.ergebnis != null }
        val folge = vm.zustand.value.matt!!.gewaehlt!!
        assertTrue(folge.vollstaendig)
        assertEquals(3, folge.zuege.size)
        vm.mattPause()
        vm.mattSchritt(1)
        vm.mattSchritt(-1)
        vm.mattSchritt(1)
        assertEquals(1, vm.zustand.value.matt!!.schritt)
        vm.abHier()
        vm.ruhe()
        // Die ganze Folge bleibt als Linie erhalten, die Position steht beim gezeigten Schritt.
        assertEquals(3, vm.sans.size)
        assertEquals(2, vm.zustand.value.stand!!.pfad().size)
        assertNull(vm.zustand.value.matt)
    }

    @Test
    fun keinMattZeigtBesteFortsetzung() {
        val (vm) = oeffne()
        vm.zeigeMatt()
        warte("Ergebnis") { vm.zustand.value.matt?.ergebnis != null }
        assertTrue(vm.zustand.value.matt!!.ergebnis is MattErgebnis.KeinMatt)
        assertNotNull(vm.zustand.value.matt!!.gewaehlt)
    }

    @Test
    fun drohendesMattWirdAlsSolchesGemeldet() {
        val fen = "3R2k1/5ppp/4r3/8/8/8/5PPP/6K1 b - - 0 1"
        engine.gib(fen, Wertung.Matt(-1) to "e6e8 d8e8")
        val (vm) = oeffne(fen)
        vm.zeigeMatt()
        warte("Ergebnis") { vm.zustand.value.matt?.ergebnis != null }
        assertTrue(vm.zustand.value.matt!!.ergebnis is MattErgebnis.WirdMattgesetzt)
    }

    @Test
    fun hintergrundBrichtDieSucheAbUndSichtbarSetztSieFort() {
        engine.haengt = true
        val (vm) = oeffne()
        warte("Suche läuft") { engine.laufend == 1 }
        vm.setzeSichtbar(false)
        warte("abgebrochen") { engine.laufend == 0 }
        assertEquals(1, engine.abgebrochen)
        assertNull(vm.zustand.value.sucht)
        vm.setzeSichtbar(true)
        warte("läuft wieder") { engine.laufend == 1 }
        vm.abbrechen()
        warte("gestoppt") { engine.laufend == 0 && vm.zustand.value.sucht == null }
        assertEquals(1, engine.stopps)
    }

    @Test
    fun abbrechenDerZugbewertungLaesstDenZugStehen() {
        val (vm) = oeffne()
        vm.ruhe()
        engine.haengt = true
        vm.tippe(Square.E2)
        vm.tippe(Square.E4)
        warte("Bewertung läuft") { vm.zustand.value.sucht == Suchart.BEWERTUNG && engine.laufend == 1 }
        vm.abbrechen()
        warte("abgebrochen") { engine.laufend == 0 }
        assertEquals(listOf("e4"), vm.sans)
        assertTrue(vm.zustand.value.feedback.isEmpty())
    }

    @Test
    fun hinweisZeigtPfeilUndBegruendung() {
        engine.gib(GRUNDSTELLUNG_FEN, Wertung.Cp(40) to "g1f3")
        val (vm) = oeffne()
        vm.ruhe()
        vm.hinweis()
        warte("Hinweis") { vm.zustand.value.hinweis != null }
        assertEquals("g1f3", vm.zustand.value.hinweis!!.zugUci)
        assertTrue(vm.zustand.value.hinweis!!.begruendung.isNotEmpty())
    }

    @Test
    fun standUeberlebtNeuesViewModelSamtVariantenUndPosition() {
        val (vm, id) = oeffne()
        vm.zieh(Square.E2, Square.E4)
        vm.zurueck()
        vm.zieh(Square.D2, Square.D4)
        vm.zieh(Square.D7, Square.D5)
        vm.zurueck()
        warte("gesichert") { block { container.partien.lade(id) }?.pfad == "1" }
        val neu = oeffneId(id)
        val stand = neu.zustand.value.stand!!
        assertEquals("d4", stand.aktuell.san)
        assertEquals(listOf("e4", "d4"), stand.wurzel.kinder.map { stand.knoten.getValue(it).san })
    }

    @Test
    fun speichernUndAuswerten() {
        val (vm, id) = oeffne()
        vm.zieh(Square.E2, Square.E4)
        var gemeldet: Long? = null
        vm.auswerten("Test") { gemeldet = it }
        warte("gemeldet") { gemeldet == id }
        val p = block { container.partien.lade(id) }!!
        assertTrue(p.gespeichert && "e4" in p.pgn)
    }
}
