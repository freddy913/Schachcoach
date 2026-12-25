package de.schachcoach.vision

import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.Random
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Ergebnis der Fotosuche: Ecken im Eingabebild und Guete. */
internal data class Viereck(val ecken: List<Point>, val farbe: Double, val kante: Double, val schaerfe: Double = 0.0) {
    val guete get() = 0.6 * farbe + 0.4 * kante

    /** Zum Vergleich mehrerer Fotokandidaten: Guete zuerst, dann Lagegenauigkeit. */
    val rang get() = guete + schaerfe / 100
}

/**
 * Brettsuche bei Perspektive: Liniensegmente -> Fluchtpunkte -> Bild entzerren, sodass beide
 * Linienscharen achsenparallel sind -> Gittersuche -> Homographie an den Gitterlinien nachfuehren.
 */
internal class FotoFinder {
    private class Segment(val x1: Double, val y1: Double, val x2: Double, val y2: Double) {
        val laenge = hypot(x2 - x1, y2 - y1)
        val mx = (x1 + x2) / 2
        val my = (y1 + y2) / 2
        val dx = (x2 - x1) / laenge
        val dy = (y2 - y1) / laenge
        // homogene Gerade
        val l = kreuz(doubleArrayOf(x1, y1, 1.0), doubleArrayOf(x2, y2, 1.0))
    }

    private class Schar(val punkt: DoubleArray, val segmente: List<Segment>) {
        val gewicht = segmente.sumOf { it.laenge }
    }

    fun finde(rgb: Mat): Viereck? {
        val (klein, k) = Bildtools.verkleinere(rgb, 1000)
        try {
            val segmente = segmente(klein)
            if (segmente.size < 8) return null
            val cx = klein.width() / 2.0
            val cy = klein.height() / 2.0
            // Koordinaten um die Bildmitte, damit die Rechnung stabil bleibt
            val zentriert = segmente.map { Segment(it.x1 - cx, it.y1 - cy, it.x2 - cx, it.y2 - cy) }
            val scharen = scharen(zentriert)
            var best: Viereck? = null
            val paare = ArrayList<Pair<Schar, Schar>>()
            for (i in scharen.indices) for (j in i + 1 until scharen.size) paare += scharen[i] to scharen[j]
            paare.sortByDescending { it.first.gewicht * it.second.gewicht }
            for ((a, b) in paare.take(5)) {
                val v = versuche(klein, a, b, cx, cy) ?: continue
                if (best == null || v.rang > best.rang) best = v
                if (v.farbe > 0.93 && v.kante > 0.75) break
            }
            return best?.let { v -> v.copy(ecken = v.ecken.map { Point(it.x / k, it.y / k) }) }
        } finally {
            klein.release()
        }
    }

    private fun segmente(rgb: Mat): List<Segment> {
        val grau = Mat()
        val kanten = Mat()
        val linien = Mat()
        Imgproc.cvtColor(rgb, grau, Imgproc.COLOR_RGB2GRAY)
        Imgproc.GaussianBlur(grau, grau, Size(5.0, 5.0), 1.2)
        Imgproc.Canny(grau, kanten, 30.0, 90.0)
        val minLaenge = max(rgb.width(), rgb.height()) * 0.045
        Imgproc.HoughLinesP(kanten, linien, 1.0, Math.PI / 360, 40, minLaenge, 6.0)
        val aus = (0 until linien.rows()).map { i ->
            val v = linien.get(i, 0)
            Segment(v[0], v[1], v[2], v[3])
        }
        grau.release()
        kanten.release()
        linien.release()
        return aus.sortedByDescending { it.laenge }.take(600)
    }

    private fun passt(s: Segment, p: DoubleArray): Boolean {
        val rx = p[0] - s.mx * p[2]
        val ry = p[1] - s.my * p[2]
        val n = hypot(rx, ry)
        if (n < 1e-9) return false
        return abs(s.dx * ry - s.dy * rx) / n < 0.026 // ca. 1,5 Grad
    }

    /** Bis zu 4 Fluchtpunkte nacheinander per RANSAC (fester Startwert, also reproduzierbar). */
    private fun scharen(alle: List<Segment>): List<Schar> {
        val zufall = Random(7)
        var rest = alle
        val aus = ArrayList<Schar>()
        repeat(4) {
            if (rest.size < 4) return aus
            var best: DoubleArray? = null
            var bestW = 0.0
            val pool = rest.take(120)
            repeat(900) {
                val a = pool[zufall.nextInt(pool.size)]
                val b = pool[zufall.nextInt(pool.size)]
                if (a !== b) {
                    val p = kreuz(a.l, b.l)
                    val n = hypot(p[0], hypot(p[1], p[2]))
                    if (n > 1e-9) {
                        for (i in 0..2) p[i] /= n
                        // Fluchtpunkt nahe der Bildmitte ist bei Schachbrettfotos unplausibel
                        if (abs(p[2]) < 1e-9 || hypot(p[0] / p[2], p[1] / p[2]) > 700) {
                            var w = 0.0
                            for (s in rest) if (passt(s, p)) w += s.laenge
                            if (w > bestW) { bestW = w; best = p }
                        }
                    }
                }
            }
            val p = best ?: return aus
            val innen = rest.filter { passt(it, p) }
            if (innen.size < 4) return aus
            aus += Schar(p, innen)
            rest = rest.filterNot { passt(it, p) }
        }
        return aus
    }

    private fun versuche(klein: Mat, a: Schar, b: Schar, cx: Double, cy: Double): Viereck? {
        val l = kreuz(a.punkt, b.punkt)
        if (abs(l[2]) < 1e-9) return null
        val l1 = l[0] / l[2]
        val l2 = l[1] / l[2]
        // Richtung der Schar nach der projektiven Entzerrung (dritte Komponente wird 0)
        fun richtung(p: DoubleArray): DoubleArray {
            val n = hypot(p[0], p[1])
            return doubleArrayOf(p[0] / n, p[1] / n)
        }
        var u = richtung(a.punkt)
        var v = richtung(b.punkt)
        if (abs(u[0]) < abs(v[0])) u = v.also { v = u }
        if (u[0] < 0) u = doubleArrayOf(-u[0], -u[1])
        if (v[1] < 0) v = doubleArrayOf(-v[0], -v[1])
        val det = u[0] * v[1] - u[1] * v[0]
        if (abs(det) < 0.35) return null
        // H = A^-1 * P (P: Fluchtgerade ins Unendliche, A: Scharen auf die Achsen)
        val i00 = v[1] / det
        val i01 = -v[0] / det
        val i10 = -u[1] / det
        val i11 = u[0] / det
        fun abbilden(x: Double, y: Double): Point? {
            val z = l1 * x + l2 * y + 1
            if (z < 0.2) return null
            return Point((i00 * x + i01 * y) / z, (i10 * x + i11 * y) / z)
        }
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        for (s in a.segmente + b.segmente) {
            for (p in listOfNotNull(abbilden(s.x1, s.y1), abbilden(s.x2, s.y2))) {
                xs += p.x
                ys += p.y
            }
        }
        if (xs.size < 16) return null
        xs.sort()
        ys.sort()
        val q = { list: List<Double>, f: Double -> list[((list.size - 1) * f).toInt()] }
        var x0 = q(xs, 0.01)
        var x1 = q(xs, 0.99)
        var y0 = q(ys, 0.01)
        var y1 = q(ys, 0.99)
        val rx = (x1 - x0) * 0.06
        val ry = (y1 - y0) * 0.06
        x0 -= rx; x1 += rx; y0 -= ry; y1 += ry
        if (x1 - x0 < 50 || y1 - y0 < 50) return null
        val kx = 800 / (x1 - x0)
        val ky = 800 / (y1 - y0)
        // Seitenverhaeltnis grob erhalten, aber nicht zu schmal werden lassen
        val kk = min(kx, ky)
        val sx = min(kx, kk * 1.6)
        val sy = min(ky, kk * 1.6)
        val ziel = Bildtools.matrix(sx, 0.0, -x0 * sx, 0.0, sy, -y0 * sy, 0.0, 0.0, 1.0)
        val ainv = Bildtools.matrix(i00, i01, 0.0, i10, i11, 0.0, 0.0, 0.0, 1.0)
        val proj = Bildtools.matrix(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, l1, l2, 1.0)
        val mitte = Bildtools.matrix(1.0, 0.0, -cx, 0.0, 1.0, -cy, 0.0, 0.0, 1.0)
        val h = mal(mal(mal(ziel, ainv), proj), mitte)
        val entzerrt = Mat()
        val bw = ((x1 - x0) * sx).toInt()
        val bh = ((y1 - y0) * sy).toInt()
        Imgproc.warpPerspective(klein, entzerrt, h, Size(bw.toDouble(), bh.toDouble()))
        val inv = h.inv()
        try {
            val sucher = Gittersucher(entzerrt, gleichSeitig = false)
            val beste = sucher.suche().sortedByDescending { it.guete }.take(3)
            var ergebnis: Viereck? = null
            for (g in beste) {
                if (g.farbe < 0.62) continue
                val f = sucher.verfeinere(g).let { if (it.guete >= g.guete) it else g }
                if (sucher.fortsetzungen(f) >= 3) continue
                val ecken = Bildtools.transformiere(
                    inv,
                    listOf(
                        Point(f.x0, f.y0), Point(f.x0 + 8 * f.sx, f.y0),
                        Point(f.x0 + 8 * f.sx, f.y0 + 8 * f.sy), Point(f.x0, f.y0 + 8 * f.sy),
                    ),
                )
                val fein = verfeinere(klein, ordne(ecken))
                if (ergebnis == null || fein.rang > ergebnis.rang) ergebnis = fein
            }
            return ergebnis
        } finally {
            entzerrt.release()
            inv.release()
            listOf(ziel, ainv, proj, mitte, h).forEach { it.release() }
        }
    }

    private fun mal(a: Mat, b: Mat): Mat {
        val aus = Mat()
        val leer = Mat()
        Core.gemm(a, b, 1.0, leer, 0.0, aus)
        leer.release()
        return aus
    }

    /** Fuehrt die Homographie an den Gitterlinien nach; behaelt die schaerfste Lage. */
    fun verfeinere(rgb: Mat, start: List<Point>): Viereck {
        var ecken = start
        var best = start
        var bestS = schaerfe(rgb, start)
        for (i in 0 until 6) {
            // zuerst weiter Suchbereich (grobe Startlage), dann eng
            val neu = schritt(rgb, ecken, if (i < 2) FELD / 4 else FELD / 8) ?: break
            val s = schaerfe(rgb, neu)
            if (s > bestS) { best = neu; bestS = s }
            ecken = neu
        }
        val warp = Bildtools.entzerre(rgb, best, 8 * FELD, FELD)
        val g = Gittersucher(warp, gleichSeitig = true)
            .verfeinere(Gitter(FELD.toDouble(), FELD.toDouble(), FELD.toDouble(), FELD.toDouble()))
        warp.release()
        return Viereck(best, g.farbe, g.kante, bestS)
    }

    /** Mittlerer (gekappter) Helligkeitssprung mit richtigem Vorzeichen genau auf den inneren Linien. */
    private fun schaerfe(rgb: Mat, ecken: List<Point>): Double {
        val warp = Bildtools.entzerre(rgb, ecken, 8 * FELD, FELD)
        val grau = Mat()
        Imgproc.cvtColor(warp, grau, Imgproc.COLOR_RGB2GRAY)
        val n = grau.width()
        val pix = ByteArray(n * n).also { grau.get(0, 0, it) }
        warp.release()
        grau.release()
        fun g(x: Int, y: Int) = pix[y * n + x].toInt() and 0xff
        var a = 0.0
        var b = 0.0
        for (k in 1..7) for (j in 0 until 8) {
            val vz = if ((k + j) % 2 == 0) 1 else -1
            val p = FELD * (k + 1)
            var v = 0
            var w = 0
            for (q in FELD * (j + 1) + 4 until FELD * (j + 2) - 4) {
                v += g(p, q) - g(p - 1, q)
                w += g(q, p) - g(q, p - 1)
            }
            for (d in intArrayOf(v, w)) {
                val m = (vz * d / (FELD - 8.0)).coerceIn(-30.0, 30.0)
                a += m
                b -= m
            }
        }
        return max(a, b) / 112
    }

    /**
     * Ein Nachfuehrschritt: auf jeder der 2x9 Linien je Segment die staerkste Kante quer zur Linie
     * suchen, daraus per RANSAC die Homographie "Gitterpunkt -> Messpunkt" bestimmen.
     */
    private fun schritt(rgb: Mat, ecken: List<Point>, r: Int): List<Point>? {
        val warp = Bildtools.entzerre(rgb, ecken, 8 * FELD, FELD)
        val grau = Mat()
        Imgproc.cvtColor(warp, grau, Imgproc.COLOR_RGB2GRAY)
        val n = grau.width()
        val pix = ByteArray(n * n).also { grau.get(0, 0, it) }
        warp.release()
        grau.release()
        fun g(x: Int, y: Int) = pix[y * n + x].toInt() and 0xff
        // Vorzeichen des Helligkeitssprungs an inneren Linien folgt dem Schachmuster; die Polung
        // (ist oben-links hell?) wird an den Sollpositionen bestimmt.
        fun sprung(senkrecht: Boolean, p: Int, von: Int): Double {
            var s = 0.0
            for (q in von until von + FELD / 2 - 6) {
                s += if (senkrecht) g(p, q) - g(p - 1, q) else g(q, p) - g(q, p - 1)
            }
            return s / (FELD / 2 - 6)
        }
        fun muster(k: Int, j: Int) = if ((k + j / 2) % 2 == 0) 1 else -1
        var summe = 0.0
        for (k in 1..7) for (j in 0 until 16) {
            val von = FELD + j * FELD / 2 + 3
            summe += muster(k, j) * (sprung(true, FELD * (k + 1) + 1, von) + sprung(false, FELD * (k + 1) + 1, von))
        }
        val polung = if (summe >= 0) 1 else -1
        // je innerer Linie ein robuster Ausgleich pos = a + b*quer, dann Schnittpunkte
        fun linie(senkrecht: Boolean, k: Int): DoubleArray? {
            val soll = FELD * (k + 1)
            val qs = ArrayList<Double>()
            val ps = ArrayList<Double>()
            for (j in 0 until 16) {
                val von = FELD + j * FELD / 2 + 3
                var best = 0.0
                var pos = 0
                for (p in soll - r..soll + r) {
                    val s = polung * muster(k, j) * sprung(senkrecht, p, von)
                    if (s > best) { best = s; pos = p }
                }
                if (best > 10 && abs(pos - soll) < r) {
                    qs += (von + FELD / 4 - 3).toDouble()
                    ps += pos.toDouble()
                }
            }
            if (ps.size < 4) return null
            // Median der paarweisen Steigungen (Theil-Sen)
            val steig = ArrayList<Double>()
            for (i in ps.indices) for (j in i + 1 until ps.size) if (qs[j] - qs[i] > FELD) steig += (ps[j] - ps[i]) / (qs[j] - qs[i])
            if (steig.isEmpty()) return null
            steig.sort()
            val b = steig[steig.size / 2]
            val achsen = ps.indices.map { ps[it] - b * qs[it] }.sorted()
            return doubleArrayOf(achsen[achsen.size / 2], b)
        }
        val senk = Array(9) { if (it in 1..7) linie(true, it) else null }
        val waag = Array(9) { if (it in 1..7) linie(false, it) else null }
        val modell = ArrayList<Point>()
        val mess = ArrayList<Point>()
        for (i in 0..8) for (j in 0..8) {
            val s = senk[i] ?: continue
            val w = waag[j] ?: continue
            val x = (s[0] + s[1] * w[0]) / (1 - s[1] * w[1])
            val y = w[0] + w[1] * x
            modell += Point(i.toDouble(), j.toDouble())
            mess += Point(x, y)
        }
        if (mess.size < 12) return null
        val hw = Bildtools.homographie(ecken, 8 * FELD, FELD)
        val zurueck = hw.inv()
        val imBild = Bildtools.transformiere(zurueck, mess)
        val m = MatOfPoint2f(*modell.toTypedArray())
        val z = MatOfPoint2f(*imBild.toTypedArray())
        val h = Calib3d.findHomography(m, z, Calib3d.RANSAC, 2.0)
        val aus = if (h.empty()) null else {
            Bildtools.transformiere(h, listOf(Point(0.0, 0.0), Point(8.0, 0.0), Point(8.0, 8.0), Point(0.0, 8.0)))
        }
        listOf(hw, zurueck, m, z, h).forEach { it.release() }
        return aus
    }

    private companion object {
        const val FELD = 48
        fun kreuz(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
            a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0],
        )
    }
}

/** Ordnet 4 Ecken: oben-links, oben-rechts, unten-rechts, unten-links (bezogen auf das Bild). */
internal fun ordne(ecken: List<Point>): List<Point> {
    require(ecken.size == 4) { "genau 4 Ecken noetig" }
    val mx = ecken.sumOf { it.x } / 4
    val my = ecken.sumOf { it.y } / 4
    val kreis = ecken.sortedBy { atan2(it.y - my, it.x - mx) } // im Uhrzeigersinn (y nach unten)
    // Start so waehlen, dass die erste Kante am ehesten nach rechts zeigt und oben liegt
    val start = (0 until 4).minByOrNull { kreis[it].y + kreis[(it + 1) % 4].y }!!
    return (0 until 4).map { kreis[(start + it) % 4] }
}
