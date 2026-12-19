package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun CarRoute(
    onOpenCharge: () -> Unit,
    onOpenClimate: () -> Unit,
    viewModel: CarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onOpenCharge, onOpenClimate) {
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
            onOpenCharge = onOpenCharge,
            onOpenClimate = onOpenClimate,
        )
    }
    CarScreen(state = state, actions = actions)
}
