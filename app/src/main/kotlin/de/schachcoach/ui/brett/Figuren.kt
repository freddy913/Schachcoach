package de.schachcoach.ui.brett

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.github.bhlangonijr.chesslib.Piece
import de.schachcoach.R

@DrawableRes
fun figurBild(p: Piece): Int = when (p) {
    Piece.WHITE_PAWN -> R.drawable.figur_wp
    Piece.WHITE_KNIGHT -> R.drawable.figur_wn
    Piece.WHITE_BISHOP -> R.drawable.figur_wb
    Piece.WHITE_ROOK -> R.drawable.figur_wr
    Piece.WHITE_QUEEN -> R.drawable.figur_wq
    Piece.WHITE_KING -> R.drawable.figur_wk
    Piece.BLACK_PAWN -> R.drawable.figur_bp
    Piece.BLACK_KNIGHT -> R.drawable.figur_bn
    Piece.BLACK_BISHOP -> R.drawable.figur_bb
    Piece.BLACK_ROOK -> R.drawable.figur_br
    Piece.BLACK_QUEEN -> R.drawable.figur_bq
    Piece.BLACK_KING -> R.drawable.figur_bk
    Piece.NONE -> error("keine Figur")
}

@StringRes
fun figurName(p: Piece): Int = when (p) {
    Piece.WHITE_PAWN -> R.string.figur_wp
    Piece.WHITE_KNIGHT -> R.string.figur_wn
    Piece.WHITE_BISHOP -> R.string.figur_wb
    Piece.WHITE_ROOK -> R.string.figur_wr
    Piece.WHITE_QUEEN -> R.string.figur_wq
    Piece.WHITE_KING -> R.string.figur_wk
    Piece.BLACK_PAWN -> R.string.figur_bp
    Piece.BLACK_KNIGHT -> R.string.figur_bn
    Piece.BLACK_BISHOP -> R.string.figur_bb
    Piece.BLACK_ROOK -> R.string.figur_br
    Piece.BLACK_QUEEN -> R.string.figur_bq
    Piece.BLACK_KING -> R.string.figur_bk
    Piece.NONE -> R.string.feld_leer
}
