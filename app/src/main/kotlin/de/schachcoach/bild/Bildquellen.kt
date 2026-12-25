package de.schachcoach.bild

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.schachcoach.R
import java.io.File
import java.util.UUID

const val MAX_BILDER = 100

class Bildquellen(
    val galerie: () -> Unit,
    val kamera: () -> Unit,
    val kameraVerweigert: Boolean,
)

/**
 * Galerie über den Photo Picker (ohne Speicherberechtigung) und System-Kamera in eine eigene
 * Cache-Datei. Weil die App CAMERA deklariert, muss die Berechtigung vor dem Aufnehmen erteilt sein.
 */
@Composable
fun rememberBildquellen(mehrere: Boolean, onBilder: (List<Uri>, kamera: Boolean) -> Unit): Bildquellen {
    val context = LocalContext.current
    var aufnahme by rememberSaveable { mutableStateOf("") }
    var verweigert by rememberSaveable { mutableStateOf(false) }

    val eins = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) onBilder(listOf(it), false)
    }
    val viele = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BILDER)) {
        if (it.isNotEmpty()) onBilder(it, false)
    }
    val foto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val datei = File(aufnahme)
        if (ok && datei.length() > 0) onBilder(listOf(Uri.fromFile(datei)), true) else datei.delete()
    }

    fun nimmAuf() {
        // Reste früherer Aufnahmen (z. B. nach Prozessende) nicht ansammeln.
        Bildspeicher.raeumeAuf(Bildspeicher.aufnahmeOrdner(context), emptySet())
        val datei = File(Bildspeicher.aufnahmeOrdner(context), UUID.randomUUID().toString() + ".jpg")
        aufnahme = datei.absolutePath
        try {
            foto.launch(FileProvider.getUriForFile(context, context.packageName + ".dateien", datei))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.bild_keine_kamera, Toast.LENGTH_LONG).show()
        }
    }

    val erlaubnis = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erlaubt ->
        verweigert = !erlaubt
        if (erlaubt) nimmAuf()
    }

    val anfrage = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    return Bildquellen(
        galerie = {
            verweigert = false
            if (mehrere) viele.launch(anfrage) else eins.launch(anfrage)
        },
        kamera = {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                verweigert = false
                nimmAuf()
            } else erlaubnis.launch(Manifest.permission.CAMERA)
        },
        kameraVerweigert = verweigert,
    )
}

/** Hinweis nach abgelehnter Kamera-Berechtigung, mit Weg in die App-Einstellungen. */
@Composable
fun KameraHinweis() {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().testTag("kamera_verweigert")) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.bild_kamera_verweigert))
            TextButton({
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }) { Text(stringResource(R.string.bild_app_einstellungen)) }
        }
    }
}
