package dev.davwheat.kamereonbrowser.providers.api

import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation

/**
 * One account on one brand's servers. Failures are thrown as `ApiException`, a missing reading as
 * `NoDataException`.
 */
public interface VehicleBackend {
    public val brand: Brand

    public suspend fun vehicles(): List<Vehicle>

    public suspend fun battery(vehicle: Vehicle): BatteryStatus

    public suspend fun cockpit(vehicle: Vehicle): Cockpit

    public suspend fun location(vehicle: Vehicle): VehicleLocation

    public suspend fun climate(vehicle: Vehicle): ClimateStatus

    public suspend fun charges(vehicle: Vehicle): List<ChargeSession>

    public suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit

    /** False when the servers have no endpoint that reports a command's outcome, so only re-reading confirms one. */
    public val hasActionStatus: Boolean
        get() = true

    /** Returns the action ID, when the server gives one. */
    public suspend fun send(vehicle: Vehicle, command: VehicleCommand): String?

    /** Throws `ApiException` when the status endpoint can't be used. */
    public suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState

    public suspend fun signOut() {}
}

public sealed interface ActionState {
    public data object InProgress : ActionState

    public data object Succeeded : ActionState

    public data class Failed(public val reason: String) : ActionState
}
