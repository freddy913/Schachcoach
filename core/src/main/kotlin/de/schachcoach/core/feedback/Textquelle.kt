package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.PieceType

fun interface Textquelle {
    fun text(aussage: Aussage): String
    fun texte(aussagen: List<Aussage>): List<String> = aussagen.map { text(it) }
}

/**
 * Füllt Vorlagen. Platzhalter: `{name}`, `{name:form}` mit form = nom, akk, dat, dein_nom, dein_akk,
 * dein_dat, ein_dat (Großbuchstabe am Anfang = Satzanfang) und `{name|Einzahl|Mehrzahl}`.
 * Die App kann so dieselben Vorlagen aus ihren String-Ressourcen liefern.
 */
class VorlagenTextquelle(private val vorlage: (String) -> String?) : Textquelle {
    override fun text(aussage: Aussage): String {
        val v = vorlage(aussage.schluessel) ?: error("Kein Text für ${aussage.schluessel}")
        return PLATZHALTER.replace(v) { m ->
            val (name, form, einzahl, mehrzahl) = m.destructured
            val a = aussage.argumente[name] ?: error("Argument '$name' fehlt für ${aussage.schluessel}")
            if (einzahl.isNotEmpty()) {
                val n = (a as Argument.Zahl).wert
                "$n ${if (n == 1) einzahl else mehrzahl}"
            } else {
                fuelle(a, form.ifEmpty { "nom" })
            }
        }
    }

    private fun fuelle(a: Argument, form: String): String {
        val roh = when (a) {
            is Argument.Figur -> figur(a, form.lowercase())
            is Argument.Figuren -> a.liste.map { figur(it, form.lowercase()) }.let { l ->
                if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " und " + l.last()
            }
            is Argument.Zug -> deutscheSan(a.san)
            is Argument.Zugfolge -> a.san.joinToString(" ") { deutscheSan(it) }
            is Argument.Zahl -> a.wert.toString()
            is Argument.Feld -> a.feld.name.lowercase()
        }
        return if (form.first().isUpperCase()) roh.replaceFirstChar { it.uppercase() } else roh
    }

    private fun figur(f: Argument.Figur, form: String): String {
        val weiblich = f.art == PieceType.QUEEN
        val fall = form.substringAfter('_')
        val begleiter = when {
            form.startsWith("dein_") -> if (weiblich) mapOf("nom" to "deine", "akk" to "deine", "dat" to "deiner")
                else mapOf("nom" to "dein", "akk" to "deinen", "dat" to "deinem")
            form.startsWith("ein_") -> if (weiblich) mapOf("dat" to "einer") else mapOf("dat" to "einem")
            else -> if (weiblich) mapOf("nom" to "die", "akk" to "die", "dat" to "der")
                else mapOf("nom" to "der", "akk" to "den", "dat" to "dem")
        }.getValue(fall)
        val name = when (f.art) {
            PieceType.PAWN -> if (fall == "nom") "Bauer" else "Bauern"
            PieceType.KNIGHT -> "Springer"
            PieceType.BISHOP -> "Läufer"
            PieceType.ROOK -> "Turm"
            PieceType.QUEEN -> "Dame"
            PieceType.KING -> "König"
            else -> error("Keine Figur")
        }
        return "$begleiter $name" + (f.feld?.let { " auf ${it.name.lowercase()}" } ?: "")
    }

    private companion object {
        val PLATZHALTER = Regex("\\{(\\w+)(?::(\\w+)|\\|([^|\\}]*)\\|([^\\}]*))?\\}")
    }
}

/** Englische SAN mit deutschen Figurenbuchstaben (K, D, T, L, S). */
fun deutscheSan(san: String): String =
    if (san.startsWith("O-O")) san else san.map { c ->
        when (c) { 'Q' -> 'D'; 'R' -> 'T'; 'B' -> 'L'; 'N' -> 'S'; else -> c }
    }.joinToString("")
