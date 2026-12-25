package de.schachcoach.bild

import de.schachcoach.core.schach.StellungsFehler
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.R
import de.schachcoach.ui.editor.Stellungseditor
import de.schachcoach.ui.editor.fehlerText
import de.schachcoach.vision.Meldung
import java.io.File

/**
 * Erkanntes Brett über dem Originalausschnitt, mit Editor. Unten in Daumenreichweite Zugrecht und
 * Weiter. [einzelbild]: Zugrecht ist Pflicht, Rochade und en passant sind änderbar; sonst zählt nur
 * die Figurenstellung und das Zugrecht ist freiwillig.
 */
@Composable
fun KorrekturAnsicht(
    datei: File,
    eintrag: BildEintrag,
    onAendere: ((BildEintrag) -> BildEintrag) -> Unit,
    onEcken: () -> Unit,
    onFertig: () -> Unit,
    onFoto: (Boolean) -> Unit,
    einzelbild: Boolean,
    modifier: Modifier = Modifier,
    onEinlernen: (() -> Unit)? = null,
) {
    // Neu lesen verwirft Korrekturen; dann wird erst gefragt.
    var umschalten by rememberSaveable { mutableStateOf<Boolean?>(null) }
    umschalten?.let { foto ->
        AlertDialog(
            onDismissRequest = { umschalten = null },
            title = { Text(stringResource(R.string.korrektur_neu_lesen_titel)) },
            text = { Text(stringResource(R.string.korrektur_neu_lesen)) },
            confirmButton = {
                TextButton({ umschalten = null; onFoto(foto) }, Modifier.testTag("neu_lesen")) {
                    Text(stringResource(R.string.korrektur_neu_lesen_ja))
                }
            },
            dismissButton = { TextButton({ umschalten = null }) { Text(stringResource(R.string.abbrechen)) } },
        )
    }
    val leiste: @Composable () -> Unit = {
        Weiterleiste(eintrag, onAendere, onFertig, einzelbild)
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val quer = maxWidth > maxHeight
        Column {
            Stellungseditor(
                eintrag.entwurf,
                { neu -> onAendere { it.mitEntwurf(neu) } },
                gedreht = eintrag.drehung == 180,
                onDrehen = { onAendere { it.gedreht() } },
                modifier = Modifier.weight(1f),
                unsicher = eintrag.unsicher.map { Square.entries[it] }.toSet(),
                onFeldBearbeitet = { feld -> onAendere { it.copy(unsicher = it.unsicher - feld.ordinal) } },
                kopf = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Originalausschnitt(
                            datei, eintrag, stringResource(R.string.korrektur_original),
                            Modifier.width(132.dp).heightIn(max = 150.dp).clickable(role = Role.Button, onClick = onEcken),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Meldungen(eintrag)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Falls die automatische Einschätzung nicht stimmt.
                                for ((istFoto, text, tag) in listOf(
                                    Triple(false, R.string.art_screenshot, "art_screenshot"),
                                    Triple(true, R.string.art_foto, "art_foto"),
                                )) {
                                    FilterChip(
                                        eintrag.alsFoto == istFoto,
                                        { if (eintrag.korrigiert && istFoto != eintrag.alsFoto) umschalten = istFoto else onFoto(istFoto) },
                                        { Text(stringResource(text)) },
                                        modifier = Modifier.testTag(tag),
                                    )
                                }
                            }
                            TextButton(onEcken, Modifier.heightIn(min = 48.dp).testTag("ecken_anpassen")) {
                                Text(stringResource(R.string.korrektur_ecken))
                            }
                            if (onEinlernen != null && eintrag.alsFoto) {
                                TextButton(onEinlernen, Modifier.heightIn(min = 48.dp).testTag("einlernen")) {
                                    Text(stringResource(R.string.einlernen_titel))
                                }
                            }
                        }
                    }
                },
                aktionen = { if (quer) leiste() },
                zeigeZugrecht = false,
                zeigeRechte = einzelbild,
                quer = quer,
            )
            if (!quer) Surface(tonalElevation = 3.dp) { Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { leiste() } }
        }
    }
}

@Composable
private fun Meldungen(eintrag: BildEintrag) {
    val texte = buildList {
        if (eintrag.status == Bildstatus.FEHLER) add(stringResource(R.string.meldung_fehler))
        if (eintrag.status == Bildstatus.KEIN_BRETT) add(stringResource(R.string.meldung_kein_brett))
        if (eintrag.unsicher.isNotEmpty()) {
            add(pluralStringResource(R.plurals.meldung_unsichere_felder, eintrag.unsicher.size, eintrag.unsicher.size))
        } else if (Meldung.UNSICHER in eintrag.meldungen) add(stringResource(R.string.meldung_unsicher))
        if (Meldung.AUSRICHTUNG_UNSICHER in eintrag.meldungen) add(stringResource(R.string.meldung_ausrichtung))
    }
    if (texte.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag("meldungen").semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            texte.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun Weiterleiste(
    eintrag: BildEintrag,
    onAendere: ((BildEintrag) -> BildEintrag) -> Unit,
    onFertig: () -> Unit,
    einzelbild: Boolean,
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        for ((seite, wert, text) in listOf(
            Triple(Side.WHITE, "w", R.string.zug_weiss), Triple(Side.BLACK, "b", R.string.zug_schwarz),
        )) {
            FilterChip(
                eintrag.zugrecht == wert, { onAendere { it.mitZugrecht(seite) } }, { Text(stringResource(text)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("zugrecht_$wert"),
            )
        }
    }
    val hindernisse = eintrag.hindernisse()
    // Vor der Wahl gilt intern Weiß; der Vorwurf an das Zugrecht wäre dann verfrüht.
    val nurZugrecht = eintrag.zugrecht == null && hindernisse == listOf(StellungsFehler.GEGNER_STEHT_IM_SCHACH)
    val grund = when {
        einzelbild && hindernisse.isNotEmpty() && !nurZugrecht -> stringResource(fehlerText(hindernisse.first()))
        einzelbild && eintrag.zugrecht == null -> stringResource(R.string.korrektur_zugrecht_fehlt)
        else -> null
    }
    grund?.let {
        Text(
            it, Modifier.fillMaxWidth().testTag("grund"), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
    if (einzelbild) {
        Button(onFertig, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("weiter"), enabled = eintrag.analysierbar) {
            Text(stringResource(R.string.analysieren))
        }
    } else {
        OutlinedButton(onFertig, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("weiter")) {
            Text(stringResource(R.string.uebernehmen))
        }
    }
}
