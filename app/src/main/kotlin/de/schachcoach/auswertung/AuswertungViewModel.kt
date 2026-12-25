package de.schachcoach.auswertung

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.schachcoach.AppContainer
import de.schachcoach.core.auswertung.Auswertung
import de.schachcoach.core.auswertung.Auswertungslogik
import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.auswertung.PartieAuswerter
import de.schachcoach.core.auswertung.PartieZug
import de.schachcoach.core.engine.Engine
import de.schachcoach.core.engine.EngineFehler
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Suchoptionen
import de.schachcoach.core.schach.Pgn
import de.schachcoach.core.schach.Zuege
import de.schachcoach.daten.AuswertungsSpeicher
import de.schachcoach.daten.GespeicherteAuswertung
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

sealed interface AuswertungZustand {
    data object Laedt : AuswertungZustand
    data object Leer : AuswertungZustand
    data object Farbfrage : AuswertungZustand
    data class Laeuft(val fertig: Int, val gesamt: Int) : AuswertungZustand
    data object Abgebrochen : AuswertungZustand
    data object Fehler : AuswertungZustand
    data class Fertig(val auswertung: Auswertung, val titel: String) : AuswertungZustand
}

/** Wertet eine gespeicherte Partie einmal aus und merkt sich das Ergebnis. */
class AuswertungViewModel(
    private val container: AppContainer,
    val id: Long,
    private val handle: SavedStateHandle,
) : ViewModel() {
    private val speicher = AuswertungsSpeicher(container.context)
    private val _zustand = MutableStateFlow<AuswertungZustand>(AuswertungZustand.Laedt)
    val zustand: StateFlow<AuswertungZustand> = _zustand

    /** Fertige Suchergebnisse bleiben, damit nach dem Hintergrund nichts neu gesucht wird. */
    private val gemerkt = ConcurrentHashMap<Pair<String, Suchoptionen>, Suchergebnis>()
    private val engine = object : Engine by container.engine {
        override suspend fun analysiere(fen: String, optionen: Suchoptionen, fortschritt: (Suchergebnis) -> Unit) =
            gemerkt[fen to optionen] ?: container.engine.analysiere(fen, optionen, fortschritt).also {
                if (!it.abgebrochen && it.varianten.isNotEmpty()) gemerkt[fen to optionen] = it
            }
    }

    private var zuege: List<PartieZug> = emptyList()
    private var titel = ""
    private var farbe: Nutzerfarbe? = handle.get<String>(FARBE)?.let(Nutzerfarbe::valueOf)
    private var lauf: Job? = null
    private var sichtbar = true
    private var pausiert = false
    private var geladen = false

    init {
        viewModelScope.launch { lade() }
    }

    private suspend fun lade() {
        val partie = container.partien.lade(id)
        if (partie != null) {
            titel = partie.titel
            zuege = withContext(Dispatchers.Default) {
                val baum = Pgn.import(partie.pgn).firstOrNull()?.baum ?: return@withContext emptyList()
                baum.stand.hauptvariante().zipWithNext { vor, nach -> PartieZug(vor.fen, Zuege.nachUci(nach.zug!!)) }
            }
        }
        geladen = true
        if (zuege.isEmpty()) {
            _zustand.value = AuswertungZustand.Leer
            return
        }
        val alt = withContext(Dispatchers.IO) { speicher.lade(id) }
        if (farbe == null) farbe = alt?.farbe ?: partie?.nutzerfarbe?.let(Nutzerfarbe::valueOf)
        val f = farbe
        when {
            alt != null && alt.signatur == signatur() && alt.farbe == f -> zeige(alt)
            f == null -> _zustand.value = AuswertungZustand.Farbfrage
            else -> starte()
        }
    }

    private fun signatur() = zuege.first().fen + " " + zuege.joinToString(" ") { it.zugUci }

    private suspend fun zeige(a: GespeicherteAuswertung) {
        val ergebnis = withContext(Dispatchers.Default) { Auswertungslogik.erstelle(a.zuege, a.farbe, a.frueher) }
        _zustand.value = AuswertungZustand.Fertig(ergebnis, titel)
    }

    fun waehle(f: Nutzerfarbe) {
        farbe = f
        handle[FARBE] = f.name
        lauf?.cancel()
        viewModelScope.launch {
            // Gibt es für diese Farbe schon ein Ergebnis, muss die Engine nicht noch einmal rechnen.
            val alt = withContext(Dispatchers.IO) { speicher.lade(id) }
            if (alt != null && alt.farbe == f && alt.signatur == signatur()) zeige(alt) else starte()
        }
    }

    /** Erneut nach der Farbe fragen; das alte Ergebnis bleibt, bis eine neue Auswertung fertig ist. */
    fun farbeAendern() {
        lauf?.cancel()
        _zustand.value = AuswertungZustand.Farbfrage
    }

    fun starte() {
        val f = farbe ?: return
        lauf?.cancel()
        if (!sichtbar) {
            pausiert = true
            return
        }
        _zustand.value = AuswertungZustand.Laeuft(0, zuege.size)
        lauf = viewModelScope.launch {
            try {
                val frueher = container.partien.fruehereKennzahlen(ausser = id)
                val ergebnis = withContext(Dispatchers.Default) {
                    engine.neuesSpiel()
                    PartieAuswerter(engine).auswerte(
                        zuege, f, container.einstellungen.aktuell.suchoptionen(multiPv = 2), frueher,
                    ) { fertig, gesamt -> if (isActive) _zustand.value = AuswertungZustand.Laeuft(fertig, gesamt) }
                }
                withContext(Dispatchers.IO) {
                    speicher.sichere(id, GespeicherteAuswertung(signatur(), f, frueher, ergebnis.zuege))
                }
                container.partien.setzeAuswertung(id, f, ergebnis.kennzahlen)
                _zustand.value = AuswertungZustand.Fertig(ergebnis, titel)
            } catch (abbruch: CancellationException) {
                // Eigener Abbruch oder Engine-Stopp von außen.
                // Nur wenn dieser Lauf noch gilt; sonst hat abbrechen() oder ein neuer Lauf den Zustand schon gesetzt.
                if (isActive) _zustand.value = AuswertungZustand.Abgebrochen
                throw abbruch
            } catch (e: EngineFehler) {
                android.util.Log.e("Auswertung", "Engine-Fehler", e)
                _zustand.value = AuswertungZustand.Fehler
            }
        }
    }

    fun abbrechen() {
        pausiert = false
        lauf?.cancel()
        _zustand.value = AuswertungZustand.Abgebrochen
    }

    /** Im Hintergrund rechnet die Engine nicht weiter; beim Zurückkehren beginnt der Lauf erneut. */
    fun setzeSichtbar(an: Boolean) {
        sichtbar = an
        if (!an && lauf?.isActive == true) {
            pausiert = true
            lauf?.cancel()
        } else if (an && pausiert && geladen) {
            pausiert = false
            starte()
        }
    }

    /**
     * Legt die Stellung nach Halbzug [index] als aktuelle Stellung der Partie ab,
     * damit die Analyse dort öffnet.
     */
    fun springe(index: Int, danach: () -> Unit) {
        viewModelScope.launch {
            val p = container.partien.lade(id) ?: return@launch
            val pfad = List(index + 1) { "0" }.joinToString(".")
            container.partien.sichere(id, p.pgn, pfad, p.engineSeite, p.gedreht)
            danach()
        }
    }

    private companion object {
        const val FARBE = "farbe"
    }
}
