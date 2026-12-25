package de.schachcoach.core.rekonstruktion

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
        var stellungen = zusammenfassen(gelesen, nurNachbarn = !optionen.sortieren)
        if (optionen.sortieren) stellungen = Sortierung.sortiere(stellungen, abbruch)
        if (stellungen.isEmpty()) return Ergebnis(emptyList(), emptyList(), emptyList(), verworfen)

        // Vorwärts: je Übergang alle Wege der kleinsten Tiefe aus allen noch möglichen Zuständen
        val wege = ArrayList<List<Weg>>()
        val abgebrochen = BooleanArray(stellungen.size - 1)
        var zustaende = moeglicheZustaende(stellungen[0])
        for (i in 0 until stellungen.size - 1) {
            val naechste = stellungen[i + 1]
            val ziel = Ziel(naechste.platzierung)
            var gefunden = emptyList<Weg>()
            var tiefe = 1
            while (gefunden.isEmpty() && tiefe <= optionen.maxHalbzuege && !abgebrochen[i]) {
                val liste = mutableListOf<Weg>()
                for (z in zustaende) {
                    if (!suche(z, ziel, tiefe, abbruch, liste)) {
                        abgebrochen[i] = true
                        break
                    }
                }
                // ein bekanntes Zugrecht im Zielbild schränkt ein
                if (!abgebrochen[i]) gefunden = liste.filter {
                    naechste.amZug == null || it.ende.split(' ')[1] == if (naechste.amZug.name == "WHITE") "w" else "b"
                }
                tiefe++
            }
            val wahl = optionen.auswahl[Paar(stellungen[i].id, naechste.id)]
            if (wahl != null) {
                val passend = gefunden.filter { w -> w.zuege.map { it.toString() } == wahl }
                if (passend.isNotEmpty()) gefunden = passend
            }
            wege += gefunden
            zustaende = if (gefunden.isNotEmpty()) gefunden.map { it.ende }.distinct()
            else moeglicheZustaende(naechste, zustaende.flatMap { rechteVon(it) }.toSet())
        }

        // Rückwärts: Wege streichen, von denen aus der nächste Übergang nicht möglich ist
        for (i in wege.size - 2 downTo 0) {
            if (wege[i + 1].isEmpty()) continue
            val gebraucht = wege[i + 1].map { it.start }.toSet()
            wege[i] = wege[i].filter { it.ende in gebraucht }
        }

        val uebergaenge = ArrayList<Uebergang>()
        val abschnitte = ArrayList<Zugbaum>()
        var baum: Zugbaum? = null
        var zustand: String? = null
        for (i in wege.indices) {
            val paar = Paar(stellungen[i].id, stellungen[i + 1].id)
            val folgen = wege[i].distinctBy { w -> w.zuege.map { it.toString() } }
            val wahl = optionen.auswahl[paar]
            val bestaetigt = folgen.singleOrNull()?.takeIf { w -> wahl == w.zuege.map { it.toString() } }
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
                val weg = wege[i].firstOrNull { it.start == zustand && it.zuege == klar.zuege } ?: klar
                val b = baum ?: Zugbaum(weg.start)
                weg.zuege.forEach { checkNotNull(b.zieh(it)) }
                baum = b
                zustand = b.aktuell.fen
            } else {
                // Abschnitt endet bei Stellung i
                abschnitte += baum ?: einzel(stellungen[i], wege.getOrNull(i))
                baum = null
                zustand = null
            }
        }
        abschnitte += baum ?: einzel(stellungen.last(), null)
        abschnitte.forEach { it.zumAnfang() }
        return Ergebnis(stellungen, uebergaenge, abschnitte, verworfen)
    }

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

    private fun einzel(s: Stellung, wege: List<Weg>?) =
        Zugbaum(wege?.firstOrNull()?.start ?: moeglicheZustaende(s).first())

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
