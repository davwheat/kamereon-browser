package dev.davwheat.kamereonbrowser.inspector.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class InspectorViewModel(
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
