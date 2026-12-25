package de.schachcoach.core.auswertung

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.feedback.*
import kotlin.math.roundToInt

/** Reine Zusammenfassung bereits bewerteter Züge (ohne Engine). */
object Auswertungslogik {

    fun erstelle(zuege: List<ZugBewertung>, farbe: Nutzerfarbe, frueher: List<PartieKennzahlen> = emptyList()): Auswertung {
        val eigene = zuege.filter { farbe.umfasst(it.seite) }
        val kennzahlen = if (eigene.isEmpty()) null else PartieKennzahlen(
            genauigkeit = eigene.map { it.genauigkeit }.average(),
            zuege = eigene.size,
            patzer = eigene.count { it.einstufung == Einstufung.PATZER },
            fehler = eigene.count { it.einstufung == Einstufung.FEHLER },
            ungenauigkeiten = eigene.count { it.einstufung == Einstufung.UNGENAUIGKEIT },
        )
        fun genauigkeit(s: Side) = zuege.filter { it.seite == s }.map { it.genauigkeit }.takeIf { it.isNotEmpty() }?.average()

        return Auswertung(
            zuege = zuege.map { if (farbe.umfasst(it.seite)) it else alsGegnerzug(it) },
            nutzerfarbe = farbe,
            genauigkeitWeiss = genauigkeit(Side.WHITE),
            genauigkeitSchwarz = genauigkeit(Side.BLACK),
            anzahl = listOf(Side.WHITE, Side.BLACK).associateWith { s ->
                Einstufung.values().associateWith { e -> zuege.count { it.seite == s && it.einstufung == e } }
            },
            wendepunkte = wendepunkte(zuege, farbe),
            staerken = staerken(eigene),
            schwerpunkte = schwerpunkte(eigene),
            fortschritt = if (kennzahlen == null) emptyList() else fortschritt(kennzahlen, frueher),
            kennzahlen = kennzahlen,
            genauigkeitshinweis = Aussage("genauigkeit.eigene_berechnung"),
        )
    }

    private fun zahl(n: Int) = Argument.Zahl(n)
    private fun aussage(k: String, vararg a: Pair<String, Argument>) = Aussage(k, mapOf(*a))

    private fun alsGegnerzug(b: ZugBewertung) = b.copy(
        aussagen = listOf(aussage("gegner.zug", "zug" to Argument.Zug(b.san))),
        alternative = b.alternative?.copy(warum = emptyList()),
    )

    private fun wendepunkte(zuege: List<ZugBewertung>, farbe: Nutzerfarbe): List<Wendepunkt> =
        zuege.withIndex().filter { it.value.verlust >= 10 }
            .sortedByDescending { it.value.verlust }.take(3).sortedBy { it.index }
            .map { (i, b) ->
                val nutzer = farbe.umfasst(b.seite)
                val erklaerung = if (nutzer) b.aussagen + b.alternative?.warum.orEmpty() else listOf(
                    aussage("wendepunkt.gegner", "zugnr" to zahl(b.zugNummer), "zug" to Argument.Zug(b.san),
                        "vorher" to zahl((100 - b.gewinnVorher).roundToInt()),
                        "nachher" to zahl((100 - b.gewinnNachher).roundToInt()))
                )
                Wendepunkt(i, b, nutzer, erklaerung)
            }

    private val TAKTIK = setOf("gut.gabel", "gut.schlag", "gut.fesselung")

    private fun sauber(b: ZugBewertung) = b.einstufung <= Einstufung.GUT && b.mattVerpasst == null

    /** In entschiedener Stellung ist Lob nichts wert. */
    private fun offen(b: ZugBewertung) = b.gewinnVorher in 10.0..95.0

    /** Höchstens drei belegte Stärken, die aussagekräftigsten zuerst. */
    private fun staerken(eigene: List<ZugBewertung>): List<Aussage> {
        val liste = mutableListOf<Aussage>()
        fun mit(k: String, b: ZugBewertung) = aussage(k, "zugnr" to zahl(b.zugNummer), "zug" to Argument.Zug(b.san))

        eigene.firstOrNull { b -> b.aussagen.any { it.schluessel == "matt.gegeben" } }?.let { liste += mit("staerke.matt", it) }
        eigene.firstOrNull { b -> sauber(b) && b.taktischerGewinn && b.aussagen.any { it.schluessel in TAKTIK } }?.let { liste += mit("staerke.taktik", it) }

        // Je Seite getrennt, damit bei BEIDE nichts vermischt wird.
        val seiten = eigene.groupBy { it.seite }.values
        for (s in seiten) {
            val entwickelt = s.filter { it.zugNummer <= 10 && sauber(it) }
                .count { b -> b.aussagen.any { it.schluessel == "gut.entwicklung" } }
            if (entwickelt >= 3) { liste += aussage("staerke.entwicklung", "n" to zahl(entwickelt)); break }
        }
        eigene.firstOrNull { b -> b.zugNummer <= 12 && sauber(b) && b.aussagen.any { it.schluessel == "gut.rochade" } }
            ?.let { liste += aussage("staerke.rochade", "zugnr" to zahl(it.zugNummer)) }

        val serie = seiten.map { laengsteSerie(it) }.maxByOrNull { it.size }.orEmpty()
        val echte = serie.count { !it.einzigerZug }
        if (echte >= 6) {
            liste += aussage("staerke.serie", "n" to zahl(serie.size),
                "von" to zahl(serie.first().zugNummer), "bis" to zahl(serie.last().zugNummer))
        }
        if (eigene.size >= 15 && eigene.none { it.einstufung == Einstufung.PATZER || it.gewinnVorher < 10 }) {
            liste += aussage("staerke.keine_patzer")
        }
        val frei = eigene.filter { !it.einzigerZug && offen(it) }
        val beste = frei.count { it.einstufung == Einstufung.BESTER && it.mattVerpasst == null }
        if (frei.size >= 8 && beste * 2 >= frei.size) {
            liste += aussage("staerke.beste_zuege", "n" to zahl(beste), "gesamt" to zahl(frei.size))
        }
        for (s in seiten) {
            val anfang = s.take(8)
            if (anfang.size >= 6 && anfang.all { sauber(it) && offen(it) }) {
                liste += aussage("staerke.eroeffnung", "n" to zahl(anfang.size)); break
            }
        }
        if (liste.isEmpty()) {
            // Lieber ein späterer bester Zug als der erste Eröffnungszug.
            frei.lastOrNull { it.einstufung == Einstufung.BESTER && it.mattVerpasst == null }
                ?.let { liste += mit("staerke.einzelner_zug", it) }
        }
        return if (liste.isEmpty()) listOf(aussage("staerke.keine")) else liste.take(3)
    }

    private fun laengsteSerie(zuege: List<ZugBewertung>): List<ZugBewertung> {
        var beste = emptyList<ZugBewertung>()
        var aktuell = mutableListOf<ZugBewertung>()
        for (b in zuege) {
            if (sauber(b) && offen(b)) aktuell += b else aktuell = mutableListOf()
            if (aktuell.size > beste.size) beste = aktuell.toList()
        }
        return beste
    }

    /** Ordnet jedem Fehler genau eine Ursache zu (die erste zutreffende). */
    fun art(b: ZugBewertung): Schwerpunktart? {
        if (b.mattVerpasst != null) return Schwerpunktart.MATT_VERPASST
        if (b.einstufung < Einstufung.UNGENAUIGKEIT) return null
        val k = b.aussagen.map { it.schluessel }
        val idee = b.alternative?.warum.orEmpty().map { it.schluessel }
        return when {
            "matt.zugelassen" in k -> Schwerpunktart.MATT_ZUGELASSEN
            "gabel.erlaubt" in k -> Schwerpunktart.GABELN
            k.any { it.startsWith("figur.") } -> Schwerpunktart.HAENGENDE_FIGUREN
            idee.any { it in setOf("idee.gabel", "idee.schlag", "idee.fesselung") } -> Schwerpunktart.CHANCEN
            "material.verlust" in k -> Schwerpunktart.MATERIAL
            b.zugNummer <= 10 && ("entwicklung.dame_frueh" in k ||
                !b.entwickeltOderZentrum &&
                idee.any { it in setOf("idee.entwicklung", "idee.rochade", "idee.zentrum") }) -> Schwerpunktart.EROEFFNUNG
            k.any { it.startsWith("koenig.") } -> Schwerpunktart.KOENIG
            b.einstufung >= Einstufung.FEHLER -> Schwerpunktart.RECHNEN
            else -> null
        }
    }

    private fun schwerpunkte(eigene: List<ZugBewertung>): List<Schwerpunkt> =
        eigene.mapNotNull { b -> art(b)?.let { it to b } }.groupBy({ it.first }, { it.second }).entries
            // Gewicht: Summe der Verluste; ein verpasstes Matt zählt mindestens wie ein Fehler.
            .sortedByDescending { e -> e.value.sumOf { maxOf(it.verlust, if (it.mattVerpasst != null) 10.0 else 0.0) } }
            .take(3)
            .map { (art, liste) ->
                val name = art.name.lowercase()
                Schwerpunkt(art, liste.size, aussage("schwerpunkt.$name", "n" to zahl(liste.size)), aussage("uebung.$name"))
            }

    private fun fortschritt(jetzt: PartieKennzahlen, frueher: List<PartieKennzahlen>): List<Aussage> {
        val alt = frueher.filter { it.zuege > 0 }
        if (alt.isEmpty()) return emptyList()
        val schnitt = alt.map { it.genauigkeit }.average()
        val diff = jetzt.genauigkeit - schnitt
        val schluessel = when {
            diff > 2 -> "fortschritt.genauigkeit_besser"
            diff < -2 -> "fortschritt.genauigkeit_schlechter"
            else -> "fortschritt.genauigkeit_gleich"
        }
        val liste = mutableListOf(aussage(schluessel, "jetzt" to zahl(jetzt.genauigkeit.roundToInt()),
            "frueher" to zahl(schnitt.roundToInt()), "n" to zahl(alt.size)))
        // Patzer je 20 Züge, damit lange und kurze Partien vergleichbar sind.
        val patzerAlt = alt.sumOf { it.patzer } * 20.0 / alt.sumOf { it.zuege }
        val patzerJetzt = jetzt.patzer * 20.0 / jetzt.zuege
        if (patzerJetzt <= patzerAlt - 0.5) liste += aussage("fortschritt.patzer_weniger")
        if (patzerJetzt >= patzerAlt + 0.5) liste += aussage("fortschritt.patzer_mehr")
        return liste
    }
}
