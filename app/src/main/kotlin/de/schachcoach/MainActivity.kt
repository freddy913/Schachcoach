package de.schachcoach

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.schachcoach.daten.Sprachwahl
import de.schachcoach.ui.SchachOberflaeche

class MainActivity : ComponentActivity() {
    /** Deutsch, solange der Nutzer nichts anderes wählt, auch auf anders eingestellten Geräten. */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Sprachwahl.mit(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SchachApp).container
        if (savedInstanceState == null) nimmGeteiltes(intent)
        setContent { SchachOberflaeche(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        nimmGeteiltes(intent)
    }

    private fun nimmGeteiltes(intent: Intent?) {
        // Aus „Letzte Apps“ kommt der alte Intent erneut; das Bild wurde schon verarbeitet.
        if (intent != null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_SEND -> listOfNotNull(stream(intent))
            Intent.ACTION_SEND_MULTIPLE -> streams(intent)
            else -> emptyList()
        }
        // Nur content:-Adressen, damit niemand eigene Dateien der App unterschieben kann.
        val sicher = uris.filter { it.scheme == "content" && it.authority?.startsWith(packageName) != true }
        if (sicher.isNotEmpty()) (application as SchachApp).container.eingang.value = sicher
    }

    @Suppress("DEPRECATION")
    private fun stream(i: Intent): Uri? = i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri

    @Suppress("DEPRECATION")
    private fun streams(i: Intent): List<Uri> = i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
}
