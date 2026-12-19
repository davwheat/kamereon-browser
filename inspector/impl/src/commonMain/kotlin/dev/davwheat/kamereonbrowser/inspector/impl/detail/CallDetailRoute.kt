package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorViewModel
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
internal fun CallDetailRoute(
    callId: Long,
    onBack: () -> Unit,
    viewModel: InspectorViewModel = metroViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CallDetailScreen(call = state.find(callId), onBack = onBack)
}
