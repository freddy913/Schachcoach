package de.schachcoach.vision

import org.opencv.core.Mat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Achsenparalleles 8x8-Gitter: linke obere Ecke und Feldbreite/-hoehe. */
data class Gitter(val x0: Double, val y0: Double, val sx: Double, val sy: Double, val farbe: Double = 0.0, val kante: Double = 0.0) {
    val guete get() = 0.6 * farbe + 0.4 * kante
}

/** 1D-Kandidat: Anfang, Periode, Wertung. */
private data class Kamm(val a: Double, val s: Double, val w: Double)

/**
 * Sucht Schachbrett-Gitter in einem RGB-Bild, dessen Linien (nahezu) achsenparallel sind.
 * 1. Kantenprofile in Streifen -> periodische Kaemme je Achse. 2. Pruefung ueber den Farbwechsel.
 */
class Gittersucher(rgb: Mat, private val gleichSeitig: Boolean) {
    private val w = rgb.width()
    private val h = rgb.height()
    private val pix = ByteArray(w * h * 3).also { rgb.get(0, 0, it) }
    // Integralbilder der Kanten (senkrechte bzw. waagerechte Linien) und der Farbkanaele.
    private val kx = IntArray((w + 1) * (h + 1))
    private val ky = IntArray((w + 1) * (h + 1))
    private val farbInt = Array(3) { IntArray((w + 1) * (h + 1)) }

    init {
        val b = w + 1
        for (y in 0 until h) {
            var zx = 0
            var zy = 0
            val z = IntArray(3)
            for (x in 0 until w) {
                var gx = 0
                var gy = 0
                for (c in 0 until 3) {
                    z[c] += wert(x, y, c)
                    farbInt[c][(y + 1) * b + x + 1] = farbInt[c][y * b + x + 1] + z[c]
                    gx = max(gx, abs(wert(min(w - 1, x + 1), y, c) - wert(max(0, x - 1), y, c)))
                    gy = max(gy, abs(wert(x, min(h - 1, y + 1), c) - wert(x, max(0, y - 1), c)))
                }
                // nur dort zaehlen, wo die Richtung ueberwiegt
                if (gx > SCHWELLE && gx >= gy) zx++
                if (gy > SCHWELLE && gy >= gx) zy++
                kx[(y + 1) * b + x + 1] = kx[y * b + x + 1] + zx
                ky[(y + 1) * b + x + 1] = ky[y * b + x + 1] + zy
            }
        }
    }

    private fun wert(x: Int, y: Int, c: Int) = pix[(y * w + x) * 3 + c].toInt() and 0xff

    private fun summe(t: IntArray, x0: Int, y0: Int, x1: Int, y1: Int): Int {
        val b = w + 1
        return t[y1 * b + x1] - t[y0 * b + x1] - t[y1 * b + x0] + t[y0 * b + x0]
    }

    /** Anteil Kantenpixel je Spalte (senkrecht) bzw. Zeile im Abschnitt [von, bis), um +-2 px geweitet. */
    private fun profil(senkrecht: Boolean, von: Int, bis: Int): FloatArray {
        val n = if (senkrecht) w else h
        val roh = FloatArray(n) { i ->
            val s = if (senkrecht) summe(kx, i, von, i + 1, bis) else summe(ky, von, i, bis, i + 1)
            s.toFloat() / (bis - von)
        }
        return FloatArray(n) { i ->
            var m = 0f
            for (j in max(0, i - 2)..min(n - 1, i + 2)) m = max(m, roh[j] * if (abs(i - j) == 2) 0.8f else 1f)
            m
        }
    }

    /** Beste Kaemme eines Profils: 7 innere Linien, der schwaechste Wert wird verworfen. */
    private fun kaemme(p: FloatArray, sMin: Double, sMax: Double, anzahl: Int, min: Float): List<Kamm> {
        val n = p.size
        val funde = ArrayList<Kamm>()
        var s = sMin
        while (s <= sMax) {
            var a = -2.0
            while (a + 8 * s <= n + 2) {
                var summe = 0f
                var kleinste = 1f
                for (k in 1..7) {
                    val i = (a + k * s).toInt()
                    val v = if (i in 0 until n) p[i] else 0f
                    summe += v
                    if (v < kleinste) kleinste = v
                }
                val wert = (summe - kleinste) / 6
                if (wert > min) {
                    // Aussenlinien geben einen kleinen Bonus gegen Verschiebungen um ein Feld
                    val l = p[a.roundToInt().coerceIn(0, n - 1)]
                    val r = p[(a + 8 * s).roundToInt().coerceIn(0, n - 1)]
                    funde.add(Kamm(a, s, wert + 0.05 * (l + r)))
                }
                a += 2.0
            }
            s += if (s < 40) 0.4 else 0.6
        }
        return auswahl(funde, anzahl)
    }

    private fun auswahl(funde: List<Kamm>, anzahl: Int): List<Kamm> {
        val aus = ArrayList<Kamm>()
        for (f in funde.sortedByDescending { it.w }) {
            if (aus.none { abs(it.a - f.a) < f.s * 0.3 && abs(it.s - f.s) < f.s * 0.08 }) aus.add(f)
            if (aus.size >= anzahl) break
        }
        return aus
    }

    /** Kaemme ueber mehrere ueberlappende Streifen einsammeln (Brettlage unbekannt). */
    private fun streifenKaemme(senkrecht: Boolean, sMin: Double, sMax: Double, anzahl: Int): List<Kamm> {
        val quer = if (senkrecht) h else w
        val alle = ArrayList<Kamm>()
        for (teil in intArrayOf(6, 12)) {
            val hoehe = max(16, quer / teil)
            var y = 0
            while (y + hoehe <= quer) {
                alle += kaemme(profil(senkrecht, y, y + hoehe), sMin, sMax, 6, 0.25f)
                y += hoehe / 2
            }
        }
        return auswahl(alle, anzahl)
    }

    fun suche(maxKandidaten: Int = 30): List<Gitter> {
        val sMin = max(12.0, min(w, h) / 30.0)
        val sMaxX = w / 8.0 + 0.5
        val sMaxY = h / 8.0 + 0.5
        val roh = ArrayList<Gitter>()
        if (gleichSeitig) {
            val xs = streifenKaemme(true, sMin, min(sMaxX, sMaxY), maxKandidaten)
            for (x in xs) {
                val von = max(0, x.a.toInt())
                val bis = min(w, (x.a + 8 * x.s).toInt())
                if (bis - von < 32) continue
                val ys = kaemme(profil(false, von, bis), x.s * 0.985, x.s * 1.015 + 0.01, 3, 0.2f)
                for (y in ys) roh += Gitter(x.a, y.a, x.s, y.s)
            }
        } else {
            val xs = streifenKaemme(true, sMin, sMaxX, 14)
            val ys = streifenKaemme(false, sMin, sMaxY, 14)
            for (x in xs) for (y in ys) if (x.s / y.s in 0.35..2.8) roh += Gitter(x.a, y.a, x.s, y.s)
        }
        // Verschiebungen um ein Feld mitpruefen
        val bewertet = ArrayList<Gitter>()
        val gesehen = HashSet<Long>()
        for (g in roh) for (dx in -1..1) for (dy in -1..1) {
            val v = g.copy(x0 = g.x0 + dx * g.sx, y0 = g.y0 + dy * g.sy)
            if (v.x0 < -4 || v.y0 < -4 || v.x0 + 8 * v.sx > w + 4 || v.y0 + 8 * v.sy > h + 4) continue
            val schluessel = ((v.x0 / 4).toLong() shl 48) or ((v.y0 / 4).toLong() shl 32) or ((v.sx / 2).toLong() shl 16) or (v.sy / 2).toLong()
            if (!gesehen.add(schluessel)) continue
            val f = farbwechsel(v)
            if (f < 0.6) continue
            bewertet += v.copy(farbe = f, kante = kantenStuetze(v))
        }
        return bewertet
    }

    /** Median der Farbe eines Feldes aus 8 kleinen Proben nahe am Rand (dort stehen selten Figuren). */
    private fun feldFarbe(g: Gitter, i: Int, j: Int, aus: FloatArray): Boolean {
        val pw = max(2, (g.sx * 0.11).toInt())
        val ph = max(2, (g.sy * 0.11).toInt())
        val proben = Array(3) { FloatArray(8) }
        var n = 0
        for ((u, v) in PROBEN) {
            val x = (g.x0 + (i + u) * g.sx).toInt() - pw / 2
            val y = (g.y0 + (j + v) * g.sy).toInt() - ph / 2
            if (x < 0 || y < 0 || x + pw > w || y + ph > h) continue
            for (c in 0 until 3) proben[c][n] = summe(farbInt[c], x, y, x + pw, y + ph).toFloat() / (pw * ph)
            n++
        }
        if (n < 3) return false
        for (c in 0 until 3) {
            proben[c].sort(0, n)
            aus[c] = (proben[c][(n - 1) / 2] + proben[c][n / 2]) / 2
        }
        return true
    }

    /** Je Nachbarpaar (erstes Feld, zweites Feld) die Auskunft, ob der Sprung zum Schachmuster passt. */
    private fun paare(g: Gitter): List<Triple<Int, Int, Boolean>>? {
        val f = Array(64) { FloatArray(3) }
        val da = BooleanArray(64)
        for (j in 0 until 8) for (i in 0 until 8) da[j * 8 + i] = feldFarbe(g, i, j, f[j * 8 + i])
        val v = FloatArray(3)
        for (c in 0 until 3) {
            val gerade = (0 until 64).filter { da[it] && (it / 8 + it % 8) % 2 == 0 }.map { f[it][c] }.sorted()
            val ungerade = (0 until 64).filter { da[it] && (it / 8 + it % 8) % 2 == 1 }.map { f[it][c] }.sorted()
            if (gerade.size < 20 || ungerade.size < 20) return null
            v[c] = gerade[gerade.size / 2] - ungerade[ungerade.size / 2]
        }
        val betrag = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (betrag < MIN_KONTRAST) return null
        val aus = ArrayList<Triple<Int, Int, Boolean>>(112)
        fun paar(a: Int, b: Int) {
            if (!da[a] || !da[b]) return
            var d = 0f
            for (c in 0 until 3) d += (f[a][c] - f[b][c]) * v[c] / betrag
            if ((a / 8 + a % 8) % 2 == 1) d = -d
            aus += Triple(a, b, d > 0.4f * betrag && d < 2.2f * betrag)
        }
        for (j in 0 until 8) for (i in 0 until 8) {
            if (i < 7) paar(j * 8 + i, j * 8 + i + 1)
            if (j < 7) paar(j * 8 + i, j * 8 + i + 8)
        }
        return aus
    }

    /** Anteil der 112 Nachbarpaare, deren Helligkeitssprung zum Schachmuster passt. */
    private fun farbwechsel(g: Gitter): Double = (paare(g)?.count { it.third } ?: 0) / 112.0

    /**
     * Gehoeren alle vier Randreihen/-spalten zum Brett? Je Rand zaehlen die 7 Paare entlang der Linie und
     * die 8 Paare zur inneren Nachbarlinie; mindestens 9 von 15 muessen passen. Sonst ist z. B. eine Reihe
     * abgeschnitten und das Gitter in die App-Oberflaeche verschoben (der Gesamtwert bleibt dabei ueber 0,8).
     */
    fun randStimmt(g: Gitter): Boolean {
        val alle = paare(g) ?: return false
        fun gut(aussen: (Int) -> Boolean, innen: (Int) -> Boolean) = alle.count { (a, b, ok) ->
            ok && ((aussen(a) && aussen(b)) || (aussen(a) && innen(b)) || (innen(a) && aussen(b)))
        } >= MIN_RANDPAARE
        return gut({ it / 8 == 0 }, { it / 8 == 1 }) && gut({ it / 8 == 7 }, { it / 8 == 6 }) &&
            gut({ it % 8 == 0 }, { it % 8 == 1 }) && gut({ it % 8 == 7 }, { it % 8 == 6 })
    }

    /** Anteil der Liniensegmente (7 innere Linien je Richtung, 8 Segmente) mit Kante. */
    private fun kantenStuetze(g: Gitter): Double {
        var gut = 0
        for (k in 1..7) for (j in 0 until 8) {
            if (hatKante(true, g.x0 + k * g.sx, g.y0 + (j + 0.1) * g.sy, g.y0 + (j + 0.9) * g.sy)) gut++
            if (hatKante(false, g.y0 + k * g.sy, g.x0 + (j + 0.1) * g.sx, g.x0 + (j + 0.9) * g.sx)) gut++
        }
        return gut / 112.0
    }

    private fun hatKante(senkrecht: Boolean, pos: Double, von: Double, bis: Double): Boolean {
        val a = von.toInt().coerceIn(0, (if (senkrecht) h else w) - 1)
        val e = bis.toInt().coerceIn(a + 1, if (senkrecht) h else w)
        var summe = 0
        // Summe ueber +-2 px: eine scharfe Kante liefert ca. 2 Kantenpixel je Zeile
        val p = pos.roundToInt()
        for (i in p - 2..p + 2) {
            if (i < 0 || i >= if (senkrecht) w else h) continue
            summe += if (senkrecht) summe(kx, i, a, i + 1, e) else summe(ky, a, i, e, i + 1)
        }
        return summe > 0.6 * (e - a)
    }

    /**
     * Setzt sich das Muster ueber den Rand fort (z. B. karierter Boden), ist es kein 8x8-Brett.
     * Liefert die Zahl der Seiten, an denen ein weiteres Feld im Wechsel anschliesst.
     */
    fun fortsetzungen(g: Gitter): Int {
        val innen = FloatArray(3)
        val aussen = FloatArray(3)
        val nachbar = FloatArray(3)
        var seiten = 0
        for (seite in 0 until 4) {
            var passt = 0
            for (k in 0 until 8) {
                val (i, j, di, dj) = when (seite) {
                    0 -> listOf(0, k, -1, 0)
                    1 -> listOf(7, k, 1, 0)
                    2 -> listOf(k, 0, 0, -1)
                    else -> listOf(k, 7, 0, 1)
                }
                if (!feldFarbe(g, i, j, innen) || !feldFarbe(g, i + di, j + dj, aussen)) continue
                if (!feldFarbe(g, i - di, j - dj, nachbar)) continue
                // aussen muss der Farbe des inneren Nachbarn gleichen und sich vom Randfeld abheben
                val wieNachbar = abstand(aussen, nachbar)
                val zuRand = abstand(aussen, innen)
                if (zuRand > MIN_KONTRAST && wieNachbar < 0.3 * zuRand) passt++
            }
            if (passt >= 6) seiten++
        }
        return seiten
    }

    private fun abstand(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (c in 0 until 3) s += (a[c] - b[c]) * (a[c] - b[c])
        return sqrt(s)
    }

    /** Pixelgenaue Nachfuehrung: je Linie und Segment die staerkste Kante, dann Ausgleichsgerade ueber k. */
    fun verfeinere(g: Gitter): Gitter {
        fun achse(senkrecht: Boolean, a0: Double, s: Double, b0: Double, t: Double): Pair<Double, Double> {
            val punkte = ArrayList<Pair<Int, Double>>()
            val grenze = if (senkrecht) w else h
            val quer = if (senkrecht) h else w
            val r = max(3, (s * 0.07).toInt())
            for (k in 0..8) for (j in 0 until 8) {
                val von = (b0 + (j + 0.12) * t).toInt().coerceIn(0, quer - 1)
                val bis = (b0 + (j + 0.88) * t).toInt().coerceIn(von + 1, quer)
                val mitte = (a0 + k * s).roundToInt()
                val st = DoubleArray(2 * r + 1)
                for (d in -r..r) {
                    val p = mitte + d // Kante zwischen Pixel p-1 und p
                    if (p < 1 || p >= grenze) continue
                    var summe = 0.0
                    for (q in von until bis) {
                        var m = 0
                        for (c in 0 until 3) {
                            val diff = if (senkrecht) wert(p, q, c) - wert(p - 1, q, c) else wert(q, p, c) - wert(q, p - 1, c)
                            m = max(m, abs(diff))
                        }
                        summe += m
                    }
                    st[d + r] = summe / (bis - von)
                }
                val best = st.indices.maxByOrNull { st[it] }!!
                if (st[best] < 9 || best == 0 || best == 2 * r) continue
                val nenner = st[best - 1] - 2 * st[best] + st[best + 1]
                val fein = if (nenner < 0) 0.5 * (st[best - 1] - st[best + 1]) / nenner else 0.0
                punkte += k to (mitte + best - r + fein.coerceIn(-0.5, 0.5))
            }
            if (punkte.size < 16) return a0 to s
            var a = a0
            var p = s
            for (grenzwert in doubleArrayOf(r.toDouble(), 2.0, 1.2)) {
                val u = punkte.filter { abs(it.second - (a + it.first * p)) <= grenzwert }
                if (u.size < 12) break
                val mk = u.sumOf { it.first.toDouble() } / u.size
                val mv = u.sumOf { it.second } / u.size
                val var_ = u.sumOf { (it.first - mk) * (it.first - mk) }
                if (var_ < 1) break
                p = u.sumOf { (it.first - mk) * (it.second - mv) } / var_
                a = mv - p * mk
            }
            return a to p
        }
        val (x, sx) = achse(true, g.x0, g.sx, g.y0, g.sy)
        val (y, sy) = achse(false, g.y0, g.sy, x, sx)
        val neu = g.copy(x0 = x, y0 = y, sx = sx, sy = sy)
        return neu.copy(farbe = farbwechsel(neu), kante = kantenStuetze(neu))
    }

    private companion object {
        const val SCHWELLE = 13
        const val MIN_KONTRAST = 20f
        const val MIN_RANDPAARE = 9
        val PROBEN = listOf(
            0.10 to 0.10, 0.90 to 0.10, 0.10 to 0.90, 0.90 to 0.90,
            0.50 to 0.09, 0.09 to 0.50, 0.91 to 0.50, 0.50 to 0.91,
        )
    }
}
