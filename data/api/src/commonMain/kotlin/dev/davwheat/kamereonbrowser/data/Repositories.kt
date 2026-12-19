package dev.davwheat.kamereonbrowser.data

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PinRequest
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.data.model.isFinished
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow

interface SessionRepository {
    val session: StateFlow<SessionState>

    /** The car makers that the owner can sign in with, in the order to offer them. */
    val signInBrands: List<Brand>

    /**
     * The brands whose sign-in ended without the owner signing out, for example because the maker revoked it. Each
     * stays here until [acknowledgeEndedSignIn], a new sign-in to that brand, or the end of the last account.
     */
    val endedSignIns: StateFlow<List<Brand>>

    fun acknowledgeEndedSignIn(brand: Brand)

    /**
     * Adds an account for [brand], or replaces the one that's already signed in for it. Other accounts stay signed in,
     * except the demo, which ends.
     */
    suspend fun signIn(brand: Brand, email: String, password: String): SignInResult

    /** Sends the emailed code of a sign-in that answered [SignInResult.CodeRequired]. */
    suspend fun submitCode(code: String): SignInResult

    /** Forgets a sign-in that waits for a code. */
    suspend fun cancelSignIn()

    /** Opens the demo. Does nothing while a maker's account is signed in, because the demo never sits beside one. */
    suspend fun startDemo()

    /** Signs out of [brand]'s account only. */
    suspend fun signOut(brand: Brand)

    suspend fun signOutOfEverything()
}

interface VehicleRepository {
    /** Every signed-in account's cars, in [Brand]'s declaration order. */
    val vehicles: StateFlow<Loadable<List<Vehicle>>>

    /** The accounts whose own car list didn't load, while [vehicles] still shows the others' cars. */
    val vehicleListErrors: StateFlow<Map<Brand, ApiError>>

    val selectedVin: StateFlow<String?>

    /** Newest first, capped. */
    val callLog: StateFlow<List<ApiCall>>

    fun selectVehicle(vin: String)

    /** Sets the owner's own name for a car. A blank or null [name] goes back to the car's own name. */
    suspend fun renameVehicle(vin: String, name: String?)

    fun snapshot(vin: String): StateFlow<VehicleSnapshot>

    fun commands(vin: String): StateFlow<Map<CommandKind, CommandProgress>>

    /**
     * The charge limit that the owner entered for a car that doesn't report one.
     * Needed to estimate the charging power.
     */
    fun assumedChargeLimit(vin: String): StateFlow<Int?>

    suspend fun setAssumedChargeLimit(vin: String, percent: Int?)

    suspend fun refreshVehicles()

    /**
     * Reads the given sections from the server's cache of the car's state. Doesn't wake the car.
     * With [retryUnsupported], also asks again for sections that answered `403` before.
     */
    suspend fun refresh(
        vin: String,
        sections: Set<Section> = Section.entries.toSet(),
        retryUnsupported: Boolean = false,
    )

    /**
     * Sends the command, follows its progress in [commands], and re-reads the affected section.
     * Returns the final progress: [CommandProgress.Confirmed], [CommandProgress.Unconfirmed], or [CommandProgress.Failed].
     */
    suspend fun send(vin: String, command: VehicleCommand): CommandProgress

    fun dismissCommand(vin: String, kind: CommandKind)

    fun clearCallLog()

    /**
     * Set while a command waits for the owner's PIN. Answer with [submitPin] or [cancelPin]. Answer a request with
     * [PinRequest.stopped] with [cancelPin], or with [tryPinAgain] when the owner accepts the risk of a lock.
     */
    val pinRequest: StateFlow<PinRequest?>

    fun submitPin(pin: String)

    fun cancelPin()

    fun tryPinAgain()
}

/**
 * Hands each finished command of [kinds] for the selected car to [onFinished], and then dismisses it. A command
 * outlives the screen that sent it, so a screen that comes back uses this to pick up what finished while it was away.
 */
suspend fun VehicleRepository.collectFinishedCommands(
    kinds: Set<CommandKind>,
    onFinished: (CommandKind, CommandProgress) -> Unit,
) {
    selectedVin.collectLatest { vin ->
        if (vin == null) return@collectLatest
        commands(vin).collect { commands ->
            commands.forEach { (kind, progress) ->
                if (kind in kinds && progress.isFinished) {
                    onFinished(kind, progress)
                    dismissCommand(vin, kind)
                }
            }
        }
    }
}
