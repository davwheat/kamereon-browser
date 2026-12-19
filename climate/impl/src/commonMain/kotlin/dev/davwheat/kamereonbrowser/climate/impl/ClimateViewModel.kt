package dev.davwheat.kamereonbrowser.climate.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.collectFinishedCommands
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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

private const val KEY_TARGET = "climate_target_temperature"
private const val LOW_BATTERY_PERCENT = 20

private val CLIMATE_KINDS = listOf(CommandKind.CLIMATE_START, CommandKind.CLIMATE_STOP)

private data class CarState(
    val vin: String,
    val snapshot: VehicleSnapshot,
    val commands: Map<CommandKind, CommandProgress>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@AssistedInject
class ClimateViewModel(
    private val vehicles: VehicleRepository,
    @Assisted private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(ClimateViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): ClimateViewModel = create(extras.createSavedStateHandle())

        fun create(@Assisted savedStateHandle: SavedStateHandle): ClimateViewModel
    }

    // The repository forgets a command once it's dismissed; the inline note for an unconfirmed or failed one has to outlive that.
    private val outcomes = MutableStateFlow<Map<CommandKind, CommandProgress>>(emptyMap())
    private val message = MutableStateFlow<ClimateMessage?>(null)
    private val target = savedStateHandle.getStateFlow(KEY_TARGET, TargetTemperature.DEFAULT)

    private val car: Flow<CarState?> = vehicles.selectedVin.flatMapLatest { vin ->
        if (vin == null) {
            flowOf(null)
        } else {
            combine(vehicles.snapshot(vin), vehicles.commands(vin)) { snapshot, commands ->
                CarState(vin, snapshot, commands)
            }
        }
    }

    private val capabilities: StateFlow<VehicleCapabilities> =
        combine(vehicles.vehicles, vehicles.selectedVin) { list, vin ->
            list.valueOrNull?.firstOrNull { it.vin == vin }?.capabilities ?: VehicleCapabilities()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, VehicleCapabilities())

    val state: StateFlow<ClimateUiState> =
        combine(car, vehicles.vehicles, outcomes, combine(target, capabilities, ::Pair), message) { car, list, outcomes, (target, capabilities), message ->
            val battery = car?.snapshot?.battery?.valueOrNull
            val range = capabilities.climateTemperatures
            ClimateUiState(
                carName = car?.let { current -> list.valueOrNull?.firstOrNull { it.vin == current.vin }?.displayName },
                climate = car?.snapshot?.climate ?: Loadable.Idle,
                lowBatteryPercent = battery?.levelPercent?.takeIf {
                    it < LOW_BATTERY_PERCENT && !battery.isCableConnected
                },
                targetTemperatureC = range.nearest(target),
                temperatureRange = range,
                canStart = capabilities.supports(CommandKind.CLIMATE_START),
                canStop = capabilities.supports(CommandKind.CLIMATE_STOP),
                canAskCar = capabilities.supports(CommandKind.REFRESH_CLIMATE),
                climateCommand = CLIMATE_KINDS.firstNotNullOfOrNull { car?.commandUi(it, outcomes) },
                refreshCommand = car?.commandUi(CommandKind.REFRESH_CLIMATE, outcomes),
                message = message,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClimateUiState(targetTemperatureC = target.value))

    init {
        viewModelScope.launch {
            vehicles.collectFinishedCommands(CLIMATE_KINDS.toSet() + CommandKind.REFRESH_CLIMATE) { kind, progress ->
                if (progress != CommandProgress.Confirmed) outcomes.update { it + (kind to progress) }
            }
        }
        viewModelScope.launch {
            vehicles.selectedVin.filterNotNull().collectLatest { vin ->
                outcomes.value = emptyMap()
                loadIdleSections(vin)
            }
        }
    }

    fun setTarget(celsius: Double) {
        savedStateHandle[KEY_TARGET] = capabilities.value.climateTemperatures.nearest(celsius)
    }

    fun startClimate() =
        send(VehicleCommand.StartClimate(capabilities.value.climateTemperatures.nearest(target.value)), clears = CLIMATE_KINDS)

    fun stopClimate() = send(VehicleCommand.StopClimate, clears = CLIMATE_KINDS)

    fun askCarForReading() = send(VehicleCommand.RefreshClimate, clears = listOf(CommandKind.REFRESH_CLIMATE))

    fun refresh(retryUnsupported: Boolean = false) {
        val vin = vehicles.selectedVin.value ?: return
        viewModelScope.launch {
            vehicles.refresh(vin, setOf(Section.CLIMATE), retryUnsupported = retryUnsupported)
        }
    }

    fun onMessageShown() {
        message.value = null
    }

    fun dismissCommand(kind: CommandKind) {
        outcomes.update { it - kind }
    }

    private fun send(command: VehicleCommand, clears: List<CommandKind>) {
        val vin = vehicles.selectedVin.value ?: return
        val kind = command.kind
        outcomes.update { it - clears.toSet() }
        viewModelScope.launch {
            val result = vehicles.send(vin, command)
            if (vehicles.selectedVin.value == vin) {
                when (result) {
                    CommandProgress.Confirmed -> message.value = kind.confirmation()
                    else -> outcomes.update { it + (kind to result) }
                }
            }
        }
    }

    private suspend fun loadIdleSections(vin: String) {
        val snapshot = vehicles.snapshot(vin).value
        val idle = buildSet {
            if (snapshot.climate is Loadable.Idle) add(Section.CLIMATE)
            if (snapshot.battery is Loadable.Idle) add(Section.BATTERY)
        }
        if (idle.isNotEmpty()) vehicles.refresh(vin, idle)
    }

    private fun CarState.commandUi(kind: CommandKind, outcomes: Map<CommandKind, CommandProgress>): CommandUi? {
        val live = commands[kind]?.takeIf { it is CommandProgress.Sending || it is CommandProgress.WaitingForCar }
        return (live ?: outcomes[kind])?.let { CommandUi(kind, it) }
    }

    private fun CommandKind.confirmation(): ClimateMessage? = when (this) {
        CommandKind.CLIMATE_START -> ClimateMessage.Started
        CommandKind.CLIMATE_STOP -> ClimateMessage.Stopped
        CommandKind.REFRESH_CLIMATE -> ClimateMessage.NewReading
        else -> null
    }
}
