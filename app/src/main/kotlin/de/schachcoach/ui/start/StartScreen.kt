package de.schachcoach.ui.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.Schirm

@Composable
fun StartScreen(container: AppContainer, navigator: Navigator) {
    var spielen by rememberSaveable { mutableStateOf(false) }
    val entwurf by produceState<Long?>(null, container) { value = container.partien.letzterEntwurf()?.id }

    Schirm(
        stringResource(R.string.app_name), null,
        aktionen = {
            IconKnopf(R.drawable.ic_einstellungen, stringResource(R.string.einstellungen), Modifier.testTag("einstellungen"), onClick = navigator::einstellungen)
        },
    ) { rand ->
        Column(
            Modifier.padding(rand).fillMaxSize().verticalScroll(rememberScrollState()).wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 480.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val breit = Modifier.fillMaxWidth().heightIn(min = 60.dp)
            Button(navigator::bild, breit.testTag("start_bild")) { Text(stringResource(R.string.start_bild)) }
            FilledTonalButton({ navigator.editor() }, breit.testTag("start_einrichten")) { Text(stringResource(R.string.start_einrichten)) }
            FilledTonalButton({ spielen = true }, breit.testTag("start_spielen")) { Text(stringResource(R.string.start_spielen)) }
            FilledTonalButton(navigator::gespeichert, breit.testTag("start_gespeichert")) { Text(stringResource(R.string.start_gespeichert)) }
            FilledTonalButton(navigator::mehrbild, breit.testTag("start_mehrbild")) { Text(stringResource(R.string.start_mehrbild)) }
            entwurf?.let { id ->
                OutlinedButton({ navigator.partie(id) }, breit.testTag("start_weiter")) { Text(stringResource(R.string.start_weiter)) }
            }
        }
    }

    if (spielen) {
        fun los(engine: Side?) {
            spielen = false
            navigator.analyseFen(GRUNDSTELLUNG_FEN, engine?.name, gedreht = engine == Side.WHITE)
        }
        AlertDialog(
            onDismissRequest = { spielen = false },
            title = { Text(stringResource(R.string.start_spielen)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val breit = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    Button({ los(Side.BLACK) }, breit.testTag("spiele_weiss")) { Text(stringResource(R.string.gegner_ich_weiss)) }
                    Button({ los(Side.WHITE) }, breit.testTag("spiele_schwarz")) { Text(stringResource(R.string.gegner_ich_schwarz)) }
                    OutlinedButton({ los(null) }, breit.testTag("spiele_beide")) { Text(stringResource(R.string.gegner_beide)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ spielen = false }) { Text(stringResource(R.string.abbrechen)) } },
        )
    }
}
