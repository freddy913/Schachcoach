package de.schachcoach.vision

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.Random

class EingelerntesBrettTest {
    private val d = 16

    /** Merkmal der Klasse c mit etwas Rauschen. */
    private fun merkmal(c: Int, z: Random) = FloatArray(d) { (if (it == c) 3f else 0f) + z.nextFloat() * 0.3f }

    private fun eins(c: Int) = FloatArray(13).also { it[c] = 1f }

    private fun gelernt(): EingelerntesBrett {
        val z = Random(1)
        val klassen = EingelerntesBrett.GRUNDSTELLUNG.toList() + EingelerntesBrett.GRUNDSTELLUNG.toList()
        return EingelerntesBrett.lerne(klassen.map { merkmal(it, z) }, klassen)
    }

    @Test
    fun grundstellungHatDieRichtigenAnzahlen() {
        val n = IntArray(13)
        EingelerntesBrett.GRUNDSTELLUNG.forEach { n[it]++ }
        assertArrayEquals(intArrayOf(32, 8, 2, 2, 2, 1, 1, 8, 2, 2, 2, 1, 1), n)
        assertEquals(10, EingelerntesBrett.GRUNDSTELLUNG[0]) // a8: schwarzer Turm
        assertEquals(6, EingelerntesBrett.GRUNDSTELLUNG[60]) // e1: weisser Koenig
    }

    @Test
    fun prototypenKorrigierenFalscheSoftmax() {
        val brett = gelernt()
        val z = Random(2)
        // Modell meint "Laeufer" (3), Merkmale sehen wie ein Bauer (1) aus
        val softmax = FloatArray(13).also { it[3] = 0.55f; it[1] = 0.45f }
        val p = brett.mische(arrayOf(softmax), arrayOf(merkmal(1, z)))[0]
        assertEquals(1, p.indices.maxByOrNull { p[it] }!!)
        assertEquals(1.0, p.sum().toDouble(), 1e-4)
        val ohne = brett.mische(arrayOf(softmax), arrayOf(merkmal(1, z)), anteil = 0f)[0]
        assertArrayEquals(softmax, ohne, 1e-6f)
    }

    @Test
    fun serialisierenUndLaden() {
        val brett = gelernt()
        val kopie = EingelerntesBrett.lade(brett.serialisiere())
        val z = Random(3)
        val f = arrayOf(merkmal(5, z))
        assertArrayEquals(brett.mische(arrayOf(eins(0)), f)[0], kopie.mische(arrayOf(eins(0)), f)[0], 0f)
    }

    @Test
    fun fehlendeKlasseBekommtNurSoftmax() {
        val brett = EingelerntesBrett.lerne(listOf(floatArrayOf(1f, 0f)), listOf(0))
        val kopie = EingelerntesBrett.lade(brett.serialisiere())
        val p = kopie.mische(arrayOf(eins(4)), arrayOf(floatArrayOf(0f, 1f)), anteil = 0.5f)[0]
        assertEquals(0.5f, p[4], 1e-6f)
        assertEquals(0.5f, p[0], 1e-6f)
    }

    @Test
    fun lageDerGrundstellungWirdErkannt() {
        for (drehung in listOf(0, 90, 180, 270)) {
            val bild = EingelerntesBrett.grundstellungImBild(drehung)
            assertEquals(EingelerntesBrett.GRUNDSTELLUNG.toList(), dreheFelder(bild.toList(), drehung))
            val (d, guete) = EingelerntesBrett.lageGrundstellung(Array(64) { eins(bild[it]) })
            assertEquals(drehung, d)
            assertTrue(guete > 0.99)
        }
    }

    @Test
    fun fotoAusschnitteWieErweitert() {
        System.loadLibrary(Core.NATIVE_LIBRARY_NAME)
        val bild = Mat(700, 900, CvType.CV_8UC3)
        Core.randu(bild, 0.0, 255.0)
        Imgproc.GaussianBlur(bild, bild, Size(9.0, 9.0), 2.0)
        val fund = Brettfinder().ausEcken(
            bild, listOf(Point(200.0, 150.0), Point(700.0, 170.0), Point(800.0, 600.0), Point(100.0, 580.0)),
        )
        val alle = Kacheln.foto(bild, fund)
        assertEquals(64, alle.size)
        for (i in listOf(0, 9, 63)) {
            val einzeln = Kacheln.erweitert(bild, fund, i / 8, i % 8)
            assertEquals(Size(64.0, 96.0), alle[i].size())
            val diff = Mat()
            Core.absdiff(alle[i], einzeln, diff)
            val m = Core.mean(diff)
            assertTrue((0 until 3).all { m.`val`[it] < 0.6 })
            diff.release()
            einzeln.release()
        }
        alle.forEach { it.release() }
        fund.gibFrei()
    }
}
