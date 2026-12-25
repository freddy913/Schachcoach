package de.schachcoach.core.rekonstruktion

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.schach.Stellungsentwurf
import de.schachcoach.core.schach.Zuege
import de.schachcoach.core.schach.Zugbaum

data class Optionen(
    /** false = die Reihenfolge der Bilderliste gilt (manuelle Korrektur). */
    val sortieren: Boolean = true,
    /** Vom Nutzer gewählte Zugfolgen (UCI) je Übergang. */
    val auswahl: Map<Paar, List<String>> = emptyMap(),
    val maxHalbzuege: Int = 3,
    val maxKandidaten: Int = 40
)

/** Baut aus Stellungsbildern eine Partie. Blockierend; [abbruch] wird regelmäßig abgefragt. */
object Rekonstrukteur {

    fun rekonstruiere(
        bilder: List<Bild>,
        optionen: Optionen = Optionen(),
        abbruch: () -> Boolean = { false }
    ): Ergebnis {
        val verworfen = mutableListOf<Int>()
        val gelesen = bilder.mapNotNull { bild ->
            // Platzierung normieren, auch wenn eine volle FEN übergeben wurde
            val platz = Stellungsentwurf.vonFen(bild.platzierung)?.platzierung()
            val s = platz?.let { Stellung(it, listOf(bild.id), bild.amZug) }
            if (s == null || moeglicheZustaende(s).isEmpty()) {
                verworfen += bild.id
                null
            } else s
        }
        val stellungen = reihenfolge(gelesen, optionen, abbruch)
        val ergebnis = baue(stellungen, optionen, abbruch)

        val eingabe = gelesen.flatMap { it.bildIds }
        val platz = eingabe.withIndex().associate { it.value to it.index }
        return ergebnis.copy(
            verworfen = verworfen,
            umsortiert = ergebnis.reihenfolge != eingabe,
            wiederholungZusammengefasst = stellungen.any { s ->
                s.bildIds.map { platz.getValue(it) }.zipWithNext().any { (a, b) -> b != a + 1 }
            }
        )
    }

    /**
     * Die Eingabe hat Vorrang: Sortiert wird nur, wenn sie nicht vollständig ist und das Sortieren
     * weniger offene Übergänge ergibt. Ausnahme: Die Grundstellung liegt nicht vorn.
     * Nutzerwahlen bleiben hier außen vor, damit eine Bestätigung die Reihenfolge nicht kippt.
     */
    private fun reihenfolge(gelesen: List<Stellung>, optionen: Optionen, abbruch: () -> Boolean): List<Stellung> {
        val eingabe = zusammenfassen(gelesen, nurNachbarn = true)
        if (!optionen.sortieren || eingabe.size < 2) return eingabe
        val ohneWahl = optionen.copy(auswahl = emptyMap())
        val grund = Stellungsentwurf.grundstellung().platzierung()
        val grundSpaeter = eingabe.first().platzierung != grund && eingabe.any { it.platzierung == grund }

        val wieEingegeben = if (grundSpaeter) null else baue(eingabe, ohneWahl, abbruch)
        if (wieEingegeben?.vollstaendig == true) return eingabe
        val sortiert = Sortierung.sortiere(zusammenfassen(gelesen, nurNachbarn = false), abbruch)
        if (wieEingegeben == null) return sortiert
        val neu = baue(sortiert, ohneWahl, abbruch)
        val (luecken, offen) = offene(neu)
        val (alteLuecken, alteOffen) = offene(wieEingegeben)
        return if (luecken < alteLuecken || (luecken == alteLuecken && offen < alteOffen)) sortiert else eingabe
    }

    /** (Lücken, nicht klare Übergänge) */
    private fun offene(e: Ergebnis) =
        e.uebergaenge.count { it is Uebergang.Luecke } to e.uebergaenge.count { it !is Uebergang.Klar }

    /** Rekonstruiert die Übergänge in genau dieser Reihenfolge. */
    private fun baue(stellungen: List<Stellung>, optionen: Optionen, abbruch: () -> Boolean): Ergebnis {
        if (stellungen.isEmpty())
            return Ergebnis(emptyList(), emptyList(), emptyList(), emptyList(), optionen.auswahl.keys.toList())

        // Vorwärts: Einzelzüge aus allen noch möglichen Zuständen, sonst alle längeren Folgen
        val wege = ArrayList<List<Weg>>()
        val abgebrochen = BooleanArray(stellungen.size - 1)
        var zustaende = moeglicheZustaende(stellungen[0])
        for (i in 0 until stellungen.size - 1) {
            val naechste = stellungen[i + 1]
            val ziel = Ziel(naechste.platzierung)
            fun tiefe(t: Int): List<Weg> {
                val liste = mutableListOf<Weg>()
                for (z in zustaende) {
                    if (abgebrochen[i] || !suche(z, ziel, t, abbruch, liste)) {
                        abgebrochen[i] = true
                        return emptyList()
                    }
                }
                // ein bekanntes Zugrecht im Zielbild schränkt ein
                return liste.filter {
                    naechste.amZug == null || it.ende.split(' ')[1] == if (naechste.amZug == Side.WHITE) "w" else "b"
                }
            }
            var gefunden = tiefe(1)
            // zwei und drei Halbzüge können dieselbe Stellung ergeben: beide sammeln
            if (gefunden.isEmpty()) gefunden = (2..optionen.maxHalbzuege).flatMap { tiefe(it) }
            if (abgebrochen[i]) gefunden = emptyList()
            val wahl = optionen.auswahl[Paar(stellungen[i].id, naechste.id)]
            if (wahl != null) {
                val passend = gefunden.filter { w -> w.zuege.map { it.toString() } == wahl }
                if (passend.isNotEmpty()) gefunden = passend
            }
            wege += gefunden
            // Nach einer Lücke sind frühere Rochaderechte unsicher (Bild evtl. falsch erkannt)
            zustaende = if (gefunden.isNotEmpty()) gefunden.map { it.ende }.distinctBy(::schluessel)
            else moeglicheZustaende(naechste)
        }

        // Rückwärts: Wege streichen, von denen aus der nächste Übergang nicht möglich ist
        for (i in wege.size - 2 downTo 0) {
            if (wege[i + 1].isEmpty()) continue
            val gebraucht = wege[i + 1].mapTo(HashSet()) { schluessel(it.start) }
            wege[i] = wege[i].filter { schluessel(it.ende) in gebraucht }
        }

        /** Zustände, die an Stellung i noch in Frage kommen. */
        fun zustaendeBei(i: Int): List<String> =
            wege.getOrNull(i)?.map { it.start }?.ifEmpty { null }
                ?: wege.getOrNull(i - 1)?.map { it.ende }?.ifEmpty { null }
                ?: moeglicheZustaende(stellungen[i])

        val uebergaenge = ArrayList<Uebergang>()
        val abschnitte = ArrayList<Zugbaum>()
        val zugrechtAngenommen = ArrayList<Boolean>()
        val passendeWahlen = HashSet<Paar>()
        var baum: Zugbaum? = null
        fun schliesse(i: Int) {
            val fertig = baum
            if (fertig != null) {
                abschnitte += fertig
                zugrechtAngenommen += false
            } else {
                val moeglich = zustaendeBei(i)
                abschnitte += Zugbaum(moeglich.first())
                zugrechtAngenommen += stellungen[i].amZug == null && moeglich.map { it.split(' ')[1] }.distinct().size == 2
            }
            baum = null
        }
        for (i in wege.indices) {
            val paar = Paar(stellungen[i].id, stellungen[i + 1].id)
            val folgen = wege[i].distinctBy { w -> w.zuege.map { it.toString() } }
            val wahl = optionen.auswahl[paar]
            val gewaehlt = folgen.firstOrNull { w -> wahl == w.zuege.map { it.toString() } }
            if (gewaehlt != null) passendeWahlen += paar
            val bestaetigt = gewaehlt?.takeIf { folgen.size == 1 }
            val automatisch = folgen.singleOrNull()?.takeIf { it.zuege.size == 1 }
            val klar = bestaetigt ?: automatisch
            uebergaenge += when {
                klar != null -> Uebergang.Klar(paar, kandidat(klar), bestaetigt != null)
                folgen.isEmpty() -> Uebergang.Luecke(paar, abgebrochen[i])
                else -> Uebergang.Auswahl(
                    paar, folgen.take(optionen.maxKandidaten).map(::kandidat), folgen.size > optionen.maxKandidaten
                )
            }
            if (klar != null) {
                // zum bisherigen Zustand passenden Weg nehmen (gleiche Züge, evtl. anderer Start)
                val zustand = baum?.aktuell?.fen?.let(::schluessel)
                val weg = wege[i].firstOrNull { schluessel(it.start) == zustand && it.zuege == klar.zuege } ?: klar
                val b = baum ?: Zugbaum(weg.start)
                weg.zuege.forEach { checkNotNull(b.zieh(it)) }
                baum = b
            } else {
                schliesse(i) // Abschnitt endet bei Stellung i
            }
        }
        schliesse(stellungen.lastIndex)
        abschnitte.forEach { it.zumAnfang() }
        return Ergebnis(
            stellungen, uebergaenge, abschnitte, emptyList(),
            ignorierteAuswahl = optionen.auswahl.keys.filter { it !in passendeWahlen },
            zugrechtAngenommen = zugrechtAngenommen
        )
    }

    /** Stellung, Zugrecht, Rochade, en passant; ohne die Zugzähler. */
    private fun schluessel(fen: String) = fen.split(' ').take(4).joinToString(" ")

    /** Fasst gleiche Platzierungen zusammen (bei unterschiedlich bekanntem Zugrecht nicht). */
    private fun zusammenfassen(s: List<Stellung>, nurNachbarn: Boolean): List<Stellung> {
        val liste = mutableListOf<Stellung>()
        for (neu in s) {
            val kandidaten = if (nurNachbarn) listOfNotNull(liste.lastIndex.takeIf { it >= 0 }) else liste.indices.toList()
            val i = kandidaten.firstOrNull {
                val a = liste[it]
                a.platzierung == neu.platzierung && (a.amZug == null || neu.amZug == null || a.amZug == neu.amZug)
            }
            if (i == null) liste += neu
            else liste[i] = liste[i].copy(bildIds = liste[i].bildIds + neu.bildIds, amZug = liste[i].amZug ?: neu.amZug)
        }
        return liste
    }

    private fun kandidat(w: Weg): Kandidat {
        var fen = w.start
        val san = w.zuege.map { z ->
            val s = Zuege.san(fen, z)
            fen = Zuege.anwenden(fen, z)
            s
        }
        return Kandidat(w.zuege, san)
    }
}
