package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.runtime.Immutable
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.valueOrNull

object TargetTemperature {
    const val DEFAULT = 21.0
}

@Immutable
data class CommandUi(
    val kind: CommandKind,
    val progress: CommandProgress,
) {
    val inFlight: Boolean
        get() = progress is CommandProgress.Sending || progress is CommandProgress.WaitingForCar
}

enum class ClimateMessage { Started, Stopped, NewReading }

@Immutable
data class ClimateUiState(
    val carName: String? = null,
    val climate: Loadable<ClimateStatus> = Loadable.Idle,
    val lowBatteryPercent: Int? = null,
    val targetTemperatureC: Double = TargetTemperature.DEFAULT,
    /** The target temperatures that this car's servers accept. */
    val temperatureRange: ClimateTemperatures = VehicleCapabilities().climateTemperatures,
    val canStart: Boolean = true,
    val canStop: Boolean = true,
    val canAskCar: Boolean = true,
    val climateCommand: CommandUi? = null,
    val refreshCommand: CommandUi? = null,
    val message: ClimateMessage? = null,
) {
    val status: ClimateStatus?
        get() = climate.valueOrNull

    val isOn: Boolean
        get() = status?.state == ClimateState.ON

    val isRefreshing: Boolean
        get() = climate is Loadable.Ready && climate.refreshing

    val showsStop: Boolean
        get() = when (climateCommand?.takeIf { it.inFlight }?.kind) {
            CommandKind.CLIMATE_STOP -> true
            CommandKind.CLIMATE_START -> false
            else -> isOn
        }
}
