package de.schachcoach.core.auswertung

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.feedback.*
import kotlin.math.roundToInt

/** Ein Halbzug der Hauptvariante: Stellung davor und Zug in UCI-Schreibweise. */
data class PartieZug(val fen: String, val zugUci: String)

enum class Nutzerfarbe {
    WEISS, SCHWARZ, BEIDE;
    fun umfasst(seite: Side) = this == BEIDE || (this == WEISS) == (seite == Side.WHITE)
}

/** Werte der Nutzerzüge einer Partie; die App speichert sie für den Fortschrittsvergleich. */
data class PartieKennzahlen(val genauigkeit: Double, val zuege: Int, val patzer: Int, val fehler: Int, val ungenauigkeiten: Int)

/** [index] ist die Position des Halbzugs in der Partie (ab 0). */
data class Wendepunkt(val index: Int, val bewertung: ZugBewertung, val vonNutzer: Boolean, val erklaerung: List<Aussage>)

enum class Schwerpunktart {
    MATT_VERPASST, MATT_ZUGELASSEN, GABELN, HAENGENDE_FIGUREN, CHANCEN, MATERIAL, KOENIG, EROEFFNUNG, RECHNEN
}

data class Schwerpunkt(val art: Schwerpunktart, val anzahl: Int, val problem: Aussage, val uebung: Aussage)

data class Auswertung(
    /** Ein Eintrag je Halbzug. Gegnerzüge enthalten keine Du-Begründungen. */
    val zuege: List<ZugBewertung>,
    val nutzerfarbe: Nutzerfarbe,
    val genauigkeitWeiss: Double?,
    val genauigkeitSchwarz: Double?,
    val anzahl: Map<Side, Map<Einstufung, Int>>,
    val wendepunkte: List<Wendepunkt>,
    val staerken: List<Aussage>,
    val schwerpunkte: List<Schwerpunkt>,
    /** Leer ohne frühere Partien. */
    val fortschritt: List<Aussage>,
    val kennzahlen: PartieKennzahlen?,
    val genauigkeitshinweis: Aussage,
) {
    /** Kurze teilbare Zusammenfassung. */
    fun zusammenfassung(quelle: Textquelle = DeutscheTexte): String {
        fun t(schluessel: String, vararg a: Pair<String, Int>) =
            quelle.text(Aussage(schluessel, a.associate { it.first to Argument.Zahl(it.second) }))
        return buildString {
            appendLine(t("zusammenfassung.titel"))
            genauigkeitWeiss?.let { appendLine(t("zusammenfassung.genauigkeit_weiss", "prozent" to it.roundToInt())) }
            genauigkeitSchwarz?.let { appendLine(t("zusammenfassung.genauigkeit_schwarz", "prozent" to it.roundToInt())) }
            kennzahlen?.let {
                appendLine(t("zusammenfassung.fehlerzahl", "patzer" to it.patzer, "fehler" to it.fehler, "ungenau" to it.ungenauigkeiten))
            }
            appendLine()
            appendLine(t("zusammenfassung.staerken"))
            staerken.forEach { appendLine("• " + quelle.text(it)) }
            appendLine()
            if (schwerpunkte.isEmpty()) appendLine(t("schwerpunkt.keine")) else {
                appendLine(t("zusammenfassung.schwerpunkte"))
                schwerpunkte.forEach { appendLine("• " + quelle.text(it.problem) + " " + quelle.text(it.uebung)) }
            }
            if (fortschritt.isNotEmpty()) {
                appendLine()
                appendLine(t("zusammenfassung.fortschritt"))
                fortschritt.forEach { appendLine("• " + quelle.text(it)) }
            }
            appendLine()
            append(quelle.text(genauigkeitshinweis))
        }
    }
}
