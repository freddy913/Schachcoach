package de.schachcoach.bild

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.schachcoach.R
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.Schirm

@Composable
fun EinlernenScreen(navigator: Navigator, vm: EinlernenViewModel) {
    val z by vm.zustand.collectAsState()
    var platz by rememberSaveable { mutableIntStateOf(0) }
    val quellen = rememberBildquellen(mehrere = false) { bilder, _ -> vm.nimm(platz, bilder.first()) }
    val eckenFoto = z.ecken?.let { z.fotos[it] }
    BackHandler(eckenFoto != null) { vm.zeigeEcken(null) }

    Schirm(
        stringResource(if (eckenFoto != null) R.string.ecken_titel else R.string.einlernen_titel),
        { if (eckenFoto != null) vm.zeigeEcken(null) else navigator.zurueck() },
    ) { rand ->
        val m = Modifier.padding(rand)
        when {
            z.laedt -> Fortschritt(stringResource(R.string.bild_erkennt), vm::abbrechen, m)
            eckenFoto != null -> EckenAnsicht(
                vm.sitzung.bild(eckenFoto.eintrag), eckenFoto.eintrag, { vm.bestaetige(z.ecken!!, it) },
                { vm.zeigeEcken(null) }, m, fertigText = R.string.einlernen_ecken_ok,
            )
            else -> Box(m.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (z.eingelernt) {
                        Text(stringResource(R.string.einlernen_aktiv), Modifier.testTag("aktiv"), style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(vm::zuruecksetzen, Modifier.heightIn(min = 48.dp).testTag("zuruecksetzen")) {
                            Text(stringResource(R.string.einlernen_zuruecksetzen))
                        }
                    }
                    Text(stringResource(R.string.einlernen_anleitung))
                    for (i in 0..1) {
                        Fotokarte(
                            vm, i, z.fotos[i],
                            onKamera = { platz = i; quellen.kamera() },
                            onGalerie = { platz = i; quellen.galerie() },
                        )
                    }
                    if (quellen.kameraVerweigert) KameraHinweis()
                    z.fehler?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                    Button(vm::lerne, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lernen"), enabled = z.bereit) {
                        Text(stringResource(R.string.einlernen_start))
                    }
                }
            }
        }
    }
}

@Composable
private fun Fotokarte(
    vm: EinlernenViewModel,
    platz: Int,
    foto: Einlernfoto?,
    onKamera: () -> Unit,
    onGalerie: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().testTag("foto_$platz"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (platz == 0) R.string.einlernen_foto_weiss else R.string.einlernen_foto_schwarz),
                style = MaterialTheme.typography.titleSmall,
            )
            if (foto != null) {
                rememberBild(vm.sitzung.bild(foto.eintrag), 320)?.let {
                    Image(it.asImageBitmap(), stringResource(R.string.mehrbild_miniatur), Modifier.size(120.dp))
                }
                if (foto.geprueft) Text(stringResource(R.string.einlernen_geprueft), color = MaterialTheme.colorScheme.primary)
                foto.fehler?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onKamera, Modifier.testTag("kamera_$platz")) { Text(stringResource(R.string.bild_kamera)) }
                TextButton(onGalerie, Modifier.testTag("galerie_$platz")) { Text(stringResource(R.string.bild_galerie)) }
                if (foto != null) {
                    TextButton({ vm.zeigeEcken(platz) }, Modifier.testTag("ecken_$platz")) {
                        Text(stringResource(R.string.einlernen_ecken))
                    }
                }
            }
        }
    }
}
