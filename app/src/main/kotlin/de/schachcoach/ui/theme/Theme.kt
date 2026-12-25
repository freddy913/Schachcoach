package de.schachcoach.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import de.schachcoach.core.feedback.Einstufung
import de.schachcoach.daten.Brettfarbe
import de.schachcoach.daten.Darstellung
import de.schachcoach.daten.Einstellungen

/** Ruhiges Petrol mit warmem Ocker. */
private val Hell = lightColorScheme(
    primary = Color(0xFF1C5A56), onPrimary = Color.White,
    primaryContainer = Color(0xFFC9E6E1), onPrimaryContainer = Color(0xFF0A2E2C),
    secondary = Color(0xFF7A5320), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E2C4), onSecondaryContainer = Color(0xFF2E1D05),
    tertiary = Color(0xFF3E5C76), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD5E5F3), onTertiaryContainer = Color(0xFF0F2334),
    background = Color(0xFFF7F6F2), onBackground = Color(0xFF1B1D1C),
    surface = Color(0xFFF7F6F2), onSurface = Color(0xFF1B1D1C),
    surfaceVariant = Color(0xFFE4E4DE), onSurfaceVariant = Color(0xFF434845),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF2F1EC),
    surfaceContainer = Color(0xFFECEBE6), surfaceContainerHigh = Color(0xFFE6E5E0),
    surfaceContainerHighest = Color(0xFFE0DFDA), surfaceTint = Color(0xFF1C5A56),
    outline = Color(0xFF737975), outlineVariant = Color(0xFFC4C8C4),
    error = Color(0xFFA9352B), onError = Color.White,
    errorContainer = Color(0xFFF9DAD5), onErrorContainer = Color(0xFF3F0A05),
    inverseSurface = Color(0xFF30312F), inverseOnSurface = Color(0xFFF1F1ED), inversePrimary = Color(0xFF8FCFC6),
)

private val Dunkel = darkColorScheme(
    primary = Color(0xFF8FCFC6), onPrimary = Color(0xFF00363A),
    primaryContainer = Color(0xFF17494A), onPrimaryContainer = Color(0xFFC9E6E1),
    secondary = Color(0xFFE3BD85), onSecondary = Color(0xFF422C06),
    secondaryContainer = Color(0xFF5A4115), onSecondaryContainer = Color(0xFFF6E2C4),
    tertiary = Color(0xFFABCBE6), onTertiary = Color(0xFF133449),
    tertiaryContainer = Color(0xFF2B4A61), onTertiaryContainer = Color(0xFFD5E5F3),
    background = Color(0xFF121514), onBackground = Color(0xFFE2E3E0),
    surface = Color(0xFF121514), onSurface = Color(0xFFE2E3E0),
    surfaceVariant = Color(0xFF404745), onSurfaceVariant = Color(0xFFC1C8C5),
    surfaceContainerLowest = Color(0xFF0D100F), surfaceContainerLow = Color(0xFF1A1D1C),
    surfaceContainer = Color(0xFF1E2221), surfaceContainerHigh = Color(0xFF282D2B),
    surfaceContainerHighest = Color(0xFF333836), surfaceTint = Color(0xFF8FCFC6),
    outline = Color(0xFF8B928F), outlineVariant = Color(0xFF404745),
    error = Color(0xFFFFB4A9), onError = Color(0xFF680E07),
    errorContainer = Color(0xFF7E2A21), onErrorContainer = Color(0xFFFFDAD5),
    inverseSurface = Color(0xFFE2E3E0), inverseOnSurface = Color(0xFF2E3130), inversePrimary = Color(0xFF1C5A56),
)

/** Aussehen des Bretts und der Notation laut Einstellungen. */
data class BrettStil(
    val farbe: Brettfarbe = Brettfarbe.HOLZ,
    val koordinaten: Boolean = true,
    val figurensymbole: Boolean = false,
)

val LocalBrettStil = staticCompositionLocalOf { BrettStil() }
val LocalDunkel = staticCompositionLocalOf { false }

@Composable
fun SchachTheme(einstellungen: Einstellungen = Einstellungen(), inhalt: @Composable () -> Unit) {
    val dunkel = when (einstellungen.darstellung) {
        Darstellung.SYSTEM -> isSystemInDarkTheme()
        Darstellung.HELL -> false
        Darstellung.DUNKEL -> true
    }
    CompositionLocalProvider(
        LocalDunkel provides dunkel,
        LocalBrettStil provides BrettStil(einstellungen.brettfarbe, einstellungen.koordinaten, einstellungen.figurensymbole),
    ) {
        Systemleisten(dunkel)
        MaterialTheme(colorScheme = if (dunkel) Dunkel else Hell, content = inhalt)
    }
}

/** Symbole der Status- und Navigationsleiste passend zum Thema der App, nicht zu dem des Geräts. */
@Composable
private fun Systemleisten(dunkel: Boolean) {
    val ansicht = LocalView.current
    if (ansicht.isInEditMode) return
    SideEffect {
        var kontext: Context? = ansicht.context
        while (kontext is ContextWrapper && kontext !is Activity) kontext = kontext.baseContext
        val fenster = (kontext as? Activity)?.window ?: return@SideEffect
        val leisten = WindowCompat.getInsetsController(fenster, ansicht)
        leisten.isAppearanceLightStatusBars = !dunkel
        leisten.isAppearanceLightNavigationBars = !dunkel
    }
}

/** Farbe zur Einstufung; wird immer zusammen mit Symbol und Text gezeigt. */
@Composable
fun einstufungsFarbe(e: Einstufung): Color {
    val dunkel = LocalDunkel.current
    return when (e) {
        Einstufung.BESTER -> if (dunkel) Color(0xFF7FD19A) else Color(0xFF1E6B3A)
        Einstufung.GUT -> if (dunkel) Color(0xFF9CCFD8) else Color(0xFF23606C)
        Einstufung.UNGENAUIGKEIT -> if (dunkel) Color(0xFFE8CF77) else Color(0xFF6F5500)
        Einstufung.FEHLER -> if (dunkel) Color(0xFFF2AC6E) else Color(0xFF92450A)
        Einstufung.PATZER -> if (dunkel) Color(0xFFFFA59B) else Color(0xFFA32A22)
    }
}
