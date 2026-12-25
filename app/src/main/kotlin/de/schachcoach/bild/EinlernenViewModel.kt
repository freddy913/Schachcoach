package de.schachcoach.bild

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.schachcoach.AppContainer
import de.schachcoach.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.opencv.core.Point
import kotlin.coroutines.cancellation.CancellationException

/** Ein Foto zum Einlernen; [geprueft]: Ecken bestätigt und Grundstellung erkannt. */
data class Einlernfoto(val eintrag: BildEintrag, val geprueft: Boolean = false, val fehler: Int? = null)

data class EinlernZustand(
    /** Platz 0: von Weiß aus, Platz 1: von Schwarz aus. */
    val fotos: List<Einlernfoto?> = listOf(null, null),
    /** Platz, dessen Ecken gerade gesetzt werden. */
    val ecken: Int? = null,
    val laedt: Boolean = false,
    val eingelernt: Boolean = false,
    val fehler: Int? = null,
) {
    val bereit: Boolean get() = fotos.all { it?.geprueft == true }
}

class EinlernenViewModel(private val container: AppContainer) : ViewModel() {
    val sitzung = Sitzung(container.context, "einlernen")
    private val _zustand = MutableStateFlow(EinlernZustand(eingelernt = container.einlerner.eingelernt))
    val zustand: StateFlow<EinlernZustand> = _zustand
    private var arbeit: Job? = null

    init {
        sitzung.lade()?.let { o ->
            val fotos = List(2) { i ->
                o.optJSONObject("foto$i")?.let { f ->
                    Einlernfoto(BildEintrag.aus(f), o.optBoolean("geprueft$i")).takeIf { sitzung.bild(it.eintrag).exists() }
                }
            }
            _zustand.update { it.copy(fotos = fotos) }
        }
    }

    fun nimm(platz: Int, uri: Uri) = starte {
        val datei = withContext(Dispatchers.IO) { Bildspeicher.importiere(container.context, uri, sitzung.ordner) }
        if (uri.scheme == "file") uri.path?.let { java.io.File(it).delete() }
        if (datei == null) {
            _zustand.update { it.copy(fehler = R.string.bild_unlesbar) }
            return@starte
        }
        val eintrag = BildEintrag(platz + 1, datei.name, datei.breite, datei.hoehe, foto = true)
        val ecken = container.einlerner.findeEcken(sitzung.bild(eintrag))
        val mitEcken = eintrag.copy(
            ecken = ecken?.flatMap { listOf(it.x.toFloat(), it.y.toFloat()) } ?: eintrag.vorgabeEcken(),
        )
        setze(platz, Einlernfoto(mitEcken))
        sitzung.raeumeAuf(_zustand.value.fotos.mapNotNull { it?.eintrag })
        // Die Ecken werden immer gezeigt, damit der Nutzer sie prüfen kann.
        _zustand.update { it.copy(ecken = platz) }
    }

    fun zeigeEcken(platz: Int?) = _zustand.update { it.copy(ecken = platz) }

    fun bestaetige(platz: Int, ecken: List<Float>) {
        val foto = _zustand.value.fotos[platz] ?: return
        _zustand.update { it.copy(ecken = null) }
        starte {
            val eintrag = foto.eintrag.copy(ecken = ecken)
            val gut = container.einlerner.istGrundstellung(sitzung.bild(eintrag), eintrag.eckpunkte())
            setze(platz, Einlernfoto(eintrag, gut, R.string.einlernen_keine_grundstellung.takeUnless { gut }))
        }
    }

    fun lerne() {
        if (!_zustand.value.bereit) return
        starte {
            val fotos = _zustand.value.fotos.map { sitzung.bild(it!!.eintrag) to it.eintrag.eckpunkte() }
            val gut = container.einlerner.lerneEin(fotos)
            _zustand.update {
                it.copy(eingelernt = container.einlerner.eingelernt, fehler = R.string.einlernen_keine_grundstellung.takeUnless { gut })
            }
        }
    }

    fun zuruecksetzen() {
        container.einlerner.zuruecksetzen()
        sitzung.raeumeAuf(emptyList())
        sitzung.sichere(JSONObject())
        _zustand.value = EinlernZustand(eingelernt = container.einlerner.eingelernt)
    }

    fun abbrechen() {
        arbeit?.cancel()
        _zustand.update { it.copy(laedt = false) }
    }

    private fun starte(f: suspend () -> Unit) {
        arbeit?.cancel()
        arbeit = viewModelScope.launch {
            _zustand.update { it.copy(laedt = true, fehler = null) }
            try {
                f()
            } catch (abbruch: CancellationException) {
                throw abbruch
            } catch (e: Exception) {
                melde(e)
            } catch (e: UnsatisfiedLinkError) {
                melde(e)
            } catch (e: OutOfMemoryError) {
                melde(e)
            }
            _zustand.update { it.copy(laedt = false) }
        }
    }

    private fun melde(e: Throwable) {
        android.util.Log.e("Einlernen", "Einlernen fehlgeschlagen", e)
        _zustand.update { it.copy(fehler = R.string.einlernen_fehler) }
    }

    private fun setze(platz: Int, foto: Einlernfoto) {
        _zustand.update { z -> z.copy(fotos = z.fotos.toMutableList().also { it[platz] = foto }) }
        val o = JSONObject()
        _zustand.value.fotos.forEachIndexed { i, f ->
            if (f != null) o.put("foto$i", f.eintrag.json()).put("geprueft$i", f.geprueft)
        }
        sitzung.sichere(o)
    }
}
