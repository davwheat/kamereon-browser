package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.zacsweers.metro.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

public class CommandTiming internal constructor(
    internal val pollInterval: Duration = 3.seconds,
    internal val pollTimeout: Duration = 45.seconds,
    internal val rereadAttempts: Int = 4,
    internal val rereadInterval: Duration = 8.seconds,
)

@Inject
public class CommandFollowUpFactory(private val timing: CommandTiming) {
    internal fun create(
        backend: VehicleBackend,
        vehicle: Vehicle,
        command: VehicleCommand,
        snapshot: StateFlow<VehicleSnapshot>,
        reread: suspend (Section) -> Unit,
    ) = CommandFollowUp(backend, vehicle, command, snapshot, reread, timing)
}

internal class CommandFollowUp(
    private val backend: VehicleBackend,
    private val vehicle: Vehicle,
    private val command: VehicleCommand,
    private val snapshot: StateFlow<VehicleSnapshot>,
    private val reread: suspend (Section) -> Unit,
    private val timing: CommandTiming,
) {
    private val section: Section? = command.affectedSection

    private sealed interface StatusOutcome {
        data object Succeeded : StatusOutcome

        data class Failed(val reason: String) : StatusOutcome

        data object StillPending : StatusOutcome

        data object Unavailable : StatusOutcome
    }

    suspend fun run(publish: (CommandProgress) -> Unit): CommandProgress {
        val baseline = updatedAt(snapshot.value)
        val actionId = try {
            backend.send(vehicle, command)
        } catch (e: ApiException) {
            return CommandProgress.Failed(e.error).also(publish)
        } catch (e: RuntimeException) {
            return CommandProgress.Failed(ApiError(command.kind.name.lowercase(), null, e.message ?: e::class.simpleName.orEmpty())).also(publish)
        }
        publish(CommandProgress.WaitingForCar(actionId))

        val status = actionId?.takeIf { backend.hasActionStatus }?.let { pollStatus(it) } ?: StatusOutcome.Unavailable
        val result = when {
            status is StatusOutcome.Failed -> {
                rereadOnce()
                CommandProgress.Failed(ApiError(STATUS_ENDPOINT, null, "The car didn't carry out the command: ${status.reason}"))
            }
            command.isRefresh -> confirmByRereading { snapshot -> updatedAt(snapshot)?.let { baseline == null || it > baseline } == true }
            status is StatusOutcome.Succeeded -> {
                rereadOnce()
                CommandProgress.Confirmed
            }
            else -> confirmByRereading(expectedState())
        }
        return result.also(publish)
    }

    private suspend fun pollStatus(actionId: String): StatusOutcome {
        var waited = Duration.ZERO
        while (waited < timing.pollTimeout) {
            delay(timing.pollInterval)
            waited += timing.pollInterval
            val state = try {
                backend.actionStatus(vehicle, actionId)
            } catch (e: ApiException) {
                if (e.status == null) continue
                return StatusOutcome.Unavailable
            }
            when (state) {
                ActionState.Succeeded -> return StatusOutcome.Succeeded
                is ActionState.Failed -> return StatusOutcome.Failed(state.reason)
                ActionState.InProgress -> Unit
            }
        }
        return StatusOutcome.StillPending
    }

    private suspend fun confirmByRereading(isApplied: ((VehicleSnapshot) -> Boolean)?): CommandProgress {
        val target = section ?: return CommandProgress.Unconfirmed
        repeat(timing.rereadAttempts) {
            delay(timing.rereadInterval)
            reread(target)
            if (isApplied?.invoke(snapshot.value) == true) return CommandProgress.Confirmed
        }
        return CommandProgress.Unconfirmed
    }

    private suspend fun rereadOnce() {
        section?.let { reread(it) }
    }

    private fun expectedState(): ((VehicleSnapshot) -> Boolean)? = when (command) {
        is VehicleCommand.StartClimate -> { s -> s.climate.valueOrNull?.state == ClimateState.ON }
        VehicleCommand.StopClimate -> { s -> s.climate.valueOrNull?.state == ClimateState.OFF }
        VehicleCommand.StartCharge -> { s -> s.battery.valueOrNull?.isCharging == true }
        VehicleCommand.StopCharge -> { s -> s.battery.valueOrNull?.let { !it.isCharging } == true }
        is VehicleCommand.SetChargeLimit -> { s ->
            s.chargeLimit.valueOrNull?.let { it.stopAtPercent == command.percent && (command.fastPercent == null || it.fastStopAtPercent == command.fastPercent) } == true
        }
        else -> null
    }

    private fun updatedAt(snapshot: VehicleSnapshot): Instant? = when (section) {
        Section.BATTERY -> snapshot.battery.valueOrNull?.updatedAt
        Section.LOCATION -> snapshot.location.valueOrNull?.updatedAt
        Section.CLIMATE -> snapshot.climate.valueOrNull?.updatedAt
        else -> null
    }

    private companion object {
        const val STATUS_ENDPOINT = "actions/status"
    }
}

internal val VehicleCommand.isRefresh: Boolean
    get() = this is VehicleCommand.RefreshBattery || this is VehicleCommand.RefreshLocation || this is VehicleCommand.RefreshClimate

internal val VehicleCommand.affectedSection: Section?
    get() = when (this) {
        VehicleCommand.RefreshBattery, VehicleCommand.StartCharge, VehicleCommand.StopCharge -> Section.BATTERY
        VehicleCommand.RefreshLocation -> Section.LOCATION
        VehicleCommand.RefreshClimate, is VehicleCommand.StartClimate, VehicleCommand.StopClimate -> Section.CLIMATE
        is VehicleCommand.SetChargeLimit -> Section.CHARGE_LIMIT
        is VehicleCommand.HornLights -> null
    }
