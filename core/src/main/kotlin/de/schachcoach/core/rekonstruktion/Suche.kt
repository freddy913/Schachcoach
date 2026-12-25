package de.schachcoach.core.rekonstruktion

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.CastleRight
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.game.GameContext
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import de.schachcoach.core.schach.Stellungsentwurf

private val FIGUREN: Array<Piece> = Piece.values().filter { it != Piece.NONE }.toTypedArray()

/** Bitboards je Figur, für schnellen Vergleich. */
internal class Ziel(platzierung: String) {
    val entwurf = Stellungsentwurf.vonFen(platzierung)!!
    val bb = LongArray(FIGUREN.size) { i ->
        entwurf.felder.entries.fold(0L) { a, (s, p) -> if (p == FIGUREN[i]) a or s.bitboard else a }
    }

    fun erreicht(b: Board) = FIGUREN.indices.all { bb[it] == b.getBitboard(FIGUREN[it]) }

    /**
     * Notwendige Bedingung: Lässt sich das Ziel in [rest] Halbzügen noch erreichen?
     * Jeder Zug besetzt höchstens ein Feld neu (Rochade zwei) und räumt höchstens eine eigene
     * Figur weg; Material und Bauernzahl wachsen nie.
     */
    fun erreichbar(b: Board, rest: Int): Boolean {
        for (seite in Side.values()) {
            val eigene = if (seite == b.sideToMove) (rest + 1) / 2 else rest / 2
            val rochade = if (eigene > 0 && b.getCastleRight(seite) != CastleRight.NONE) 1 else 0
            var fehlt = 0L
            var zuviel = 0L
            var zielZahl = 0
            var istZahl = 0
            for (i in FIGUREN.indices) {
                if (FIGUREN[i].pieceSide != seite) continue
                val ist = b.getBitboard(FIGUREN[i])
                fehlt = fehlt or (bb[i] and ist.inv())
                zuviel = zuviel or (ist and bb[i].inv())
                zielZahl += bb[i].countOneBits()
                istZahl += ist.countOneBits()
                // FIGUREN beginnt je Farbe mit dem Bauern
                if (FIGUREN[i].pieceType.name == "PAWN" && bb[i].countOneBits() > ist.countOneBits()) return false
            }
            val schlaege = rest - eigene
            if (zielZahl > istZahl || istZahl - zielZahl > schlaege) return false
            if (fehlt.countOneBits() > eigene + rochade) return false
            if (zuviel.countOneBits() > eigene + rochade + schlaege) return false
        }
        return true
    }
}

internal fun neuesBrett(fen: String) = Board(GameContext(), false).apply { loadFromFen(fen) }

/** Ein gefundener Weg: Ausgangszustand, Züge, Endzustand (jeweils volle FEN). */
internal data class Weg(val start: String, val zuege: List<Move>, val ende: String)

/** Alle Zugfolgen mit genau [tiefe] Halbzügen von [start] zum [ziel]. false = abgebrochen. */
internal fun suche(start: String, ziel: Ziel, tiefe: Int, abbruch: () -> Boolean, wege: MutableList<Weg>): Boolean {
    val b = neuesBrett(start)
    if (!ziel.erreichbar(b, tiefe)) return true
    val zuege = ArrayList<Move>(tiefe)
    var zaehler = 0
    fun tiefer(rest: Int): Boolean {
        if (rest == 0) {
            if (ziel.erreicht(b)) wege += Weg(start, zuege.toList(), b.fen)
            return true
        }
        for (z in MoveGenerator.generatePseudoLegalMoves(b)) {
            if ((zaehler++ and 255) == 0 && abbruch()) return false
            if (!b.doMove(z)) continue // illegal (eigener König im Schach)
            var weiter = true
            if (ziel.erreichbar(b, rest - 1)) {
                zuege.add(z)
                weiter = tiefer(rest - 1)
                zuege.removeAt(zuege.lastIndex)
            }
            b.undoMove()
            if (!weiter) return false
        }
        return true
    }
    return tiefer(tiefe)
}
