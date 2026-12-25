package de.schachcoach.vision

import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.roundToInt

/** Zerlegung in Feldkacheln. Reihenfolge: zeilenweise von oben-links (bei richtiger Ausrichtung a8..h1). */
object Kacheln {
    const val GROESSE = 64

    /**
     * 64 RGB-Kacheln 64x64 aus dem 512x512-Brett. [rand] ist der je Seite abgeschnittene Anteil der
     * Feldbreite (Standard 0 = volles Feld, muss zum Training in ml passen). Aufrufer gibt die Mats frei.
     */
    fun zerlege(brett: Mat, rand: Double = 0.0): List<Mat> {
        require(brett.width() == 8 * GROESSE && brett.height() == 8 * GROESSE)
        require(rand >= 0 && rand < 0.3)
        val r = (rand * GROESSE).roundToInt()
        return (0 until 64).map { i ->
            val teil = brett.submat(Rect(i % 8 * GROESSE + r, i / 8 * GROESSE + r, GROESSE - 2 * r, GROESSE - 2 * r))
            val k = Mat()
            if (r == 0) teil.copyTo(k) else Imgproc.resize(teil, k, Size(GROESSE.toDouble(), GROESSE.toDouble()))
            teil.release()
            k
        }
    }

    /**
     * Fuer Fotos: Ausschnitt eines Feldes, um [oben] Feldhoehen nach oben erweitert (hohe Figuren).
     * [reihe]/[spalte] in Bildreihenfolge des Fundes. Ergebnis 64 x 64*(1+oben), RGB.
     */
    fun erweitert(bild: Mat, fund: Brettfund, reihe: Int, spalte: Int, oben: Double = 0.5): Mat {
        val rgb = Bildtools.nachRgb(bild)
        val verschiebung = Bildtools.matrix(
            1.0, 0.0, -spalte * GROESSE.toDouble(),
            0.0, 1.0, -(reihe - oben) * GROESSE,
            0.0, 0.0, 1.0,
        )
        val h = Mat()
        val leer = Mat()
        org.opencv.core.Core.gemm(verschiebung, fund.homographie, 1.0, leer, 0.0, h)
        val aus = Mat()
        Imgproc.warpPerspective(rgb, aus, h, Size(GROESSE.toDouble(), (GROESSE * (1 + oben)).roundToInt().toDouble()))
        listOf(rgb, verschiebung, h, leer).forEach { it.release() }
        return aus
    }

    /** Ecken eines Feldes im Eingabebild (z. B. zum Markieren unsicherer Felder). */
    fun feldEcken(fund: Brettfund, reihe: Int, spalte: Int): List<Point> {
        val inv = fund.homographie.inv()
        val x = spalte * GROESSE.toDouble()
        val y = reihe * GROESSE.toDouble()
        val aus = Bildtools.transformiere(
            inv,
            listOf(Point(x, y), Point(x + GROESSE, y), Point(x + GROESSE, y + GROESSE), Point(x, y + GROESSE)),
        )
        inv.release()
        return aus
    }
}
