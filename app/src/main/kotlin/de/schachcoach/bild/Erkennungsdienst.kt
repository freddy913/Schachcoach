package de.schachcoach.bild

import android.content.Context
import android.graphics.BitmapFactory
import de.schachcoach.vision.Bilderkennung
import de.schachcoach.vision.Brettfinder
import de.schachcoach.vision.Brettfund
import de.schachcoach.vision.EingelerntesBrett
import de.schachcoach.vision.Erkennung
import de.schachcoach.vision.FigurenErkenner
import de.schachcoach.vision.Kacheln
import de.schachcoach.vision.Meldung
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Point
import java.io.File
import java.io.IOException

/** Austauschbare Erkennung ganzer Bilder; in Tests eine Attrappe. */
interface Erkennungsdienst {
    /**
     * [ecken] sind vom Nutzer gesetzte Brettecken in Bildpixeln, sonst wird das Brett gesucht.
     * [istFoto] erzwingt Foto- oder Screenshot-Modell; null entscheidet nach dem Fund.
     * Ein Bild ohne Brett liefert [Meldung.KEIN_BRETT]. Wirft [IOException] bei unlesbarer Datei.
     */
    suspend fun erkenne(datei: File, ecken: List<Point>?, istFoto: Boolean? = null): Erkennung
}

/** „Mein Brett einlernen“ aus Fotos der Grundstellung. */
interface Einlerndienst {
    val eingelernt: Boolean

    /** Brettecken in Bildpixeln oder null. */
    suspend fun findeEcken(datei: File): List<Point>?

    /** Zeigt das entzerrte Foto eine Grundstellung? */
    suspend fun istGrundstellung(datei: File, ecken: List<Point>): Boolean

    /** Lernt aus allen Fotos zusammen und speichert lokal; false, wenn eines keine Grundstellung zeigt. */
    suspend fun lerneEin(fotos: List<Pair<File, List<Point>>>): Boolean

    fun zuruecksetzen()
}

/** OpenCV findet das Brett, LiteRT liest die Figuren. */
class LiteRtErkennungsdienst(private val context: Context) : Erkennungsdienst, Einlerndienst {
    private val mutex = Mutex()
    private var screenshot: LiteRtFigurenErkenner? = null
    private var foto: LiteRtFigurenErkenner? = null
    private val hatFotoModell by lazy { context.assets.list("")?.contains(FOTO_MODELL) == true }

    /** Die Modellgröße im Namen sorgt dafür, dass nach einem Modellwechsel neu eingelernt wird. */
    private val brettDatei by lazy {
        val laenge = if (hatFotoModell) context.assets.openFd(FOTO_MODELL).use { it.length } else 0L
        File(context.filesDir, "eingelerntes_brett_$laenge.bin")
    }

    override val eingelernt: Boolean get() = brettDatei.exists()

    override suspend fun erkenne(datei: File, ecken: List<Point>?, istFoto: Boolean?): Erkennung = mitBild(datei) { bild ->
        val finder = Brettfinder()
        val fund = if (ecken == null) finder.finde(bild) else finder.ausEcken(bild, ecken)
        // Ohne Brett liefert Bilderkennung.erkenne die passende leere Erkennung.
        if (fund == null) return@mitBild Bilderkennung(finder, screenshotModell()).erkenne(bild)
        try {
            val alsFoto = hatFotoModell && (istFoto ?: (fund.art == de.schachcoach.vision.Art.FOTO))
            val brett = if (alsFoto) eingelerntesBrett() else null
            val erkennung = Bilderkennung(
                finder,
                // Wird nur ohne Foto-Modell benutzt.
                erkenner = if (alsFoto) NIE else screenshotModell(),
                schwelle = if (brett != null) SCHWELLE_EINGELERNT else SCHWELLE,
                fotoErkenner = if (alsFoto) fotoErkenner(brett) else null,
            )
            erkennung.erkenne(bild, fund, alsFoto)
        } finally {
            fund.gibFrei()
        }
    }

    override suspend fun findeEcken(datei: File): List<Point>? = mitBild(datei) { bild ->
        Brettfinder().finde(bild)?.let { fund -> fund.ecken.also { fund.gibFrei() } }
    }

    override suspend fun istGrundstellung(datei: File, ecken: List<Point>): Boolean =
        mitBild(datei) { grundstellung(it, ecken) != null }

    override suspend fun lerneEin(fotos: List<Pair<File, List<Point>>>): Boolean {
        val merkmale = mutableListOf<FloatArray>()
        val klassen = mutableListOf<Int>()
        for ((datei, ecken) in fotos) {
            val (m, k) = mitBild(datei) { grundstellung(it, ecken) } ?: return false
            merkmale += m
            klassen += k
        }
        withContext(Dispatchers.IO) { brettDatei.writeBytes(EingelerntesBrett.lerne(merkmale, klassen).serialisiere()) }
        return true
    }

    override fun zuruecksetzen() {
        brettDatei.delete()
    }

    /** Merkmale und Sollklassen der 64 Felder eines Grundstellungsfotos. */
    private fun grundstellung(bild: Mat, ecken: List<Point>): Pair<List<FloatArray>, List<Int>>? {
        check(hatFotoModell) { "Kein Foto-Modell" }
        val fund = Brettfinder().ausEcken(bild, ecken)
        val felder = Kacheln.foto(bild, fund)
        try {
            val (softmax, merkmale) = fotoModell().mitMerkmalen(felder)
            val (drehung, guete) = EingelerntesBrett.lageGrundstellung(softmax)
            if (guete < MINDEST_GUETE) return null
            return merkmale.toList() to EingelerntesBrett.grundstellungImBild(drehung).toList()
        } finally {
            felder.forEach { it.release() }
            fund.gibFrei()
        }
    }

    private fun eingelerntesBrett(): EingelerntesBrett? = try {
        if (brettDatei.exists()) EingelerntesBrett.lade(brettDatei.readBytes()) else null
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun fotoErkenner(brett: EingelerntesBrett?): FigurenErkenner = object : FigurenErkenner {
        override fun klassifiziere(felder: List<Mat>): Array<FloatArray> {
            if (brett == null) return fotoModell().klassifiziere(felder)
            val (softmax, merkmale) = fotoModell().mitMerkmalen(felder)
            return brett.mische(softmax, merkmale)
        }
    }

    private fun screenshotModell() =
        screenshot ?: LiteRtFigurenErkenner(context, SCREENSHOT_MODELL).also { screenshot = it }

    private fun fotoModell() =
        foto ?: LiteRtFigurenErkenner(context, FOTO_MODELL, hoehe = Kacheln.FOTO_HOEHE).also { foto = it }

    /** Lädt OpenCV und das Bild; Aufrufe laufen nacheinander, weil die Modelle nicht threadsicher sind. */
    private suspend fun <T> mitBild(datei: File, f: (Mat) -> T): T = withContext(Dispatchers.Default) {
        mutex.withLock {
            check(OpenCVLoader.initLocal()) { "OpenCV lässt sich nicht laden" }
            val bitmap = BitmapFactory.decodeFile(datei.absolutePath) ?: throw IOException("Bild unlesbar")
            val bild = Mat()
            try {
                Utils.bitmapToMat(bitmap, bild)
                bitmap.recycle()
                f(bild)
            } finally {
                bild.release()
            }
        }
    }

    private companion object {
        const val SCREENSHOT_MODELL = "figuren_screenshot.tflite"
        const val FOTO_MODELL = "figuren_foto.tflite"

        /** Felder unter dieser Modellkonfidenz werden als unsicher markiert (berichte/D.md, G.md). */
        const val SCHWELLE = 0.99

        /** Gemischte Werte des eingelernten Bretts sind anders verteilt (berichte/G.md). */
        const val SCHWELLE_EINGELERNT = 0.9

        /** Darunter passt das Foto zu keiner Lage der Grundstellung (berichte/G.md). */
        const val MINDEST_GUETE = 0.2

        val NIE = object : FigurenErkenner {
            override fun klassifiziere(felder: List<Mat>): Array<FloatArray> = error("Screenshot-Modell nicht geladen")
        }
    }
}
