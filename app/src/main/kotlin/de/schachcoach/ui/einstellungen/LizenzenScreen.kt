package de.schachcoach.ui.einstellungen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.schachcoach.R
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.Schirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Lizenz(val name: Int, val angabe: Int, val datei: String)

private val LIZENZEN = listOf(
    Lizenz(R.string.liz_stockfish, R.string.liz_stockfish_text, "gpl-3.0.txt"),
    Lizenz(R.string.liz_figuren, R.string.liz_figuren_text, "gpl-2.0.txt"),
    Lizenz(R.string.liz_chesslib, R.string.liz_chesslib_text, "apache-2.0.txt"),
    Lizenz(R.string.liz_opencv, R.string.liz_opencv_text, "apache-2.0.txt"),
    Lizenz(R.string.liz_litert, R.string.liz_litert_text, "apache-2.0.txt"),
    Lizenz(R.string.liz_androidx, R.string.liz_androidx_text, "apache-2.0.txt"),
    Lizenz(R.string.liz_fotomodell, R.string.liz_fotomodell_text, "cc-by-nc-sa-4.0.txt"),
    Lizenz(R.string.liz_saetze, R.string.liz_saetze_text, "cc-by-4.0.txt"),
)

/** Alle Lizenztexte liegen in der App und sind ohne Netz lesbar. */
@Composable
fun LizenzenScreen(navigator: Navigator) {
    val context = LocalContext.current
    var offen by rememberSaveable { mutableIntStateOf(-1) }
    val absaetze by produceState(emptyList<String>(), offen) {
        value = emptyList()
        val datei = LIZENZEN.getOrNull(offen)?.datei ?: return@produceState
        value = withContext(Dispatchers.IO) {
            context.assets.open("lizenzen/$datei").bufferedReader().use { it.readText() }
                // Feste Zeilenumbrüche der Textdateien auflösen, damit schmale Bildschirme sauber umbrechen.
                .split(Regex("\\n\\s*\\n"))
                .map { a -> a.lines().joinToString(" ") { it.trim() }.trim() }
        }
    }
    Schirm(stringResource(R.string.lizenzen), navigator::zurueck) { rand ->
        LazyColumn(Modifier.padding(rand).fillMaxSize()) {
            LIZENZEN.forEachIndexed { i, l ->
                item(key = "kopf$i") {
                    Column(Modifier.fillMaxWidth().clickable { offen = if (offen == i) -1 else i }.heightIn(min = 48.dp).padding(16.dp).testTag("lizenz_$i")) {
                        Text(stringResource(l.name), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(l.angabe), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(if (offen == i) R.string.liz_zu else R.string.liz_auf),
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                if (offen == i) {
                    items(absaetze) {
                        Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Default)
                    }
                }
                item(key = "linie$i") { HorizontalDivider() }
            }
        }
    }
}
