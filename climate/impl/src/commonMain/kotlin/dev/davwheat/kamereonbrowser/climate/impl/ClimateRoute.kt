package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel

@Composable
internal fun ClimateRoute(viewModel: ClimateViewModel = assistedMetroViewModel()) {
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
    val onTargetChange: (Double) -> Unit = {},
    val onStart: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onAskCar: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onDismissCommand: (CommandKind) -> Unit = {},
)
