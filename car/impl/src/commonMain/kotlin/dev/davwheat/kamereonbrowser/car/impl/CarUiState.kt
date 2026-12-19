package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Immutable
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.data.model.valueOrNull

internal val CarSections: Set<Section> = setOf(Section.BATTERY, Section.COCKPIT, Section.LOCATION, Section.CLIMATE)

@Immutable
internal data class CarUiState(
    val vehicles: Loadable<List<Vehicle>> = Loadable.Idle,
    val selectedVin: String? = null,
    val snapshot: VehicleSnapshot = VehicleSnapshot(),
    val commands: Map<CommandKind, CommandProgress> = emptyMap(),
    val hornLightsTarget: HornLightsTarget? = null,
    val confirmation: CarConfirmation? = null,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETRES,
    val isDemo: Boolean = false,
    /** The name of the signed-in account, such as "My Renault". */
    val accountName: String? = null,
    val isPulling: Boolean = false,
) {
    val cars: List<Vehicle>
        get() = vehicles.valueOrNull.orEmpty()

    val selectedVehicle: Vehicle?
        get() = cars.firstOrNull { it.vin == selectedVin }

    val capabilities: VehicleCapabilities
        get() = selectedVehicle?.capabilities ?: VehicleCapabilities()

    val hornLights: CommandProgress?
        get() = commands[CommandKind.HORN_LIGHTS]

    val locate: CommandProgress?
        get() = commands[CommandKind.REFRESH_LOCATION]

    val isRefreshing: Boolean
        get() = isPulling || listOf(snapshot.battery, snapshot.cockpit, snapshot.location, snapshot.climate)
            .any { it is Loadable.Ready && it.refreshing }
}

internal enum class CarConfirmation { LightsFlashed, HornSounded, PositionUpdated }

internal val CommandProgress?.isBusy: Boolean
    get() = this is CommandProgress.Sending || this is CommandProgress.WaitingForCar

@Immutable
internal data class CarActions(
    val onRetryCars: () -> Unit = {},
    val onSelectVehicle: (String) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetrySection: (Section, Boolean) -> Unit = { _, _ -> },
    val onSendHornLights: (HornLightsTarget) -> Unit = {},
    val onAskForPosition: () -> Unit = {},
    val onDismissCommand: (CommandKind) -> Unit = {},
    val onConfirmationShown: () -> Unit = {},
    val onDistanceUnitChange: (DistanceUnit) -> Unit = {},
    val onRenameCar: (vin: String, name: String?) -> Unit = { _, _ -> },
    val onSignOut: () -> Unit = {},
    val onOpenCharge: () -> Unit = {},
    val onOpenClimate: () -> Unit = {},
)
