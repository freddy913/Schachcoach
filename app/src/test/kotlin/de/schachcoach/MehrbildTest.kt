package de.schachcoach

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.bild.Bildstatus
import de.schachcoach.core.rekonstruktion.Uebergang
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.core.schach.Zuege
import de.schachcoach.mehrbild.MehrbildViewModel
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Platzierungen nach 0, 1, 2, ... Halbzügen. */
fun stellungen(vararg uci: String): List<String> {
    var fen = GRUNDSTELLUNG_FEN
    return listOf(fen.substringBefore(' ')) + uci.map {
        fen = Zuege.anwenden(fen, Zuege.vonUci(fen, it)!!)
        fen.substringBefore(' ')
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MehrbildTest {
    private val erkennung = FakeErkennung()
    private val container = testContainer().also { it.erkennung = erkennung }
    private val p = stellungen("e2e4", "e7e5", "g1f3", "b8c6", "f1b5")

    private fun vm(handle: SavedStateHandle = SavedStateHandle()) = MehrbildViewModel(container, handle)

    private fun MehrbildViewModel.ruhig() = warte("Rekonstruktion") {
        val z = zustand.value
        z.erkennt == null && !z.laedt && !z.rechnet && z.offen == 0 && z.ergebnis != null
    }

    private fun MehrbildViewModel.lies(vararg platzierungen: String): List<Uri> {
        erkennung.gib(*platzierungen)
        val bilder = platzierungen.map { testBild() }
        nimm(bilder, ersetzen = true)
        ruhig()
        return bilder
    }

    @Test
    fun vertauschteBilderWerdenSortiertUndAlsPartieGespeichert() {
        val vm = vm()
        vm.lies(p[0], p[3], p[1], p[2])
        val z = vm.zustand.value
        assertTrue(z.ergebnis!!.umsortiert)
        assertEquals(listOf(listOf(1), listOf(3), listOf(4), listOf(2)), z.folge)
        assertTrue(z.fertig)
        var id = 0L
        vm.speichere("Testpartie") { id = it }
        warte("Speichern") { id > 0 }
        val partie = block { container.partien.lade(id) }!!
        assertTrue("1. e4 e5 2. Nf3" in partie.pgn, partie.pgn)
        assertTrue(partie.gespeichert)
        // Zweites Speichern legt keinen weiteren Datensatz an.
        var nochmal = 0L
        vm.speichere("Testpartie") { nochmal = it }
        assertEquals(id, nochmal)
    }

    @Test
    fun mehrereMoeglicheZuegeWaehltDerNutzer() {
        val vm = vm()
        vm.lies(p[0], p[3])
        val u = assertIs<Uebergang.Auswahl>(vm.zustand.value.ergebnis!!.uebergaenge.single())
        assertEquals(false, vm.zustand.value.fertig)
        val wahl = u.kandidaten.first()
        vm.waehle(u.paar, wahl.uci)
        warte("Wahl") { vm.zustand.value.ergebnis?.uebergaenge?.single() is Uebergang.Klar }
        assertTrue(vm.zustand.value.fertig)
    }

    @Test
    fun grosseLueckeWirdGezeigtUndDurchErgaenzenGeschlossen() {
        val vm = vm()
        val q = stellungen("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "b1c3", "g8f6", "d2d3", "d7d6")
        vm.lies(q[0], q[1], q[10])
        assertIs<Uebergang.Luecke>(vm.zustand.value.ergebnis!!.uebergaenge.last())
        erkennung.gib(q[2], q[3], q[4], q[5], q[6], q[7], q[8], q[9])
        vm.nimm(List(8) { testBild() }, nach = 2)
        warte("Ergänzt") { vm.zustand.value.eintraege.size == 11 && vm.zustand.value.fertig }
    }

    @Test
    fun reihenfolgeVonHandGilt() {
        val vm = vm()
        vm.lies(p[0], p[1], p[2])
        vm.verschiebe(3, -1)
        warte("Neu gerechnet") { vm.zustand.value.manuell && !vm.zustand.value.rechnet }
        assertEquals(listOf(listOf(1), listOf(3), listOf(2)), vm.zustand.value.folge)
        warte("Lücke") { vm.zustand.value.ergebnis?.uebergaenge?.none { it is Uebergang.Klar } == true }
        assertEquals(false, vm.zustand.value.fertig)
        vm.verschiebe(3, 1)
        warte("Zurück") { vm.zustand.value.fertig }
    }

    @Test
    fun entfernenLoeschtBildUndDatei() {
        val vm = vm()
        vm.lies(p[0], p[1], p[2])
        val weg = vm.zustand.value.eintrag(3)!!
        vm.entferne(listOf(3))
        warte("Entfernt") { vm.zustand.value.ergebnis?.stellungen?.size == 2 }
        assertEquals(false, vm.sitzung.bild(weg).exists())
    }

    @Test
    fun standUeberlebtProzessende() {
        val vm = vm()
        vm.lies(p[0], p[3])
        val u = vm.zustand.value.ergebnis!!.uebergaenge.single() as Uebergang.Auswahl
        vm.waehle(u.paar, u.kandidaten.first().uci)
        warte("Wahl") { vm.zustand.value.fertig }
        val neu = vm()
        neu.ruhig()
        assertTrue(neu.zustand.value.fertig)
        assertEquals(2, erkennung.aufrufe)
        assertEquals(vm.zustand.value.auswahl, neu.zustand.value.auswahl)
    }

    @Test
    fun abbrechenUndFortsetzen() {
        erkennung.haengt = CompletableDeferred()
        val vm = vm()
        vm.nimm(listOf(testBild(), testBild()), ersetzen = true)
        warte("Start") { vm.zustand.value.erkennt != null }
        assertEquals(0 to 2, vm.zustand.value.erkennt)
        vm.abbrechen()
        assertNull(vm.zustand.value.erkennt)
        assertEquals(2, vm.zustand.value.offen)
        // Auch nach Neustart wird Abgebrochenes nicht von selbst weitergelesen.
        erkennung.haengt = null
        val neu = vm()
        assertEquals(null, neu.zustand.value.erkennt)
        erkennung.gib(p[0], p[1])
        neu.fortsetzen()
        neu.ruhig()
        assertTrue(neu.zustand.value.fertig)
    }

    @Test
    fun korrekturEinesBildesRechnetNeu() {
        val vm = vm()
        // Zweites Bild ohne die Bauern auf e: nicht erreichbar, erst die Korrektur macht es richtig.
        vm.lies(p[0], "rnbqkbnr/pppppppp/8/8/8/8/PPPP1PPP/RNBQKBNR")
        assertEquals(false, vm.zustand.value.fertig)
        vm.bearbeite(2)
        vm.aendere { it.copy(fen = "${p[1]} w - - 0 1") }
        vm.bearbeite(null)
        warte("Geklärt") { vm.zustand.value.fertig }
    }

    @Test
    fun zugrechtWirdNachgefragt() {
        val vm = vm()
        vm.lies("4k3/8/8/8/8/8/4P3/4K3")
        assertEquals(listOf(true), vm.zustand.value.ergebnis!!.zugrechtAngenommen)
        vm.setzeZugrecht(listOf(1), Side.BLACK)
        warte("Zugrecht") { vm.zustand.value.ergebnis?.zugrechtAngenommen == listOf(false) }
        assertNotNull(vm.zustand.value.eintrag(1)!!.zugrecht)
        assertEquals(Bildstatus.FERTIG, vm.zustand.value.eintrag(1)!!.status)
    }
}
