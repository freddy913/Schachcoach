package de.schachcoach.vision

import org.opencv.core.Mat
import org.opencv.core.Point
import kotlin.math.abs
import kotlin.math.hypot

/** Findet das Brett in Screenshots (achsenparallel) oder Fotos (Perspektive). Kein Brett -> null. */
class Brettfinder {
    fun finde(bild: Mat): Brettfund? {
        val rgb = Bildtools.nachRgb(bild)
        val (arbeit, k) = Bildtools.verkleinere(rgb, MAX_KANTE)
        rgb.release()
        try {
            val shot = screenshot(arbeit)
            if (shot != null && shot.guete >= 0.9) return fund(arbeit, k, shot.ecken, shot.guete, Art.SCREENSHOT)
            val foto = FotoFinder().finde(arbeit)?.takeIf { it.farbe >= MIN_FARBE_FOTO && it.kante >= MIN_KANTE_FOTO }
            return when {
                shot != null && (foto == null || foto.guete < shot.guete + 0.08) ->
                    fund(arbeit, k, shot.ecken, shot.guete, Art.SCREENSHOT)
                foto != null -> fund(arbeit, k, foto.ecken, foto.guete, if (achsenparallel(foto.ecken)) Art.SCREENSHOT else Art.FOTO)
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
        val f = fund(arbeit, k, geordnet.map { Point(it.x * k, it.y * k) }, 1.0, art)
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
        if (fein.isEmpty()) return null
        val bestGuete = fein.maxOf { it.guete }
        // "groesstes Brett": nur unter Kandidaten, die nicht deutlich schlechter sind
        val groesste = fein.filter { it.guete >= bestGuete - 0.12 }.maxOf { it.sx }
        val wahl = fein.filter { it.sx >= groesste * 0.93 && it.guete >= bestGuete - 0.12 }.maxByOrNull { it.guete }!!
        if (sucher.fortsetzungen(wahl) >= 3) return null
        val x1 = wahl.x0 + 8 * wahl.sx
        val y1 = wahl.y0 + 8 * wahl.sy
        val ecken = listOf(Point(wahl.x0, wahl.y0), Point(x1, wahl.y0), Point(x1, y1), Point(wahl.x0, y1))
        return Viereck(ecken, wahl.farbe, wahl.kante)
    }

    private fun achsenparallel(e: List<Point>): Boolean {
        val seite = hypot(e[1].x - e[0].x, e[1].y - e[0].y)
        val t = seite * 0.012
        return abs(e[0].y - e[1].y) < t && abs(e[3].y - e[2].y) < t && abs(e[0].x - e[3].x) < t && abs(e[1].x - e[2].x) < t
    }

    private companion object {
        const val MAX_KANTE = 1600
        const val GROESSE = 512
        const val MIN_FARBE = 0.8
        const val MIN_KANTE = 0.5
        const val MIN_FARBE_FOTO = 0.72
        const val MIN_KANTE_FOTO = 0.45
    }
}
