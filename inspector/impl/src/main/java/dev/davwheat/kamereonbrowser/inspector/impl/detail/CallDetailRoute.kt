package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorViewModel

@Composable
internal fun CallDetailRoute(
    callId: Long,
    onBack: () -> Unit,
    viewModel: InspectorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CallDetailScreen(call = state.find(callId), onBack = onBack)
}
