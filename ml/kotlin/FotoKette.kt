// Ende zu Ende: gefundene Ecken + Modellausgaben (aus foto_messen.py) durch die echte Bilderkennung.
// Aufruf: FotoKette <bilderordner> <kette.txt> <kette.f32> <aus.out>
import de.schachcoach.vision.Bilderkennung
import de.schachcoach.vision.Brettfinder
import de.schachcoach.vision.FigurenErkenner
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.DataInputStream
import java.io.File

fun main(args: Array<String>) {
    System.loadLibrary(Core.NATIVE_LIBRARY_NAME)
    Core.setNumThreads(1)
    val werte = DataInputStream(File(args[2]).inputStream().buffered())
    var aktuell = Array(64) { FloatArray(13) }
    val erkenner = object : FigurenErkenner {
        override fun klassifiziere(felder: List<Mat>) = aktuell
    }
    val finder = Brettfinder()
    val kennung = Bilderkennung(finder, erkenner, fotoErkenner = erkenner)
    File(args[3]).printWriter().use { aus ->
        for (z in File(args[1]).readLines().filter { it.isNotBlank() }) {
            val t = z.split(';')
            val bild = Imgcodecs.imread("${args[0]}/${t[0]}")
            Imgproc.cvtColor(bild, bild, Imgproc.COLOR_BGR2RGB)
            aktuell = Array(64) { FloatArray(13) { werte.readFloat() } }
            val fund = finder.ausEcken(bild, (0 until 4).map { Point(t[1 + 2 * it].toDouble(), t[2 + 2 * it].toDouble()) })
            val e = kennung.erkenne(bild, fund, istFoto = true)
            aus.println("${t[0]};${e.drehung};${e.klassen.joinToString(",")};${e.meldungen.joinToString("+")}")
            fund.gibFrei()
            bild.release()
        }
    }
}
