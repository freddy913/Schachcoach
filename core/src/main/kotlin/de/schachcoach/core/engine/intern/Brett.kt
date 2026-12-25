package de.schachcoach.core.engine.intern

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveList

/** Kleine interne Hilfen rund um chesslib. Alle Regeln kommen aus der Bibliothek. */

/** Lädt eine FEN; fehlende Felder werden ergänzt. Wirft [IllegalArgumentException] bei unbrauchbaren Stellungen. */
fun brett(fen: String): Board {
    val teile = fen.trim().split(Regex("\\s+")).toMutableList()
    require(teile.isNotEmpty() && teile[0].count { it == '/' } == 7) { "Ungültige FEN: $fen" }
    // Zeilenumbrüche o. Ä. dürfen nie in die UCI-Befehlszeile gelangen; split() hat sie bereits entfernt.
    val standard = listOf("w", "-", "-", "0", "1")
    while (teile.size < 6) teile.add(standard[teile.size - 1])
    require(teile[0].count { it == 'K' } == 1 && teile[0].count { it == 'k' } == 1) { "Jede Seite braucht genau einen König: $fen" }
    require(teile[1] == "w" || teile[1] == "b") { "Ungültiges Zugrecht: $fen" }
    val b = Board()
    try {
        b.loadFromFen(teile.take(6).joinToString(" "))
    } catch (e: RuntimeException) {
        throw IllegalArgumentException("Ungültige FEN: $fen", e)
    }
    val wartend = b.sideToMove.flip()
    require(b.squareAttackedBy(b.getKingSquare(wartend), b.sideToMove) == 0L) { "Die Seite, die nicht am Zug ist, steht im Schach: $fen" }
    return b
}

fun Move.uci(): String = toString().lowercase()

/** Legaler Zug zur UCI-Schreibweise oder null. */
fun Board.zugVonUci(uci: String): Move? = legalMoves().firstOrNull { it.uci() == uci.lowercase() }

/** Kopie der Stellung mit ausgeführtem Zug. */
fun Board.nach(zug: Move): Board {
    val b = brett(fen)
    check(b.doMove(zug)) { "Zug ${zug.uci()} nicht ausführbar in $fen" }
    return b
}

fun san(fen: String, zug: Move): String {
    val liste = MoveList(fen)
    liste.add(zug)
    return liste.toSanArray()[0]
}

/** SAN einer Zugfolge (UCI); bricht beim ersten illegalen Zug ab. */
fun sanFolge(fen: String, zuege: List<String>): List<String> {
    var b = brett(fen)
    val ergebnis = mutableListOf<String>()
    for (u in zuege) {
        val z = b.zugVonUci(u) ?: break
        ergebnis += san(b.fen, z)
        b = b.nach(z)
    }
    return ergebnis
}

fun Board.istMatt(): Boolean = isKingAttacked && legalMoves().isEmpty()
fun Board.istPatt(): Boolean = !isKingAttacked && legalMoves().isEmpty()

fun wert(typ: PieceType?): Int = when (typ) {
    PieceType.PAWN -> 1
    PieceType.KNIGHT, PieceType.BISHOP -> 3
    PieceType.ROOK -> 5
    PieceType.QUEEN -> 9
    else -> 0
}

fun Board.figur(feld: Square): Piece? = getPiece(feld).takeIf { it != Piece.NONE }

fun Board.figurenVon(seite: Side): List<Pair<Square, PieceType>> =
    Square.values().filter { it != Square.NONE }.mapNotNull { f ->
        figur(f)?.takeIf { it.pieceSide == seite }?.let { f to it.pieceType!! }
    }

/** Material aus Sicht von [seite] (eigenes minus gegnerisches, in Bauerneinheiten). */
fun Board.bilanz(seite: Side): Int =
    figurenVon(seite).sumOf { wert(it.second) } - figurenVon(seite.flip()).sumOf { wert(it.second) }
