package de.schachcoach

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.auswertung.AuswertungViewModel
import de.schachcoach.auswertung.AuswertungZustand
import de.schachcoach.bild.BildEintrag
import de.schachcoach.bild.BildViewModel
import de.schachcoach.bild.Bildspeicher
import de.schachcoach.bild.Bildstatus
import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.auswertung.PartieKennzahlen
import de.schachcoach.core.rekonstruktion.Paar
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.mehrbild.MehrbildViewModel
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Gegenproben zu berichte/korrektur_F.md (Befunde aus pruefung_F.md). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KorrekturFBildTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val erkennung = FakeErkennung()
    private val engine = FakeEngine().also(::narrenmattEngine)
    private val container = testContainer(engine).also { it.erkennung = erkennung }
    private val p = stellungen("e2e4", "e7e5", "g1f3", "b8c6")

    private fun bild() = BildViewModel(container, SavedStateHandle())
    private fun mehr() = MehrbildViewModel(container, SavedStateHandle())
    private fun BildViewModel.fertig() = warte("Bild") { zustand.value.let { !it.laedt && it.eintrag?.status == Bildstatus.FERTIG } }
    private fun MehrbildViewModel.ruhig() = warte("Mehrbild") {
        zustand.value.let { it.erkennt == null && !it.laedt && !it.rechnet && it.ergebnis != null }
    }
    private fun MehrbildViewModel.lies(vararg s: String) {
        erkennung.gib(*s)
        nimm(s.map { testBild() }, ersetzen = true)
        ruhig()
    }

    @Test fun f01FertigeStellungenWerdenNachDemHintergrundNichtNeuGesucht() {
        val id = block { container.partien.fuegeGespeicherteEin("Narrenmatt", NARRENMATT) }
        val erste = CompletableDeferred<Unit>()
        engine.haltAnalyse = erste
        val vm = AuswertungViewModel(container, id, SavedStateHandle())
        warte { vm.zustand.value == AuswertungZustand.Farbfrage }
        vm.waehle(Nutzerfarbe.entries.first())
        warte { engine.laufend == 1 }
        engine.haltAnalyse = CompletableDeferred()
        erste.complete(Unit)
        warte { engine.analysiert.size == 2 && engine.laufend == 1 }
        vm.setzeSichtbar(false)
        warte { engine.laufend == 0 }
        engine.haltAnalyse = null
        vm.setzeSichtbar(true)
        warte("Auswertung") { vm.zustand.value is AuswertungZustand.Fertig }
        assertEquals(1, engine.analysiert.count { it == GRUNDSTELLUNG_FEN }, engine.analysiert.joinToString("\n"))
    }

    @Test fun f05RochadeKommtMitDerKorrekturZurueck() {
        val e = BildEintrag(1, "a", 400, 400, fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQQBNR w kq - 0 1")
        val gut = e.mitEntwurf(e.entwurf.setze(Square.E1, Piece.WHITE_KING))
        assertEquals("KQkq", gut.fen.split(' ')[2])
        // Ein abgewähltes Recht bleibt auch nach weiteren Änderungen aus.
        val ohne = gut.copy(fen = gut.fen.replace("KQkq", "Qkq"))
        assertEquals("Qkq", ohne.mitEntwurf(ohne.entwurf.entferne(Square.E2)).fen.split(' ')[2])
    }

    @Test fun f08IdsNieZweimalUndAlteWahlVerschwindet() {
        val vm = mehr()
        vm.lies(p[0], p[1], p[2])
        vm.entferne(listOf(3)); vm.ruhig()
        erkennung.gib(p[2])
        vm.nimm(listOf(testBild())); vm.ruhig()
        assertEquals(listOf(1, 2, 4), vm.zustand.value.eintraege.map { it.id })
        vm.waehle(Paar(1, 9), listOf("e2e4")); vm.ruhig()
        vm.setzeZugrecht(listOf(1), com.github.bhlangonijr.chesslib.Side.WHITE); vm.ruhig()
        assertEquals(emptyMap(), vm.zustand.value.auswahl)
        assertEquals(emptyList(), vm.zustand.value.ergebnis!!.ignorierteAuswahl)
    }

    @Test fun f09HandarbeitAnUngelesenemBildBleibt() {
        erkennung.haengt = CompletableDeferred()
        val vm = mehr()
        vm.nimm(listOf(testBild()), ersetzen = true)
        warte { erkennung.fotoAufrufe.isNotEmpty() }
        vm.abbrechen()
        erkennung.haengt = null
        vm.bearbeite(1)
        vm.aendere { it.copy(fen = "${p[1]} w - - 0 1") }
        assertEquals(Bildstatus.FERTIG, vm.zustand.value.eintrag(1)!!.status)
        erkennung.gib(p[2])
        vm.bearbeite(null); vm.fortsetzen(); vm.ruhig()
        assertEquals(p[1], vm.zustand.value.eintrag(1)!!.platzierung)
    }

    /** Schlussprüfung S1: Nur das Zugrecht zu wählen macht ein ungelesenes Bild nicht fertig. */
    @Test fun s1ZugrechtAlleinMachtUngelesenesBildNichtFertig() {
        erkennung.haengt = CompletableDeferred()
        val vm = mehr()
        vm.nimm(listOf(testBild()), ersetzen = true)
        warte { erkennung.fotoAufrufe.isNotEmpty() }
        vm.abbrechen()
        erkennung.haengt = null
        vm.bearbeite(1)
        vm.aendere { it.copy(fen = it.fen.replace(" w ", " b ")) }
        assertEquals(Bildstatus.OFFEN, vm.zustand.value.eintrag(1)!!.status)
        erkennung.gib(p[2])
        vm.bearbeite(null); vm.fortsetzen(); vm.ruhig()
        assertEquals(p[2], vm.zustand.value.eintrag(1)!!.platzierung)
    }

    @Test fun f07ErneutesSpeichernLegtKeinDoppelAn() {
        val vm = mehr()
        vm.lies(p[0], p[1], p[2])
        fun speichere(): Long {
            var id = 0L
            vm.speichere("Partie") { id = it }
            warte("Speichern") { id > 0 }
            return id
        }
        val erste = speichere()
        vm.bearbeite(2); vm.aendere { it.copy(unsicher = setOf(1)) }; vm.bearbeite(null); vm.ruhig()
        assertEquals(erste, speichere(), "gleiches PGN")
        erkennung.gib(p[3])
        vm.nimm(listOf(testBild())); vm.ruhig()
        assertEquals(erste, speichere(), "verlängerte Partie wird aktualisiert")
        assertTrue("Nf3" in block { container.partien.lade(erste) }!!.pgn)
        // Wurde der Datensatz anderswo geändert, bleibt er unangetastet.
        block { container.partien.sichere(erste, "1. d4 *", "", null, false) }
        vm.bearbeite(2); vm.aendere { it.copy(unsicher = setOf(2)) }; vm.bearbeite(null); vm.ruhig()
        assertNotEquals(erste, speichere())
    }

    @Test fun f11NurAeltereParteienGeltenAlsFruehere() {
        val alt = block { container.partien.fuegeGespeicherteEin("alt", NARRENMATT) }
        val neu = block { container.partien.fuegeGespeicherteEin("neu", NARRENMATT) }
        block {
            for (id in listOf(alt, neu)) {
                container.partien.setzeAuswertung(id, Nutzerfarbe.entries.first(), PartieKennzahlen(50.0, 2, 0, 0, 0))
            }
        }
        assertEquals(0, block { container.partien.fruehereKennzahlen(ausser = alt) }.size)
        assertEquals(1, block { container.partien.fruehereKennzahlen(ausser = neu) }.size)
    }

    @Test fun f12UnbekannteNamenImStandStuerzenNichtAb() {
        val o = BildEintrag(1, "a", 400, 400).json()
            .put("status", "NEU_ERFUNDEN").put("meldungen", org.json.JSONArray(listOf("GIBT_ES_NICHT", "UNSICHER")))
        val e = BildEintrag.aus(o)
        assertEquals(setOf(de.schachcoach.vision.Meldung.UNSICHER), e.meldungen)
        assertEquals(Bildstatus.OFFEN, e.status)
    }

    @Test fun f13UnlesbaresBildLaesstNichtsOffen() {
        erkennung.haengt = CompletableDeferred()
        val vm = bild()
        vm.nimm(testBild())
        warte { erkennung.fotoAufrufe.isNotEmpty() }
        vm.nimm(Uri.fromFile(File(context.cacheDir, "kaputt.png").apply { writeText("kein Bild") }))
        warte { vm.zustand.value.unlesbar }
        assertEquals(Bildstatus.FEHLER, vm.zustand.value.eintrag!!.status)
    }

    @Test fun f14AbbruchBeimUmschaltenStelltDenAltenEintragWiederHer() {
        erkennung.gib(GRUNDSTELLUNG_FEN.substringBefore(' '))
        val vm = bild()
        vm.nimm(testBild()); vm.fertig()
        val vorher = vm.zustand.value.eintrag
        erkennung.haengt = CompletableDeferred()
        vm.setzeFoto(true)
        warte { erkennung.fotoAufrufe.size == 2 }
        vm.abbrechen()
        assertEquals(vorher, vm.zustand.value.eintrag)
        assertEquals(vorher, bild().zustand.value.eintrag)
    }

    @Test fun f22FehlerDesAnbietersBeendetDieAppNicht() {
        val uri = Uri.parse("content://fremd/bild")
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { throw IllegalStateException("kaputt") }
        assertEquals(null, Bildspeicher.importiere(context, uri, File(context.cacheDir, "f22")))
    }

    @Test fun f16WegfallendeBilderWerdenGemeldet() {
        erkennung.fehler = true
        val vm = mehr()
        vm.nimm(List(102) { testBild(40, 40) }, ersetzen = true)
        warte("Import") { vm.zustand.value.let { !it.laedt && it.eintraege.size == 100 } }
        assertEquals(2, vm.zustand.value.zuViele)
    }

    @Test fun f18NachVerschiebenKannWiederSortiertWerden() {
        val vm = mehr()
        vm.lies(p[0], p[1], p[2])
        vm.verschiebe(1, 1); vm.ruhig()
        assertTrue(vm.zustand.value.manuell)
        vm.automatischSortieren(); vm.ruhig()
        assertEquals(listOf(listOf(1), listOf(2), listOf(3)), vm.zustand.value.folge)
        assertEquals(false, vm.zustand.value.manuell)
    }
}
