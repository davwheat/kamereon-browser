package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Immutable
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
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
    /** The signed-in accounts' brands, in [Brand]'s order. */
    val accounts: List<Brand> = emptyList(),
    /** The accounts whose own car list didn't load, while the other accounts' cars still show. */
    val vehicleListErrors: Map<Brand, ApiError> = emptyMap(),
    val isPulling: Boolean = false,
) {
    val isDemo: Boolean
        get() = Brand.DEMO in accounts

    /** The name of the one signed-in account, such as "My Renault", or null with several. */
    val accountName: String?
        get() = accounts.singleOrNull()?.account

    /** With more than one account, the car switcher names each car's maker. */
    val showsMakers: Boolean
        get() = accounts.size > 1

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
    val onSignOut: (Brand) -> Unit = {},
    val onSignOutOfEverything: () -> Unit = {},
    val onAddAccount: () -> Unit = {},
    val onOpenCharge: () -> Unit = {},
    val onOpenClimate: () -> Unit = {},
)
