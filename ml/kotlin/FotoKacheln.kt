// Gegenprobe der App-Geometrie: Brettfinder + Kacheln.foto auf beliebig grossen Fotos; schreibt die Ausschnitte roh
// (64x96x64x3 uint8 je Bild) und die Ecken. Aufruf: FotoKacheln <ordner> <liste.txt> <aus.u8> <ecken.csv>
import de.schachcoach.vision.Brettfinder
import de.schachcoach.vision.Kacheln
import org.opencv.core.Core
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File

fun main(args: Array<String>) {
    System.loadLibrary(Core.NATIVE_LIBRARY_NAME)
    Core.setNumThreads(1)
    val finder = Brettfinder()
    File(args[2]).outputStream().buffered().use { roh ->
        File(args[3]).printWriter().use { ecken ->
            for (name in File(args[1]).readLines().filter { it.isNotBlank() }) {
                val bild = Imgcodecs.imread("${args[0]}/$name")
                Imgproc.cvtColor(bild, bild, Imgproc.COLOR_BGR2RGB)
                val f = finder.finde(bild)
                if (f == null) ecken.println("$name;-") else {
                    ecken.println("$name;" + f.ecken.joinToString(";") { "${it.x};${it.y}" })
                    for (k in Kacheln.foto(bild, f)) {
                        val b = ByteArray(64 * 96 * 3)
                        k.get(0, 0, b)
                        roh.write(b)
                        k.release()
                    }
                    f.gibFrei()
                }
                bild.release()
            }
        }
    }
}
