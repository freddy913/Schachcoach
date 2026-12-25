package de.schachcoach.ui.gespeichert

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.daten.Partie
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.Schirm
import de.schachcoach.ui.bausteine.TextDialog
import de.schachcoach.ui.bausteine.pgnAlsDatei
import de.schachcoach.ui.bausteine.teilePgn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.text.DateFormat
import java.util.Date

private const val MAX_DATEI = 2_000_000

/** PGN ist oft noch in ISO-8859-1 geschrieben; gültiges UTF-8 hat Vorrang. */
fun pgnText(bytes: ByteArray): String = try {
    Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
} catch (_: CharacterCodingException) {
    String(bytes, Charsets.ISO_8859_1)
}

@Composable
fun GespeichertScreen(container: AppContainer, navigator: Navigator) {
    val context = LocalContext.current
    val ressourcen = LocalResources.current
    val scope = rememberCoroutineScope()
    val meldungen = remember { SnackbarHostState() }
    var suche by rememberSaveable { mutableStateOf("") }
    val partien by remember(suche) { container.partien.gespeicherte(suche) }.collectAsState(null)
    var umbenennen by rememberSaveable { mutableStateOf<Long?>(null) }
    val alsDatei = pgnAlsDatei()

    val geloescht = stringResource(R.string.geloescht)
    val rueckgaengig = stringResource(R.string.rueckgaengig)
    val importTitel = stringResource(R.string.import_titel)

    val oeffnen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        container.scope.launch {
            var zuGross = false
            val text = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { ein ->
                        val puffer = ByteArray(MAX_DATEI + 1)
                        var n = 0
                        while (n < puffer.size) {
                            val gelesen = ein.read(puffer, n, puffer.size - n)
                            if (gelesen < 0) break
                            n += gelesen
                        }
                        if (n > MAX_DATEI) {
                            zuGross = true
                            null
                        } else pgnText(puffer.copyOf(n))
                    }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            val (gut, fehlerhaft) = if (text == null) 0 to 1 else container.partien.importiere(text) { nummer, tags ->
                val namen = listOfNotNull(tags["White"], tags["Black"]).filter { it != "?" }
                if (namen.size == 2) "${namen[0]} – ${namen[1]}" else "$importTitel $nummer"
            }
            val meldung = if (zuGross) ressourcen.getString(R.string.import_zu_gross)
            else ressourcen.getString(R.string.import_ergebnis, gut, fehlerhaft)
            Toast.makeText(context, meldung, Toast.LENGTH_LONG).show()
        }
    }

    Schirm(
        stringResource(R.string.start_gespeichert), navigator::zurueck, meldungen = meldungen,
        aktionen = { TextButton({ oeffnen.launch(arrayOf("*/*")) }, Modifier.testTag("importieren")) { Text(stringResource(R.string.pgn_import)) } },
    ) { rand ->
        Column(Modifier.padding(rand).fillMaxSize()) {
            OutlinedTextField(
                suche, { suche = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("suche_feld"),
                label = { Text(stringResource(R.string.suchen)) }, singleLine = true,
            )
            val liste = partien ?: return@Column
            if (liste.isEmpty()) {
                Text(stringResource(if (suche.isEmpty()) R.string.liste_leer else R.string.liste_ohne_treffer), Modifier.padding(16.dp))
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(liste, key = { it.id }) { p ->
                    Zeile(
                        p,
                        onOeffnen = { navigator.partie(p.id) },
                        onUmbenennen = { umbenennen = p.id },
                        onAuswerten = { navigator.auswertung(p.id) },
                        onTeilen = { scope.launch { teilePgn(context, p.titel, p.pgn) } },
                        onDatei = { alsDatei(p.titel, p.pgn) },
                        onLoeschen = {
                            scope.launch {
                                val alt = container.partien.loesche(p.id) ?: return@launch
                                val antwort = meldungen.showSnackbar(geloescht, rueckgaengig, duration = SnackbarDuration.Long)
                                if (antwort == SnackbarResult.ActionPerformed) container.partien.stelleWiederHer(alt)
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    umbenennen?.let { id ->
        val p = partien?.firstOrNull { it.id == id } ?: return@let
        TextDialog(stringResource(R.string.umbenennen), p.titel, { umbenennen = null }) {
            umbenennen = null
            container.scope.launch { container.partien.benenne(id, it) }
        }
    }
}

@Composable
private fun Zeile(
    p: Partie,
    onOeffnen: () -> Unit,
    onUmbenennen: () -> Unit,
    onAuswerten: () -> Unit,
    onTeilen: () -> Unit,
    onDatei: () -> Unit,
    onLoeschen: () -> Unit,
) {
    var menue by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOeffnen).padding(start = 16.dp, top = 8.dp, bottom = 8.dp).testTag("partie_${p.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.titel, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val datum = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, LocalConfiguration.current.locales[0]).format(Date(p.geaendert))
            val farbe = when (p.nutzerfarbe) {
                "WEISS" -> stringResource(R.string.gegner_ich_weiss)
                "SCHWARZ" -> stringResource(R.string.gegner_ich_schwarz)
                "BEIDE" -> stringResource(R.string.gegner_beide)
                else -> null
            }
            val genau = p.genauigkeit?.let { stringResource(R.string.liste_genauigkeit, Math.round(it).toInt()) }
            Text(
                listOfNotNull(datum, farbe, genau).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconKnopf(R.drawable.ic_mehr, stringResource(R.string.mehr), Modifier.testTag("menue_${p.id}")) { menue = true }
            DropdownMenu(menue, { menue = false }) {
                for ((text, tag, f) in listOf(
                    Triple(R.string.umbenennen, "umbenennen", onUmbenennen),
                    Triple(R.string.auswerten, "auswerten", onAuswerten),
                    Triple(R.string.pgn_teilen, "pgn_teilen", onTeilen),
                    Triple(R.string.pgn_datei, "pgn_datei", onDatei),
                    Triple(R.string.loeschen, "loeschen", onLoeschen),
                )) {
                    DropdownMenuItem({ Text(stringResource(text)) }, {
                        menue = false
                        f()
                    }, Modifier.testTag(tag))
                }
            }
        }
    }
}
