package de.schachcoach.ui.brett

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.schach.Stellungsentwurf
import kotlin.math.abs

/** Pfeil auf dem Brett. [nummer] wird an der Spitze angezeigt. */
data class Brettpfeil(val von: Square, val nach: Square, val art: PfeilArt, val nummer: Int? = null)

enum class PfeilArt { HAUPT, FOLGE, NEBEN, HINWEIS, ALTERNATIVE }

/** Feld zu Linie (0 = a) und Reihe (0 = 1). */
fun feldVon(linie: Int, reihe: Int): Square = Square.squareAt(reihe * 8 + linie)

val Square.linie: Int get() = ordinal % 8
val Square.reihe: Int get() = ordinal / 8

/** Spalte und Zeile auf dem Bildschirm (0/0 = oben links). */
fun Square.anzeige(gedreht: Boolean): Pair<Int, Int> =
    if (gedreht) 7 - linie to reihe else linie to 7 - reihe

fun feldAnzeige(spalte: Int, zeile: Int, gedreht: Boolean): Square =
    if (gedreht) feldVon(7 - spalte, zeile) else feldVon(spalte, 7 - zeile)

/** Figuren einer FEN oder reinen Platzierung; die Stellung muss nicht gültig sein. */
fun figurenAus(platzierung: String): Map<Square, Piece> =
    Stellungsentwurf.vonFen(platzierung.trim().substringBefore(' '))?.felder.orEmpty()

data class Bewegung(val von: Square, val nach: Square, val figur: Piece)

/**
 * Welche Figuren zwischen zwei Stellungen gezogen sind (Zug vorwärts oder zurück, auch Rochade,
 * en passant und Umwandlung). Bei größeren Unterschieden leer, dann wird nicht animiert.
 */
fun bewegungen(alt: Map<Square, Piece>, neu: Map<Square, Piece>): List<Bewegung> {
    val geaendert = Square.entries.filter { it != Square.NONE && alt[it] != neu[it] }
    if (geaendert.size > 4) return emptyList()
    val abgang = geaendert.filter { alt[it] != null }.toMutableList()
    val ergebnis = mutableListOf<Bewegung>()
    for (ziel in geaendert) {
        val figur = neu[ziel] ?: continue
        // gleiche Figur; sonst Umwandlung (oder deren Rücknahme) derselben Farbe
        val von = abgang.filter { alt[it] == figur }.minByOrNull { abstand(it, ziel) }
            ?: abgang.firstOrNull {
                val a = alt[it]!!
                a.pieceSide == figur.pieceSide && abstand(it, ziel) <= 2 && (istBauer(a) || istBauer(figur))
            }
            ?: continue
        abgang.remove(von)
        ergebnis += Bewegung(von, ziel, figur)
    }
    return if (ergebnis.size <= 2) ergebnis else emptyList()
}

private fun istBauer(p: Piece) = p == Piece.WHITE_PAWN || p == Piece.BLACK_PAWN

private fun abstand(a: Square, b: Square) = maxOf(abs(a.linie - b.linie), abs(a.reihe - b.reihe))
