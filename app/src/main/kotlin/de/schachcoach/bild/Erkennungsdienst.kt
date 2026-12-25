package de.schachcoach.bild

import android.content.Context
import android.graphics.BitmapFactory
import de.schachcoach.vision.Art
import de.schachcoach.vision.Bilderkennung
import de.schachcoach.vision.Brettfinder
import de.schachcoach.vision.Brettfund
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
     * Ein Bild ohne Brett liefert [Meldung.KEIN_BRETT]. Wirft [IOException] bei unlesbarer Datei.
     */
    suspend fun erkenne(datei: File, ecken: List<Point>?): Erkennung
}

/** OpenCV findet das Brett, LiteRT liest die Figuren. */
class LiteRtErkennungsdienst(private val context: Context) : Erkennungsdienst {
    private val mutex = Mutex()
    private var screenshot: LiteRtFigurenErkenner? = null
    private var foto: LiteRtFigurenErkenner? = null
    private val hatFotoModell by lazy { context.assets.list("")?.contains(FOTO_MODELL) == true }

    override suspend fun erkenne(datei: File, ecken: List<Point>?): Erkennung = withContext(Dispatchers.Default) {
        mutex.withLock {
            check(OpenCVLoader.initLocal()) { "OpenCV lässt sich nicht laden" }
            val bitmap = BitmapFactory.decodeFile(datei.absolutePath) ?: throw IOException("Bild unlesbar")
            val bild = Mat()
            try {
                Utils.bitmapToMat(bitmap, bild)
                bitmap.recycle()
                val finder = Brettfinder()
                val fund = if (ecken == null) finder.finde(bild) else finder.ausEcken(bild, ecken)
                // Ohne Brett liefert Bilderkennung.erkenne die passende leere Erkennung.
                if (fund == null) return@withLock Bilderkennung(finder, erkenner(bild, null), SCHWELLE).erkenne(bild)
                try {
                    Bilderkennung(finder, erkenner(bild, fund), SCHWELLE).erkenne(bild, fund)
                } finally {
                    fund.gibFrei()
                }
            } finally {
                bild.release()
            }
        }
    }

    /** Für Fotos das zweite Modell mit höheren Kacheln, sofern es mitgeliefert ist. */
    private fun erkenner(bild: Mat, fund: Brettfund?): FigurenErkenner {
        if (fund?.art == Art.FOTO && hatFotoModell) {
            val modell = foto ?: LiteRtFigurenErkenner(context, FOTO_MODELL, hoehe = 96).also { foto = it }
            return object : FigurenErkenner {
                override fun klassifiziere(felder: List<Mat>): Array<FloatArray> {
                    val hohe = List(64) { Kacheln.erweitert(bild, fund, it / 8, it % 8) }
                    return try { modell.klassifiziere(hohe) } finally { hohe.forEach { it.release() } }
                }
            }
        }
        return screenshot ?: LiteRtFigurenErkenner(context, SCREENSHOT_MODELL).also { screenshot = it }
    }

    private companion object {
        const val SCREENSHOT_MODELL = "figuren_screenshot.tflite"
        const val FOTO_MODELL = "figuren_foto.tflite"
        /** Felder unter dieser Modellkonfidenz werden als unsicher markiert (berichte/D.md). */
        const val SCHWELLE = 0.99
    }
}
