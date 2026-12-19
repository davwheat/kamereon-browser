package dev.davwheat.kamereonbrowser.data.model

import java.time.Instant

enum class Brand { NISSAN, DEMO }

data class Vehicle(
    val vin: String,
    val brand: Brand,
    val modelCode: String?,
    val modelName: String?,
    val nickname: String?,
    val modelYear: String?,
    val color: String?,
    val pictureUrl: String?,
    val registrationNumber: String?,
    val canGeneration: String?,
    val ccsGen: String?,
    val crossBadged: Boolean,
    val isElectric: Boolean,
    val activeServiceIds: Set<Int>,
    /** The owner's own name for the car. Kept on the device; the car's servers never see it. */
    val customName: String? = null,
) {
    val displayName: String
        get() = customName?.takeIf { it.isNotBlank() }
            ?: nickname?.takeIf { it.isNotBlank() }
            ?: modelName?.takeIf { it.isNotBlank() }?.lowercase()?.replaceFirstChar { it.titlecase() }
            ?: modelCode
            ?: "Vehicle"

    companion object {
        const val MAX_CUSTOM_NAME_LENGTH = 24
    }
}

enum class PlugState { UNPLUGGED, PLUGGED_IN, ERROR, UNKNOWN }

enum class ChargingState {
    NOT_CHARGING,
    WAITING_FOR_SCHEDULE,
    ENDED,
    WAITING_FOR_CURRENT,
    FLAP_OPEN,
    CHARGING,
    ERROR,
    UNAVAILABLE,
    UNKNOWN,
}

data class BatteryStatus(
    val levelPercent: Int?,
    val rangeKm: Int?,
    val rangeHvacOnKm: Int?,
    val temperatureC: Int?,
    val plug: PlugState,
    val charging: ChargingState,
    val remainingMinutes: Int?,
    val chargePowerLevel: Int?,
    val capacity: Double?,
    val availableEnergy: Double?,
    val barLevel: Int?,
    val updatedAt: Instant?,
) {
    // The Micra omits plugStatus when unplugged, so a positive charging state is the only cable signal.
    val isCableConnected: Boolean
        get() = plug == PlugState.PLUGGED_IN || (plug == PlugState.UNKNOWN && charging in CABLE_STATES)

    val isCharging: Boolean
        get() = charging == ChargingState.CHARGING && plug != PlugState.UNPLUGGED

    private companion object {
        val CABLE_STATES = setOf(
            ChargingState.WAITING_FOR_SCHEDULE,
            ChargingState.ENDED,
            ChargingState.WAITING_FOR_CURRENT,
            ChargingState.FLAP_OPEN,
            ChargingState.CHARGING,
        )
    }
}

data class Cockpit(
    val totalMileageKm: Double?,
    val fuelAutonomyKm: Double?,
    val fuelQuantity: Double?,
)

data class VehicleLocation(
    val latitude: Double,
    val longitude: Double,
    val directionDegrees: Double?,
    val updatedAt: Instant?,
)

enum class ClimateState { ON, OFF, UNKNOWN }

data class ClimateStatus(
    val state: ClimateState,
    val internalTemperatureC: Double?,
    val targetTemperatureC: Double?,
    val externalTemperatureC: Double?,
    val updatedAt: Instant?,
)

data class ChargeSession(
    val start: Instant?,
    val end: Instant?,
    val durationMinutes: Int?,
    val startLevelPercent: Int?,
    val endLevelPercent: Int?,
    val energyKwh: Double?,
)

data class ChargeLimit(
    val stopAtPercent: Int?,
    val notifyAtPercent: Int?,
)

data class ApiError(
    val endpoint: String,
    val status: Int?,
    val message: String,
)

sealed interface Loadable<out T> {
    data object Idle : Loadable<Nothing>

    data object Loading : Loadable<Nothing>

    data class Ready<T>(
        val value: T,
        val fetchedAt: Instant,
        val refreshing: Boolean = false,
    ) : Loadable<T>

    /** The endpoint answered, but the car has sent no data yet (`404`). */
    data class Empty(val detail: String?) : Loadable<Nothing>

    /** The car doesn't have the feature (`403`). Remembered per VIN until a manual retry. */
    data class Unsupported(val status: Int) : Loadable<Nothing>

    data class Failed<T>(val error: ApiError, val stale: T? = null) : Loadable<T>
}

val <T> Loadable<T>.valueOrNull: T?
    get() = when (this) {
        is Loadable.Ready -> value
        is Loadable.Failed -> stale
        else -> null
    }

enum class Section { BATTERY, COCKPIT, LOCATION, CLIMATE, CHARGES, CHARGE_LIMIT }

data class VehicleSnapshot(
    val battery: Loadable<BatteryStatus> = Loadable.Idle,
    val cockpit: Loadable<Cockpit> = Loadable.Idle,
    val location: Loadable<VehicleLocation> = Loadable.Idle,
    val climate: Loadable<ClimateStatus> = Loadable.Idle,
    val charges: Loadable<List<ChargeSession>> = Loadable.Idle,
    val chargeLimit: Loadable<ChargeLimit> = Loadable.Idle,
) {
    val isRefreshing: Boolean
        get() = listOf(battery, cockpit, location, climate, charges, chargeLimit).any {
            it is Loadable.Loading || (it is Loadable.Ready && it.refreshing)
        }
}

enum class HornLightsTarget { HORN, LIGHTS, HORN_LIGHTS }

enum class CommandKind {
    REFRESH_BATTERY,
    REFRESH_LOCATION,
    REFRESH_CLIMATE,
    CLIMATE_START,
    CLIMATE_STOP,
    CHARGE_START,
    CHARGE_STOP,
    HORN_LIGHTS,
    SET_CHARGE_LIMIT,
}

sealed interface VehicleCommand {
    val kind: CommandKind

    data object RefreshBattery : VehicleCommand {
        override val kind = CommandKind.REFRESH_BATTERY
    }

    data object RefreshLocation : VehicleCommand {
        override val kind = CommandKind.REFRESH_LOCATION
    }

    data object RefreshClimate : VehicleCommand {
        override val kind = CommandKind.REFRESH_CLIMATE
    }

    data class StartClimate(val targetTemperatureC: Int) : VehicleCommand {
        override val kind = CommandKind.CLIMATE_START
    }

    data object StopClimate : VehicleCommand {
        override val kind = CommandKind.CLIMATE_STOP
    }

    data object StartCharge : VehicleCommand {
        override val kind = CommandKind.CHARGE_START
    }

    data object StopCharge : VehicleCommand {
        override val kind = CommandKind.CHARGE_STOP
    }

    data class HornLights(val target: HornLightsTarget) : VehicleCommand {
        override val kind = CommandKind.HORN_LIGHTS
    }

    data class SetChargeLimit(val percent: Int) : VehicleCommand {
        override val kind = CommandKind.SET_CHARGE_LIMIT
    }
}

sealed interface CommandProgress {
    data object Sending : CommandProgress

    /** The server accepted the command and returned an action ID. The car hasn't confirmed yet. */
    data class WaitingForCar(val actionId: String?) : CommandProgress

    data object Confirmed : CommandProgress

    /** Accepted, but neither the action status nor a re-read of the state confirmed it in time. */
    data object Unconfirmed : CommandProgress

    data class Failed(val error: ApiError) : CommandProgress
}

val CommandProgress.isFinished: Boolean
    get() = this is CommandProgress.Confirmed || this is CommandProgress.Unconfirmed || this is CommandProgress.Failed

data class ApiCall(
    val id: Long,
    val at: Instant,
    val method: String,
    /** Path and query only, with the VIN and user ID masked. */
    val maskedUrl: String,
    val host: String,
    val status: Int?,
    val durationMs: Long,
    /** Pretty-printed and truncated; tokens, VINs, and personal fields are redacted. */
    val responseBody: String?,
    val failure: String?,
)

sealed interface SessionState {
    data object Restoring : SessionState

    data object SignedOut : SessionState

    data class SignedIn(val brand: Brand) : SessionState
}

sealed interface SignInResult {
    data object Success : SignInResult

    data object WrongCredentials : SignInResult

    data class Failed(val error: ApiError) : SignInResult
}
