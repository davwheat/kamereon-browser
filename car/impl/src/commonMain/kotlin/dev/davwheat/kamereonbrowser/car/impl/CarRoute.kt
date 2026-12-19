package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
internal fun CarRoute(
    onOpenCharge: () -> Unit,
    onOpenClimate: () -> Unit,
    onAddAccount: () -> Unit,
    viewModel: CarViewModel = metroViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onOpenCharge, onOpenClimate, onAddAccount) {
        CarActions(
            onRetryCars = viewModel::retryCars,
            onSelectVehicle = viewModel::selectVehicle,
            onRefresh = viewModel::refresh,
            onRetrySection = viewModel::retrySection,
            onSendHornLights = viewModel::sendHornLights,
            onAskForPosition = viewModel::askForPosition,
            onDismissCommand = viewModel::dismissCommand,
            onConfirmationShown = viewModel::onConfirmationShown,
            onDistanceUnitChange = viewModel::setDistanceUnit,
            onRenameCar = viewModel::renameCar,
            onSignOut = viewModel::signOut,
            onSignOutOfEverything = viewModel::signOutOfEverything,
            onAddAccount = onAddAccount,
            onOpenCharge = onOpenCharge,
            onOpenClimate = onOpenClimate,
        )
    }
    CarScreen(state = state, actions = actions)
}
