package de.schachcoach.ui.bausteine

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import de.schachcoach.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

const val PGN_TYP = "application/x-chess-pgn"

/** Dateiname ohne Zeichen, die Dateisysteme nicht mögen. */
fun pgnDateiname(titel: String): String =
    titel.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").trim().take(60).ifEmpty { "partie" } + ".pgn"

/** Gibt das PGN über das Teilen-Menü weiter. */
suspend fun teilePgn(context: Context, titel: String, pgn: String) {
    val datei = withContext(Dispatchers.IO) {
        val ordner = File(context.cacheDir, "export").apply { mkdirs() }
        File(ordner, pgnDateiname(titel)).apply { writeText(pgn) }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".dateien", datei)
    val senden = Intent(Intent.ACTION_SEND).apply {
        type = PGN_TYP
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, titel)
        clipData = ClipData.newRawUri(titel, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(senden, null))
}

/** Liefert eine Funktion, die über die Dateiauswahl (ohne Berechtigung) ein PGN speichert. */
@Composable
fun pgnAlsDatei(): (titel: String, pgn: String) -> Unit {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var inhalt by rememberSaveable { mutableStateOf("") }
    val wahl = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PGN_TYP)) { ziel: Uri? ->
        if (ziel != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(ziel, "wt")?.use { it.write(inhalt.toByteArray()) } != null
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            Toast.makeText(context, if (ok) R.string.datei_gespeichert else R.string.datei_fehler, Toast.LENGTH_SHORT).show()
        }
    }
    return remember(wahl) {
        { titel, pgn ->
            inhalt = pgn
            wahl.launch(pgnDateiname(titel))
        }
    }
}
