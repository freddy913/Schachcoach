package de.schachcoach.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Tests zu den Befunden V1-V10 aus berichte/pruefung_V.md. */
class KorrekturVTest {
    init {
        System.loadLibrary(Core.NATIVE_LIBRARY_NAME)
    }

    private val hell = Scalar(240.0, 217.0, 181.0)
    private val dunkel = Scalar(181.0, 136.0, 99.0)

    private fun rechteck(bild: Mat, x: Int, y: Int, b: Int, h: Int, farbe: Scalar) =
        Imgproc.rectangle(bild, Point(x.toDouble(), y.toDouble()), Point((x + b - 1).toDouble(), (y + h - 1).toDouble()), farbe, -1)

    /** 8x8-Brett (Feld 64 px) mit Figurenkreisen auf den oberen und unteren zwei Reihen. */
    private fun brett(markiert: Boolean = false): Mat {
        val m = Mat(512, 512, CvType.CV_8UC3)
        for (r in 0 until 8) for (c in 0 until 8) {
            rechteck(m, c * 64, r * 64, 64, 64, if ((r + c) % 2 == 0) hell else dunkel)
            if (r < 2 || r > 5) Imgproc.circle(m, Point(c * 64 + 32.0, r * 64 + 32.0), 20, if (r < 2) Scalar(20.0, 20.0, 20.0) else Scalar(250.0, 250.0, 250.0), -1)
        }
        if (markiert) {
            for (c in listOf(1, 4)) rechteck(m, c * 64, 7 * 64, 64, 64, Scalar(205.0, 210.0, 106.0))
            rechteck(m, 0, 3 * 64, 64, 64, Scalar(205.0, 210.0, 106.0))
            Imgproc.arrowedLine(m, Point(96.0, 480.0), Point(480.0, 480.0), Scalar(0.0, 160.0, 60.0), 12)
            Imgproc.arrowedLine(m, Point(480.0, 32.0), Point(480.0, 420.0), Scalar(220.0, 60.0, 20.0), 12)
        }
        return m
    }

    /**
     * Bildschirm, auf dem an einer Seite [fehlt] Felder abgeschnitten sind und gegenueber App-Oberflaeche liegt.
     * Seite: 0 oben, 1 unten, 2 links, 3 rechts.
     */
    private fun schnitt(seite: Int, fehlt: Double): Mat {
        val weg = (fehlt * 64).toInt()
        val sicht = 512 - weg
        val ui = 220
        val quer = seite >= 2
        val bild = Mat(if (quer) 592 else sicht + ui, if (quer) sicht + ui else 592, CvType.CV_8UC3, Scalar(38.0, 36.0, 33.0))
        val b = brett()
        val quelle = when (seite) {
            0 -> Rect(0, weg, 512, sicht)
            1 -> Rect(0, 0, 512, sicht)
            2 -> Rect(weg, 0, sicht, 512)
            else -> Rect(0, 0, sicht, 512)
        }
        val ziel = when (seite) {
            0 -> Rect(40, 0, 512, sicht)
            1 -> Rect(40, ui, 512, sicht)
            2 -> Rect(0, 40, sicht, 512)
            else -> Rect(ui, 40, sicht, 512)
        }
        b.submat(quelle).copyTo(bild.submat(ziel))
        return bild
    }

    @Test
    fun abgeschnitteneBretterWerdenNichtGelesen() {
        val gefunden = ArrayList<String>()
        for (seite in 0..3) for (fehlt in listOf(0.3, 0.5, 1.0)) {
            Brettfinder().finde(schnitt(seite, fehlt))?.let {
                gefunden += "Seite $seite fehlt $fehlt: ${it.art} ${it.konfidenz} ${it.ecken}"
                it.gibFrei()
            }
        }
        assertEquals(emptyList<String>(), gefunden)
    }

    @Test
    fun vollstaendigeBretterMitMarkierungenBleiben() {
        for (markiert in listOf(false, true)) {
            val bild = Mat(900, 592, CvType.CV_8UC3, Scalar(38.0, 36.0, 33.0))
            brett(markiert).copyTo(bild.submat(Rect(40, 200, 512, 512)))
            val f = Brettfinder().finde(bild)
            assertNotNull("markiert=$markiert", f)
            assertEquals(40.0, f!!.ecken[0].x, 1.5)
            assertEquals(200.0, f.ecken[0].y, 1.5)
            assertEquals(712.0, f.ecken[2].y, 1.5)
        }
    }

    private fun erkenne(fen: String): Erkennung {
        val bild = Mat(600, 600, CvType.CV_8UC3, Scalar(20.0, 20.0, 20.0))
        for (r in 0 until 8) for (c in 0 until 8) rechteck(bild, 44 + c * 64, 44 + r * 64, 64, 64, if ((r + c) % 2 == 0) hell else dunkel)
        return Bilderkennung(Brettfinder(), Orakel(Testdaten.klassen(fen))).erkenne(bild)
    }

    @Test
    fun endspielOhneKoordinatenIstUnsicher() {
        for (fen in listOf("8/7k/8/8/5K2/4q3/8/8", "3b4/8/7p/8/6k1/8/3K4/8")) {
            val e = erkenne(fen)
            assertTrue(fen, Meldung.AUSRICHTUNG_UNSICHER in e.meldungen)
            assertTrue(fen, e.ausrichtungSicherheit <= 0.6)
        }
        for (fen in listOf("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR", "r1bq1rk1/pp2bppp/2n1pn2/2pp4/3P1B2/2PBPN2/PP1N1PPP/R2Q1RK1")) {
            assertFalse(fen, Meldung.AUSRICHTUNG_UNSICHER in erkenne(fen).meldungen)
        }
    }

    @Test
    fun vieleUnsichereFelderMeldenAusrichtung() {
        val bild = Mat(600, 600, CvType.CV_8UC3, Scalar(20.0, 20.0, 20.0))
        for (r in 0 until 8) for (c in 0 until 8) rechteck(bild, 44 + c * 64, 44 + r * 64, 64, 64, if ((r + c) % 2 == 0) hell else dunkel)
        val start = Testdaten.klassen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR")
        val erkenner = object : FigurenErkenner {
            override fun klassifiziere(felder: List<Mat>) =
                Array(64) { i -> FloatArray(13).also { it[start[i]] = if (i < 8) 0.6f else 1f } }
        }
        val e = Bilderkennung(Brettfinder(), erkenner).erkenne(bild)
        assertTrue(Meldung.AUSRICHTUNG_UNSICHER in e.meldungen)
    }

    private fun eins(c: Int) = FloatArray(13).also { it[c] = 1f }

    @Test
    fun nurDieGrundstellungWirdZumEinlernenAngenommen() {
        val grund = EingelerntesBrett.GRUNDSTELLUNG
        for ((von, nach) in listOf(52 to 36, 62 to 45)) { // e4, Sf3
            val zug = grund.copyOf()
            zug[nach] = zug[von]
            zug[von] = 0
            for (drehung in listOf(0, 90, 180, 270)) {
                val bild = dreheFelder(zug.toList(), 360 - drehung)
                assertTrue(EingelerntesBrett.lageGrundstellung(Array(64) { eins(bild[it]) }).second < 0.2)
                val gut = EingelerntesBrett.grundstellungImBild(drehung)
                assertTrue(EingelerntesBrett.lageGrundstellung(Array(64) { eins(gut[it]) }).second > 0.99)
            }
        }
    }

    @Test
    fun keinBrettOhneErkenner() {
        val e = Bilderkennung.keinBrett()
        assertNull(e.fen)
        assertEquals(setOf(Meldung.KEIN_BRETT), e.meldungen)
    }

    @Test
    fun unbrauchbareEckenSindNichtSicher() {
        fun p(vararg v: Int) = List(4) { Point(v[2 * it].toDouble(), v[2 * it + 1].toDouble()) }
        val gut = p(100, 100, 500, 120, 520, 500, 80, 480)
        val schlecht = listOf(
            p(100, 100, 100, 100, 100, 100, 100, 100),
            p(100, 100, 200, 200, 300, 300, 400, 400),
            p(100, 100, 500, 100, 250, 200, 100, 500), // einspringend
            p(100, 100, 500, 100, 500, 500, 500, 500), // zwei gleiche
            p(100, 100, 110, 100, 110, 110, 100, 110), // winzig
        )
        assertTrue(Brettfinder.eckenGueltig(gut))
        assertTrue(Brettfinder.eckenGueltig(listOf(gut[2], gut[0], gut[3], gut[1])))
        assertFalse(Brettfinder.eckenGueltig(gut.take(3)))
        val bild = Mat(600, 600, CvType.CV_8UC3, Scalar(20.0, 20.0, 20.0))
        for (e in schlecht) {
            assertFalse("$e", Brettfinder.eckenGueltig(e))
            assertEquals("$e", 0.0, Brettfinder().ausEcken(bild, e).konfidenz, 0.0)
        }
        assertEquals(1.0, Brettfinder().ausEcken(bild, gut).konfidenz, 0.0)
    }

    @Test
    fun extremSchmaleBilderWerfenNicht() {
        for (g in listOf(Size(1.0, 5000.0), Size(5000.0, 1.0))) {
            val bild = Mat(g, CvType.CV_8UC3, Scalar(20.0, 20.0, 20.0))
            assertNull(Brettfinder().finde(bild))
        }
        assertNull(Brettfinder().finde(Mat(300, 300, CvType.CV_16UC1, Scalar(3000.0))))
    }
}
