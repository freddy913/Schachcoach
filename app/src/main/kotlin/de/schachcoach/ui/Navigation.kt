package de.schachcoach.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.auswertung.auswertungZiele
import de.schachcoach.bild.bildZiele
import de.schachcoach.daten.Sprachwahl
import de.schachcoach.mehrbild.mehrbildZiele
import de.schachcoach.ui.analyse.AnalyseScreen
import de.schachcoach.ui.editor.EditorScreen
import de.schachcoach.ui.einstellungen.EinstellungenScreen
import de.schachcoach.ui.einstellungen.LizenzenScreen
import de.schachcoach.ui.gespeichert.GespeichertScreen
import de.schachcoach.ui.start.StartScreen
import de.schachcoach.ui.theme.SchachTheme
import kotlinx.coroutines.launch

/** Feste Navigationsziele. */
object Ziel {
    const val START = "start"
    const val ANALYSE = "analyse/{id}"
    const val EDITOR = "editor?fen={fen}"
    const val GESPEICHERT = "gespeichert"
    const val EINSTELLUNGEN = "einstellungen"
    const val LIZENZEN = "lizenzen"
    const val BILD = "bild"
    const val MEHRBILD = "mehrbild"
    const val AUSWERTUNG = "auswertung/{id}"
}

/** Alle Wege durch die App. */
class Navigator(val nav: NavHostController, private val container: AppContainer) {
    fun zurueck() {
        if (!nav.popBackStack()) nav.navigate(Ziel.START)
    }

    fun start() {
        nav.popBackStack(Ziel.START, inclusive = false)
    }

    fun editor(fen: String? = null) = nav.navigate(if (fen == null) "editor" else "editor?fen=" + Uri.encode(fen)) { launchSingleTop = true }
    fun gespeichert() = nav.navigate(Ziel.GESPEICHERT) { launchSingleTop = true }
    fun einstellungen() = nav.navigate(Ziel.EINSTELLUNGEN) { launchSingleTop = true }
    fun lizenzen() = nav.navigate(Ziel.LIZENZEN) { launchSingleTop = true }
    // Jeden dieser Bildschirme gibt es nur einmal: beide Exemplare teilten sich sonst einen Bildordner.
    fun bild() = einzig(Ziel.BILD)
    fun mehrbild() = einzig(Ziel.MEHRBILD)

    private fun einzig(ziel: String) {
        if (!nav.popBackStack(ziel, inclusive = false)) nav.navigate(ziel) { launchSingleTop = true }
    }
    fun auswertung(partieId: Long) = nav.navigate("auswertung/$partieId") { launchSingleTop = true }

    /**
     * Öffnet eine vorhandene Partie oder einen Entwurf. Es gibt nie zwei Analysen, die sich gegenseitig
     * überschreiben könnten: eine vorhandene wird ersetzt, die neue lädt aus der Datenbank.
     */
    fun partie(id: Long) = nav.navigate("analyse/$id") {
        popUpTo(Ziel.ANALYSE) { inclusive = true }
        launchSingleTop = true
    }

    private var oeffnet = false

    /** Öffnet eine neue Analyse nur einmal, auch bei einem Doppeltipp (auch während der Überblendung). */
    private fun einmalOeffnen(f: suspend () -> Unit) {
        if (oeffnet || nav.currentDestination?.route == Ziel.ANALYSE) return
        oeffnet = true
        container.scope.launch {
            try {
                f()
            } finally {
                oeffnet = false
            }
        }
    }

    /** Neue Analyse einer gültigen Stellung. [engineSeite]: "WHITE", "BLACK" oder null. */
    fun analyseFen(fen: String, engineSeite: String? = null, gedreht: Boolean = false) {
        einmalOeffnen { partie(container.partien.neueStellung(fen, engineSeite, gedreht)) }
    }

    /** Neue Analyse einer Partie aus PGN. */
    fun analysePgn(pgn: String) {
        einmalOeffnen {
            val id = container.partien.neuAusPgn(pgn)
            if (id != null) partie(id)
            else Toast.makeText(Sprachwahl.mit(container.context), R.string.pgn_unlesbar, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun SchachOberflaeche(container: AppContainer, nav: NavHostController = rememberNavController()) {
    val einstellungen by container.einstellungen.werte.collectAsState()
    val navigator = remember(nav) { Navigator(nav, container) }
    val eingang by container.eingang.collectAsState()

    SchachTheme(einstellungen) {
        NavHost(nav, startDestination = Ziel.START) {
            composable(Ziel.START) { StartScreen(container, navigator) }
            composable(Ziel.ANALYSE, listOf(navArgument("id") { type = NavType.LongType })) {
                AnalyseScreen(container, navigator, it.arguments!!.getLong("id"))
            }
            composable(Ziel.EDITOR, listOf(navArgument("fen") { type = NavType.StringType; nullable = true })) {
                EditorScreen(navigator, it.arguments?.getString("fen"))
            }
            composable(Ziel.GESPEICHERT) { GespeichertScreen(container, navigator) }
            composable(Ziel.EINSTELLUNGEN) { EinstellungenScreen(container, navigator) }
            composable(Ziel.LIZENZEN) { LizenzenScreen(navigator) }
            bildZiele(container, navigator)
            mehrbildZiele(container, navigator)
            auswertungZiele(container, navigator)
        }
        // Geteilte Bilder: ein Bild -> Bildeingabe, mehrere -> Mehrbild. Die Ziele leeren den Eingang.
        LaunchedEffect(eingang) {
            if (eingang.size == 1) navigator.bild() else if (eingang.size > 1) navigator.mehrbild()
        }
    }
}
