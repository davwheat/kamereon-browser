package dev.davwheat.kamereonbrowser.data.model

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Instant

/**
 * A car maker whose account the app can sign in to, or the demo.
 *
 * [maker] and [account] are proper names, the same in every language. [signInOperator] owns the sign-in service that
 * receives the password. Each brand's behaviour lives behind its backend in `:data:impl`, so a screen reads these
 * fields instead of branching on the brand.
 */
enum class Brand(
    val maker: String,
    val account: String?,
    val signInOperator: String?,
) {
    NISSAN("Nissan", "NissanConnect Services", "Nissan"),
    RENAULT("Renault", "My Renault", "Renault Group"),
    DACIA("Dacia", "My Dacia", "Renault Group"),
    ALPINE("Alpine", "My Alpine", "Renault Group"),
    HYUNDAI("Hyundai", "Bluelink", "Hyundai"),
    DEMO("Demo", null, null),
}

/**
 * What the app can ask of one car. The backend fills it in from what the car's servers are known to accept, so a
 * screen offers only these commands.
 */
data class VehicleCapabilities(
    val commands: Set<CommandKind> = CommandKind.entries.toSet(),
    val hornLightsTargets: Set<HornLightsTarget> = HornLightsTarget.entries.toSet(),
    /** The climate target temperatures that the car's servers accept. */
    val climateTemperatures: ClimateTemperatures = ClimateTemperatures(16.0, 30.0),
    /** The charge limits that the car's servers accept. */
    val chargeLimits: ChargeLimitOptions = ChargeLimitOptions(),
) {
    fun supports(kind: CommandKind): Boolean = kind in commands

    fun supports(command: VehicleCommand): Boolean = supports(command.kind) && when (command) {
        is VehicleCommand.HornLights -> command.target in hornLightsTargets
        is VehicleCommand.StartClimate -> command.targetTemperatureC in climateTemperatures
        is VehicleCommand.SetChargeLimit -> command.percent in chargeLimits.percents &&
            (command.fastPercent == null || (chargeLimits.separateFastLimit && command.fastPercent in chargeLimits.percents))
        else -> true
    }

    /** The horn and lights targets that the car accepts, or none when it doesn't accept the command at all. */
    val availableHornLightsTargets: Set<HornLightsTarget>
        get() = if (supports(CommandKind.HORN_LIGHTS)) hornLightsTargets else emptySet()
}

/** Climate target temperatures in degrees Celsius, from [minC] to [maxC] in steps of [stepC]. */
data class ClimateTemperatures(
    val minC: Double,
    val maxC: Double,
    val stepC: Double = 1.0,
) {
    init {
        require(stepC > 0 && maxC >= minC)
    }

    val hasFractionalSteps: Boolean
        get() = stepC % 1.0 != 0.0

    operator fun contains(celsius: Double): Boolean {
        if (celsius < minC - EPSILON || celsius > maxC + EPSILON) return false
        val steps = (celsius - minC) / stepC
        return abs(steps - steps.roundToLong()) < EPSILON
    }

    /** [celsius] moved to the nearest temperature that the car accepts. */
    fun nearest(celsius: Double): Double {
        val steps = ((celsius.coerceIn(minC, maxC) - minC) / stepC).roundToLong()
        return (minC + steps * stepC).coerceAtMost(maxC)
    }

    private companion object {
        const val EPSILON = 1e-6
    }
}

/**
 * The charge limits that a car accepts. [percents] lists them in order. With [separateFastLimit], the car keeps a
 * second limit for DC fast charging, set from the same list.
 */
data class ChargeLimitOptions(
    val percents: List<Int> = (40..100 step 5).toList(),
    val separateFastLimit: Boolean = false,
)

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
    val capabilities: VehicleCapabilities = VehicleCapabilities(),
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
    /** Vehicle-to-grid: plugged in to a bidirectional charger and waiting for the grid session to act. */
    GRID_WAITING,
    /** Vehicle-to-grid: charging under the grid session's control. */
    GRID_CHARGING,
    /** Vehicle-to-grid: giving power back to the grid. */
    GRID_DISCHARGING,
    /** Vehicle-to-load: an adapter that takes power from the car is connected. */
    LOAD_ADAPTER_CONNECTED,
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
    /** The power that the car reports, in kW. Negative while it gives power back. Null when the car doesn't report it. */
    val reportedPowerKw: Double? = null,
) {
    // Some Nissans, such as model code HTB, omit plugStatus when unplugged, so a positive charging state is the only cable signal.
    val isCableConnected: Boolean
        get() = plug == PlugState.PLUGGED_IN || (plug == PlugState.UNKNOWN && charging in CABLE_STATES)

    val isCharging: Boolean
        get() = charging in CHARGING_STATES && plug != PlugState.UNPLUGGED

    val isDischarging: Boolean
        get() = charging == ChargingState.GRID_DISCHARGING && plug != PlugState.UNPLUGGED

    private companion object {
        val CHARGING_STATES = setOf(ChargingState.CHARGING, ChargingState.GRID_CHARGING)

        val CABLE_STATES = setOf(
            ChargingState.WAITING_FOR_SCHEDULE,
            ChargingState.ENDED,
            ChargingState.WAITING_FOR_CURRENT,
            ChargingState.FLAP_OPEN,
            ChargingState.CHARGING,
            ChargingState.GRID_WAITING,
            ChargingState.GRID_CHARGING,
            ChargingState.GRID_DISCHARGING,
            ChargingState.LOAD_ADAPTER_CONNECTED,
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
    /** The limit for AC charging, or for every kind of charging when the car keeps only one. */
    val stopAtPercent: Int?,
    val notifyAtPercent: Int?,
    /** The limit for DC fast charging, when the car keeps it apart from [stopAtPercent]. */
    val fastStopAtPercent: Int? = null,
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

    data class StartClimate(val targetTemperatureC: Double) : VehicleCommand {
        constructor(targetTemperatureC: Int) : this(targetTemperatureC.toDouble())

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

    /** Sets the charge limit to [percent]. A car with a separate fast-charging limit sets it to [fastPercent]. */
    data class SetChargeLimit(val percent: Int, val fastPercent: Int? = null) : VehicleCommand {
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

    /** One account per brand, in [Brand]'s declaration order. Never empty. The demo is never beside another account. */
    data class SignedIn(val accounts: List<SignedInAccount>) : SessionState {
        init {
            require(accounts.isNotEmpty())
        }

        val brands: List<Brand>
            get() = accounts.map { it.brand }

        val isDemo: Boolean
            get() = accounts.any { it.brand == Brand.DEMO }

        companion object {
            fun of(vararg brands: Brand) = SignedIn(brands.sortedBy { it.ordinal }.map(::SignedInAccount))
        }
    }
}

data class SignedInAccount(val brand: Brand)

sealed interface SignInResult {
    data object Success : SignInResult

    data object WrongCredentials : SignInResult

    /** Too many failed attempts. The sign-in service refuses this account for a while. */
    data object AccountLocked : SignInResult

    /** The credentials are right, but the person has no active account for [brand]. */
    data class NoAccountForBrand(val brand: Brand) : SignInResult

    /**
     * The sign-in service emailed a code. Finish with `SessionRepository.submitCode`, or stop with
     * `SessionRepository.cancelSignIn`. [sentTo] is the address as the service masks it, when it gives one.
     */
    data class CodeRequired(val sentTo: String?) : SignInResult

    /** The code doesn't match. The owner can try again. */
    data object WrongCode : SignInResult

    /** Too many wrong codes. The pending sign-in has ended. */
    data object CodeAttemptsExceeded : SignInResult

    /** The credentials are right, but the account has terms to accept in the maker's own app first. */
    data object ConsentRequired : SignInResult

    /** The sign-in service no longer accepts this app's sign-in. Only an app update can fix it. */
    data object AppUpdateRequired : SignInResult

    data class Failed(val error: ApiError) : SignInResult
}

/**
 * The car's servers want the owner's PIN before they accept a command. The PIN is never stored: the app asks again
 * once the servers' permission runs out.
 */
data class PinRequest(
    /** The maker whose PIN this is. An owner with several accounts needs it to know which PIN to enter. */
    val brand: Brand,
    /** The attempts that the servers allow before they lock the PIN, when known. */
    val attemptsLeft: Int?,
    val previousAttemptWrong: Boolean,
    /**
     * The next wrong PIN would lock it, so the app stops asking. The owner checks the PIN in the maker's own app.
     */
    val stopped: Boolean = false,
    val length: Int = 4,
)
