package dev.davwheat.kamereonbrowser.inspector.impl.log

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorViewModel
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
internal fun LogRoute(
    onOpenCall: (callId: Long) -> Unit,
    viewModel: InspectorViewModel = metroViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(CallFilter.All) }

    LogScreen(
        state = state,
        filter = filter,
        onFilterChange = { filter = it },
        onOpenCall = onOpenCall,
        onClear = viewModel::clearLog,
    )
}
