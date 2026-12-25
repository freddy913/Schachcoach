package de.schachcoach.core.schach

import com.github.bhlangonijr.chesslib.File
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Rank
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square

enum class Rochade(val fen: Char, val koenig: Piece, val koenigsfeld: Square, val turm: Piece, val turmfeld: Square) {
    WEISS_KURZ('K', Piece.WHITE_KING, Square.E1, Piece.WHITE_ROOK, Square.H1),
    WEISS_LANG('Q', Piece.WHITE_KING, Square.E1, Piece.WHITE_ROOK, Square.A1),
    SCHWARZ_KURZ('k', Piece.BLACK_KING, Square.E8, Piece.BLACK_ROOK, Square.H8),
    SCHWARZ_LANG('q', Piece.BLACK_KING, Square.E8, Piece.BLACK_ROOK, Square.A8)
}

/**
 * Unveränderlicher Editor-Zustand; darf (noch) regelwidrig sein. Änderungen an Figuren
 * streichen unmöglich gewordene Rochaderechte und en passant, fügen aber keine hinzu.
 */
data class Stellungsentwurf(
    val felder: Map<Square, Piece> = emptyMap(),
    val amZug: Side = Side.WHITE,
    val rochade: Set<Rochade> = emptySet(),
    val enPassant: Square? = null
) {
    fun setze(feld: Square, figur: Piece): Stellungsentwurf =
        if (figur == Piece.NONE) entferne(feld) else copy(felder = felder + (feld to figur)).bereinigt()

    fun entferne(feld: Square): Stellungsentwurf = copy(felder = felder - feld).bereinigt()

    fun mitZugrecht(seite: Side): Stellungsentwurf = copy(amZug = seite).bereinigt()

    /** Ein unmögliches Recht wird nicht gesetzt. */
    fun mitRochade(recht: Rochade, an: Boolean): Stellungsentwurf = copy(
        rochade = if (an && recht in moeglicheRochaden()) rochade + recht else if (an) rochade else rochade - recht
    )

    fun mitEnPassant(feld: Square?): Stellungsentwurf =
        if (feld == null || enPassantPlausibel(feld)) copy(enPassant = feld) else this

    fun moeglicheRochaden(): Set<Rochade> =
        Rochade.values().filter { felder[it.koenigsfeld] == it.koenig && felder[it.turmfeld] == it.turm }.toSet()

    /** Nimmt alle Rechte an, bei denen König und Turm auf den Ausgangsfeldern stehen. */
    fun rochadeAusGrundstellung(): Stellungsentwurf = copy(rochade = moeglicheRochaden())

    /** En-passant-Felder, bei denen auch ein Bauer schlagen könnte (zur Auswahl im Editor). */
    fun moeglicheEnPassant(): List<Square> {
        val eigener = if (amZug == Side.WHITE) Piece.WHITE_PAWN else Piece.BLACK_PAWN
        val reihe = if (amZug == Side.WHITE) 4 else 3
        return (0..7).map { feld(it, if (amZug == Side.WHITE) 5 else 2) }.filter { ep ->
            enPassantPlausibel(ep) && listOf(-1, 1).any { d ->
                val l = ep.file.ordinal + d
                l in 0..7 && felder[feld(l, reihe)] == eigener
            }
        }
    }

    /** Feld passt zu einem Doppelschritt des Gegners im letzten Zug. */
    internal fun enPassantPlausibel(ep: Square): Boolean {
        val weiss = amZug == Side.WHITE
        if (ep == Square.NONE || ep.rank.ordinal != if (weiss) 5 else 2) return false
        val l = ep.file.ordinal
        return felder[ep] == null && felder[feld(l, if (weiss) 6 else 1)] == null &&
            felder[feld(l, if (weiss) 4 else 3)] == if (weiss) Piece.BLACK_PAWN else Piece.WHITE_PAWN
    }

    private fun bereinigt() = copy(
        rochade = rochade.intersect(moeglicheRochaden()),
        enPassant = enPassant?.takeIf { enPassantPlausibel(it) }
    )

    /** Nur die Figurenstellung (erstes FEN-Feld). */
    fun platzierung(): String = (7 downTo 0).joinToString("/") { r ->
        val sb = StringBuilder()
        var frei = 0
        for (l in 0..7) {
            val p = felder[feld(l, r)]
            if (p == null) frei++ else {
                if (frei > 0) sb.append(frei)
                frei = 0
                sb.append(p.fenSymbol)
            }
        }
        if (frei > 0) sb.append(frei)
        sb.toString()
    }

    fun toFen(halbzuege: Int = 0, zugnummer: Int = 1): String {
        val r = Rochade.values().filter { it in rochade }.joinToString("") { it.fen.toString() }.ifEmpty { "-" }
        val w = if (amZug == Side.WHITE) "w" else "b"
        val ep = enPassant?.name?.lowercase() ?: "-"
        return "${platzierung()} $w $r $ep $halbzuege $zugnummer"
    }

    fun pruefe(): FenErgebnis {
        val f = FenPruefer.fehler(this)
        return if (f.isEmpty()) FenErgebnis.Ok(toFen()) else FenErgebnis.Fehler(f)
    }

    companion object {
        private fun feld(linie: Int, reihe: Int) = Square.encode(Rank.allRanks[reihe], File.allFiles[linie])

        fun leer() = Stellungsentwurf()

        fun grundstellung() = vonFen(GRUNDSTELLUNG_FEN)!!

        /** Liest eine FEN nur syntaktisch; null bei Syntaxfehler. Auch ein reines Platzierungsfeld ist erlaubt. */
        fun vonFen(text: String): Stellungsentwurf? {
            val t = text.trim().split(Regex("\\s+"))
            if (t.size > 6) return null
            val reihen = t[0].split("/")
            if (reihen.size != 8) return null
            val felder = LinkedHashMap<Square, Piece>()
            for ((i, reihe) in reihen.withIndex()) {
                var l = 0
                var zifferDavor = false
                for (c in reihe) {
                    if (c in '1'..'8') {
                        if (zifferDavor) return null
                        l += c - '0'
                        zifferDavor = true
                    } else {
                        if (c !in "PNBRQKpnbrqk" || l > 7) return null
                        felder[feld(l++, 7 - i)] = Piece.fromFenSymbol(c.toString())
                        zifferDavor = false
                    }
                }
                if (l != 8) return null
            }
            val seite = when (t.getOrElse(1) { "w" }) { "w" -> Side.WHITE; "b" -> Side.BLACK; else -> return null }
            val r = t.getOrElse(2) { "-" }
            if (r != "-" && (r.any { it !in "KQkq" } || r.toSet().size != r.length)) return null
            val ep = t.getOrElse(3) { "-" }
            if (ep != "-" && !ep.matches(Regex("[a-h][36]"))) return null
            if (t.drop(4).any { (it.toIntOrNull() ?: -1) < 0 }) return null
            return Stellungsentwurf(
                felder, seite,
                Rochade.values().filter { it.fen in r }.toSet(),
                if (ep == "-") null else FenPruefer.feld(ep)
            )
        }
    }
}
