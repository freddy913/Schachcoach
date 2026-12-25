package de.schachcoach.daten

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Sprache der Oberfläche. Standard ist Deutsch, unabhängig von der Gerätesprache. */
enum class Sprache(val locale: Locale) { DEUTSCH(Locale.GERMANY), ENGLISCH(Locale.US) }

object Sprachwahl {
    fun gewaehlt(context: Context): Sprache {
        val name = context.getSharedPreferences("einstellungen", Context.MODE_PRIVATE).getString("sprache", null)
        return Sprache.entries.firstOrNull { it.name == name } ?: Sprache.DEUTSCH
    }

    /** [context] mit Ressourcen in der gewählten Sprache. */
    fun mit(context: Context): Context {
        val locale = gewaehlt(context).locale
        if (context.resources.configuration.locales[0] == locale) return context
        // Nur die Sprache überschreiben. fontScale 0 heißt „nicht gesetzt“, sonst ginge die
        // Schriftgröße des Geräts verloren.
        val konfiguration = Configuration()
        konfiguration.fontScale = 0f
        konfiguration.setLocale(locale)
        return context.createConfigurationContext(konfiguration)
    }
}
