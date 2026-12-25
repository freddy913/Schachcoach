package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square

/** Strukturierte Begründung. Die Schlüssel samt Vorlagen stehen in [DeutscheTexte]. */
data class Aussage(val schluessel: String, val argumente: Map<String, Argument> = emptyMap())

sealed interface Argument {
    data class Figur(val art: PieceType, val feld: Square? = null) : Argument
    data class Figuren(val liste: List<Figur>) : Argument
    /** Zug in englischer SAN; die Textquelle setzt die deutschen Figurenbuchstaben ein. */
    data class Zug(val san: String) : Argument
    data class Zugfolge(val san: List<String>) : Argument
    data class Zahl(val wert: Int) : Argument
    data class Feld(val feld: Square) : Argument
}

internal fun aussage(schluessel: String, vararg argumente: Pair<String, Argument>) = Aussage(schluessel, mapOf(*argumente))
internal fun zahl(n: Int) = Argument.Zahl(n)
internal fun zug(san: String) = Argument.Zug(san)
