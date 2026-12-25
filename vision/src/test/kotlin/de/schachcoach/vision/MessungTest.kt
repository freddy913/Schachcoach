package de.schachcoach.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.hypot

/** Eine Zeile aus wahrheit.csv. */
data class Fall(val datei: File, val typ: String, val fen: String, val gedreht: Boolean, val koord: String, val ecken: List<Point>)

/** Offline-Skript: OpenCV des Betriebssystems. Gradle: die in org.openpnp:opencv enthaltene Bibliothek. */
fun ladeOpenCv() = try {
    Class.forName("nu.pattern.OpenCV").getMethod("loadLocally").invoke(null)
    Unit
} catch (_: ClassNotFoundException) {
    System.loadLibrary("opencv_java460")
}

object Testdaten {
    init { ladeOpenCv() }

    val standard = File("src/test/resources/vision")

    fun lade(ordner: File = standard): List<Fall> = File(ordner, "wahrheit.csv").readLines().filter { it.isNotBlank() }.map { z ->
        val t = z.split(";")
        Fall(File(ordner, t[0]), t[1], t[2], t[3] == "1", t[4], (0 until 4).map { Point(t[5 + 2 * it].toDouble(), t[6 + 2 * it].toDouble()) })
    }

    fun rgb(f: Fall): Mat {
        val m = Imgcodecs.imread(f.datei.path)
        require(!m.empty()) { f.datei.path }
        Imgproc.cvtColor(m, m, Imgproc.COLOR_BGR2RGB)
        return m
    }

    /** FEN -> 64 Klassen (a8..h1). */
    fun klassen(fen: String): List<Int> = fen.split("/").flatMap { r ->
        r.flatMap { c -> if (c.isDigit()) List(c - '0') { 0 } else listOf(" PNBRQKpnbrqk".indexOf(c)) }
    }

    /** Groesste Eckenabweichung in Anteilen der (mittleren) Feldgroesse; Ecken rotationsunabhaengig. */
    fun eckenfehler(ist: List<Point>, soll: List<Point>): Double {
        val feld = (0 until 4).sumOf { hypot(soll[it].x - soll[(it + 1) % 4].x, soll[it].y - soll[(it + 1) % 4].y) } / 32
        return (0 until 4).minOf { d -> (0 until 4).maxOf { hypot(ist[(it + d) % 4].x - soll[it].x, ist[(it + d) % 4].y - soll[it].y) } } / feld
    }
}

/** Orakel: liefert die Klassen in Bildreihenfolge (so, wie ein perfekter Erkenner sie saehe). */
class Orakel(private val bildKlassen: List<Int>) : FigurenErkenner {
    override fun klassifiziere(felder: List<Mat>) = Array(64) { i -> FloatArray(13).also { it[bildKlassen[i]] = 1f } }
}

class MessungTest {
    private class Statistik {
        var n = 0; var gefunden = 0; var genau = 0; var ms = 0L
        val fehler = ArrayList<Double>(); val daneben = ArrayList<String>()
        var ausrichtungOk = 0; var ausrichtungKoord = 0; var koordOk = 0; var falschSicher = 0

        fun bericht(name: String): String {
            val s = fehler.sorted()
            val med = if (s.isEmpty()) -1.0 else s[s.size / 2] * 100
            val p90 = if (s.isEmpty()) -1.0 else s[(s.size - 1) * 9 / 10] * 100
            return "%s: %d Bilder, gefunden %d, Ecken<3%% %d (%.0f%%), Fehler Median %.2f%% P90 %.2f%% der Feldgroesse, %d ms/Bild\n".format(
                name, n, gefunden, genau, 100.0 * genau / n, med, p90, ms / maxOf(1, n),
            ) + "  Ausrichtung richtig (Orakel-Figuren) %d/%d, davon aus Koordinaten %d/%d; falsch ohne Warnung %d\n".format(
                ausrichtungOk, gefunden, koordOk, ausrichtungKoord, falschSicher,
            ) + "  daneben: $daneben"
        }
    }

    private fun messe(faelle: List<Fall>, typ: String): Statistik {
        val st = Statistik()
        val finder = Brettfinder()
        for (f in faelle.filter { it.typ == typ }) {
            val bild = Testdaten.rgb(f)
            val t0 = System.nanoTime()
            val fund = finder.finde(bild)
            st.ms += (System.nanoTime() - t0) / 1_000_000
            st.n++
            if (fund == null) {
                st.daneben += "${f.datei.name}(null)"
            } else {
                st.gefunden++
                val e = Testdaten.eckenfehler(fund.ecken, f.ecken)
                st.fehler += e
                if (e < 0.03) st.genau++ else st.daneben += "%s(%.0f%%)".format(f.datei.name, e * 100)
                if (e < 0.25) {
                    var bildKlassen = Testdaten.klassen(f.fen)
                    if (f.gedreht) bildKlassen = dreheFelder(bildKlassen, 180)
                    val r = Bilderkennung(finder, Orakel(bildKlassen)).erkenne(bild, fund)
                    val ok = r.fen == f.fen
                    if (ok) st.ausrichtungOk++
                    if (r.ausrichtungQuelle == AusrichtungQuelle.KOORDINATEN) {
                        st.ausrichtungKoord++
                        if (ok) st.koordOk++
                    }
                    if (!ok && Meldung.AUSRICHTUNG_UNSICHER !in r.meldungen) st.falschSicher++
                }
                fund.gibFrei()
            }
            bild.release()
        }
        return st
    }

    @Test
    fun entwicklungssatz() {
        val faelle = Testdaten.lade()
        val s = messe(faelle, "shot")
        val f = messe(faelle, "foto")
        println(s.bericht("Entwicklung Screenshot"))
        println(f.bericht("Entwicklung Foto (synthetisch)"))
        assertTrue(s.n >= 40 && f.n >= 20)
        assertTrue("Screenshots ${s.genau}/${s.n}", s.genau >= s.n * 0.9)
        assertTrue("Fotos ${f.genau}/${f.n}", f.genau >= f.n * 0.7)
    }

    /** Frischer Satz nur, wenn VISION_EXTRA gesetzt ist; reine Messung ohne Zusicherung. */
    @Test
    fun frischerSatz() {
        val ordner = System.getenv("VISION_EXTRA") ?: return
        val faelle = Testdaten.lade(File(ordner))
        println(messe(faelle, "shot").bericht("Frisch Screenshot"))
        println(messe(faelle, "foto").bericht("Frisch Foto (synthetisch)"))
        println("Frisch Negative: " + faelle.filter { it.typ == "neg" }.count { Brettfinder().finde(Testdaten.rgb(it)) != null } + " falsche Funde")
    }

    @Test
    fun negativeErgebenNull() {
        val neg = Testdaten.lade().filter { it.typ == "neg" }
        assertEquals(6, neg.size)
        for (f in neg) assertNull(f.datei.name, Brettfinder().finde(Testdaten.rgb(f)))
    }
}
