package de.schachcoach.auswertung

import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import de.schachcoach.AppContainer
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.Ziel

/** Argument „id“ ist die Partie in der Datenbank. */
fun NavGraphBuilder.auswertungZiele(container: AppContainer, navigator: Navigator) {
    composable(Ziel.AUSWERTUNG, listOf(navArgument("id") { type = NavType.LongType })) {
        val id = it.arguments!!.getLong("id")
        AuswertungScreen(container, navigator, viewModel(factory = viewModelFactory {
            initializer { AuswertungViewModel(container, id, createSavedStateHandle()) }
        }))
    }
}
