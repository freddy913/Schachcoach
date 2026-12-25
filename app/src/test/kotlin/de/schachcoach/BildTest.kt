package de.schachcoach

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.bild.BildEintrag
import de.schachcoach.bild.BildViewModel
import de.schachcoach.bild.Bildspeicher
import de.schachcoach.bild.Bildstatus
import de.schachcoach.core.schach.StellungsFehler
import de.schachcoach.vision.Meldung
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GRUND = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BildTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val erkennung = FakeErkennung()
    private val container = testContainer().also { it.erkennung = erkennung }

    private fun vm(handle: SavedStateHandle = SavedStateHandle()) = BildViewModel(container, handle)

    private fun BildViewModel.lies(uri: Uri = testBild()): BildEintrag {
        nimm(uri)
        warte("Erkennung") { !zustand.value.laedt && zustand.value.eintrag?.status.let { it != null && it != Bildstatus.OFFEN } }
        return zustand.value.eintrag!!
    }

    @Test
    fun zugrechtMussBewusstGewaehltWerden() {
        erkennung.gib(GRUND)
        val vm = vm()
        val e = vm.lies()
        assertEquals(Bildstatus.FERTIG, e.status)
        assertNull(e.zugrecht)
        assertFalse(e.analysierbar)
        vm.aendere { it.mitZugrecht(Side.BLACK) }
        val neu = vm.zustand.value.eintrag!!
        assertTrue(neu.analysierbar)
        assertEquals("$GRUND b KQkq - 0 1", neu.entwurf.toFen())
    }

    @Test
    fun regelverstossVerhindertAnalyseMitGrund() {
        erkennung.gib("8/8/8/8/8/8/8/4K3")
        val vm = vm()
        vm.lies()
        vm.aendere { it.mitZugrecht(Side.WHITE) }
        val e = vm.zustand.value.eintrag!!
        assertFalse(e.analysierbar)
        assertEquals(listOf(StellungsFehler.SCHWARZER_KOENIG_FEHLT), e.hindernisse())
    }

    @Test
    fun drehenSpiegeltStellungUndUnsichereFelder() {
        // Index 4 = e8
        erkennung.vorrat += erkennung("4k3/8/8/8/8/8/8/3K4", unsicher = listOf(4), meldungen = setOf(Meldung.AUSRICHTUNG_UNSICHER))
        val vm = vm()
        val e = vm.lies()
        assertEquals(setOf(Square.E8.ordinal), e.unsicher)
        vm.aendere { it.gedreht() }
        val d = vm.zustand.value.eintrag!!
        assertEquals("4K3/8/8/8/8/8/8/3k4", d.platzierung)
        assertEquals(setOf(Square.D1.ordinal), d.unsicher)
        assertEquals(180, d.drehung)
        assertFalse(Meldung.AUSRICHTUNG_UNSICHER in d.meldungen)
    }

    @Test
    fun korrekturenUeberlebenProzessende() {
        erkennung.gib(GRUND)
        val vm = vm()
        vm.lies()
        vm.aendere { it.mitEntwurf(it.entwurf.entferne(Square.D1)).mitZugrecht(Side.BLACK) }
        val vorher = vm.zustand.value.eintrag
        val neu = vm()
        assertEquals(vorher, neu.zustand.value.eintrag)
        assertEquals(1, erkennung.aufrufe)
        assertTrue(neu.sitzung.bild(vorher!!).exists())
    }

    @Test
    fun abgebrocheneErkennungLaeuftNachNeustartWeiter() {
        erkennung.haengt = CompletableDeferred()
        val vm = vm()
        vm.nimm(testBild())
        warte("Start") { vm.zustand.value.eintrag != null }
        erkennung.haengt = null
        erkennung.gib(GRUND)
        val neu = vm()
        warte("Weiterlesen") { neu.zustand.value.eintrag?.status == Bildstatus.FERTIG }
    }

    @Test
    fun ohneBrettWerdenEckenGezogen() {
        erkennung.vorrat += keinBrett()
        val handle = SavedStateHandle()
        val vm = vm(handle)
        val e = vm.lies()
        assertEquals(Bildstatus.KEIN_BRETT, e.status)
        assertTrue(vm.zustand.value.ecken)
        assertEquals(8, e.ecken.size)
        erkennung.gib(GRUND)
        val ecken = listOf(1f, 2f, 300f, 3f, 301f, 302f, 4f, 303f)
        vm.setzeEcken(ecken)
        warte("Ecken") { vm.zustand.value.eintrag?.status == Bildstatus.FERTIG && !vm.zustand.value.laedt }
        assertEquals(4, erkennung.eckenAufrufe.single().size)
        assertEquals(300.0, erkennung.eckenAufrufe.single()[1].x)
        assertFalse(vm.zustand.value.ecken)
    }

    @Test
    fun fehlerDerErkennungLaesstHandarbeitZu() {
        erkennung.fehler = true
        val vm = vm()
        assertEquals(Bildstatus.FEHLER, vm.lies().status)
    }

    @Test
    fun abbrechenBehaeltDasBild() {
        erkennung.haengt = CompletableDeferred()
        val vm = vm()
        vm.nimm(testBild())
        warte("Start") { vm.zustand.value.eintrag != null }
        vm.abbrechen()
        assertFalse(vm.zustand.value.laedt)
        assertEquals(Bildstatus.FEHLER, vm.zustand.value.eintrag!!.status)
    }

    @Test
    fun unlesbareDateiWirdGemeldet() {
        val datei = File(context.cacheDir, "kaputt.jpg").apply { writeText("kein Bild") }
        val vm = vm()
        vm.nimm(Uri.fromFile(datei))
        warte("Meldung") { vm.zustand.value.unlesbar }
        assertNull(vm.zustand.value.eintrag)
        assertEquals(emptyList(), vm.sitzung.ordner.list()!!.filter { it.startsWith("roh-") })
    }

    @Test
    fun grosseBilderWerdenVerkleinertUndAlteAufgeraeumt() {
        erkennung.gib(GRUND, GRUND)
        val vm = vm()
        val erster = vm.lies(testBild(4000, 3000))
        assertEquals(1600, erster.breite)
        assertEquals(1200, erster.hoehe)
        val zweiter = vm.lies()
        assertFalse(vm.sitzung.bild(erster).exists())
        assertTrue(vm.sitzung.bild(zweiter).exists())
    }

    @Test
    fun kamerabildIstFotoUndBleibtEsMitNeuenEcken() {
        erkennung.gib(GRUND, GRUND)
        val vm = vm()
        vm.nimm(testBild(), kamera = true)
        warte { vm.zustand.value.eintrag?.status == Bildstatus.FERTIG && !vm.zustand.value.laedt }
        assertTrue(vm.zustand.value.eintrag!!.alsFoto)
        vm.setzeEcken(listOf(1f, 1f, 300f, 1f, 300f, 300f, 1f, 300f))
        warte { erkennung.aufrufe == 2 && !vm.zustand.value.laedt }
        assertEquals(listOf<Boolean?>(true, true), erkennung.fotoAufrufe)
    }

    @Test
    fun screenshotOderFotoLaesstSichUmschalten() {
        erkennung.gib(GRUND, GRUND, GRUND)
        val vm = vm()
        val e = vm.lies()
        assertFalse(e.alsFoto)
        vm.setzeFoto(true)
        warte { erkennung.aufrufe == 2 && !vm.zustand.value.laedt }
        assertTrue(vm.zustand.value.eintrag!!.alsFoto)
        vm.setzeFoto(false)
        warte { erkennung.aufrufe == 3 && !vm.zustand.value.laedt }
        assertFalse(vm.zustand.value.eintrag!!.alsFoto)
        assertEquals(listOf(null, true, false), erkennung.fotoAufrufe)
        // Mit denselben Ecken gelesen, und die Wahl übersteht einen Neustart.
        assertEquals(2, erkennung.eckenAufrufe.size)
        assertEquals(false, vm().zustand.value.eintrag!!.foto)
    }

    @Test
    fun exifDrehungWirdBeachtet() {
        val datei = File(context.cacheDir, "quer.jpg")
        datei.outputStream().use { Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(datei.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val d = assertNotNull(Bildspeicher.importiere(context, Uri.fromFile(datei), File(context.cacheDir, "exif")))
        assertEquals(100 to 300, d.breite to d.hoehe)
    }
}
