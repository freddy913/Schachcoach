package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.CastleRight
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import de.schachcoach.core.engine.intern.*

/** Vorzüge und Schwächen eines konkreten Zugs als Aussagen. */
object ZugMerkmale {

    /**
     * Belegbare Vorzüge. [praefix] ist `gut` (gespielter Zug) oder `idee` (Alternative, Hinweis).
     * [vorigerSchlag] ist Feld und Figur, die der Gegner unmittelbar zuvor geschlagen hat.
     */
    fun vorzuege(vorher: Board, z: Move, praefix: String = "gut", vorigerSchlag: Pair<Square, PieceType>? = null): List<Aussage> {
        val seite = vorher.sideToMove
        val nach = vorher.nach(z)
        if (nach.istMatt()) return listOf(aussage(if (praefix == "gut") "matt.gegeben" else "idee.matt_gegeben"))
        val liste = mutableListOf<Aussage>()
        val art = vorher.getPiece(z.from).pieceType
        val hier = Argument.Figur(z.promotion.pieceType ?: art, z.to)
        val zugNr = vorher.moveCounter
        val sicher = Merkmale.tauschwert(nach, z.to) == 0

        z.promotion.pieceType?.let {
            if (sicher) liste += aussage("$praefix.umwandlung", "figur" to Argument.Figur(it))
        }
        val opfer = Merkmale.geschlagen(vorher, z)
        if (opfer != null) {
            val netto = wert(opfer) - Merkmale.tauschwert(nach, z.to)
            val zurueck = vorigerSchlag?.takeIf { it.first == z.to }?.let { wert(it.second) } ?: 0
            val arg = "figur" to Argument.Figur(opfer, z.to)
            // Ein Wiedernehmen ist keine eigene taktische Leistung.
            if (zurueck == 0) { if (netto >= 1) liste += aussage("$praefix.schlag", arg) }
            else if (netto >= zurueck) liste += aussage("$praefix.zurueckschlagen", arg)
        }
        val ziele = Merkmale.gabelZiele(nach, z.to)
        if (ziele.isNotEmpty()) {
            liste += aussage("$praefix.gabel", "figur" to hier,
                "ziele" to Argument.Figuren(ziele.map { Argument.Figur(it.second, it.first) }))
        }
        if (sicher) {
            val alt = Merkmale.fesselungen(vorher, z.from).map { it.gefesselt }
            Merkmale.fesselungen(nach, z.to).firstOrNull { it.gefesselt !in alt }?.let {
                liste += aussage("$praefix.fesselung", "figur" to hier,
                    "ziel" to Argument.Figur(nach.getPiece(it.gefesselt).pieceType, it.gefesselt),
                    "hinter" to Argument.Figur(nach.getPiece(it.dahinter).pieceType, it.dahinter))
            }
        }
        if (Merkmale.istRochade(vorher, z)) liste += aussage("$praefix.rochade")

        // Gerettet: vorher hing etwas, jetzt hängt nichts mehr.
        if (opfer == null) {
            val bedroht = Merkmale.haengende(vorher, seite)?.firstOrNull()
            if (bedroht != null && Merkmale.haengende(nach, seite)?.isEmpty() == true) {
                val feld = if (bedroht.feld == z.from) z.to else bedroht.feld
                liste += aussage("$praefix.rettet", "figur" to Argument.Figur(bedroht.art, feld))
            }
        }
        if (zugNr <= 15 && sicher) {
            if (Merkmale.istLeichtfigurAufStart(art, z.from, seite) && liste.none { it.schluessel == "$praefix.rettet" }) {
                liste += aussage("$praefix.entwicklung", "figur" to Argument.Figur(art, z.to))
            }
            if (art == PieceType.PAWN && Merkmale.istZentrum(z.to) && opfer == null) {
                liste += aussage("$praefix.zentrum", "feld" to Argument.Feld(z.to))
            }
        }
        return liste
    }

    /** Belegbare Schwächen; [antwortPv] ist die Hauptvariante des Gegners nach dem Zug. */
    fun schwaechen(vorher: Board, z: Move, antwortPv: List<String>): List<Aussage> {
        val seite = vorher.sideToMove
        val nach = vorher.nach(z)
        val liste = mutableListOf<Aussage>()
        val art = vorher.getPiece(z.from).pieceType
        val opfer = Merkmale.geschlagen(vorher, z)

        val zuvor = Merkmale.haengende(vorher, seite)
        Merkmale.haengende(nach, seite).orEmpty().firstOrNull { it.gewinn > wert(opfer) }?.let { h ->
            val schluessel = when {
                h.feld == z.to -> if (h.gedeckt) "figur.zieht_schlagbar" else "figur.zieht_ungedeckt"
                zuvor == null -> "figur.schlagbar"
                zuvor.any { it.feld == h.feld } -> "figur.haengt_weiterhin"
                else -> "figur.entbloesst"
            }
            liste += aussage(schluessel, "figur" to Argument.Figur(h.art, h.feld))
        }

        antwortPv.firstOrNull()?.let { nach.zugVonUci(it) }?.let { antwort ->
            val danach = nach.nach(antwort)
            val ziele = Merkmale.gabelZiele(danach, antwort.to)
            if (ziele.isNotEmpty()) {
                liste += aussage("gabel.erlaubt", "zug" to zug(san(nach.fen, antwort)),
                    "figur" to Argument.Figur(danach.getPiece(antwort.to).pieceType, antwort.to),
                    "ziele" to Argument.Figuren(ziele.map { Argument.Figur(it.second, it.first) }))
            }
        }

        val alt = Merkmale.gefesselte(vorher, seite)
        Merkmale.gefesselte(nach, seite)
            .firstOrNull { it !in alt && wert(nach.getPiece(it).pieceType) >= 3 }
            ?.let { liste += aussage("fesselung.eigene", "figur" to Argument.Figur(nach.getPiece(it).pieceType, it)) }

        Merkmale.materialfolge(nach, antwortPv, seite, vorher.bilanz(seite))?.let { (diff, folge) ->
            if (diff <= -1) liste += aussage("material.verlust", "folge" to Argument.Zugfolge(folge), "n" to zahl(-diff))
        }

        val gegnerHatDame = vorher.figurenVon(seite.flip()).any { it.second == PieceType.QUEEN }
        val rechtVorher = vorher.getCastleRight(seite)
        val rechtNachher = nach.getCastleRight(seite)
        if (gegnerHatDame && rechtVorher != rechtNachher && !Merkmale.istRochade(vorher, z)) {
            liste += aussage(if (rechtNachher == CastleRight.NONE) "koenig.rochade_verloren" else "koenig.rochade_teilweise")
        }
        val k = vorher.getKingSquare(seite).ordinal
        val grund = if (seite == com.github.bhlangonijr.chesslib.Side.WHITE) 0 else 7
        val linie = z.from.ordinal % 8
        if (gegnerHatDame && art == PieceType.PAWN && k / 8 == grund && k % 8 !in 3..5 &&
            kotlin.math.abs(linie - k % 8) <= 1 && kotlin.math.abs(z.from.ordinal / 8 - grund) <= 2
        ) liste += aussage("koenig.schild")

        if (art == PieceType.QUEEN && vorher.moveCounter <= 8 && z.from.ordinal / 8 == grund && z.from.ordinal % 8 == 3 &&
            Merkmale.entwickelteLeichtfiguren(vorher, seite) < 2 && opfer == null
        ) liste += aussage("entwicklung.dame_frueh")
        return liste
    }
}
