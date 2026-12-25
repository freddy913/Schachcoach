package de.schachcoach.mehrbild

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.AppContainer
import de.schachcoach.bild.BildEintrag
import de.schachcoach.bild.Bildspeicher
import de.schachcoach.bild.Bildstatus
import de.schachcoach.bild.MAX_BILDER
import de.schachcoach.bild.Sitzung
import de.schachcoach.bild.erkenneEintrag
import de.schachcoach.core.rekonstruktion.Bild
import de.schachcoach.core.rekonstruktion.Ergebnis
import de.schachcoach.core.rekonstruktion.Optionen
import de.schachcoach.core.rekonstruktion.Paar
import de.schachcoach.core.rekonstruktion.Rekonstrukteur
import de.schachcoach.core.schach.Pgn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class MehrbildZustand(
    val eintraege: List<BildEintrag> = emptyList(),
    val ergebnis: Ergebnis? = null,
    /** Angezeigte Reihenfolge: je Stellung die Bild-IDs (gleiche Bilder gemeinsam). */
    val folge: List<List<Int>> = emptyList(),
    val manuell: Boolean = false,
    val auswahl: Map<Paar, List<String>> = emptyMap(),
    /** Fertig gelesene und zu lesende Bilder, solange die Erkennung läuft. */
    val erkennt: Pair<Int, Int>? = null,
    val laedt: Boolean = false,
    val rechnet: Boolean = false,
    val unlesbar: Int = 0,
    val bearbeitet: Int? = null,
    val ecken: Boolean = false,
    /** Datensatz der gespeicherten Partie, solange sich nichts geändert hat. */
    val partieId: Long? = null,
    /** Zuletzt gespeicherter Datensatz und sein PGN, damit erneutes Speichern kein Doppel anlegt. */
    val merkId: Long? = null,
    val merkPgn: String? = null,
    /** Bilder, die wegen der Obergrenze nicht übernommen wurden. */
    val zuViele: Int = 0,
) {
    fun eintrag(id: Int) = eintraege.firstOrNull { it.id == id }
    val offen: Int get() = eintraege.count { it.status == Bildstatus.OFFEN }

    /** Bilder, die in keiner Stellung der Folge vorkommen. */
    val unbenutzt: List<BildEintrag>
        get() {
            val benutzt = folge.flatten().toSet()
            return eintraege.filter { it.id !in benutzt }
        }

    /** Alles geklärt und mindestens ein Zug: die Partie kann gespeichert werden. */
    val fertig: Boolean get() = ergebnis?.partie != null && (ergebnis.stellungen.size >= 2) && offen == 0 && !rechnet
}

/** Mehrere Bilder eines Spiels: erkennen, ordnen, Übergänge klären, speichern. */
class MehrbildViewModel(private val container: AppContainer, private val handle: SavedStateHandle) : ViewModel() {
    val sitzung = Sitzung(container.context, "partie")
    private val _zustand = MutableStateFlow(MehrbildZustand())
    val zustand: StateFlow<MehrbildZustand> = _zustand
    private var lesen: Job? = null
    private var rechnen: Job? = null
    private var angehalten = false
    private var speichert = false
    private var naechsteId = 1

    init {
        sitzung.lade()?.let(::stelleWiederHer)
        _zustand.update {
            val bearbeitet = handle.get<Int>(BEARBEITET)?.takeIf { id -> it.eintrag(id) != null }
            it.copy(bearbeitet = bearbeitet, ecken = bearbeitet != null && handle.get<Boolean>(ECKEN) == true)
        }
        rechneNeu()
        if (!angehalten) erkenneOffene()
    }

    /**
     * Kopiert die Bilder sofort (die Leserechte gelten nur kurz) und liest sie nacheinander.
     * [ersetzen]: neue Partie; sonst anhängen bzw. hinter dem Bild [nach] einfügen.
     */
    fun nimm(uris: List<Uri>, ersetzen: Boolean = false, nach: Int? = null, kamera: Boolean = false) {
        lesen?.cancel()
        angehalten = false
        lesen = viewModelScope.launch {
            if (ersetzen) {
                rechnen?.cancel()
                _zustand.value = MehrbildZustand()
                naechsteId = 1
                sitzung.raeumeAuf(emptyList())
            }
            _zustand.update { it.copy(laedt = true, unlesbar = 0, zuViele = 0, bearbeitet = null) }
            val platz = MAX_BILDER - _zustand.value.eintraege.size
            val neue = mutableListOf<BildEintrag>()
            var unlesbar = 0
            for (uri in uris.take(maxOf(0, platz))) {
                val datei = withContext(Dispatchers.IO) { Bildspeicher.importiere(container.context, uri, sitzung.ordner) }
                if (uri.scheme == "file") uri.path?.let { java.io.File(it).delete() }
                if (datei == null) unlesbar++ else neue += BildEintrag(naechsteId++, datei.name, datei.breite, datei.hoehe, foto = true.takeIf { kamera })
            }
            _zustand.update { z ->
                val stelle = nach?.let { n -> z.eintraege.indexOfFirst { it.id == n } }?.takeIf { it >= 0 }
                val alle = z.eintraege.toMutableList().apply { addAll(stelle?.plus(1) ?: size, neue) }
                z.copy(eintraege = alle, laedt = false, unlesbar = unlesbar, zuViele = maxOf(0, uris.size - maxOf(0, platz)), partieId = null)
            }
            sichere()
            lies()
        }
    }

    private fun erkenneOffene() {
        if (_zustand.value.offen == 0) return
        lesen?.cancel()
        lesen = viewModelScope.launch { lies() }
    }

    private suspend fun lies() {
        val gesamt = _zustand.value.offen
        var fertig = 0
        while (true) {
            val e = _zustand.value.eintraege.firstOrNull { it.status == Bildstatus.OFFEN } ?: break
            _zustand.update { it.copy(erkennt = fertig to gesamt) }
            val neu = erkenneEintrag(container.erkennung, sitzung, e)
            kotlin.coroutines.coroutineContext.ensureActive()
            // Inzwischen von Hand gefüllte Bilder behalten die Handarbeit.
            if (_zustand.value.eintrag(e.id)?.status == Bildstatus.OFFEN) ersetze(neu)
            fertig++
        }
        _zustand.update { it.copy(erkennt = null) }
        rechneNeu()
    }

    fun abbrechen() {
        lesen?.cancel()
        angehalten = true
        _zustand.update { it.copy(erkennt = null, laedt = false) }
        sichere()
        rechneNeu()
    }

    fun fortsetzen() {
        angehalten = false
        sichere()
        erkenneOffene()
    }

    fun verschiebe(stellungId: Int, um: Int) {
        val folge = _zustand.value.folge.toMutableList()
        val von = folge.indexOfFirst { it.first() == stellungId }
        val ziel = von + um
        if (von < 0 || ziel !in folge.indices) return
        folge.add(ziel, folge.removeAt(von))
        _zustand.update { z ->
            val geordnet = folge.flatten().mapNotNull(z::eintrag)
            z.copy(folge = folge, eintraege = geordnet + z.eintraege.filter { it !in geordnet }, manuell = true, partieId = null)
        }
        sichere()
        rechneNeu()
    }

    fun entferne(ids: List<Int>) {
        _zustand.update { z ->
            z.copy(
                eintraege = z.eintraege.filter { it.id !in ids },
                folge = z.folge.map { g -> g.filter { it !in ids } }.filter { it.isNotEmpty() },
                bearbeitet = null, partieId = null,
            )
        }
        sichere()
        sitzung.raeumeAuf(_zustand.value.eintraege)
        rechneNeu()
    }

    fun waehle(paar: Paar, uci: List<String>?) {
        _zustand.update {
            it.copy(auswahl = if (uci == null) it.auswahl - paar else it.auswahl + (paar to uci), partieId = null)
        }
        sichere()
        rechneNeu()
    }

    fun setzeZugrecht(ids: List<Int>, seite: Side) {
        _zustand.value.eintraege.filter { it.id in ids }.forEach { ersetze(it.mitZugrecht(seite)) }
        rechneNeu()
    }

    fun bearbeite(id: Int?) {
        handle[BEARBEITET] = id
        val ecken = id != null && _zustand.value.eintrag(id)?.status == Bildstatus.KEIN_BRETT
        handle[ECKEN] = ecken
        _zustand.update { it.copy(bearbeitet = id, ecken = ecken) }
        if (id == null) rechneNeu()
    }

    fun zeigeEcken(an: Boolean) {
        handle[ECKEN] = an
        _zustand.update { it.copy(ecken = an) }
    }

    fun aendere(f: (BildEintrag) -> BildEintrag) {
        val z = _zustand.value
        val alt = z.bearbeitet?.let(z::eintrag) ?: return
        var neu = f(alt)
        // Wer ein nicht lesbares Bild von Hand füllt, will es verwenden. Nur Figuren zählen: Das
        // Zugrecht allein macht aus einem ungelesenen Bild kein fertiges (sonst bliebe es leer).
        if (neu.platzierung != alt.platzierung) neu = neu.copy(status = Bildstatus.FERTIG)
        if (neu.korrigiertGegenueber(alt)) neu = neu.copy(korrigiert = true)
        ersetze(neu)
    }

    fun setzeEcken(ecken: List<Float>) {
        val z = _zustand.value
        val e = z.bearbeitet?.let(z::eintrag) ?: return
        zeigeEcken(false)
        lesen?.cancel()
        lesen = viewModelScope.launch {
            _zustand.update { it.copy(laedt = true) }
            val neu = e.copy(ecken = ecken)
            ersetze(erkenneEintrag(container.erkennung, sitzung, neu, neu.eckpunkte()))
            _zustand.update { it.copy(laedt = false) }
        }
    }

    fun setzeFoto(foto: Boolean) {
        val z = _zustand.value
        val e = z.bearbeitet?.let(z::eintrag) ?: return
        if (e.alsFoto == foto && e.status == Bildstatus.FERTIG) return
        // Erst das Ergebnis ersetzt den Eintrag; bei Abbruch bleibt der alte.
        val neu = e.copy(foto = foto)
        lesen?.cancel()
        lesen = viewModelScope.launch {
            _zustand.update { it.copy(laedt = true) }
            val ecken = neu.eckpunkte().takeIf { neu.status == Bildstatus.FERTIG }
            ersetze(erkenneEintrag(container.erkennung, sitzung, neu, ecken))
            _zustand.update { it.copy(laedt = false) }
        }
    }

    /** Die Reihenfolge von Hand verwerfen und wieder sortieren lassen. */
    fun automatischSortieren() {
        _zustand.update { it.copy(manuell = false, partieId = null) }
        sichere()
        rechneNeu()
    }

    /** Speichert die vollständige Partie einmal und liefert ihre ID. */
    fun speichere(titel: String, danach: (Long) -> Unit = {}) {
        val z = _zustand.value
        z.partieId?.let { return danach(it) }
        val partie = z.ergebnis?.partie ?: return
        if (!z.fertig || speichert) return
        speichert = true
        viewModelScope.launch {
            val pgn = withContext(Dispatchers.Default) { Pgn.export(partie) }
            val alt = z.merkId?.let { container.partien.lade(it) }
            val id = when {
                alt == null || alt.pgn != z.merkPgn -> container.partien.fuegeGespeicherteEin(titel, pgn)
                alt.pgn == pgn -> alt.id
                else -> alt.id.also { container.partien.sichere(it, pgn, "", alt.engineSeite, alt.gedreht) }
            }
            _zustand.update { it.copy(partieId = id, merkId = id, merkPgn = pgn) }
            sichere()
            speichert = false
            danach(id)
        }
    }

    fun pgn(): String? = _zustand.value.ergebnis?.partie?.let(Pgn::export)

    private fun ersetze(e: BildEintrag) {
        _zustand.update { z -> z.copy(eintraege = z.eintraege.map { if (it.id == e.id) e else it }, partieId = null) }
        sichere()
    }

    private fun rechneNeu() {
        rechnen?.cancel()
        rechnen = viewModelScope.launch {
            val z = _zustand.value
            val bilder = z.eintraege.filter { it.status == Bildstatus.FERTIG }.map {
                Bild(it.id, it.platzierung, it.zugrecht?.let { s -> if (s == "w") Side.WHITE else Side.BLACK })
            }
            if (bilder.isEmpty()) {
                _zustand.update { it.copy(ergebnis = null, folge = emptyList(), rechnet = false) }
                return@launch
            }
            _zustand.update { it.copy(rechnet = true) }
            val ergebnis = withContext(Dispatchers.Default) {
                Rekonstrukteur.rekonstruiere(
                    bilder, Optionen(sortieren = !z.manuell, auswahl = z.auswahl), abbruch = { !isActive },
                )
            }
            _zustand.update { it.copy(ergebnis = ergebnis, folge = ergebnis.stellungen.map { s -> s.bildIds }, rechnet = false) }
            if (_zustand.value.offen == 0 && !angehalten) bereinige(ergebnis)
        }
    }

    /** Zugwahlen verwerfen, die zu keinem Übergang mehr passen; der Hinweis endet mit der nächsten Rechnung. */
    private fun bereinige(e: Ergebnis) {
        val paare = e.uebergaenge.map { it.paar }.toSet() - e.ignorierteAuswahl.toSet()
        val alt = _zustand.value.auswahl
        if (alt.keys.all { it in paare }) return
        _zustand.update { it.copy(auswahl = alt.filterKeys { p -> p in paare }) }
        sichere()
    }

    private fun sichere() {
        val z = _zustand.value
        // Reihenfolge der Einträge ist die Eingabereihenfolge der Rekonstruktion.
        val auswahl = JSONArray()
        z.auswahl.forEach { (paar, uci) ->
            auswahl.put(JSONObject().put("von", paar.von).put("nach", paar.nach).put("uci", JSONArray(uci)))
        }
        sitzung.sichere(
            JSONObject().put("bilder", JSONArray(z.eintraege.map { it.json() })).put("manuell", z.manuell)
                .put("auswahl", auswahl).put("partie", z.partieId ?: -1L).put("angehalten", angehalten)
                .put("naechsteId", naechsteId).put("merkId", z.merkId ?: -1L).putOpt("merkPgn", z.merkPgn)
        )
    }

    private fun stelleWiederHer(o: JSONObject) {
        val bilder = o.getJSONArray("bilder")
        val eintraege = List(bilder.length()) { BildEintrag.aus(bilder.getJSONObject(it)) }
            .filter { sitzung.bild(it).exists() }
        val a = o.getJSONArray("auswahl")
        val auswahl = List(a.length()) { a.getJSONObject(it) }.associate { w ->
            val uci = w.getJSONArray("uci")
            Paar(w.getInt("von"), w.getInt("nach")) to List(uci.length()) { uci.getString(it) }
        }
        angehalten = o.optBoolean("angehalten")
        naechsteId = maxOf(o.optInt("naechsteId", 1), (eintraege.maxOfOrNull { it.id } ?: 0) + 1)
        _zustand.value = MehrbildZustand(
            eintraege, merkId = o.optLong("merkId", -1L).takeIf { it >= 0 }, merkPgn = o.optString("merkPgn").ifEmpty { null }, manuell = o.getBoolean("manuell"), auswahl = auswahl,
            partieId = o.getLong("partie").takeIf { it >= 0 },
        )
    }

    private companion object {
        const val BEARBEITET = "bearbeitet"
        const val ECKEN = "ecken"
    }
}
