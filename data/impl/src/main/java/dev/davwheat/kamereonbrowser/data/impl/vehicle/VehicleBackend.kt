package dev.davwheat.kamereonbrowser.data.impl.vehicle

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
internal interface VehicleBackend {
    val brand: Brand

    suspend fun vehicles(): List<Vehicle>

    suspend fun battery(vehicle: Vehicle): BatteryStatus

    suspend fun cockpit(vehicle: Vehicle): Cockpit

    suspend fun location(vehicle: Vehicle): VehicleLocation

    suspend fun climate(vehicle: Vehicle): ClimateStatus

    suspend fun charges(vehicle: Vehicle): List<ChargeSession>

    suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit

    /** Returns the action ID, when the server gives one. */
    suspend fun send(vehicle: Vehicle, command: VehicleCommand): String?

    /** Throws `ApiException` when the status endpoint can't be used. */
    suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState

    suspend fun signOut() {}
}

internal sealed interface ActionState {
    data object InProgress : ActionState

    data object Succeeded : ActionState

    data class Failed(val reason: String) : ActionState
}
