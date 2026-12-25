package de.schachcoach.bild

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/** Sichert den Arbeitsstand neben den Bildern; übersteht Drehen und Prozessende. */
class Sitzung(context: Context, name: String) {
    val ordner: File = Bildspeicher.ordner(context, name)
    private val datei = File(ordner, DATEI)

    fun lade(): JSONObject? = try {
        if (datei.exists()) JSONObject(datei.readText()) else null
    } catch (_: JSONException) {
        null
    }

    fun sichere(stand: JSONObject) {
        ordner.mkdirs()
        val neu = File(ordner, "$DATEI.neu")
        neu.writeText(stand.toString())
        neu.renameTo(datei)
    }

    fun bild(eintrag: BildEintrag) = File(ordner, eintrag.datei)

    /** Löscht alle Bilder, die kein Eintrag mehr braucht. */
    fun raeumeAuf(eintraege: List<BildEintrag>) =
        Bildspeicher.raeumeAuf(ordner, eintraege.map { it.datei }.toSet() + DATEI)

    private companion object {
        const val DATEI = "sitzung.json"
    }
}
