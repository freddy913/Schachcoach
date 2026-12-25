package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.engine.intern.*
import kotlin.math.abs
import kotlin.math.roundToInt

/** Bessere Alternative (für den Pfeil) mit Begründung. */
data class Alternative(val zugUci: String, val san: String, val warum: List<Aussage>)

data class ZugBewertung(
    val fenVor: String,
    val zugUci: String,
    val san: String,
    val seite: Side,
    val zugNummer: Int,
    val einstufung: Einstufung,
    val verlust: Double,
    val gewinnVorher: Double,
    val gewinnNachher: Double,
    val genauigkeit: Double,
    /** Beide Wertungen aus Sicht der ziehenden Seite; [wertungNachher] ist null, wenn der Zug mattsetzt. */
    val wertungVorher: Wertung,
    val wertungNachher: Wertung?,
    val aussagen: List<Aussage>,
    val alternative: Alternative?,
    /** Distanz des verpassten erzwungenen Matts. */
    val mattVerpasst: Int?,
    val einzigerZug: Boolean,
    /** Bester Zug mit klarem Vorsprung, kein Wiedernehmen, mit Materialgewinn in der Engine-Folge. */
    val taktischerGewinn: Boolean = false,
    /** Der Zug entwickelt eine Leichtfigur, rochiert oder besetzt d4, e4, d5 oder e5. */
    val entwickeltOderZentrum: Boolean = false,
)

object ZugBewerter {

    /**
     * @param vor Analyse der Stellung vor dem Zug
     * @param nach Analyse der Stellung nach dem Zug; darf null sein, wenn die Partie damit endet
     * @param vorigerSchlag Feld und Art der Figur, die der Gegner direkt zuvor geschlagen hat
     */
    fun bewerte(
        fenVor: String,
        zugUci: String,
        vor: Suchergebnis,
        nach: Suchergebnis?,
        vorigerSchlag: Pair<Square, PieceType>? = null,
    ): ZugBewertung {
        val b = brett(fenVor)
        val z = requireNotNull(b.zugVonUci(zugUci)) { "Illegaler Zug $zugUci in $fenVor" }
        val danach = b.nach(z)
        val erste = requireNotNull(vor.varianten.firstOrNull()) { "Analyse ohne Variante für $fenVor" }
        val besterUci = erste.zuegeUci.first()

        val matt = danach.istMatt()
        val remis = !matt && (danach.istPatt() || danach.isInsufficientMaterial)
        val antwort = nach?.varianten?.firstOrNull()
        val wNach: Wertung? = when {
            matt -> null
            remis -> Wertung.Cp(0)
            else -> umgekehrt(requireNotNull(antwort) { "Analyse nach $zugUci fehlt" }.wertung)
        }
        val gVor = Bewertung.gewinnProzent(erste.wertung)
        val gNach = wNach?.let { Bewertung.gewinnProzent(it) } ?: 100.0
        // Der erste Engine-Zug (und ein Mattzug) hat per Definition keinen Verlust.
        val istBester = matt || z.uci() == besterUci
        val verlust = if (istBester) 0.0 else Bewertung.verlust(gVor, gNach)
        val einstufung = Bewertung.einstufung(verlust, istBester)

        val mattVor = (erste.wertung as? Wertung.Matt)?.in_
        val mattNach = (wNach as? Wertung.Matt)?.in_
        // Führt die Voranalyse den gespielten Zug selbst als Matt, ist es nicht verpasst.
        val eigenesMatt = vor.varianten.firstOrNull { it.zuegeUci.first() == z.uci() }
            ?.let { (it.wertung as? Wertung.Matt)?.in_ }?.takeIf { it > 0 }
        val verpasst = mattVor?.takeIf {
            it > 0 && !istBester && eigenesMatt == null && !(mattNach != null && mattNach > 0)
        }
        // Um wie viele Züge das Matt später kommt als beim besten Zug.
        val spaeter = if (istBester || mattVor == null || mattVor <= 0) null
        else eigenesMatt?.let { it - mattVor } ?: mattNach?.takeIf { it > 0 }?.let { it - (mattVor - 1) }

        val aussagen = mutableListOf<Aussage>()
        val besterZug = b.zugVonUci(besterUci)
        val besterSan = besterZug?.let { san(b.fen, it) }
        if (verpasst != null && besterSan != null) {
            aussagen += aussage("matt.verpasst", "n" to zahl(verpasst), "zug" to zug(besterSan))
            if (gNach >= 75 && !remis) aussagen += aussage("matt.trotzdem_gewonnen")
        }
        if (mattNach != null && mattNach > 0) {
            aussagen += aussage("matt.eingeleitet", "n" to zahl(mattNach))
        }
        // Ein Zug Unterschied ist Suchrauschen.
        val laenger = spaeter != null && spaeter >= 2 && besterSan != null
        if (laenger) aussagen += aussage("matt.laenger", "d" to zahl(spaeter!!), "zug" to zug(besterSan!!))
        if (mattNach != null && mattNach < 0) {
            aussagen += if (mattVor != null && mattVor < 0) aussage("matt.unvermeidbar")
            else aussage("matt.zugelassen", "n" to zahl(abs(mattNach)))
        }
        if (danach.istPatt() && gVor > 60) aussagen += aussage("patt.gegeben")

        if (matt || einstufung <= Einstufung.GUT) {
            if (!remis) aussagen += ZugMerkmale.vorzuege(b, z, "gut", vorigerSchlag)
        } else {
            aussagen += ZugMerkmale.schwaechen(b, z, antwort?.zuegeUci.orEmpty())
        }

        val mattHinweis = verpasst != null || laenger
        val alternative = if (besterZug == null || besterSan == null || besterUci == z.uci() ||
            (einstufung == Einstufung.BESTER && !mattHinweis)
        ) null else {
            val warum = mutableListOf<Aussage>()
            val setztMatt = b.nach(besterZug).istMatt()
            if (mattHinweis) {
                warum += if (setztMatt) aussage("idee.matt_gegeben") else aussage("idee.matt", "n" to zahl(mattVor!!))
            } else {
                warum += if (einstufung >= Einstufung.UNGENAUIGKEIT) {
                    aussage("alternative.besser", "zug" to zug(besterSan),
                        "prozent" to zahl(gVor.roundToInt()), "gespielt" to zahl(gNach.roundToInt()))
                } else aussage("alternative.etwas_besser", "zug" to zug(besterSan))
                if (mattVor != null && mattVor > 0 && !setztMatt) warum += aussage("idee.matt", "n" to zahl(mattVor))
                warum += ZugMerkmale.vorzuege(b, besterZug, "idee", vorigerSchlag)
                if (!setztMatt && !b.nach(besterZug).isKingAttacked &&
                    aussagen.any { it.schluessel.startsWith("figur.") } &&
                    Merkmale.haengende(b.nach(besterZug), b.sideToMove)?.isEmpty() == true
                ) warum += aussage("alternative.sicher", "zug" to zug(besterSan))
            }
            Alternative(besterUci, besterSan, warum)
        }

        val zweite = vor.varianten.getOrNull(1)
        val wiedernehmen = vorigerSchlag?.first == z.to && Merkmale.geschlagen(b, z) != null
        val taktischerGewinn = z.uci() == besterUci && !wiedernehmen && zweite != null &&
            gVor - Bewertung.gewinnProzent(zweite.wertung) >= 10 &&
            (Merkmale.materialfolge(danach, antwort?.zuegeUci.orEmpty(), b.sideToMove, b.bilanz(b.sideToMove))
                ?.first ?: 0) >= 2

        val art = b.getPiece(z.from).pieceType
        val entwickeltOderZentrum = Merkmale.istLeichtfigurAufStart(art, z.from, b.sideToMove) ||
            Merkmale.istRochade(b, z) || Merkmale.istZentrum(z.to)

        return ZugBewertung(
            fenVor = fenVor, zugUci = z.uci(), san = san(b.fen, z), seite = b.sideToMove, zugNummer = b.moveCounter,
            einstufung = einstufung, verlust = verlust, gewinnVorher = gVor, gewinnNachher = gNach,
            genauigkeit = Bewertung.genauigkeit(verlust), wertungVorher = erste.wertung, wertungNachher = wNach,
            aussagen = aussagen, alternative = alternative, mattVerpasst = verpasst,
            einzigerZug = b.legalMoves().size == 1,
            taktischerGewinn = taktischerGewinn,
            entwickeltOderZentrum = entwickeltOderZentrum,
        )
    }

    private fun umgekehrt(w: Wertung): Wertung = when (w) {
        is Wertung.Cp -> Wertung.Cp(-w.cp)
        is Wertung.Matt -> Wertung.Matt(-w.in_)
    }

    /** Feld und Art der beim Zug [uci] geschlagenen Figur, oder null. */
    fun schlag(fenVor: String, uci: String): Pair<Square, PieceType>? {
        val b: Board = brett(fenVor)
        val z = b.zugVonUci(uci) ?: return null
        return Merkmale.geschlagen(b, z)?.let { z.to to it }
    }
}
