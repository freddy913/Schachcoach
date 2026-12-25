package de.schachcoach.core.schach

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.game.GameContext
import com.github.bhlangonijr.chesslib.move.MoveGenerator

enum class StellungsFehler {
    SYNTAX, WEISSER_KOENIG_FEHLT, SCHWARZER_KOENIG_FEHLT, ZU_VIELE_KOENIGE, BAUER_AUF_GRUNDREIHE,
    ZU_VIELE_FIGUREN, GEGNER_STEHT_IM_SCHACH, ROCHADE_UNMOEGLICH, EN_PASSANT_UNMOEGLICH, SPIEL_BEENDET
}

sealed interface FenErgebnis {
    data class Ok(val fen: String) : FenErgebnis
    data class Fehler(val gruende: List<StellungsFehler>) : FenErgebnis
}

const val GRUNDSTELLUNG_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** chesslib-Brett zu einer bereits geprüften FEN. */
internal fun brett(fen: String): Board = Board(GameContext(), false).apply { loadFromFen(fen) }

/**
 * Prüft FEN-Text. Fehlende Felder ab dem dritten werden mit "-", "-", 0, 1 ergänzt.
 * Ungeprüfte Rochaderechte dürfen nie in chesslib gelangen (sonst schaltet es auf Chess960 um).
 */
object FenPruefer {

    fun pruefe(text: String): FenErgebnis {
        val entwurf = Stellungsentwurf.vonFen(text) ?: return FenErgebnis.Fehler(listOf(StellungsFehler.SYNTAX))
        val teile = text.trim().split(Regex("\\s+"))
        val halb = teile.getOrNull(4)?.toInt() ?: 0
        val voll = maxOf(1, teile.getOrNull(5)?.toInt() ?: 1)
        val fehler = fehler(entwurf)
        return if (fehler.isEmpty()) FenErgebnis.Ok(entwurf.toFen(halb, voll)) else FenErgebnis.Fehler(fehler)
    }

    /** Alle Regelverstöße eines Entwurfs; leer = analysierbar. */
    internal fun fehler(e: Stellungsentwurf): List<StellungsFehler> {
        val f = mutableListOf<StellungsFehler>()
        val werte = e.felder.values
        val wk = werte.count { it == Piece.WHITE_KING }
        val sk = werte.count { it == Piece.BLACK_KING }
        if (wk == 0) f += StellungsFehler.WEISSER_KOENIG_FEHLT
        if (sk == 0) f += StellungsFehler.SCHWARZER_KOENIG_FEHLT
        if (wk > 1 || sk > 1) f += StellungsFehler.ZU_VIELE_KOENIGE
        if (e.felder.any { (s, p) -> p.pieceType == PieceType.PAWN && (s.rank.ordinal == 0 || s.rank.ordinal == 7) })
            f += StellungsFehler.BAUER_AUF_GRUNDREIHE
        if (Side.values().any { zuViele(werte.filter { p -> p.pieceSide == it }) }) f += StellungsFehler.ZU_VIELE_FIGUREN
        if (!e.rochade.all { it in e.moeglicheRochaden() }) f += StellungsFehler.ROCHADE_UNMOEGLICH
        if (e.enPassant != null && !e.enPassantPlausibel(e.enPassant)) f += StellungsFehler.EN_PASSANT_UNMOEGLICH

        // Schach- und Endeprüfung brauchen genau je einen König
        if (wk == 1 && sk == 1) {
            val ohneRechte = e.copy(rochade = emptySet(), enPassant = null)
            val gegner = brett(ohneRechte.copy(amZug = e.amZug.flip()).toFen())
            if (gegner.isKingAttacked) f += StellungsFehler.GEGNER_STEHT_IM_SCHACH
            else if (f.isEmpty() && MoveGenerator.generateLegalMoves(brett(e.toFen())).isEmpty())
                f += StellungsFehler.SPIEL_BEENDET
        }
        return f
    }

    /** Mehr Figuren als durch Umwandlung erklärbar. */
    private fun zuViele(figuren: List<Piece>): Boolean {
        fun n(t: PieceType) = figuren.count { it.pieceType == t }
        val bauern = n(PieceType.PAWN)
        val umgewandelt = maxOf(0, n(PieceType.QUEEN) - 1) + maxOf(0, n(PieceType.ROOK) - 2) +
            maxOf(0, n(PieceType.BISHOP) - 2) + maxOf(0, n(PieceType.KNIGHT) - 2)
        return figuren.size > 16 || bauern > 8 || umgewandelt > 8 - minOf(bauern, 8)
    }

    internal fun feld(name: String): Square = Square.valueOf(name.uppercase())
}
