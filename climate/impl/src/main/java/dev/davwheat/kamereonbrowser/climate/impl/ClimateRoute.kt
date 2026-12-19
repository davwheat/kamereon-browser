package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.data.model.CommandKind

@Composable
internal fun ClimateRoute(viewModel: ClimateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ClimateScreen(
        state = state,
        actions = ClimateActions(
            onTargetChange = viewModel::setTarget,
            onStart = viewModel::startClimate,
            onStop = viewModel::stopClimate,
            onAskCar = viewModel::askCarForReading,
            onRefresh = { viewModel.refresh() },
            onCheckAgain = { viewModel.refresh(retryUnsupported = true) },
            onMessageShown = viewModel::onMessageShown,
            onDismissCommand = viewModel::dismissCommand,
        ),
    )
}

internal data class ClimateActions(
    val onTargetChange: (Int) -> Unit = {},
    val onStart: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onAskCar: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onDismissCommand: (CommandKind) -> Unit = {},
)
