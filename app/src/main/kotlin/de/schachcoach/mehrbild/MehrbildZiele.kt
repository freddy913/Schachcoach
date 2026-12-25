package de.schachcoach.mehrbild

import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.schachcoach.AppContainer
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.Ziel

fun NavGraphBuilder.mehrbildZiele(container: AppContainer, navigator: Navigator) {
    composable(Ziel.MEHRBILD) {
        MehrbildScreen(container, navigator, viewModel(factory = viewModelFactory {
            initializer { MehrbildViewModel(container, createSavedStateHandle()) }
        }))
    }
}
