package de.schachcoach.vision

import org.opencv.core.Mat
import org.opencv.core.Point
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** Findet das Brett in Screenshots (achsenparallel) oder Fotos (Perspektive). Kein Brett -> null. */
class Brettfinder {
    fun finde(bild: Mat): Brettfund? {
        val rgb = Bildtools.nachRgb(bild)
        val (arbeit, k) = Bildtools.verkleinere(rgb, MAX_KANTE)
        rgb.release()
        try {
            val shot = screenshot(arbeit)
            if (shot != null && shot.guete >= 0.9) return fund(arbeit, k, shot.ecken, shot.guete, Art.SCREENSHOT)
            val foto = FotoFinder().finde(arbeit)?.takeIf {
                it.farbe >= MIN_FARBE_FOTO && it.kante >= MIN_KANTE_FOTO &&
                    (!achsenparallel(it.ecken) || vollstaendig(arbeit, it.ecken))
            }
            return when {
                shot != null && (foto == null || foto.guete < shot.guete + 0.08) ->
                    fund(arbeit, k, shot.ecken, shot.guete, Art.SCREENSHOT)
                foto != null -> if (achsenparallel(foto.ecken)) {
                    fund(arbeit, k, foto.ecken, foto.guete, Art.SCREENSHOT)
                } else {
                    // Perspektive: nicht verwerfen (Figuren verdecken Randfelder), aber als unsicher kennzeichnen
                    val guete = if (vollstaendig(arbeit, foto.ecken)) foto.guete else min(foto.guete, KONFIDENZ_RAND)
                    fund(arbeit, k, foto.ecken, guete, Art.FOTO)
                }
                else -> null
            }
        } finally {
            arbeit.release()
        }
    }

    /** Alternativer Weg: 4 vom Nutzer gezogene Ecken (beliebige Reihenfolge, Bildpixel). */
    fun ausEcken(bild: Mat, ecken: List<Point>): Brettfund {
        val geordnet = ordne(ecken)
        val rgb = Bildtools.nachRgb(bild)
        val (arbeit, k) = Bildtools.verkleinere(rgb, MAX_KANTE)
        rgb.release()
        val art = if (achsenparallel(geordnet)) Art.SCREENSHOT else Art.FOTO
        val sicher = if (eckenGueltig(ecken)) 1.0 else 0.0
        val f = fund(arbeit, k, geordnet.map { Point(it.x * k, it.y * k) }, sicher, art)
        arbeit.release()
        return f
    }

    private fun fund(arbeit: Mat, k: Double, ecken: List<Point>, guete: Double, art: Art): Brettfund {
        val original = ecken.map { Point(it.x / k, it.y / k) }
        return Brettfund(
            original,
            guete.coerceIn(0.0, 1.0),
            art,
            Bildtools.entzerre(arbeit, ecken, GROESSE),
            Bildtools.homographie(original, GROESSE),
        )
    }

    private fun screenshot(rgb: Mat): Viereck? {
        val sucher = Gittersucher(rgb, gleichSeitig = true)
        val alle = sucher.suche().filter { it.farbe >= MIN_FARBE && it.kante >= MIN_KANTE }
        if (alle.isEmpty()) return null
        // Nachfuehren der besten je Ort/Groesse, dann das groesste gute Brett waehlen
        val kandidaten = ArrayList<Gitter>()
        for (g in alle.sortedByDescending { it.guete }) {
            if (kandidaten.none { abs(it.x0 - g.x0) < g.sx * 0.5 && abs(it.y0 - g.y0) < g.sy * 0.5 && abs(it.sx - g.sx) < g.sx * 0.1 }) {
                kandidaten.add(g)
            }
            if (kandidaten.size >= 12) break
        }
        val fein = kandidaten.map { sucher.verfeinere(it) }
            .filter { it.farbe >= MIN_FARBE && it.kante >= MIN_KANTE && abs(it.sx / it.sy - 1) < 0.04 }
            .filter { imBild(rgb, ecken(it)) && sucher.randStimmt(it) }
        if (fein.isEmpty()) return null
        val bestGuete = fein.maxOf { it.guete }
        // "groesstes Brett": nur unter Kandidaten, die nicht deutlich schlechter sind
        val groesste = fein.filter { it.guete >= bestGuete - 0.12 }.maxOf { it.sx }
        val wahl = fein.filter { it.sx >= groesste * 0.93 && it.guete >= bestGuete - 0.12 }.maxByOrNull { it.guete }!!
        if (sucher.fortsetzungen(wahl) >= 3) return null
        return Viereck(ecken(wahl), wahl.farbe, wahl.kante)
    }

    private fun ecken(g: Gitter): List<Point> {
        val x1 = g.x0 + 8 * g.sx
        val y1 = g.y0 + 8 * g.sy
        return listOf(Point(g.x0, g.y0), Point(x1, g.y0), Point(x1, y1), Point(g.x0, y1))
    }

    /** Liegen alle Ecken im Bild (Spielraum: [UEBERSTAND] Feldbreiten)? Sonst ist das Brett abgeschnitten. */
    private fun imBild(bild: Mat, e: List<Point>): Boolean {
        val t = (0 until 4).minOf { hypot(e[(it + 1) % 4].x - e[it].x, e[(it + 1) % 4].y - e[it].y) } / 8 * UEBERSTAND
        return e.all { it.x >= -t && it.y >= -t && it.x <= bild.width() + t && it.y <= bild.height() + t }
    }

    /** Brett ganz im Bild und an allen vier Raendern im Schachmuster (Fotoweg). */
    private fun vollstaendig(bild: Mat, e: List<Point>): Boolean {
        if (!imBild(bild, e)) return false
        val f = 48
        val warp = Bildtools.entzerre(bild, e, 8 * f, f)
        val feld = f.toDouble()
        val ok = Gittersucher(warp, gleichSeitig = true).randStimmt(Gitter(feld, feld, feld, feld))
        warp.release()
        return ok
    }

    private fun achsenparallel(e: List<Point>): Boolean {
        val seite = hypot(e[1].x - e[0].x, e[1].y - e[0].y)
        val t = seite * 0.012
        return abs(e[0].y - e[1].y) < t && abs(e[3].y - e[2].y) < t && abs(e[0].x - e[3].x) < t && abs(e[1].x - e[2].x) < t
    }

    companion object {
        /**
         * Taugen vom Nutzer gesetzte Ecken (Bildpixel, beliebige Reihenfolge)? Verlangt 4 Punkte, die ein
         * konvexes Viereck bilden, mit Seiten ab 8 px je Feld und ohne nahezu gestreckte Winkel.
         */
        fun eckenGueltig(ecken: List<Point>): Boolean {
            if (ecken.size != 4) return false
            val e = ordne(ecken)
            var vorzeichen = 0
            for (i in 0 until 4) {
                val a = e[i]
                val b = e[(i + 1) % 4]
                val c = e[(i + 2) % 4]
                val l1 = hypot(b.x - a.x, b.y - a.y)
                val l2 = hypot(c.x - b.x, c.y - b.y)
                if (l1 < MIN_SEITE || l2 < MIN_SEITE) return false
                val sinus = ((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)) / (l1 * l2)
                if (abs(sinus) < 0.1) return false
                val v = if (sinus > 0) 1 else -1
                if (vorzeichen != 0 && v != vorzeichen) return false
                vorzeichen = v
            }
            return true
        }

        private const val MIN_SEITE = 64.0
        private const val UEBERSTAND = 0.2
        private const val KONFIDENZ_RAND = 0.7 // unter 0,75 meldet die Bilderkennung UNSICHER

        private const val MAX_KANTE = 1600
        private const val GROESSE = 512
        private const val MIN_FARBE = 0.8
        private const val MIN_KANTE = 0.5
        private const val MIN_FARBE_FOTO = 0.72
        private const val MIN_KANTE_FOTO = 0.45
    }
}
