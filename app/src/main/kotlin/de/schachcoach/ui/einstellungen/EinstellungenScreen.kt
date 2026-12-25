package de.schachcoach.ui.einstellungen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.bild.einlernen
import de.schachcoach.daten.Sprache
import de.schachcoach.daten.Brettfarbe
import de.schachcoach.daten.Darstellung
import de.schachcoach.daten.Einstellungen
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.analyse.StaerkeWahl
import de.schachcoach.ui.bausteine.Schirm

private tailrec fun Context.activity(): Activity? =
    this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

@Composable
fun EinstellungenScreen(container: AppContainer, navigator: Navigator) {
    val e by container.einstellungen.werte.collectAsState()
    val aendere = container.einstellungen::aendere
    val kerne = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)

    Schirm(stringResource(R.string.einstellungen), navigator::zurueck) { rand ->
        Column(
            Modifier.padding(rand).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Gruppe(R.string.einst_engine)
            Wahl(R.string.einst_suchzeit, Einstellungen.SUCHZEITEN, e.suchzeitMs, "suchzeit", {
                stringResource(R.string.einst_sekunden, String.format(androidx.compose.ui.platform.LocalConfiguration.current.locales[0], "%.1f", it / 1000.0))
            }) { v -> aendere { it.copy(suchzeitMs = v) } }
            Wahl(R.string.einst_varianten, (1..5).toList(), e.varianten, "varianten", { it.toString() }) { v -> aendere { it.copy(varianten = v) } }
            Wahl(R.string.einst_threads, (1..kerne).toList(), e.threads, "threads", { it.toString() }) { v -> aendere { it.copy(threads = v) } }
            Wahl(R.string.einst_hash, Einstellungen.HASH_GROESSEN, e.hashMb, "hash", { stringResource(R.string.einst_mb, it) }) { v ->
                aendere { it.copy(hashMb = v) }
            }
            Text(stringResource(R.string.einst_staerke), style = MaterialTheme.typography.titleSmall)
            StaerkeWahl(e.staerke) { v -> aendere { it.copy(staerke = v) } }

            Gruppe(R.string.einst_anzeige)
            val context = LocalContext.current
            Wahl(R.string.einst_sprache, Sprache.entries, e.sprache, "sprache", {
                stringResource(if (it == Sprache.DEUTSCH) R.string.sprache_deutsch else R.string.sprache_englisch)
            }) { v ->
                if (v != e.sprache) {
                    aendere { it.copy(sprache = v) }
                    context.activity()?.recreate()
                }
            }
            Wahl(R.string.einst_darstellung, Darstellung.entries, e.darstellung, "darstellung", {
                stringResource(
                    when (it) {
                        Darstellung.SYSTEM -> R.string.darstellung_system
                        Darstellung.HELL -> R.string.darstellung_hell
                        Darstellung.DUNKEL -> R.string.darstellung_dunkel
                    }
                )
            }) { v -> aendere { it.copy(darstellung = v) } }
            Text(stringResource(R.string.einst_brettfarbe), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in Brettfarbe.entries) {
                    FilterChip(
                        e.brettfarbe == f, { aendere { it.copy(brettfarbe = f) } },
                        {
                            Text(
                                stringResource(
                                    when (f) {
                                        Brettfarbe.HOLZ -> R.string.farbe_holz
                                        Brettfarbe.GRUEN -> R.string.farbe_gruen
                                        Brettfarbe.BLAU -> R.string.farbe_blau
                                    }
                                )
                            )
                        },
                        Modifier.testTag("brettfarbe_" + f.name),
                        leadingIcon = {
                            Row {
                                androidx.compose.foundation.layout.Box(Modifier.size(9.dp, 18.dp).background(Color(f.hell)))
                                androidx.compose.foundation.layout.Box(Modifier.size(9.dp, 18.dp).background(Color(f.dunkel)))
                            }
                        },
                    )
                }
            }
            Schalter(R.string.einst_koordinaten, e.koordinaten, "koordinaten") { v -> aendere { it.copy(koordinaten = v) } }
            Wahl(R.string.einst_notation, listOf(false, true), e.figurensymbole, "notation", {
                stringResource(if (it) R.string.notation_symbole else R.string.notation_buchstaben)
            }) { v -> aendere { it.copy(figurensymbole = v) } }

            OutlinedButton(navigator::einlernen, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("einlernen")) {
                Text(stringResource(R.string.einlernen_titel))
            }
            OutlinedButton(navigator::lizenzen, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lizenzen")) {
                Text(stringResource(R.string.lizenzen))
            }
        }
    }
}

@Composable
private fun Gruppe(@StringRes titel: Int) {
    Text(stringResource(titel), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun <T> Wahl(
    @StringRes titel: Int,
    werte: List<T>,
    gewaehlt: T,
    tag: String,
    text: @Composable (T) -> String,
    onWahl: (T) -> Unit,
) {
    Column {
        Text(stringResource(titel), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (w in werte) FilterChip(w == gewaehlt, { onWahl(w) }, { Text(text(w)) }, Modifier.testTag("${tag}_$w"))
        }
    }
}

@Composable
private fun Schalter(@StringRes titel: Int, an: Boolean, tag: String, onWahl: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(an, role = Role.Switch, onValueChange = onWahl).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(titel), Modifier.weight(1f))
        Switch(an, null)
    }
}
