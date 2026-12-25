package de.schachcoach.vision

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Kleine Hilfen rund um Mats. Alle Eingabebilder sind RGB, RGBA (Android bitmapToMat) oder Grau. */
object Bildtools {
    fun nachRgb(bild: Mat): Mat {
        require(!bild.empty()) { "leeres Bild" }
        // 16-Bit-Bilder u. ae. zuerst auf 8 Bit bringen
        val acht = Mat()
        if (bild.depth() == CvType.CV_8U) bild.copyTo(acht)
        else bild.convertTo(acht, CvType.CV_8U, if (bild.depth() == CvType.CV_16U) 1.0 / 257 else 1.0)
        val aus = Mat()
        when (acht.channels()) {
            4 -> Imgproc.cvtColor(acht, aus, Imgproc.COLOR_RGBA2RGB)
            1 -> Imgproc.cvtColor(acht, aus, Imgproc.COLOR_GRAY2RGB)
            else -> acht.copyTo(aus)
        }
        acht.release()
        return aus
    }

    /** Verkleinert auf maximale Kantenlaenge; liefert (Bild, Faktor neu/alt). Immer eine neue Mat. */
    fun verkleinere(rgb: Mat, maxKante: Int): Pair<Mat, Double> {
        val k = minOf(1.0, maxKante.toDouble() / maxOf(rgb.width(), rgb.height()))
        val aus = Mat()
        when {
            k >= 1.0 -> rgb.copyTo(aus)
            // extrem schmale Bilder: jede Kante mindestens 1 px
            minOf(rgb.width(), rgb.height()) * k < 1.0 -> Imgproc.resize(
                rgb, aus, Size(maxOf(1.0, rgb.width() * k), maxOf(1.0, rgb.height() * k)), 0.0, 0.0, Imgproc.INTER_AREA,
            )
            else -> Imgproc.resize(rgb, aus, Size(), k, k, Imgproc.INTER_AREA)
        }
        return aus to k
    }

    /** Homographie von 4 Quellpunkten auf das Rechteck (rand,rand)-(rand+groesse,rand+groesse). */
    fun homographie(ecken: List<Point>, groesse: Int, rand: Int = 0): Mat {
        val a = rand.toDouble()
        val b = (rand + groesse).toDouble()
        val src = MatOfPoint2f(*ecken.toTypedArray())
        val dst = MatOfPoint2f(Point(a, a), Point(b, a), Point(b, b), Point(a, b))
        val h = Imgproc.getPerspectiveTransform(src, dst)
        src.release()
        dst.release()
        return h
    }

    /**
     * Entzerrt das Viereck [ecken] auf groesse x groesse, optional mit Rand ringsum.
     * Es wird in doppelter Aufloesung abgetastet und gemittelt, damit nichts flimmert.
     */
    fun entzerre(rgb: Mat, ecken: List<Point>, groesse: Int = 512, rand: Int = 0): Mat {
        val gesamt = groesse + 2 * rand
        // [ecken] sind Kantenkoordinaten (Pixel i reicht von i bis i+1); OpenCV rechnet mit Pixelmitten
        val src = MatOfPoint2f(*ecken.map { Point(it.x - 0.5, it.y - 0.5) }.toTypedArray())
        val a = 2.0 * rand - 0.5
        val b = 2.0 * (rand + groesse) - 0.5
        val dst = MatOfPoint2f(Point(a, a), Point(b, a), Point(b, b), Point(a, b))
        val h = Imgproc.getPerspectiveTransform(src, dst)
        src.release()
        dst.release()
        val gross = Mat()
        Imgproc.warpPerspective(rgb, gross, h, Size(gesamt * 2.0, gesamt * 2.0), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE)
        val aus = Mat()
        Imgproc.resize(gross, aus, Size(gesamt.toDouble(), gesamt.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        h.release()
        gross.release()
        return aus
    }

    fun transformiere(h: Mat, punkte: List<Point>): List<Point> {
        val src = MatOfPoint2f(*punkte.toTypedArray())
        val dst = MatOfPoint2f()
        Core.perspectiveTransform(src, dst, h)
        val aus = dst.toList()
        src.release()
        dst.release()
        return aus
    }

    fun matrix(vararg werte: Double): Mat {
        val m = Mat(3, 3, CvType.CV_64F)
        m.put(0, 0, *werte)
        return m
    }
}
