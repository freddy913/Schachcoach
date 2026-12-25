package de.schachcoach.ui.analyse

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import de.schachcoach.AppContainer
import de.schachcoach.core.auswertung.Hinweis
import de.schachcoach.core.auswertung.Hinweisgeber
import de.schachcoach.core.engine.EngineFehler
import de.schachcoach.core.engine.MattErgebnis
import de.schachcoach.core.engine.MattPfad
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.Nachpruefung
import de.schachcoach.core.feedback.ZugBewerter
import de.schachcoach.core.feedback.ZugBewertung
import de.schachcoach.core.schach.Knoten
import de.schachcoach.core.schach.Pgn
import de.schachcoach.core.schach.Spielzustand
import de.schachcoach.core.schach.Status
import de.schachcoach.core.schach.Zugart
import de.schachcoach.core.schach.Zugbaum
import de.schachcoach.core.schach.ZugbaumStand
import de.schachcoach.core.schach.Zuege
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Was die Engine gerade tut. */
enum class Suchart { STELLUNG, BEWERTUNG, ENGINEZUG, MATT, HINWEIS }

/** Eine abspielbare Zugfolge ab der Ausgangsstellung; [fens] hat einen Eintrag mehr als [zuege]. */
data class Folge(
    val zuege: List<Move>,
    val sans: List<String>,
    val fens: List<String>,
    val wertung: Wertung?,
    val mattIn: Int?,
    val vollstaendig: Boolean,
)

data class MattAnzeige(
    val startId: Int,
    val startFen: String,
    /** null, solange gesucht wird. */
    val ergebnis: MattErgebnis? = null,
    val folgen: List<Folge> = emptyList(),
    val folge: Int = 0,
    val schritt: Int = 0,
    val laeuft: Boolean = false,
    val alternativen: Boolean = false,
) {
    val gewaehlt: Folge? get() = folgen.getOrNull(folge)
    val fen: String get() = gewaehlt?.fens?.getOrNull(schritt) ?: startFen
}

data class AnalyseZustand(
    val stand: ZugbaumStand? = null,
    val fehlt: Boolean = false,
    val titel: String = "",
    val gespeichert: Boolean = false,
    val gedreht: Boolean = false,
    val engineSeite: Side? = null,
    val auswahl: Square? = null,
    val ziele: Set<Square> = emptySet(),
    val schlagZiele: Set<Square> = emptySet(),
    /** Analyse der aktuellen Stellung. */
    val bewertung: Suchergebnis? = null,
    val sucht: Suchart? = null,
    /** Zug-Feedback je Knoten. */
    val feedback: Map<Int, ZugBewertung> = emptyMap(),
    val hinweis: Hinweis? = null,
    val matt: MattAnzeige? = null,
    val umwandlung: Pair<Square, Square>? = null,
    val engineFehler: Boolean = false,
    /** Ein Zug der Engine steht noch aus (vor ihm läuft ggf. die Bewertung). */
    val engineZugOffen: Boolean = false,
) {
    /** Die Engine zieht gerade oder soll gleich ziehen. */
    val engineDran: Boolean
        get() = matt == null && (sucht == Suchart.ENGINEZUG || engineZugOffen && !engineFehler)

    /** Zurücknehmen nur am Ende einer Linie und nur, wenn darauf ein eigener Zug liegt. */
    val kannZuruecknehmen: Boolean
        get() {
            val s = stand ?: return false
            val seite = engineSeite ?: return false
            // Nach einem eigenen Zug ist die Engine am Zug.
            return s.aktuell.kinder.isEmpty() && s.pfad().any { it.zug != null && it.fen.fenSeite == seite }
        }

    /** Auf dem Brett gezeigte Stellung (beim Abspielen die der Folge). */
    val fen: String? get() = matt?.fen ?: stand?.aktuell?.fen
    val status: Status?
        get() = stand?.let { s ->
            val m = matt
            if (m == null || m.schritt == 0) s.status(m?.startId ?: s.aktuellId) else Zuege.status(m.fen)
        }
}

class AnalyseViewModel(private val container: AppContainer, gemerkt: SavedStateHandle) : ViewModel() {
    private val id: Long = checkNotNull(gemerkt.get<Long>("id"))
    private val engine = container.engine
    private val einstellungen get() = container.einstellungen.aktuell

    /** Nur auf dem Main-Thread ändern. */
    private var baum: Zugbaum? = null
    private val _zustand = MutableStateFlow(AnalyseZustand())
    val zustand: StateFlow<AnalyseZustand> = _zustand.asStateFlow()

    private var arbeit: Job? = null
    private var abspielen: Job? = null
    private var sichtbar = false

    /** Offene Aufgaben, damit sie nach Hintergrund oder Drehen weiterlaufen. */
    private val offeneBewertungen = LinkedHashSet<Int>()
    private var offenerEngineZug: Boolean
        get() = _zustand.value.engineZugOffen
        set(wert) = _zustand.update { it.copy(engineZugOffen = wert) }
    private var hinweisAbgebrochen = false
    private val eigeneZuege = mutableSetOf<Int>()
    private val analysen = HashMap<String, Suchergebnis>()

    private data class Sicherung(val stand: ZugbaumStand, val engineSeite: Side?, val gedreht: Boolean)

    private val sicherungen = Channel<Sicherung>(Channel.CONFLATED)
    private val schreibSperre = Mutex()

    init {
        // Eigener Scope: der letzte Stand wird auch geschrieben, wenn der Bildschirm schon zu ist.
        container.scope.launch { for (s in sicherungen) schreibe(s) }
        viewModelScope.launch { lade() }
    }

    private suspend fun lade() {
        val p = container.partien.lade(id)
        val geladen = p?.let { withContext(Dispatchers.Default) { Pgn.import(it.pgn).firstOrNull()?.baum } }
        if (p == null || geladen == null) {
            _zustand.update { it.copy(fehlt = true) }
            return
        }
        // Gemerkte Position: Folge der Kind-Indizes.
        geladen.zumAnfang()
        for (i in p.pfad.split('.').mapNotNull(String::toIntOrNull)) if (!geladen.vor(i)) break
        baum = geladen
        val seite = p.engineSeite?.let { runCatching { Side.valueOf(it) }.getOrNull() }
        _zustand.update {
            it.copy(stand = geladen.stand, titel = p.titel, gespeichert = p.gespeichert, gedreht = p.gedreht, engineSeite = seite)
        }
        offenerEngineZug = geladen.aktuell.kinder.isEmpty() && geladen.aktuell.fen.fenSeite == seite
        weiter()
    }

    // ---- Sichtbarkeit ----

    fun setzeSichtbar(an: Boolean) {
        sichtbar = an
        if (an) {
            if (arbeit?.isActive != true) weiter()
        } else {
            arbeit?.cancel()
            pause()
            _zustand.update { z ->
                // Eine unfertige Mattsuche wird verworfen, ein fertiges Ergebnis bleibt.
                z.copy(sucht = null, matt = z.matt?.takeIf { it.ergebnis != null })
            }
        }
    }

    // ---- Eingaben am Brett ----

    private val eingabeGesperrt
        get() = _zustand.value.let { it.sucht == Suchart.ENGINEZUG || sichtbar && it.engineDran }

    fun darfZiehen(feld: Square): Boolean {
        val fen = _zustand.value.fen ?: return false
        return !eingabeGesperrt && Zuege.legaleZuege(fen, feld).isNotEmpty()
    }

    fun tippe(feld: Square) {
        val z = _zustand.value
        val fen = z.fen ?: return
        if (eingabeGesperrt) return
        pause()
        val von = z.auswahl
        if (von != null && feld in z.ziele) {
            versuche(von, feld)
            return
        }
        val zuege = if (von == feld) emptyList() else Zuege.legaleZuege(fen, feld)
        _zustand.update { s ->
            s.copy(
                auswahl = if (zuege.isEmpty()) null else feld,
                ziele = zuege.map { it.to }.toSet(),
                schlagZiele = zuege.filter { Zugart.SCHLAG in Zuege.art(fen, it) }.map { it.to }.toSet(),
            )
        }
    }

    fun ziehe(von: Square, nach: Square?) {
        if (eingabeGesperrt || nach == null) return
        pause()
        versuche(von, nach)
    }

    private fun versuche(von: Square, nach: Square) {
        val fen = _zustand.value.fen ?: return
        val zuege = Zuege.legaleZuege(fen, von).filter { it.to == nach }
        when {
            zuege.isEmpty() -> leereAuswahl()
            zuege.size > 1 -> _zustand.update { it.copy(umwandlung = von to nach, auswahl = null, ziele = emptySet()) }
            else -> spiele(zuege.single())
        }
    }

    fun waehleUmwandlung(art: PieceType?) {
        val z = _zustand.value
        val (von, nach) = z.umwandlung ?: return
        _zustand.update { it.copy(umwandlung = null) }
        if (art == null) return
        val fen = z.fen ?: return
        Zuege.legaleZuege(fen, von).firstOrNull { it.to == nach && it.promotion != Piece.NONE && it.promotion.pieceType == art }
            ?.let(::spiele)
    }

    /** Eigener Zug des Nutzers, auch aus der abgespielten Folge heraus. */
    private fun spiele(zug: Move) {
        val b = baum ?: return
        val neu = if (_zustand.value.matt == null) b.zieh(zug) else uebernimmFolge(zug)
        if (neu == null) return
        eigeneZuege += neu.id
        if (neu.id !in _zustand.value.feedback) offeneBewertungen += neu.id
        offenerEngineZug = neu.kinder.isEmpty() && neu.fen.fenSeite == _zustand.value.engineSeite
        nachAenderung()
    }

    /**
     * Verlässt die Matt-Ansicht und übernimmt, was gezeigt wurde, dazu ggf. [eigener] Zug (dessen Knoten
     * ist das Ergebnis). Nie gespielte Züge werden nicht zur Hauptlinie einer gespielten Partie: Die ganze
     * Folge bleibt nur dann als Linie, wenn beide Seiten selbst gezogen werden, noch keine Züge da waren
     * und sie ein Matt zeigt (Analyse einer Stellung).
     */
    private fun uebernimmFolge(eigener: Move? = null): Knoten? {
        val b = baum ?: return null
        val m = _zustand.value.matt ?: return null
        abspielen?.cancel()
        val beideSelbst = _zustand.value.engineSeite == null
        val zuege = m.gewaehlt?.zuege.orEmpty()
        val mattLinie = beideSelbst && b.stand.wurzel.kinder.isEmpty() && m.gewaehlt?.mattIn != null &&
            (m.ergebnis is MattErgebnis.SetztMatt || m.ergebnis is MattErgebnis.WirdMattgesetzt)
        b.gehZu(m.startId)
        val pfad = mutableListOf(m.startId)
        for (zug in if (mattLinie) zuege else zuege.take(m.schritt)) pfad += (b.zieh(zug) ?: break).id
        val gezeigt = pfad[m.schritt.coerceAtMost(pfad.lastIndex)]
        b.gehZu(gezeigt)
        var neu: Knoten? = null
        if (eigener != null) {
            neu = b.zieh(eigener)
            // Den Rest der Folge daneben behalten; der eigene Zug steht vor ihm.
            val rest = zuege.drop(m.schritt)
            if (neu != null && beideSelbst && !mattLinie && rest.firstOrNull() != eigener) {
                b.gehZu(gezeigt)
                for (zug in rest) b.zieh(zug) ?: break
                b.gehZu(neu.id)
                neu = b.aktuell
            }
        }
        _zustand.update { it.copy(matt = null) }
        return neu
    }

    /** „Ab hier selbst ziehen“: die bis hierher gezeigten Züge in die Zugliste übernehmen. */
    fun abHier() {
        if (_zustand.value.matt == null) return
        uebernimmFolge()
        offenerEngineZug = false
        nachAenderung()
    }

    // ---- Navigation im Zugbaum ----

    private fun navigiere(f: (Zugbaum) -> Unit) {
        val b = baum ?: return
        abspielen?.cancel()
        f(b)
        _zustand.update { it.copy(matt = null) }
        b.aktuell.id.takeIf { it in eigeneZuege && it !in _zustand.value.feedback }?.let { offeneBewertungen += it }
        offenerEngineZug = false
        nachAenderung()
    }

    fun geheZu(knoten: Int) = navigiere { it.gehZu(knoten) }
    fun vor() = navigiere { it.vor() }
    fun zurueck() = navigiere { it.zurueck() }
    fun anfang() = navigiere { it.zumAnfang() }
    fun ende() = navigiere { it.zumEnde() }
    fun zurHauptvariante() = navigiere { it.zurHauptvariante() }
    fun befoerdere() = navigiere { it.befoerdere(it.aktuell.id) }

    fun loesche() = navigiere {
        eigeneZuege -= it.aktuell.id
        it.loesche(it.aktuell.id)
    }

    /** Im Spiel gegen die Engine: eigenen Zug samt Antwort entfernen. */
    fun nimmZurueck() {
        if (!_zustand.value.kannZuruecknehmen) return
        navigiere { b ->
            val seite = _zustand.value.engineSeite
            do {
                b.loesche(b.aktuell.id)
            } while (b.aktuell.elternId != null && b.aktuell.fen.fenSeite == seite)
        }
    }

    // ---- Einstellungen am Bildschirm ----

    /** [seite] = Farbe der Engine oder null, wenn der Nutzer beide Seiten spielt. */
    fun setzeEngineSeite(seite: Side?) {
        val b = baum ?: return
        _zustand.update { it.copy(engineSeite = seite) }
        offenerEngineZug = seite != null && b.aktuell.kinder.isEmpty() && b.aktuell.fen.fenSeite == seite
        sichere()
        weiter()
    }

    fun engineSollZiehen() {
        offenerEngineZug = true
        weiter()
    }

    fun drehen() {
        _zustand.update { it.copy(gedreht = !it.gedreht) }
        sichere()
    }

    fun erneutVersuchen() {
        _zustand.update { it.copy(engineFehler = false) }
        if (_zustand.value.matt?.let { it.ergebnis == null } == true) zeigeMatt() else weiter()
    }

    // ---- Engine ----

    private fun leereAuswahl() = _zustand.update { it.copy(auswahl = null, ziele = emptySet(), schlagZiele = emptySet()) }

    private fun nachAenderung() {
        val b = baum ?: return
        leereAuswahl()
        _zustand.update {
            it.copy(stand = b.stand, bewertung = analysen[b.aktuell.fen], hinweis = null, umwandlung = null)
        }
        sichere()
        weiter()
    }

    private fun weiter() {
        // Eine laufende Mattsuche wird nicht unterbrochen; danach (Stopp) geht es weiter.
        if (_zustand.value.matt?.let { it.ergebnis == null } == true && arbeit?.isActive == true) return
        arbeit?.cancel()
        _zustand.update { it.copy(sucht = null) }
        if (!sichtbar || baum == null || _zustand.value.matt != null || _zustand.value.engineFehler) return
        arbeit = viewModelScope.launch {
            engineAufgabe {
                bewerteOffene()
                if (offenerEngineZug) zieheEngine()
                analysiereStellung()
            }
        }
    }

    private suspend fun engineAufgabe(f: suspend () -> Unit) {
        try {
            f()
        } catch (_: EngineFehler) {
            if (coroutineContext.isActive) _zustand.update { it.copy(engineFehler = true) }
        }
        if (coroutineContext.isActive) _zustand.update { it.copy(sucht = null) }
    }

    private fun vorbei(fen: String) = Zuege.legaleZuege(fen).isEmpty()

    /** Vollständige Analyse mit mindestens [varianten] Zeilen; null, wenn abgebrochen. */
    private suspend fun analyse(fen: String, varianten: Int, fortschritt: (Suchergebnis) -> Unit = {}): Suchergebnis? {
        val noetig = minOf(varianten, Zuege.legaleZuege(fen).size)
        analysen[fen]?.let { if (it.varianten.size >= noetig) return it }
        val e = engine.analysiere(fen, einstellungen.suchoptionen(varianten), fortschritt)
        if (e.varianten.isEmpty()) return null
        if (!e.abgebrochen) analysen[fen] = e
        return e
    }

    private suspend fun analysiereStellung() {
        val fen = baum?.aktuell?.fen ?: return
        if (vorbei(fen)) return
        _zustand.update { it.copy(sucht = Suchart.STELLUNG, bewertung = analysen[fen]) }
        val e = analyse(fen, einstellungen.varianten) { zwischen -> zeige(zwischen) }
        if (e != null) zeige(e)
    }

    private fun zeige(e: Suchergebnis) = _zustand.update {
        if (it.stand?.aktuell?.fen == e.fen && e.varianten.isNotEmpty()) it.copy(bewertung = e) else it
    }

    /** Arbeitet die ausstehenden Zug-Bewertungen ab, die des aktuellen Zugs zuerst. */
    private suspend fun bewerteOffene() {
        val b = baum ?: return
        offeneBewertungen.retainAll(b.stand.knoten.keys)
        val reihenfolge = offeneBewertungen.sortedByDescending { it == b.aktuell.id }
        for (knotenId in reihenfolge) {
            if (knotenId !in offeneBewertungen) continue
            if (bewerte(knotenId)) offeneBewertungen -= knotenId
        }
    }

    /** false, wenn die Bewertung nicht fertig wurde und später nachgeholt werden soll. */
    private suspend fun bewerte(knotenId: Int): Boolean {
        val stand = baum?.stand ?: return false
        val knoten = stand.knoten[knotenId] ?: return true
        val eltern = stand.knoten[knoten.elternId ?: return true] ?: return true
        val uci = Zuege.nachUci(knoten.zug ?: return true)
        _zustand.update { it.copy(sucht = Suchart.BEWERTUNG) }
        val vor = analyse(eltern.fen, maxOf(2, einstellungen.varianten))
        if (vor == null || vor.abgebrochen) return false
        var nach: Suchergebnis? = null
        if (!vorbei(knoten.fen)) {
            nach = analyse(knoten.fen, einstellungen.varianten)
            if (nach == null || nach.abgebrochen) return false
            zeige(nach)
        }
        val grossvater = eltern.elternId?.let(stand.knoten::get)
        val voriger = if (grossvater != null && eltern.zug != null) ZugBewerter.schlag(grossvater.fen, Zuege.nachUci(eltern.zug!!)) else null
        val ergebnis = Nachpruefung.bewerte(engine, eltern.fen, uci, vor, nach, voriger, einstellungen.suchoptionen(1))
        _zustand.update { it.copy(feedback = it.feedback + (knotenId to ergebnis)) }
        return true
    }

    private suspend fun zieheEngine() {
        val b = baum ?: return
        val knoten = b.aktuell
        offenerEngineZug = false
        if (knoten.fen.fenSeite != _zustand.value.engineSeite || vorbei(knoten.fen)) return
        if (b.stand.status().zustand != Spielzustand.LAEUFT) return
        offenerEngineZug = true
        _zustand.update { it.copy(sucht = Suchart.ENGINEZUG, auswahl = null, ziele = emptySet()) }
        val uci = engine.besterZug(knoten.fen, einstellungen.spielstaerke, einstellungen.suchzeitMs.toLong())
        offenerEngineZug = false
        if (uci == null || b.aktuell.id != knoten.id) return
        val neu = b.ziehUci(uci) ?: throw EngineFehler("Engine-Zug $uci ist illegal")
        _zustand.update { it.copy(stand = b.stand, bewertung = analysen[neu.fen], hinweis = null) }
        sichere()
    }

    /** Laufende Suche abbrechen. Bei Stellung, Matt und Hinweis bleibt das Zwischenergebnis. */
    fun abbrechen() {
        when (_zustand.value.sucht) {
            null -> return
            Suchart.STELLUNG, Suchart.MATT, Suchart.HINWEIS -> {
                hinweisAbgebrochen = true
                val laufend = arbeit
                engine.stopp()
                // Falls die Suche noch gar nicht begonnen hatte, wird die Aufgabe selbst beendet.
                viewModelScope.launch {
                    delay(1_000)
                    if (laufend?.isActive == true) {
                        laufend.cancel()
                        _zustand.update { z -> z.copy(sucht = null, matt = z.matt?.takeIf { it.ergebnis != null }) }
                    }
                }
            }
            Suchart.BEWERTUNG, Suchart.ENGINEZUG -> {
                arbeit?.cancel()
                if (_zustand.value.sucht == Suchart.BEWERTUNG) offeneBewertungen.clear()
                offenerEngineZug = false
                _zustand.update { it.copy(sucht = null) }
            }
        }
    }

    fun hinweis() {
        val b = baum ?: return
        if (_zustand.value.engineDran) return
        if (_zustand.value.matt != null) abHier()
        arbeit?.cancel()
        val knoten = b.aktuell
        if (vorbei(knoten.fen)) return
        val eltern = knoten.elternId?.let(b.stand.knoten::get)
        val voriger = if (eltern != null && knoten.zug != null) ZugBewerter.schlag(eltern.fen, Zuege.nachUci(knoten.zug!!)) else null
        leereAuswahl()
        hinweisAbgebrochen = false
        _zustand.update { it.copy(sucht = Suchart.HINWEIS, hinweis = null) }
        arbeit = viewModelScope.launch {
            engineAufgabe {
                bewerteOffene()
                _zustand.update { it.copy(sucht = Suchart.HINWEIS) }
                val h = Hinweisgeber(engine).hinweis(knoten.fen, einstellungen.suchoptionen(1), voriger)
                if (baum?.aktuell?.id == knoten.id) _zustand.update { it.copy(hinweis = h) }
                if (!hinweisAbgebrochen) {
                    if (offenerEngineZug) zieheEngine()
                    analysiereStellung()
                }
            }
        }
    }

    // ---- Matt zeigen ----

    fun zeigeMatt() {
        val b = baum ?: return
        arbeit?.cancel()
        abspielen?.cancel()
        val knoten = b.aktuell
        leereAuswahl()
        offenerEngineZug = false
        _zustand.update { it.copy(matt = MattAnzeige(knoten.id, knoten.fen), sucht = Suchart.MATT, hinweis = null, engineFehler = false) }
        arbeit = viewModelScope.launch {
            engineAufgabe {
                val ergebnis = MattPfad(engine).berechne(knoten.fen, einstellungen.suchoptionen())
                val folgen = withContext(Dispatchers.Default) { folgen(knoten.fen, ergebnis) }
                _zustand.update { z ->
                    val m = z.matt?.takeIf { it.startId == knoten.id } ?: return@update z
                    z.copy(matt = m.copy(ergebnis = ergebnis, folgen = folgen, laeuft = folgen.isNotEmpty()))
                }
                if (folgen.isNotEmpty()) spieleAb()
            }
        }
    }

    private fun folgen(fen: String, e: MattErgebnis): List<Folge> {
        fun folge(uci: List<String>, wertung: Wertung?, mattIn: Int?, vollstaendig: Boolean): Folge? {
            var stellung = fen
            val zuege = mutableListOf<Move>()
            val sans = mutableListOf<String>()
            val fens = mutableListOf(fen)
            for (u in uci) {
                val z = Zuege.vonUci(stellung, u) ?: break
                sans += Zuege.san(stellung, z)
                zuege += z
                stellung = Zuege.anwenden(stellung, z)
                fens += stellung
            }
            return if (zuege.isEmpty()) null else Folge(zuege, sans, fens, wertung, mattIn, vollstaendig)
        }
        return when (e) {
            is MattErgebnis.SetztMatt ->
                e.varianten.mapNotNull { folge(it.zuegeUci, null, it.mattIn, it.vollstaendig) } +
                    e.weitere.mapNotNull { folge(it.zuegeUci, it.wertung, null, true) }
            is MattErgebnis.WirdMattgesetzt -> e.varianten.mapNotNull { folge(it.zuegeUci, null, it.mattIn, it.vollstaendig) }
            is MattErgebnis.KeinMatt -> e.varianten.mapNotNull { folge(it.zuegeUci, it.wertung, null, true) }
            is MattErgebnis.Beendet -> emptyList()
        }
    }

    private fun spieleAb() {
        abspielen?.cancel()
        abspielen = viewModelScope.launch {
            while (true) {
                delay(ABSPIEL_PAUSE_MS)
                val m = _zustand.value.matt ?: break
                val folge = m.gewaehlt ?: break
                if (!m.laeuft || m.schritt >= folge.zuege.size) break
                setzeMatt { it.copy(schritt = it.schritt + 1, laeuft = it.schritt + 1 < folge.zuege.size) }
            }
        }
    }

    private fun setzeMatt(f: (MattAnzeige) -> MattAnzeige) {
        leereAuswahl()
        _zustand.update { z -> z.copy(matt = z.matt?.let(f)) }
    }

    private fun pause() {
        abspielen?.cancel()
        _zustand.update { z -> z.copy(matt = z.matt?.copy(laeuft = false)) }
    }

    fun mattPause() = pause()

    fun mattWeiter() {
        val m = _zustand.value.matt ?: return
        val folge = m.gewaehlt ?: return
        setzeMatt { it.copy(schritt = if (it.schritt >= folge.zuege.size) 0 else it.schritt, laeuft = true) }
        spieleAb()
    }

    fun mattSchritt(richtung: Int) {
        pause()
        setzeMatt { it.copy(schritt = (it.schritt + richtung).coerceIn(0, it.gewaehlt?.zuege?.size ?: 0)) }
    }

    fun mattFolge(index: Int) {
        pause()
        setzeMatt { if (index in it.folgen.indices) it.copy(folge = index, schritt = 0) else it }
    }

    fun mattAlternativen(an: Boolean) = setzeMatt { it.copy(alternativen = an) }

    /** Abspielen beenden; das Brett zeigt wieder die Ausgangsstellung. */
    fun mattStopp() {
        abspielen?.cancel()
        arbeit?.cancel()
        _zustand.update { it.copy(matt = null, sucht = null) }
        leereAuswahl()
        weiter()
    }

    // ---- Speichern ----

    private fun sichere() {
        val b = baum ?: return
        sicherungen.trySend(Sicherung(b.stand, _zustand.value.engineSeite, _zustand.value.gedreht))
    }

    private suspend fun schreibe(s: Sicherung) = schreibSperre.withLock {
        val pgn = withContext(Dispatchers.Default) { Pgn.export(s.stand) }
        val pfad = s.stand.pfad().zipWithNext().joinToString(".") { (e, k) -> e.kinder.indexOf(k.id).toString() }
        container.partien.sichere(id, pgn, pfad, s.engineSeite?.name, s.gedreht)
    }

    private suspend fun sichereJetzt() {
        val b = baum ?: return
        schreibe(Sicherung(b.stand, _zustand.value.engineSeite, _zustand.value.gedreht))
    }

    fun speichere(titel: String) {
        val name = titel.trim().ifEmpty { return }
        container.scope.launch {
            sichereJetzt()
            container.partien.speichere(id, name)
            _zustand.update { it.copy(titel = name, gespeichert = true) }
        }
    }

    /** Speichert die Partie (falls nötig unter [titel]) und meldet dann die ID für die Auswertung. */
    fun auswerten(titel: String, dann: (Long) -> Unit) {
        container.scope.launch {
            sichereJetzt()
            if (!_zustand.value.gespeichert) {
                container.partien.speichere(id, titel)
                _zustand.update { it.copy(titel = titel, gespeichert = true) }
            }
            dann(id)
        }
    }

    suspend fun pgn(): String? = baum?.stand?.let { withContext(Dispatchers.Default) { Pgn.export(it) } }

    override fun onCleared() {
        sicherungen.close()
    }

    companion object {
        const val ABSPIEL_PAUSE_MS = 900L
    }
}
