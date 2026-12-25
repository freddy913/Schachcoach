package de.schachcoach.vision

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class AusrichtungQuelle { KOORDINATEN, STELLUNG, NUTZER }

/** Dreht eine Liste von 64 Feldern im Uhrzeigersinn um 0, 90, 180 oder 270 Grad. */
fun <T> dreheFelder(felder: List<T>, grad: Int): List<T> {
    require(felder.size == 64 && grad % 90 == 0)
    var aus = felder
    repeat(Math.floorMod(grad, 360) / 90) {
        val alt = aus
        aus = List(64) { i -> alt[(7 - i % 8) * 8 + i / 8] }
    }
    return aus
}

object Ausrichtung {
    /** Plausibilitaet, dass Weiss unten spielt; [klassen] in Bildreihenfolge (0..12). */
    fun stellungsWert(klassen: List<Int>): Double {
        var w = 0.0
        for ((i, k) in klassen.withIndex()) {
            if (k == 0) continue
            val reihe = i / 8
            val spalte = i % 8
            val weiss = k <= 6
            val art = (k - 1) % 6 // 0 P,1 N,2 B,3 R,4 Q,5 K
            // Abstand zur "eigenen Seite": positiv, wenn die Figur auf der erwarteten Haelfte steht
            val lage = (if (weiss) reihe - 3.5 else 3.5 - reihe) / 3.5
            w += lage * when (art) { 5 -> 3.0; 0 -> 1.5; else -> 0.6 }
            // Figuren auf Ausgangsfeldern (unterscheidet e- von d-Linie)
            val grund = if (weiss) 7 else 0
            if (reihe == grund && art == 5 && spalte == 4) w += 1.5
            if (reihe == grund && art == 4 && spalte == 3) w += 1.0
            if (art == 0 && reihe == (if (weiss) 6 else 1)) w += 0.3
            if (art == 0 && reihe == (if (weiss) 7 else 0)) w -= 2.0 // unmoeglich
        }
        return w
    }

    /**
     * Liest die Rangziffern: in der Standardansicht steht oben "8" (mit Loechern) und unten "1".
     * [mitRand] ist das Brett 512x512 mit [RAND] Pixeln Rand. Liefert 0, 180 oder null (unsicher).
     */
    fun ausKoordinaten(mitRand: Mat): Int? {
        val grau = Mat()
        Imgproc.cvtColor(mitRand, grau, Imgproc.COLOR_RGB2GRAY)
        try {
            val s = 64
            val ecke = 21
            // Orte: innen oben-links, innen oben-rechts, aussen links, aussen rechts
            val orte = listOf<(Int) -> Rect>(
                { r -> Rect(RAND + 1, RAND + r * s + 1, ecke, ecke) },
                { r -> Rect(RAND + 8 * s - ecke - 1, RAND + r * s + 1, ecke, ecke) },
                { r -> Rect(3, RAND + r * s + 12, RAND - 7, s - 24) },
                { r -> Rect(RAND + 8 * s + 4, RAND + r * s + 12, RAND - 7, s - 24) },
            )
            var ergebnis: Int? = null
            for (ort in orte) {
                val oben = glyphe(grau, ort(0)) ?: continue
                val unten = glyphe(grau, ort(7)) ?: continue
                if (glyphe(grau, ort(3)) == null && glyphe(grau, ort(2)) == null) continue
                val hoehen = max(oben.hoehe, unten.hoehe).toDouble() / min(oben.hoehe, unten.hoehe)
                if (hoehen > 1.3) continue
                val r = when {
                    oben.loecher >= 1 && unten.loecher == 0 && oben.tinte > unten.tinte * 1.15 -> 0
                    unten.loecher >= 1 && oben.loecher == 0 && unten.tinte > oben.tinte * 1.15 -> 180
                    else -> null
                } ?: continue
                if (ergebnis != null && ergebnis != r) return null
                ergebnis = r
            }
            return ergebnis
        } finally {
            grau.release()
        }
    }

    private class Glyphe(val hoehe: Int, val tinte: Int, val loecher: Int)

    /** Einzelnes kleines Zeichen im Ausschnitt, das den Ausschnittrand nicht beruehrt. */
    private fun glyphe(grau: Mat, r: Rect): Glyphe? {
        val teil = grau.submat(r)
        val gross = Mat()
        Imgproc.resize(teil, gross, Size(), 5.0, 5.0, Imgproc.INTER_CUBIC)
        teil.release()
        val werte = ByteArray(gross.width() * gross.height()).also { gross.get(0, 0, it) }.map { it.toInt() and 0xff }
        val bg = werte.sorted()[werte.size / 2]
        val spitze = werte.map { abs(it - bg) }.sorted()[werte.size * 98 / 100]
        if (spitze < 35) { gross.release(); return null }
        val diff = Mat()
        Core.absdiff(gross, org.opencv.core.Scalar(bg.toDouble()), diff)
        Imgproc.threshold(diff, diff, spitze * 0.5, 255.0, Imgproc.THRESH_BINARY)
        val konturen = ArrayList<MatOfPoint>()
        val baum = Mat()
        val kopie = diff.clone()
        Imgproc.findContours(kopie, konturen, baum, Imgproc.RETR_CCOMP, Imgproc.CHAIN_APPROX_SIMPLE)
        var best: Glyphe? = null
        var bestFlaeche = 0
        for ((i, k) in konturen.withIndex()) {
            val eltern = baum.get(0, i)[3].toInt()
            if (eltern >= 0) continue
            val b = Imgproc.boundingRect(k)
            if (b.x <= 1 || b.y <= 1 || b.x + b.width >= diff.width() - 1 || b.y + b.height >= diff.height() - 1) continue
            if (b.height < 25 || b.height > 120 || b.width > b.height * 1.1 || b.width < 6) continue
            if (b.area() <= bestFlaeche) continue
            var loecher = 0
            for (j in konturen.indices) {
                if (baum.get(0, j)[3].toInt() == i && Imgproc.contourArea(konturen[j]) > 6) loecher++
            }
            val maske = Mat.zeros(diff.size(), CvType.CV_8U)
            Imgproc.drawContours(maske, konturen, i, org.opencv.core.Scalar(255.0), -1)
            Core.bitwise_and(maske, diff, maske)
            best = Glyphe(b.height, Core.countNonZero(maske), loecher)
            bestFlaeche = b.area().toInt()
            maske.release()
        }
        konturen.forEach { it.release() }
        listOf(gross, diff, baum, kopie).forEach { it.release() }
        return best
    }

    const val RAND = 48
}
