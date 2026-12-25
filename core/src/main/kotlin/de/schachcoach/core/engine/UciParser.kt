package de.schachcoach.core.engine

/** Reines Parsen der UCI-Ausgaben. */
object UciParser {
    private val ZUG = Regex("[a-h][1-8][a-h][1-8][qrbn]?")

    /** Liefert eine Variante nur für exakte Wertungen mit PV; lowerbound/upperbound werden ignoriert. */
    fun info(zeile: String): Variante? {
        val t = zeile.trim().split(Regex("\\s+"))
        if (t.firstOrNull() != "info") return null
        var tiefe = 0
        var rang = 1
        var wertung: Wertung? = null
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "string" -> return null
                "depth" -> tiefe = t.getOrNull(++i)?.toIntOrNull() ?: return null
                "multipv" -> rang = t.getOrNull(++i)?.toIntOrNull() ?: return null
                "score" -> {
                    val art = t.getOrNull(++i)
                    val v = t.getOrNull(++i)?.toIntOrNull() ?: return null
                    wertung = when (art) { "cp" -> Wertung.Cp(v); "mate" -> Wertung.Matt(v); else -> return null }
                }
                "lowerbound", "upperbound" -> return null
                "pv" -> {
                    val zuege = t.drop(i + 1).takeWhile { ZUG.matches(it) }
                    val w = wertung ?: return null
                    return if (zuege.isEmpty()) null else Variante(rang, w, tiefe, zuege)
                }
            }
            i++
        }
        return null
    }

    /** `bestmove e2e4 ponder e7e5` → `e2e4`; `bestmove (none)` → null. */
    fun besterZug(zeile: String): String? =
        zeile.trim().split(Regex("\\s+")).getOrNull(1)?.takeIf { ZUG.matches(it) }
}
