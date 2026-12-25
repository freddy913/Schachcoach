package de.schachcoach.ui.editor

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.schachcoach.R
import de.schachcoach.core.schach.FenErgebnis
import de.schachcoach.core.schach.StellungsFehler
import de.schachcoach.core.schach.Stellungsentwurf
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.Schirm

/** „Stellung einrichten“; der Entwurf übersteht Drehen und Prozessende als FEN. */
@Composable
fun EditorScreen(navigator: Navigator, startFen: String?) {
    var fen by rememberSaveable {
        mutableStateOf((startFen?.let(Stellungsentwurf::vonFen) ?: Stellungsentwurf.grundstellung()).toFen())
    }
    var halbzuege by rememberSaveable { mutableStateOf(startFen?.let { fenZaehler(it).first } ?: 0) }
    var zugnummer by rememberSaveable { mutableStateOf(startFen?.let { fenZaehler(it).second } ?: 1) }
    var gedreht by rememberSaveable { mutableStateOf(false) }
    val entwurf = Stellungsentwurf.vonFen(fen) ?: Stellungsentwurf.grundstellung()

    Schirm(stringResource(R.string.start_einrichten), navigator::zurueck) { rand ->
        Stellungseditor(
            entwurf, { fen = it.toFen() }, gedreht, { gedreht = !gedreht }, Modifier.padding(rand),
            zaehler = halbzuege to zugnummer,
            onZaehler = { (h, z) ->
                halbzuege = h
                zugnummer = z
            },
            aktionen = {
                val pruefung = entwurf.pruefe()
                // Eine beendete Stellung (Matt, Patt) darf man ansehen.
                val frei = pruefung is FenErgebnis.Ok ||
                    (pruefung as FenErgebnis.Fehler).gruende == listOf(StellungsFehler.SPIEL_BEENDET)
                Button(
                    { navigator.analyseFen(entwurf.toFen(halbzuege, zugnummer), gedreht = gedreht) },
                    Modifier.fillMaxWidth().testTag("analysieren"), enabled = frei,
                ) { Text(stringResource(R.string.analysieren)) }
            },
        )
    }
}
