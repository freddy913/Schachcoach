package de.schachcoach.core.schach

import com.github.bhlangonijr.chesslib.Bitboard
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlin.math.abs

enum class Zugart { SCHLAG, ROCHADE, EN_PASSANT, UMWANDLUNG, SCHACH, MATT, PATT }

enum class Spielzustand { LAEUFT, MATT, PATT, REMIS_MATERIAL, REMIS_50_ZUEGE, REMIS_WIEDERHOLUNG }

data class Status(val zustand: Spielzustand, val imSchach: Boolean, val amZug: Side) {
    /** PGN-Ergebnis. */
    val ergebnis: String
        get() = when (zustand) {
            Spielzustand.LAEUFT -> "*"
            Spielzustand.MATT -> if (amZug == Side.WHITE) "0-1" else "1-0"
            else -> "1/2-1/2"
        }
}

/** Zugabfragen auf geprüften FENs. Die Regeln liefert chesslib. */
object Zuege {

    fun legaleZuege(fen: String, von: Square? = null): List<Move> =
        MoveGenerator.generateLegalMoves(brett(fen)).filter { von == null || it.from == von }

    /** FEN nach dem Zug; IllegalArgumentException bei illegalem Zug. */
    fun anwenden(fen: String, zug: Move): String {
        val b = brett(fen)
        pruefeLegal(b, zug)
        b.doMove(zug)
        return b.fen
    }

    fun art(fen: String, zug: Move): Set<Zugart> {
        val b = brett(fen)
        pruefeLegal(b, zug)
        val art = mutableSetOf<Zugart>()
        val figur = b.getPiece(zug.from)
        val diagonal = zug.from.file != zug.to.file
        if (b.getPiece(zug.to) != Piece.NONE) art += Zugart.SCHLAG
        else if (figur.pieceType == PieceType.PAWN && diagonal) {
            art += Zugart.SCHLAG
            art += Zugart.EN_PASSANT
        }
        if (istRochade(b, zug)) art += Zugart.ROCHADE
        if (zug.promotion != Piece.NONE) art += Zugart.UMWANDLUNG
        b.doMove(zug)
        val keinZug = MoveGenerator.generateLegalMoves(b).isEmpty()
        if (b.isKingAttacked) {
            art += Zugart.SCHACH
            if (keinZug) art += Zugart.MATT
        } else if (keinZug) art += Zugart.PATT
        return art
    }

    /** SAN mit englischen Figurenbuchstaben (PGN-Norm). */
    fun san(fen: String, zug: Move): String {
        val b = brett(fen)
        val legal = MoveGenerator.generateLegalMoves(b)
        require(zug in legal) { "Illegaler Zug $zug in $fen" }
        return san(b, zug, legal)
    }

    /** b bleibt unverändert. */
    private fun san(b: Board, zug: Move, legal: List<Move>): String {
        val s = StringBuilder()
        val figur = b.getPiece(zug.from)
        val typ = figur.pieceType
        if (istRochade(b, zug)) {
            s.append(if (zug.to.file.ordinal > zug.from.file.ordinal) "O-O" else "O-O-O")
        } else {
            val linie = zug.from.name[0].lowercaseChar()
            val schlag = b.getPiece(zug.to) != Piece.NONE || (typ == PieceType.PAWN && zug.from.file != zug.to.file)
            if (typ == PieceType.PAWN) {
                if (schlag) s.append(linie)
            } else {
                s.append(typ.sanSymbol)
                val andere = legal.filter { it.to == zug.to && it.from != zug.from && b.getPiece(it.from) == figur }
                if (andere.isNotEmpty()) {
                    if (andere.none { it.from.file == zug.from.file }) s.append(linie)
                    else if (andere.none { it.from.rank == zug.from.rank }) s.append(zug.from.name[1])
                    else s.append(zug.from.name.lowercase())
                }
            }
            if (schlag) s.append('x')
            s.append(zug.to.name.lowercase())
            if (zug.promotion != Piece.NONE) s.append('=').append(zug.promotion.pieceType.sanSymbol)
        }
        b.doMove(zug)
        if (b.isKingAttacked) s.append(if (MoveGenerator.generateLegalMoves(b).isEmpty()) '#' else '+')
        b.undoMove()
        return s.toString()
    }

    /** Deutsche Anzeige (K D T L S) aus englischer SAN. */
    fun sanDeutsch(san: String): String = san.map {
        when (it) { 'Q' -> 'D'; 'R' -> 'T'; 'B' -> 'L'; 'N' -> 'S'; else -> it }
    }.joinToString("")

    /** Liest englische SAN tolerant (0-0, fehlendes "=", überzählige Herkunftsangabe); null wenn nicht eindeutig legal. */
    fun vonSan(fen: String, text: String): Move? {
        val b = brett(fen)
        val legal = MoveGenerator.generateLegalMoves(b)
        val s = text.replace("e.p.", "").trimEnd('+', '#', '!', '?', ' ').replace('0', 'O')
        if (s == "O-O" || s == "O-O-O") {
            return legal.singleOrNull { istRochade(b, it) && (it.to.file.ordinal > it.from.file.ordinal) == (s == "O-O") }
        }
        val m = Regex("([KQRBN])?([a-h])?([1-8])?[x:-]?([a-h][1-8])(?:=?([QRBN]))?").matchEntire(s) ?: return null
        val (buchstabe, linie, reihe, ziel, umw) = m.destructured
        val typ = if (buchstabe.isEmpty()) "" else buchstabe
        return legal.singleOrNull { z ->
            val t = b.getPiece(z.from).pieceType
            val passtTyp = if (typ.isEmpty()) t == PieceType.PAWN else t != PieceType.PAWN && t.sanSymbol == typ
            passtTyp && z.to.name.lowercase() == ziel &&
                (linie.isEmpty() || z.from.name[0].lowercase() == linie) &&
                (reihe.isEmpty() || z.from.name.substring(1) == reihe) &&
                (if (z.promotion == Piece.NONE) umw.isEmpty() else z.promotion.pieceType.sanSymbol == umw) &&
                // "e4" ohne Herkunftslinie ist nie ein Schlagzug
                (typ.isNotEmpty() || linie.isNotEmpty() || z.from.file == z.to.file)
        }
    }

    fun nachUci(zug: Move): String = zug.toString()

    fun vonUci(fen: String, uci: String): Move? = legaleZuege(fen).firstOrNull { it.toString() == uci.lowercase() }

    /**
     * @param verlauf FENs aller früheren Stellungen der Partie (ohne die aktuelle), soweit bekannt;
     *                nur damit wird dreifache Wiederholung erkannt.
     */
    fun status(fen: String, verlauf: List<String> = emptyList()): Status {
        val b = brett(fen)
        val schach = b.isKingAttacked
        val keinZug = MoveGenerator.generateLegalMoves(b).isEmpty()
        val zustand = when {
            keinZug && schach -> Spielzustand.MATT
            keinZug -> Spielzustand.PATT
            zuWenigMaterial(b) -> Spielzustand.REMIS_MATERIAL
            b.halfMoveCounter >= 100 -> Spielzustand.REMIS_50_ZUEGE
            verlauf.size >= 2 && wiederholungen(b, verlauf) >= 3 -> Spielzustand.REMIS_WIEDERHOLUNG
            else -> Spielzustand.LAEUFT
        }
        return Status(zustand, schach, b.sideToMove)
    }

    private fun wiederholungen(b: Board, verlauf: List<String>): Int {
        // en passant zählt nur, wenn wirklich geschlagen werden kann
        val schluessel = b.getFen(false, true)
        return 1 + verlauf.count { brett(it).getFen(false, true) == schluessel }
    }

    /** K-K, K+Leichtfigur-K, oder nur Läufer auf gleicher Feldfarbe. (chesslib wertet auch KSS-K als Remis.) */
    private fun zuWenigMaterial(b: Board): Boolean {
        fun bb(vararg p: Piece) = p.fold(0L) { a, x -> a or b.getBitboard(x) }
        if (bb(Piece.WHITE_PAWN, Piece.BLACK_PAWN, Piece.WHITE_ROOK, Piece.BLACK_ROOK,
                Piece.WHITE_QUEEN, Piece.BLACK_QUEEN) != 0L) return false
        val springer = bb(Piece.WHITE_KNIGHT, Piece.BLACK_KNIGHT)
        val laeufer = bb(Piece.WHITE_BISHOP, Piece.BLACK_BISHOP)
        if ((springer or laeufer).countOneBits() <= 1) return true
        return springer == 0L && (laeufer and Bitboard.lightSquares == 0L || laeufer and Bitboard.darkSquares == 0L)
    }

    private fun istRochade(b: Board, zug: Move) =
        b.getPiece(zug.from).pieceType == PieceType.KING && abs(zug.from.file.ordinal - zug.to.file.ordinal) == 2

    private fun pruefeLegal(b: Board, zug: Move) =
        require(zug in MoveGenerator.generateLegalMoves(b)) { "Illegaler Zug $zug in ${b.fen}" }
}
