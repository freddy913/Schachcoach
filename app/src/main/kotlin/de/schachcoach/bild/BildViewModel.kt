package de.schachcoach.bild

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.schachcoach.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.opencv.core.Point
import kotlin.coroutines.cancellation.CancellationException

data class BildZustand(
    val eintrag: BildEintrag? = null,
    val laedt: Boolean = false,
    val unlesbar: Boolean = false,
    val ecken: Boolean = false,
)

/** Führt die Erkennung für ein Bild aus; liefert immer einen abgeschlossenen Eintrag. */
suspend fun erkenneEintrag(dienst: Erkennungsdienst, sitzung: Sitzung, e: BildEintrag, ecken: List<Point>? = null): BildEintrag =
    try {
        // Ein als Foto gelesenes Brett bleibt Foto, auch wenn die neuen Ecken ein Rechteck bilden.
        e.mit(dienst.erkenne(sitzung.bild(e), ecken, e.foto ?: (ecken != null && e.erkanntFoto).takeIf { it }))
    } catch (abbruch: CancellationException) {
        throw abbruch
    } catch (fehler: Exception) {
        fehlgeschlagen(e, fehler)
    } catch (fehler: UnsatisfiedLinkError) {
        fehlgeschlagen(e, fehler)
    } catch (fehler: OutOfMemoryError) {
        fehlgeschlagen(e, fehler)
    }

private fun fehlgeschlagen(e: BildEintrag, fehler: Throwable): BildEintrag {
    android.util.Log.e("Erkennung", "Erkennung fehlgeschlagen", fehler)
    return e.copy(status = Bildstatus.FEHLER, ecken = e.ecken.ifEmpty { e.vorgabeEcken() })
}

/** Ein einzelnes Bild: laden, erkennen, korrigieren. */
class BildViewModel(private val container: AppContainer, private val handle: SavedStateHandle) : ViewModel() {
    val sitzung = Sitzung(container.context, "einzel")
    private val _zustand = MutableStateFlow(BildZustand())
    val zustand: StateFlow<BildZustand> = _zustand
    private var arbeit: Job? = null

    /** Eintrag vor einem laufenden Neulesen; bei Abbruch gilt er wieder. */
    private var vorher: BildEintrag? = null

    init {
        val eintrag = sitzung.lade()?.optJSONObject("bild")?.let(BildEintrag::aus)?.takeIf { sitzung.bild(it).exists() }
        _zustand.value = BildZustand(eintrag, ecken = eintrag != null && handle.get<Boolean>(ECKEN) == true)
        // Nach einem Prozessende während der Erkennung weitermachen.
        if (eintrag?.status == Bildstatus.OFFEN) arbeit = viewModelScope.launch { erkenne(eintrag) }
    }

    /** [kamera]: gerade fotografiert, also sicher ein Foto. */
    fun nimm(uri: Uri, kamera: Boolean = false) {
        arbeit?.cancel()
        arbeit = viewModelScope.launch {
            _zustand.value = _zustand.value.copy(laedt = true, unlesbar = false, ecken = false)
            val datei = withContext(Dispatchers.IO) { Bildspeicher.importiere(container.context, uri, sitzung.ordner) }
            // Die Rohaufnahme der Kamera wird nach dem Kopieren nicht mehr gebraucht.
            if (uri.scheme == "file") uri.path?.let { java.io.File(it).delete() }
            if (datei == null) {
                haltAn()
                _zustand.value = _zustand.value.copy(laedt = false, unlesbar = true)
                return@launch
            }
            val neu = BildEintrag(1, datei.name, datei.breite, datei.hoehe, foto = true.takeIf { kamera })
            vorher = null
            setze(neu)
            sitzung.raeumeAuf(listOf(neu))
            erkenne(neu)
        }
    }

    private suspend fun erkenne(e: BildEintrag, ecken: List<Point>? = null) = coroutineScope {
        _zustand.value = _zustand.value.copy(eintrag = e, laedt = true)
        val fertig = erkenneEintrag(container.erkennung, sitzung, e, ecken)
        ensureActive()
        vorher = null
        setze(fertig)
        handle[ECKEN] = fertig.status == Bildstatus.KEIN_BRETT
        _zustand.value = _zustand.value.copy(laedt = false, ecken = fertig.status == Bildstatus.KEIN_BRETT)
    }

    /** Erkennung abbrechen; das Bild bleibt und kann von Hand bearbeitet werden. */
    fun abbrechen() {
        arbeit?.cancel()
        haltAn()
        _zustand.value = _zustand.value.copy(laedt = false)
    }

    /** Nach einem abgebrochenen Lesen bleibt kein Eintrag offen. */
    private fun haltAn() {
        val alt = vorher
        vorher = null
        val e = alt ?: _zustand.value.eintrag ?: return
        if (e.status == Bildstatus.OFFEN) setze(e.copy(status = Bildstatus.FEHLER, ecken = e.vorgabeEcken()))
        else if (alt != null) setze(alt)
    }

    fun aendere(f: (BildEintrag) -> BildEintrag) {
        _zustand.value.eintrag?.let { alt ->
            val neu = f(alt)
            setze(if (neu.korrigiertGegenueber(alt)) neu.copy(korrigiert = true) else neu)
        }
    }

    fun zeigeEcken(an: Boolean) {
        handle[ECKEN] = an
        _zustand.value = _zustand.value.copy(ecken = an)
    }

    /** Neu lesen mit den vom Nutzer gesetzten Ecken. */
    fun setzeEcken(ecken: List<Float>) {
        val e = _zustand.value.eintrag ?: return
        zeigeEcken(false)
        arbeit?.cancel()
        vorher = vorher ?: e
        val neu = e.copy(ecken = ecken)
        arbeit = viewModelScope.launch { erkenne(neu, neu.eckpunkte()) }
    }

    /** Falsche Einschätzung Screenshot/Foto berichtigen; liest das Bild mit denselben Ecken neu. */
    fun setzeFoto(foto: Boolean) {
        val e = _zustand.value.eintrag ?: return
        if (e.alsFoto == foto && e.status == Bildstatus.FERTIG) return
        arbeit?.cancel()
        vorher = vorher ?: e
        // Erst das Ergebnis wird gesichert.
        val neu = e.copy(foto = foto)
        arbeit = viewModelScope.launch { erkenne(neu, neu.eckpunkte().takeIf { neu.status == Bildstatus.FERTIG }) }
    }

    private fun setze(e: BildEintrag) {
        _zustand.value = _zustand.value.copy(eintrag = e)
        sitzung.sichere(JSONObject().put("bild", e.json()))
    }

    private companion object {
        const val ECKEN = "ecken"
    }
}
