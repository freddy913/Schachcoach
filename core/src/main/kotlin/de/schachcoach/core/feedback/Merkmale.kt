package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.CastleRight
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import de.schachcoach.core.engine.intern.*

data class Haengend(val feld: Square, val art: PieceType, val gewinn: Int, val gedeckt: Boolean)
data class Fesselung(val fesselnd: Square, val gefesselt: Square, val dahinter: Square)
data class Koenigssicherheit(val angegriffeneNachbarfelder: Int, val schildBauern: Int, val darfRochieren: Boolean)

/** Aus der Stellung berechnete Merkmale. Alle Funktionen lassen die übergebene Stellung unverändert. */
object Merkmale {
    private val ZENTRUM = listOf(Square.D4, Square.E4, Square.D5, Square.E5)

    private fun felder(bits: Long): List<Square> =
        (0..63).filter { bits ushr it and 1L != 0L }.map { Square.values()[it] }

    fun angreifer(b: Board, feld: Square, seite: Side): List<Square> = felder(b.squareAttackedBy(feld, seite))

    /** Figuren von [seite], die vom Gegner angegriffen werden. */
    fun angegriffene(b: Board, seite: Side): List<Square> =
        b.figurenVon(seite).map { it.first }.filter { angreifer(b, it, seite.flip()).isNotEmpty() }

    /** Figuren (ohne König), die keine eigene Figur deckt. */
    fun ungedeckte(b: Board, seite: Side): List<Square> =
        b.figurenVon(seite).filter { it.second != PieceType.KING }.map { it.first }
            .filter { angreifer(b, it, seite).isEmpty() }

    /** Dieselbe Stellung mit anderem Zugrecht; null, wenn das nicht legal wäre (Schach). */
    fun zugrechtGetauscht(b: Board): Board? {
        val t = b.fen.split(" ").toMutableList()
        t[1] = if (t[1] == "w") "b" else "w"
        t[3] = "-"
        return try { brett(t.joinToString(" ")) } catch (_: IllegalArgumentException) { null }
    }

    /**
     * Statischer Tausch auf [feld]: Materialgewinn der Seite am Zug, wenn sie dort bestmöglich
     * schlägt (oder verzichtet). Nutzt nur legale Züge, berücksichtigt also Fesselungen.
     */
    fun tauschwert(b: Board, feld: Square): Int {
        val opfer = b.figur(feld) ?: return 0
        var bester = 0
        val schlaege = b.legalMoves().filter { it.to == feld }.groupBy { it.from }.values
            .map { zuege -> zuege.maxBy { wert(it.promotion.pieceType) } }
        for (z in schlaege) {
            val umwandlung = z.promotion.pieceType?.let { wert(it) - 1 } ?: 0
            bester = maxOf(bester, wert(opfer.pieceType) + umwandlung - tauschwert(b.nach(z), feld))
        }
        return bester
    }

    /** Figuren von [seite], die der Gegner mit Materialgewinn schlagen könnte. Null, wenn nicht bestimmbar. */
    fun haengende(b: Board, seite: Side): List<Haengend>? {
        val pruefung = if (b.sideToMove != seite) b else zugrechtGetauscht(b) ?: return null
        return b.figurenVon(seite).filter { it.second != PieceType.KING }.mapNotNull { (feld, art) ->
            if (angreifer(b, feld, seite.flip()).isEmpty()) return@mapNotNull null
            val g = tauschwert(pruefung, feld)
            if (g > 0) Haengend(feld, art, g, angreifer(b, feld, seite).isNotEmpty()) else null
        }.sortedByDescending { it.gewinn }
    }

    /** Figuren von [seite], die absolut (vor dem eigenen König) gefesselt sind. */
    fun gefesselte(b: Board, seite: Side): List<Square> {
        val koenig = b.getKingSquare(seite)
        val gegner = seite.flip()
        val schonDa = b.squareAttackedBy(koenig, gegner)
        return b.figurenVon(seite).filter { it.second != PieceType.KING }.map { it.first }.filter { feld ->
            val ohne = b.bitboard and (1L shl feld.ordinal).inv()
            // Nur Langschrittler können durch das Entfernen neu auf den König wirken.
            felder(b.squareAttackedBy(koenig, gegner, ohne) and ohne and schonDa.inv()).any {
                b.getPiece(it).pieceType in listOf(PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)
            }
        }
    }

    /** Fesselungen, die die Figur auf [von] ausübt (vor König oder Dame). */
    fun fesselungen(b: Board, von: Square): List<Fesselung> {
        val f = b.figur(von) ?: return emptyList()
        val gerade = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        val schraeg = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        val richtungen = when (f.pieceType) {
            PieceType.ROOK -> gerade
            PieceType.BISHOP -> schraeg
            PieceType.QUEEN -> gerade + schraeg
            else -> return emptyList()
        }
        return richtungen.mapNotNull { (dx, dy) ->
            var x = von.ordinal % 8 + dx
            var y = von.ordinal / 8 + dy
            val getroffen = mutableListOf<Square>()
            while (x in 0..7 && y in 0..7 && getroffen.size < 2) {
                val s = Square.values()[y * 8 + x]
                if (b.figur(s) != null) getroffen += s
                x += dx
                y += dy
            }
            if (getroffen.size < 2) return@mapNotNull null
            val vorn = b.getPiece(getroffen[0])
            val hinten = b.getPiece(getroffen[1])
            val gegner = f.pieceSide.flip()
            val passt = vorn.pieceSide == gegner && hinten.pieceSide == gegner &&
                vorn.pieceType in listOf(PieceType.KNIGHT, PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN) &&
                (hinten.pieceType == PieceType.KING ||
                    (hinten.pieceType == PieceType.QUEEN && wert(vorn.pieceType) < 9 && wert(f.pieceType) < 9))
            // Eine Figur, die längs derselben Linie zurückschlagen kann, ist nicht sinnvoll gefesselt.
            val kannSchlagen = vorn.pieceType == PieceType.QUEEN && f.pieceType != PieceType.KNIGHT ||
                vorn.pieceType == f.pieceType
            if (passt && !kannSchlagen) Fesselung(von, getroffen[0], getroffen[1]) else null
        }
    }

    /**
     * „Fremdes Schach“: Der König der Gegenseite von [seite] steht im Schach, und nicht allein durch
     * die Figur auf [von] (Abzug, Doppelschach, Rochadeturm).
     */
    fun fremdesSchach(b: Board, von: Square, seite: Side): Boolean =
        angreifer(b, b.getKingSquare(seite.flip()), seite).any { it != von }

    /**
     * Ziele einer Gabel der Figur auf [von] (leer, wenn keine). Ziele sind König, wertvollere oder
     * ungedeckte Figuren ab Leichtfigur; die Gabelfigur selbst darf nicht mit Gewinn schlagbar sein.
     */
    fun gabelZiele(b: Board, von: Square): List<Pair<Square, PieceType>> {
        val f = b.figur(von) ?: return emptyList()
        val seite = f.pieceSide
        if (f.pieceType == PieceType.KING || von in gefesselte(b, seite) || fremdesSchach(b, von, seite)) return emptyList()
        val gegnerAmZug = if (b.sideToMove != seite) b else zugrechtGetauscht(b) ?: return emptyList()
        if (tauschwert(gegnerAmZug, von) > 0) return emptyList()
        val ziele = b.figurenVon(seite.flip()).filter { (feld, art) ->
            von in angreifer(b, feld, seite) &&
                (art == PieceType.KING || wert(art) > wert(f.pieceType) ||
                    (wert(art) >= 3 && angreifer(b, feld, seite.flip()).isEmpty()))
        }
        return if (ziele.size >= 2) ziele else emptyList()
    }

    /**
     * Materialveränderung für [seite] nach der Antwortfolge [pv] (ab [nach]), gemessen an [basis].
     * Gewertet wird nur bis zur letzten ruhigen Stelle innerhalb von 8 Halbzügen.
     */
    fun materialfolge(nach: Board, pv: List<String>, seite: Side, basis: Int): Pair<Int, List<String>>? {
        var b = nach
        val gespielt = mutableListOf<Move>()
        var ergebnis: Pair<Int, Int>? = null
        for (i in 0 until minOf(pv.size, 8)) {
            val z = b.zugVonUci(pv[i]) ?: break
            val schlug = b.figur(z.to) != null
            b = b.nach(z)
            gespielt += z
            val naechsterSchlaegt = pv.getOrNull(i + 1)?.let { u ->
                b.zugVonUci(u)?.let { b.figur(it.to) != null }
            }
            val ruhig = if (naechsterSchlaegt == null) !schlug || tauschwert(b, z.to) == 0 else !naechsterSchlaegt
            if (ruhig && !b.isKingAttacked) ergebnis = (b.bilanz(seite) - basis) to gespielt.size
        }
        val (diff, laenge) = ergebnis ?: return null
        var s = nach
        val sanListe = gespielt.take(laenge).map { z -> san(s.fen, z).also { s = s.nach(z) } }
        return diff to sanListe
    }

    fun koenigssicherheit(b: Board, seite: Side): Koenigssicherheit {
        val k = b.getKingSquare(seite)
        val x = k.ordinal % 8
        val y = k.ordinal / 8
        val vor = if (seite == Side.WHITE) 1 else -1
        var angegriffen = 0
        var schild = 0
        for (dx in -1..1) for (dy in -1..1) {
            val nx = x + dx
            val ny = y + dy
            if ((dx != 0 || dy != 0) && nx in 0..7 && ny in 0..7 &&
                b.squareAttackedBy(Square.values()[ny * 8 + nx], seite.flip()) != 0L
            ) angegriffen++
        }
        for (dx in -1..1) for (dy in 1..2) {
            val nx = x + dx
            val ny = y + dy * vor
            if (nx in 0..7 && ny in 0..7) {
                val p = b.figur(Square.values()[ny * 8 + nx])
                if (p?.pieceSide == seite && p.pieceType == PieceType.PAWN) schild++
            }
        }
        return Koenigssicherheit(angegriffen, schild, b.getCastleRight(seite) != CastleRight.NONE)
    }

    private fun grundreihe(seite: Side) = if (seite == Side.WHITE) 0 else 7

    fun istLeichtfigurAufStart(art: PieceType, feld: Square, seite: Side): Boolean =
        feld.ordinal / 8 == grundreihe(seite) &&
            (art == PieceType.KNIGHT && feld.ordinal % 8 in listOf(1, 6) ||
                art == PieceType.BISHOP && feld.ordinal % 8 in listOf(2, 5))

    fun entwickelteLeichtfiguren(b: Board, seite: Side): Int = b.figurenVon(seite).count { (f, art) ->
        (art == PieceType.KNIGHT || art == PieceType.BISHOP) && !istLeichtfigurAufStart(art, f, seite)
    }

    /** Zahl der Angriffe und Besetzungen der vier Zentrumsfelder. */
    fun zentrumskontrolle(b: Board, seite: Side): Int =
        ZENTRUM.sumOf { angreifer(b, it, seite).size + if (b.figur(it)?.pieceSide == seite) 1 else 0 }

    fun istZentrum(feld: Square): Boolean = feld in ZENTRUM

    fun istRochade(b: Board, z: Move): Boolean =
        b.getPiece(z.from).pieceType == PieceType.KING && kotlin.math.abs(z.from.ordinal % 8 - z.to.ordinal % 8) == 2

    /** Geschlagene Figurenart, auch en passant; null ohne Schlag. */
    fun geschlagen(b: Board, z: Move): PieceType? = b.figur(z.to)?.pieceType
        ?: PieceType.PAWN.takeIf { b.getPiece(z.from).pieceType == PieceType.PAWN && z.from.ordinal % 8 != z.to.ordinal % 8 }
}
