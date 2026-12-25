package de.schachcoach.bild

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.Ziel
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.Schirm

fun NavGraphBuilder.bildZiele(container: AppContainer, navigator: Navigator) {
    composable(Ziel.BILD) {
        BildScreen(container, navigator, viewModel(factory = viewModelFactory {
            initializer { BildViewModel(container, createSavedStateHandle()) }
        }))
    }
    composable(EINLERNEN) {
        EinlernenScreen(navigator, viewModel(factory = viewModelFactory {
            initializer { EinlernenViewModel(container) }
        }))
    }
}

private const val EINLERNEN = "einlernen"

/** „Mein Brett einlernen“ öffnen. */
fun Navigator.einlernen() = nav.navigate(EINLERNEN) { launchSingleTop = true }

@Composable
fun BildScreen(container: AppContainer, navigator: Navigator, vm: BildViewModel) {
    val zustand by vm.zustand.collectAsState()
    val quellen = rememberBildquellen(mehrere = false) { bilder, kamera -> vm.nimm(bilder.first(), kamera) }
    val eingang by container.eingang.collectAsState()
    LaunchedEffect(eingang) {
        if (eingang.size == 1) {
            vm.nimm(eingang.first())
            container.eingang.value = emptyList()
        }
    }
    val eintrag = zustand.eintrag
    BackHandler(zustand.ecken) { vm.zeigeEcken(false) }

    Schirm(
        stringResource(if (zustand.ecken) R.string.ecken_titel else R.string.start_bild),
        { if (zustand.ecken) vm.zeigeEcken(false) else navigator.zurueck() },
        aktionen = {
            if (eintrag != null && !zustand.laedt && !zustand.ecken) {
                IconKnopf(R.drawable.ic_bild_galerie, stringResource(R.string.bild_galerie), Modifier.testTag("neu_galerie"), onClick = quellen.galerie)
                IconKnopf(R.drawable.ic_bild_kamera, stringResource(R.string.bild_kamera), Modifier.testTag("neu_kamera"), onClick = quellen.kamera)
            }
        },
    ) { rand ->
        val m = Modifier.padding(rand)
        when {
            zustand.laedt -> Fortschritt(stringResource(R.string.bild_erkennt), vm::abbrechen, m)
            eintrag == null -> Quellwahl(quellen, zustand.unlesbar, navigator::einlernen, m)
            zustand.ecken -> EckenAnsicht(vm.sitzung.bild(eintrag), eintrag, vm::setzeEcken, { vm.zeigeEcken(false) }, m)
            else -> Column(m) {
                if (zustand.unlesbar) Text(stringResource(R.string.bild_unlesbar), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                if (quellen.kameraVerweigert) Box(Modifier.padding(12.dp)) { KameraHinweis() }
                KorrekturAnsicht(
                    vm.sitzung.bild(eintrag), eintrag, vm::aendere, { vm.zeigeEcken(true) },
                    onFertig = {
                        navigator.analyseFen(eintrag.entwurf.toFen(), gedreht = eintrag.drehung == 180)
                    },
                    onFoto = vm::setzeFoto,
                    einzelbild = true,
                    onEinlernen = navigator::einlernen,
                )
            }
        }
    }
}

@Composable
private fun Quellwahl(quellen: Bildquellen, unlesbar: Boolean, onEinlernen: () -> Unit, modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (unlesbar) Text(stringResource(R.string.bild_unlesbar), color = MaterialTheme.colorScheme.error)
            Button(quellen.galerie, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("galerie")) {
                Text(stringResource(R.string.bild_galerie))
            }
            OutlinedButton(quellen.kamera, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("kamera")) {
                Text(stringResource(R.string.bild_kamera))
            }
            if (quellen.kameraVerweigert) KameraHinweis()
            TextButton(onEinlernen, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("einlernen")) {
                Text(stringResource(R.string.einlernen_titel))
            }
        }
    }
}

/** Warten mit Abbrechen; auch von der Mehrbild-Ansicht genutzt. */
@Composable
fun Fortschritt(text: String, onAbbrechen: () -> Unit, modifier: Modifier = Modifier, anteil: Float? = null) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(24.dp).testTag("fortschritt"), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (anteil == null) CircularProgressIndicator() else CircularProgressIndicator({ anteil })
            Text(text, textAlign = TextAlign.Center)
            OutlinedButton(onAbbrechen, Modifier.heightIn(min = 48.dp).testTag("abbrechen")) {
                Text(stringResource(R.string.abbrechen))
            }
        }
    }
}
