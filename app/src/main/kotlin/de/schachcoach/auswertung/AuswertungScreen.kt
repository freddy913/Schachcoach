package de.schachcoach.auswertung

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.bild.Fortschritt
import de.schachcoach.core.auswertung.Auswertung
import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.feedback.Aussage
import de.schachcoach.core.feedback.Einstufung
import de.schachcoach.core.feedback.ZugBewertung
import de.schachcoach.core.schach.Zuege
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.Schirm
import de.schachcoach.ui.theme.einstufungsFarbe
import kotlin.math.roundToInt

/** Übliche Notationszeichen; immer zusammen mit Farbe und Text. */
fun einstufungsZeichen(e: Einstufung) = when (e) {
    Einstufung.BESTER -> "!"
    Einstufung.GUT -> "✓"
    Einstufung.UNGENAUIGKEIT -> "?!"
    Einstufung.FEHLER -> "?"
    Einstufung.PATZER -> "??"
}

private fun einstufungsText(e: Einstufung) = Aussage(e.schluessel)

private tailrec fun Context.activity(): ComponentActivity? =
    this as? ComponentActivity ?: (this as? ContextWrapper)?.baseContext?.activity()

private fun zugName(b: ZugBewertung) =
    "${b.zugNummer}${if (b.seite == Side.WHITE) "." else "…"} ${Zuege.sanDeutsch(b.san)}"

@Composable
fun AuswertungScreen(container: AppContainer, navigator: Navigator, vm: AuswertungViewModel) {
    val zustand by vm.zustand.collectAsState()
    val context = LocalContext.current
    val activity = context.activity()
    LifecycleStartEffect(vm) {
        vm.setzeSichtbar(true)
        onStopOrDispose { if (activity?.isChangingConfigurations != true) vm.setzeSichtbar(false) }
    }

    // Bei abgeschaltetem Bildschirm würde die Auswertung angehalten.
    val view = LocalView.current
    val laeuft = zustand is AuswertungZustand.Laeuft
    DisposableEffect(view, laeuft) {
        view.keepScreenOn = laeuft
        onDispose { view.keepScreenOn = false }
    }

    Schirm(
        stringResource(R.string.auswertung), navigator::zurueck,
        aktionen = {
            (zustand as? AuswertungZustand.Fertig)?.let { f ->
                IconKnopf(R.drawable.ic_teilen, stringResource(R.string.auswertung_teilen), Modifier.testTag("teilen")) {
                    teile(context, f.auswertung.zusammenfassung(container.textquelle))
                }
            }
        },
    ) { rand ->
        val m = Modifier.padding(rand)
        when (val z = zustand) {
            AuswertungZustand.Laedt -> Box(m.fillMaxSize())
            AuswertungZustand.Leer -> Mitte(m) { Text(stringResource(R.string.auswertung_leer)) }
            AuswertungZustand.Farbfrage -> Mitte(m) {
                Text(stringResource(R.string.auswertung_farbfrage), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                for ((farbe, text) in listOf(
                    Nutzerfarbe.WEISS to R.string.weiss, Nutzerfarbe.SCHWARZ to R.string.schwarz,
                    Nutzerfarbe.BEIDE to R.string.auswertung_beide,
                )) {
                    Button({ vm.waehle(farbe) }, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("farbe_${farbe.name}")) {
                        Text(stringResource(text))
                    }
                }
            }
            is AuswertungZustand.Laeuft -> Fortschritt(
                stringResource(R.string.auswertung_laeuft, z.fertig, z.gesamt), vm::abbrechen, m,
                anteil = z.fertig.toFloat() / maxOf(1, z.gesamt),
            )
            AuswertungZustand.Abgebrochen -> Mitte(m) {
                Text(stringResource(R.string.auswertung_abgebrochen))
                Button(vm::starte, Modifier.testTag("neu_starten")) { Text(stringResource(R.string.auswertung_neu_starten)) }
            }
            AuswertungZustand.Fehler -> Mitte(m) {
                Text(stringResource(R.string.auswertung_fehler))
                Button(vm::starte) { Text(stringResource(R.string.auswertung_neu_starten)) }
            }
            is AuswertungZustand.Fertig -> Uebersicht(z.auswertung, container, navigator, vm, m)
        }
    }
}

private fun teile(context: Context, text: String) {
    val senden = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(senden, null))
}

@Composable
private fun Mitte(modifier: Modifier, inhalt: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { inhalt() }
    }
}

@Composable
private fun Abschnitt(titel: Int, inhalt: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(titel), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        )
        inhalt()
    }
}

@Composable
private fun Karte(modifier: Modifier = Modifier, inhalt: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { inhalt() }
    }
}

@Composable
private fun Uebersicht(
    a: Auswertung,
    container: AppContainer,
    navigator: Navigator,
    vm: AuswertungViewModel,
    modifier: Modifier,
) {
    var auswahl by rememberSaveable { mutableIntStateOf(-1) }
    val q = container.textquelle
    fun springe(i: Int) = vm.springe(i) { navigator.partie(vm.id) }
    val werte = buildList {
        a.zuege.firstOrNull()?.let { add(if (it.seite == Side.WHITE) it.gewinnVorher else 100 - it.gewinnVorher) }
        a.zuege.forEach { add(if (it.seite == Side.WHITE) it.gewinnNachher else 100 - it.gewinnNachher) }
    }
    val punkte = a.wendepunkte.associate { it.index to einstufungsFarbe(it.bewertung.einstufung) }

    LazyColumn(
        modifier.fillMaxSize().testTag("auswertung_liste"),
        contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((text, wert, tag) in listOf(
                        Triple(R.string.weiss, a.genauigkeitWeiss, "genauigkeit_w"),
                        Triple(R.string.schwarz, a.genauigkeitSchwarz, "genauigkeit_s"),
                    )) {
                        Karte(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                            Text(stringResource(text), style = MaterialTheme.typography.labelLarge)
                            Text(
                                wert?.let { stringResource(R.string.auswertung_prozent, it.roundToInt()) } ?: "–",
                                style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(tag),
                            )
                            Text(stringResource(R.string.auswertung_genauigkeit), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text(q.text(a.genauigkeitshinweis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(vm::farbeAendern) {
                    Text(
                        stringResource(
                            R.string.auswertung_deine_farbe,
                            stringResource(
                                when (a.nutzerfarbe) {
                                    Nutzerfarbe.WEISS -> R.string.weiss
                                    Nutzerfarbe.SCHWARZ -> R.string.schwarz
                                    Nutzerfarbe.BEIDE -> R.string.auswertung_beide
                                }
                            ),
                        )
                    )
                }
            }
        }
        item {
            Abschnitt(R.string.auswertung_staerken) {
                Karte(Modifier.testTag("staerken")) { a.staerken.forEach { Text(q.text(it)) } }
            }
        }
        item {
            Abschnitt(R.string.auswertung_schwerpunkte) {
                if (a.schwerpunkte.isEmpty()) Karte { Text(q.text(Aussage("schwerpunkt.keine"))) }
                a.schwerpunkte.forEach { s ->
                    Karte {
                        Text(q.text(s.problem), fontWeight = FontWeight.SemiBold)
                        Text(q.text(s.uebung))
                    }
                }
            }
        }
        if (a.fortschritt.isNotEmpty()) item {
            Abschnitt(R.string.auswertung_fortschritt) {
                Karte(Modifier.testTag("fortschritt_partien")) { a.fortschritt.forEach { Text(q.text(it)) } }
            }
        }
        item {
            Abschnitt(R.string.auswertung_verlauf) {
                val gewaehlt = a.zuege.getOrNull(auswahl)
                val text = if (gewaehlt == null) stringResource(R.string.auswertung_antippen) else stringResource(
                    R.string.auswertung_auswahl, zugName(gewaehlt), werte[auswahl + 1].roundToInt(),
                )
                Verlaufsdiagramm(
                    werte, auswahl, punkte, stringResource(R.string.auswertung_diagramm), text,
                    stringResource(R.string.auswertung_naechster), stringResource(R.string.auswertung_vorheriger),
                    { auswahl = it },
                )
                Text(text, Modifier.testTag("auswahl"), style = MaterialTheme.typography.bodyMedium)
                if (gewaehlt != null) {
                    OutlinedButton({ springe(auswahl) }, Modifier.testTag("auswahl_ansehen")) {
                        Text(stringResource(R.string.auswertung_stellung_ansehen))
                    }
                }
            }
        }
        if (a.wendepunkte.isNotEmpty()) item {
            Abschnitt(R.string.auswertung_wendepunkte) {
                a.wendepunkte.forEachIndexed { n, w ->
                    Karte(Modifier.testTag("wendepunkt_$n")) {
                        Zugzeile(w.bewertung, container)
                        w.erklaerung.forEach { Text(q.text(it)) }
                        TextButton({ springe(w.index) }, Modifier.testTag("wendepunkt_ansehen_$n")) {
                            Text(stringResource(R.string.auswertung_stellung_ansehen))
                        }
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.auswertung_alle_zuege), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
        itemsIndexed(a.zuege) { i, b ->
            Box(Modifier.fillMaxWidth().clickable { springe(i) }.heightIn(min = 48.dp).testTag("zug_$i"), contentAlignment = Alignment.CenterStart) {
                Zugzeile(b, container)
            }
        }
    }
}

@Composable
private fun Zugzeile(b: ZugBewertung, container: AppContainer) {
    val farbe = einstufungsFarbe(b.einstufung)
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(zugName(b), Modifier.weight(1f))
        Text(einstufungsZeichen(b.einstufung), Modifier.width(32.dp), color = farbe, fontWeight = FontWeight.Bold)
        Text(container.textquelle.text(einstufungsText(b.einstufung)), Modifier.weight(1f), color = farbe)
    }
}
