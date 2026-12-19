package dev.davwheat.kamereonbrowser.inspector.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class InspectorViewModel @Inject constructor(
    private val vehicles: VehicleRepository,
) : ViewModel() {
    val uiState: StateFlow<InspectorUiState> = vehicles.callLog
        .map(::InspectorUiState)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = InspectorUiState(vehicles.callLog.value),
        )

    fun clearLog() = vehicles.clearCallLog()
}
