// Messprogramm: Brettfinder auf Fotos. Aufruf: FotoMessen <bilderordner> <liste.txt> <aus.csv>
// Ausgabe je Bild: name;ms;konfidenz;art;x0;y0;...;x3;y3  (ohne Fund: name;ms;-)
import de.schachcoach.vision.Brettfinder
import org.opencv.core.Core
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File

fun main(args: Array<String>) {
    System.loadLibrary(Core.NATIVE_LIBRARY_NAME)
    Core.setNumThreads(1)
    val finder = Brettfinder()
    File(args[2]).printWriter().use { aus ->
        for (name in File(args[1]).readLines().filter { it.isNotBlank() }) {
            val bild = Imgcodecs.imread("${args[0]}/$name")
            Imgproc.cvtColor(bild, bild, Imgproc.COLOR_BGR2RGB)
            val t = System.nanoTime()
            val f = finder.finde(bild)
            val ms = (System.nanoTime() - t) / 1_000_000
            if (f == null) aus.println("$name;$ms;-")
            else aus.println("$name;$ms;${f.konfidenz};${f.art};" + f.ecken.joinToString(";") { "${it.x};${it.y}" })
            aus.flush()
            f?.gibFrei()
            bild.release()
        }
    }
}
