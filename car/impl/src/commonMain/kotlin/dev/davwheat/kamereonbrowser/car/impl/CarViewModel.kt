package dev.davwheat.kamereonbrowser.car.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.davwheat.kamereonbrowser.data.DisplayPreferencesRepository
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.collectFinishedCommands
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class LocalState(
    val hornLightsTarget: HornLightsTarget?,
    val pulling: Boolean,
    val outcomes: Map<CommandKind, CommandProgress>,
    val confirmation: CarConfirmation?,
)

private data class SelectedCar(
    val vin: String?,
    val snapshot: VehicleSnapshot,
    val commands: Map<CommandKind, CommandProgress>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class CarViewModel(
    private val vehicles: VehicleRepository,
    private val session: SessionRepository,
    private val displayPreferences: DisplayPreferencesRepository,
) : ViewModel() {

    private val hornLightsTarget = MutableStateFlow<HornLightsTarget?>(null)
    private val pulling = MutableStateFlow(false)

    // The repository forgets a command once it's dismissed; the inline note for an unconfirmed or failed one has to outlive that.
    private val outcomes = MutableStateFlow<Map<CommandKind, CommandProgress>>(emptyMap())
    private val confirmation = MutableStateFlow<CarConfirmation?>(null)
    private val local = combine(hornLightsTarget, pulling, outcomes, confirmation, ::LocalState)

    private val selectedCar = vehicles.selectedVin.flatMapLatest { vin ->
        if (vin == null) {
            flowOf(SelectedCar(null, VehicleSnapshot(), emptyMap()))
        } else {
            combine(vehicles.snapshot(vin), vehicles.commands(vin)) { snapshot, commands ->
                SelectedCar(vin, snapshot, commands)
            }
        }
    }

    private val accounts = combine(session.session, vehicles.vehicleListErrors) { session, errors ->
        ((session as? SessionState.SignedIn)?.brands.orEmpty()) to errors
    }

    val state: StateFlow<CarUiState> = combine(
        vehicles.vehicles,
        selectedCar,
        accounts,
        local,
        displayPreferences.distanceUnit,
    ) { cars, car, (accounts, errors), local, unit ->
        CarUiState(
            vehicles = cars,
            selectedVin = car.vin,
            snapshot = car.snapshot,
            commands = local.outcomes + car.commands.filterValues { it.isBusy },
            hornLightsTarget = local.hornLightsTarget,
            confirmation = local.confirmation,
            distanceUnit = unit,
            accounts = accounts,
            vehicleListErrors = errors,
            isPulling = local.pulling,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CarUiState())

    init {
        viewModelScope.launch {
            vehicles.collectFinishedCommands(CAR_COMMANDS) { kind, progress ->
                if (progress != CommandProgress.Confirmed) outcomes.update { it + (kind to progress) }
            }
        }
        viewModelScope.launch {
            vehicles.vehicles.collect { cars ->
                when {
                    cars is Loadable.Idle -> vehicles.refreshVehicles()
                    cars is Loadable.Ready && !cars.refreshing && cars.value.isNotEmpty() &&
                        cars.value.none { it.vin == vehicles.selectedVin.value } ->
                        vehicles.selectVehicle(cars.value.first().vin)
                }
            }
        }
        viewModelScope.launch {
            vehicles.selectedVin.filterNotNull().collectLatest { vin ->
                outcomes.value = emptyMap()
                val snapshot = vehicles.snapshot(vin).value
                val idle = CarSections.filterTo(mutableSetOf()) { snapshot.section(it) is Loadable.Idle }
                if (idle.isNotEmpty()) vehicles.refresh(vin, idle)
            }
        }
    }

    fun retryCars() {
        viewModelScope.launch { vehicles.refreshVehicles() }
    }

    fun selectVehicle(vin: String) = vehicles.selectVehicle(vin)

    fun refresh() {
        val vin = vehicles.selectedVin.value ?: return
        if (pulling.value) return
        viewModelScope.launch {
            pulling.value = true
            try {
                vehicles.refresh(vin, CarSections)
            } finally {
                pulling.value = false
            }
        }
    }

    fun retrySection(section: Section, retryUnsupported: Boolean) {
        val vin = vehicles.selectedVin.value ?: return
        viewModelScope.launch { vehicles.refresh(vin, setOf(section), retryUnsupported) }
    }

    fun sendHornLights(target: HornLightsTarget) {
        hornLightsTarget.value = target
        val confirmed = if (target == HornLightsTarget.HORN) CarConfirmation.HornSounded else CarConfirmation.LightsFlashed
        send(VehicleCommand.HornLights(target), confirmed)
    }

    fun askForPosition() = send(VehicleCommand.RefreshLocation, CarConfirmation.PositionUpdated)

    fun dismissCommand(kind: CommandKind) {
        outcomes.update { it - kind }
    }

    fun onConfirmationShown() {
        confirmation.value = null
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch { displayPreferences.setDistanceUnit(unit) }
    }

    fun renameCar(vin: String, name: String?) {
        viewModelScope.launch { vehicles.renameVehicle(vin, name) }
    }

    fun signOut(brand: Brand) {
        viewModelScope.launch { session.signOut(brand) }
    }

    fun signOutOfEverything() {
        viewModelScope.launch { session.signOutOfEverything() }
    }

    private fun send(command: VehicleCommand, onConfirmed: CarConfirmation) {
        val vin = vehicles.selectedVin.value ?: return
        val kind = command.kind
        outcomes.update { it - kind }
        viewModelScope.launch {
            val result = vehicles.send(vin, command)
            if (vehicles.selectedVin.value == vin) {
                when (result) {
                    CommandProgress.Confirmed -> confirmation.value = onConfirmed
                    else -> outcomes.update { it + (kind to result) }
                }
            }
        }
    }
}

private val CAR_COMMANDS = setOf(CommandKind.HORN_LIGHTS, CommandKind.REFRESH_LOCATION)

private fun VehicleSnapshot.section(section: Section): Loadable<*> = when (section) {
    Section.BATTERY -> battery
    Section.COCKPIT -> cockpit
    Section.LOCATION -> location
    Section.CLIMATE -> climate
    Section.CHARGES -> charges
    Section.CHARGE_LIMIT -> chargeLimit
}
