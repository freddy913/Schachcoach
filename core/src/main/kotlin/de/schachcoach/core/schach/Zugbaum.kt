package de.schachcoach.core.schach

import com.github.bhlangonijr.chesslib.move.Move

/** Unveränderlicher Knoten. Der Wurzelknoten (id 0) hat keinen Zug. */
data class Knoten(
    val id: Int,
    val zug: Move?,
    val san: String,
    val fen: String,
    val elternId: Int?,
    val kinder: List<Int> = emptyList(),
    val kommentar: String = "",
    /** Kommentar vor dem Zug (nur am Anfang einer Variante). */
    val vorKommentar: String = "",
    /** PGN-NAGs, z. B. 1 = "!". */
    val nags: List<Int> = emptyList()
)

/** Unveränderlicher Schnappschuss für die Oberfläche. */
data class ZugbaumStand(
    val startFen: String,
    val knoten: Map<Int, Knoten>,
    val aktuellId: Int,
    val tags: Map<String, String>
) {
    val wurzel: Knoten get() = knoten.getValue(0)
    val aktuell: Knoten get() = knoten.getValue(aktuellId)

    /** Knoten von der Wurzel bis id (beide eingeschlossen). */
    fun pfad(id: Int = aktuellId): List<Knoten> =
        generateSequence(knoten.getValue(id)) { k -> k.elternId?.let { knoten.getValue(it) } }.toList().asReversed()

    /** Folge der jeweils ersten Kinder ab der Wurzel. */
    fun hauptvariante(): List<Knoten> =
        generateSequence(wurzel) { k -> k.kinder.firstOrNull()?.let { knoten.getValue(it) } }.toList()

    fun istHauptvariante(id: Int): Boolean =
        pfad(id).zipWithNext().all { (eltern, kind) -> eltern.kinder.first() == kind.id }

    /** Status inkl. dreifacher Wiederholung entlang des Pfads. */
    fun status(id: Int = aktuellId): Status {
        val p = pfad(id)
        return Zuege.status(p.last().fen, p.dropLast(1).map { it.fen })
    }
}

/**
 * Partie mit Varianten. Nicht thread-sicher; jede Änderung ersetzt die Knotenkarte,
 * so dass [stand] ohne Kopie weitergegeben werden kann.
 */
class Zugbaum(startFen: String = GRUNDSTELLUNG_FEN) {

    var stand: ZugbaumStand
        private set
    private var naechsteId = 1

    init {
        val fen = when (val e = FenPruefer.pruefe(startFen)) {
            is FenErgebnis.Ok -> e.fen
            // Eine beendete Stellung darf als (zugloser) Start dienen
            is FenErgebnis.Fehler -> {
                require(e.gruende == listOf(StellungsFehler.SPIEL_BEENDET)) { "Ungültige FEN: ${e.gruende}" }
                val teile = startFen.trim().split(Regex("\\s+"))
                Stellungsentwurf.vonFen(startFen)!!.toFen(
                    teile.getOrNull(4)?.toInt() ?: 0, maxOf(1, teile.getOrNull(5)?.toInt() ?: 1)
                )
            }
        }
        stand = ZugbaumStand(fen, mapOf(0 to Knoten(0, null, "", fen, null)), 0, emptyMap())
    }

    val startFen: String get() = stand.startFen
    val aktuell: Knoten get() = stand.aktuell
    val tags: Map<String, String> get() = stand.tags

    fun setzeTag(name: String, wert: String) {
        stand = stand.copy(tags = stand.tags + (name to einzeilig(wert)))
    }

    /** Zieht ab dem aktuellen Knoten; ein vorhandenes Kind wird wiederverwendet. null = illegal. */
    fun zieh(zug: Move): Knoten? {
        val eltern = stand.aktuell
        eltern.kinder.map { stand.knoten.getValue(it) }.firstOrNull { it.zug == zug }?.let {
            gehZu(it.id)
            return it
        }
        if (zug !in Zuege.legaleZuege(eltern.fen)) return null
        val neu = Knoten(naechsteId++, zug, Zuege.san(eltern.fen, zug), Zuege.anwenden(eltern.fen, zug), eltern.id)
        aendereStruktur {
            stand = stand.copy(
                knoten = stand.knoten + (neu.id to neu) + (eltern.id to eltern.copy(kinder = eltern.kinder + neu.id)),
                aktuellId = neu.id
            )
        }
        return neu
    }

    fun ziehSan(san: String): Knoten? = Zuege.vonSan(aktuell.fen, san)?.let { zieh(it) }

    fun ziehUci(uci: String): Knoten? = Zuege.vonUci(aktuell.fen, uci)?.let { zieh(it) }

    fun gehZu(id: Int) {
        require(id in stand.knoten)
        stand = stand.copy(aktuellId = id)
    }

    fun vor(variante: Int = 0): Boolean = aktuell.kinder.getOrNull(variante)?.also { gehZu(it) } != null

    fun zurueck(): Boolean = aktuell.elternId?.also { gehZu(it) } != null

    fun zumAnfang() = gehZu(0)

    fun zumEnde() {
        while (vor()) Unit
    }

    /** Springt zum Abzweig zurück, an dem die Hauptvariante verlassen wurde. */
    fun zurHauptvariante() = gehZu(stand.pfad().last { stand.istHauptvariante(it.id) }.id)

    /** Hebt die Variante, in der id liegt, um eine Stufe an. */
    fun befoerdere(id: Int) {
        val abzweig = stand.pfad(id).zipWithNext().lastOrNull { (e, k) -> e.kinder.first() != k.id } ?: return
        nachVorn(abzweig.first, abzweig.second.id)
    }

    /** Macht den Pfad zu id vollständig zur Hauptvariante. */
    fun macheZurHauptvariante(id: Int) {
        for ((e, k) in stand.pfad(id).zipWithNext()) nachVorn(stand.knoten.getValue(e.id), k.id)
    }

    private fun nachVorn(eltern: Knoten, kindId: Int) {
        val kinder = listOf(kindId) + (eltern.kinder - kindId)
        aendereStruktur {
            stand = stand.copy(knoten = stand.knoten + (eltern.id to eltern.copy(kinder = kinder)))
            ohneVorKommentar(kindId)
        }
    }

    /** Löscht den Knoten samt Nachfolgern. Die Wurzel kann nicht gelöscht werden. */
    fun loesche(id: Int) {
        val elternId = stand.knoten[id]?.elternId ?: return
        val weg = mutableSetOf<Int>()
        val offen = ArrayDeque(listOf(id))
        while (offen.isNotEmpty()) {
            val k = offen.removeLast()
            weg += k
            offen.addAll(stand.knoten.getValue(k).kinder)
        }
        val eltern = stand.knoten.getValue(elternId)
        aendereStruktur {
            stand = stand.copy(
                knoten = (stand.knoten - weg) + (elternId to eltern.copy(kinder = eltern.kinder - id)),
                aktuellId = if (stand.aktuellId in weg) elternId else stand.aktuellId
            )
            if (eltern.kinder.first() == id) eltern.kinder.getOrNull(1)?.let { ohneVorKommentar(it) }
        }
    }

    /** Ein Ergebnis-Tag (z. B. Aufgabe) gilt nur, solange die Hauptvariante gleich endet. */
    private inline fun aendereStruktur(aenderung: () -> Unit) {
        val ende = stand.hauptvariante().last().id
        aenderung()
        if (stand.hauptvariante().last().id != ende) stand = stand.copy(tags = stand.tags - "Result")
    }

    /** Ein erstes Kind hat in PGN keinen eigenen Vorkommentar. */
    private fun ohneVorKommentar(id: Int) = aendere(id) {
        if (it.vorKommentar.isEmpty()) it
        else it.copy(vorKommentar = "", kommentar = "${it.vorKommentar} ${it.kommentar}".trim())
    }

    /** Kommentare werden einzeilig gespeichert, "}" wird zu ")" (in PGN nicht darstellbar). */
    fun setzeKommentar(id: Int, text: String) = aendere(id) { it.copy(kommentar = kommentarText(text)) }

    fun setzeVorKommentar(id: Int, text: String) = aendere(id) { it.copy(vorKommentar = kommentarText(text)) }

    fun setzeNags(id: Int, nags: List<Int>) = aendere(id) { it.copy(nags = nags.toList()) }

    private fun aendere(id: Int, f: (Knoten) -> Knoten) {
        stand = stand.copy(knoten = stand.knoten + (id to f(stand.knoten.getValue(id))))
    }

    private fun einzeilig(s: String) = s.replace(Regex("\\s+"), " ").trim()

    private fun kommentarText(s: String) = einzeilig(s.replace('}', ')'))
}
