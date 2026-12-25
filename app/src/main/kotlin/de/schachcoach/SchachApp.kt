package de.schachcoach

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import de.schachcoach.bild.Einlerndienst
import de.schachcoach.bild.Erkennungsdienst
import de.schachcoach.bild.LiteRtErkennungsdienst
import de.schachcoach.core.engine.BinaerStarter
import de.schachcoach.core.engine.Engine
import de.schachcoach.core.engine.UciEngine
import de.schachcoach.core.feedback.Textquelle
import de.schachcoach.core.feedback.VorlagenTextquelle
import de.schachcoach.daten.Datenbank
import de.schachcoach.daten.EinstellungenSpeicher
import de.schachcoach.daten.PartienRepository
import de.schachcoach.daten.Sprachwahl
import de.schachcoach.ui.feedbackTextIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Handgebaute Abhängigkeiten der App. In Tests werden Engine und Datenbank ersetzt. */
class AppContainer(
    val context: Context,
    /** Genau eine Engine für die ganze App; Aufrufe werden in [UciEngine] nacheinander ausgeführt. */
    val engine: Engine = UciEngine(BinaerStarter(context.applicationInfo.nativeLibraryDir + "/libstockfish.so")),
    val datenbank: Datenbank = Room.databaseBuilder(context, Datenbank::class.java, "schachcoach.db").build(),
) {
    val einstellungen = EinstellungenSpeicher(context)
    val partien = PartienRepository(datenbank.partien())

    /** Bilderkennung; lädt OpenCV und Modell erst beim ersten Bild. In Tests ersetzbar. */
    var erkennung: Erkennungsdienst = LiteRtErkennungsdienst(context)

    /** Dasselbe Objekt wie [erkennung], solange kein Test es ersetzt. */
    var einlerner: Einlerndienst = erkennung as Einlerndienst

    /** Feedbacktexte aus den Android-Ressourcen. */
    val textquelle: Textquelle = VorlagenTextquelle { schluessel ->
        feedbackTextIds[schluessel]?.let { Sprachwahl.mit(context).getString(it) }
    }

    /** Überlebt Bildschirme, für Schreibvorgänge, die nicht abgebrochen werden dürfen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Von außen geteilte Bilder (Share-Intent), bis die Bildeingabe sie abholt. */
    val eingang = MutableStateFlow<List<Uri>>(emptyList())
}

// Die Sprachwahl sitzt in MainActivity; Texte außerhalb davon holen sie sich über Sprachwahl.mit().
open class SchachApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
