package de.schachcoach.vision

import org.junit.Assert.assertEquals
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

class ApiTest {
    private val faelle = Testdaten.lade()
    private val shot = faelle.first { it.typ == "shot" }

    /** Gezeichnetes Brett mit Feldgroesse [s] an Position (x,y), oben-links hell. */
    private fun maleBrett(bild: Mat, x: Int, y: Int, s: Int) {
        for (r in 0 until 8) for (c in 0 until 8) {
            val farbe = if ((r + c) % 2 == 0) Scalar(240.0, 217.0, 181.0) else Scalar(181.0, 136.0, 99.0)
            Imgproc.rectangle(bild, Rect(x + c * s, y + r * s, s, s), farbe, -1)
        }
    }

    private val start = Testdaten.klassen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR")

    @Test
    fun groesstesVonZweiBrettern() {
        val bild = Mat(1400, 700, CvType.CV_8UC3, Scalar(30.0, 30.0, 30.0))
        maleBrett(bild, 40, 50, 30)
        maleBrett(bild, 60, 500, 70)
        val f = Brettfinder().finde(bild)!!
        assertEquals(60.0, f.ecken[0].x, 1.0)
        assertEquals(500.0, f.ecken[0].y, 1.0)
        assertEquals(620.0, f.ecken[2].x, 1.0)
        assertEquals(Art.SCREENSHOT, f.art)
        f.gibFrei()
    }

    @Test
    fun grosseRgbaBilderUndKoordinatenInOriginalpixeln() {
        val klein = Testdaten.rgb(shot)
        val gross = Mat()
        Imgproc.resize(klein, gross, Size(), 3.0, 3.0, Imgproc.INTER_CUBIC)
        Imgproc.cvtColor(gross, gross, Imgproc.COLOR_RGB2RGBA)
        val f = Brettfinder().finde(gross)!!
        assertTrue(Testdaten.eckenfehler(f.ecken, shot.ecken.map { Point(it.x * 3, it.y * 3) }) < 0.03)
        assertEquals(512, f.brett.width())
        assertEquals(CvType.CV_8UC3, f.brett.type())
    }

    @Test
    fun kachelnUndRandzuschnitt() {
        val f = Brettfinder().finde(Testdaten.rgb(shot))!!
        for (rand in listOf(0.0, 0.08)) {
            val k = Kacheln.zerlege(f.brett, rand)
            assertEquals(64, k.size)
            assertTrue(k.all { it.width() == 64 && it.height() == 64 && it.type() == CvType.CV_8UC3 })
        }
        val hoch = Kacheln.erweitert(Testdaten.rgb(shot), f, 3, 3, 0.5)
        assertEquals(96, hoch.height())
        val feld = Kacheln.feldEcken(f, 0, 0)
        assertEquals(f.ecken[0].x, feld[0].x, 0.5)
    }

    @Test
    fun manuelleEckenInBeliebigerReihenfolge() {
        val bild = Testdaten.rgb(shot)
        val e = shot.ecken
        val f = Brettfinder().ausEcken(bild, listOf(e[2], e[0], e[3], e[1]))
        assertTrue(Testdaten.eckenfehler(f.ecken, e) < 0.001)
        assertEquals(e[0], f.ecken[0])
        assertEquals(Art.SCREENSHOT, f.art)
    }

    @Test
    fun keinBrettMeldung() {
        val leer = Mat(800, 400, CvType.CV_8UC3, Scalar(10.0, 200.0, 10.0))
        val r = Bilderkennung(Brettfinder(), Orakel(start)).erkenne(leer)
        assertNull(r.fen)
        assertEquals(setOf(Meldung.KEIN_BRETT), r.meldungen)
    }

    /** Ohne Koordinaten: Ausrichtung aus der Stellung, auch bei quer liegendem Brett. */
    @Test
    fun ausrichtungAusStellungInAllenDrehungen() {
        val soll = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
        for (grad in listOf(0, 90, 180, 270)) {
            val bild = Mat(600, 600, CvType.CV_8UC3, Scalar(20.0, 20.0, 20.0))
            maleBrett(bild, 44, 44, 64)
            if (grad != 0) {
                Core.rotate(
                    bild, bild,
                    when (grad) { 90 -> Core.ROTATE_90_CLOCKWISE; 180 -> Core.ROTATE_180; else -> Core.ROTATE_90_COUNTERCLOCKWISE },
                )
            }
            val r = Bilderkennung(Brettfinder(), Orakel(dreheFelder(start, grad))).erkenne(bild)
            assertEquals("bei $grad", soll, r.fen)
            assertEquals(AusrichtungQuelle.STELLUNG, r.ausrichtungQuelle)
            assertEquals("KQkq", r.rochade)
            assertTrue(Meldung.AUSRICHTUNG_UNSICHER !in r.meldungen)
            assertEquals(SeiteAmZug.VOM_NUTZER_FESTZULEGEN, r.amZug)
        }
    }

    @Test
    fun meldungenUnsicherUndRegeln() {
        val bild = Mat(600, 600, CvType.CV_8UC3, Scalar(20.0, 20.0, 20.0))
        maleBrett(bild, 44, 44, 64)
        val erkenner = object : FigurenErkenner {
            override fun klassifiziere(felder: List<Mat>) = Array(64) { i ->
                FloatArray(13).also {
                    when (i) {
                        0, 1 -> it[6] = 1f // zwei weisse Koenige auf der Grundreihe, kein schwarzer
                        2 -> it[1] = 1f // Bauer auf Grundreihe
                        10 -> { it[0] = 0.5f; it[2] = 0.5f }
                        else -> it[0] = 1f
                    }
                }
            }
        }
        val r = Bilderkennung(Brettfinder(), erkenner).erkenne(bild)
        assertTrue(r.meldungen.containsAll(listOf(Meldung.UNSICHER, Meldung.KOENIG_FEHLT, Meldung.ZWEI_KOENIGE, Meldung.BAUER_AUF_GRUNDREIHE)))
        assertEquals(1, r.unsichereFelder.size)
        val d = r.gedreht().gedreht()
        assertEquals(r.fen, d.fen)
        assertEquals(r.unsichereFelder, d.unsichereFelder)
        assertEquals(63 - r.unsichereFelder[0], r.gedreht().unsichereFelder[0])
        assertNotNull(r.fen)
    }

    @Test
    fun drehenVonFeldern() {
        val l = List(64) { it }
        assertEquals(56, dreheFelder(l, 90)[0])
        assertEquals(63, dreheFelder(l, 180)[0])
        assertEquals(l, dreheFelder(dreheFelder(l, 90), 270))
    }
}
