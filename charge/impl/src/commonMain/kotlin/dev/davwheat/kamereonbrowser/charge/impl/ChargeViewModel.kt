package dev.davwheat.kamereonbrowser.charge.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.collectFinishedCommands
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.time.Clock
import kotlinx.datetime.TimeZoneContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val CHARGE_SECTIONS = setOf(Section.BATTERY, Section.CHARGES, Section.CHARGE_LIMIT)

@OptIn(ExperimentalCoroutinesApi::class)
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class ChargeViewModel(
    private val vehicles: VehicleRepository,
) : ViewModel() {

    private val outcomes = MutableStateFlow<Map<CommandKind, CommandProgress>>(emptyMap())
    private val confirmation = MutableStateFlow<ChargeConfirmation?>(null)
    private val pullRefreshing = MutableStateFlow(false)

    private val vehicle = combine(vehicles.vehicles, vehicles.selectedVin) { list, vin ->
        list.valueOrNull?.firstOrNull { it.vin == vin }
    }

    private val vehicleState = vehicles.selectedVin.flatMapLatest { vin ->
        if (vin == null) {
            flowOf(VehicleData())
        } else {
            combine(
                vehicles.snapshot(vin),
                vehicles.commands(vin),
                vehicles.assumedChargeLimit(vin),
            ) { snapshot, commands, assumed -> VehicleData(snapshot, commands, assumed) }
        }
    }

    private val history = vehicles.selectedVin.flatMapLatest { vin ->
        if (vin == null) flowOf<Loadable<List<ChargeSession>>>(Loadable.Idle) else vehicles.snapshot(vin).map { it.charges }
    }
        .distinctUntilChanged()
        .map { charges -> charges.mapValue { buildChargeHistory(it, Clock.System.now(), TimeZoneContext.System.currentTimeZone()) } }

    val state: StateFlow<ChargeUiState> = combine(
        vehicle,
        vehicleState,
        history,
        combine(outcomes, confirmation, pullRefreshing, ::LocalState),
    ) { vehicle, data, history, local ->
        ChargeUiState(
            vehicleName = vehicle?.displayName,
            capabilities = vehicle?.capabilities ?: VehicleCapabilities(),
            battery = data.snapshot.battery,
            chargeLimit = data.snapshot.chargeLimit,
            assumedChargeLimit = data.assumedLimit,
            history = history,
            commands = local.outcomes + data.commands.filter { (kind, progress) -> kind in CHARGE_COMMANDS && progress.isInFlight },
            confirmation = local.confirmation,
            isRefreshing = local.pullRefreshing || data.snapshot.isRefreshingChargeSections,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChargeUiState())

    init {
        viewModelScope.launch {
            vehicles.collectFinishedCommands(CHARGE_COMMANDS) { kind, progress ->
                if (progress != CommandProgress.Confirmed) outcomes.update { it + (kind to progress) }
            }
        }
        viewModelScope.launch {
            vehicles.selectedVin.filterNotNull().distinctUntilChanged().collect { vin ->
                outcomes.value = emptyMap()
                val snapshot = vehicles.snapshot(vin).value
                val idle = snapshot.idleChargeSections()
                if (idle.isNotEmpty()) vehicles.refresh(vin, idle)
            }
        }
    }

    fun refresh() {
        val vin = vehicles.selectedVin.value ?: return
        viewModelScope.launch {
            pullRefreshing.value = true
            try {
                vehicles.refresh(vin, CHARGE_SECTIONS)
            } finally {
                pullRefreshing.value = false
            }
        }
    }

    fun retry(section: Section) {
        val vin = vehicles.selectedVin.value ?: return
        viewModelScope.launch { vehicles.refresh(vin, setOf(section), retryUnsupported = true) }
    }

    fun startCharging() = send(VehicleCommand.StartCharge, ChargeConfirmation.Started)

    fun stopCharging() = send(VehicleCommand.StopCharge, ChargeConfirmation.Stopped)

    fun setChargeLimit(percent: Int, fastPercent: Int?) =
        send(VehicleCommand.SetChargeLimit(percent, fastPercent), ChargeConfirmation.LimitSet(percent, fastPercent))

    fun setAssumedChargeLimit(percent: Int) {
        val vin = vehicles.selectedVin.value ?: return
        viewModelScope.launch { vehicles.setAssumedChargeLimit(vin, percent) }
    }

    fun onConfirmationShown() {
        confirmation.value = null
    }

    fun dismissCommand(kind: CommandKind) {
        outcomes.update { it - kind }
    }

    private fun send(command: VehicleCommand, onConfirmed: ChargeConfirmation) {
        val vin = vehicles.selectedVin.value ?: return
        val kind = command.kind
        val related = if (kind == CommandKind.SET_CHARGE_LIMIT) setOf(kind) else START_STOP_COMMANDS
        outcomes.update { it - related }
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

    private data class VehicleData(
        val snapshot: VehicleSnapshot = VehicleSnapshot(),
        val commands: Map<CommandKind, CommandProgress> = emptyMap(),
        val assumedLimit: Int? = null,
    )

    private data class LocalState(
        val outcomes: Map<CommandKind, CommandProgress>,
        val confirmation: ChargeConfirmation?,
        val pullRefreshing: Boolean,
    )
}

private val START_STOP_COMMANDS = setOf(CommandKind.CHARGE_START, CommandKind.CHARGE_STOP)
private val CHARGE_COMMANDS = START_STOP_COMMANDS + CommandKind.SET_CHARGE_LIMIT

private fun VehicleSnapshot.idleChargeSections(): Set<Section> = buildSet {
    if (battery is Loadable.Idle) add(Section.BATTERY)
    if (charges is Loadable.Idle) add(Section.CHARGES)
    if (chargeLimit is Loadable.Idle) add(Section.CHARGE_LIMIT)
}

private val VehicleSnapshot.isRefreshingChargeSections: Boolean
    get() = listOf(battery, charges, chargeLimit).any { it is Loadable.Ready && it.refreshing }

internal fun <T, R> Loadable<T>.mapValue(transform: (T) -> R): Loadable<R> = when (this) {
    is Loadable.Ready -> Loadable.Ready(transform(value), fetchedAt, refreshing)
    is Loadable.Failed -> Loadable.Failed(error, stale?.let(transform))
    Loadable.Idle -> Loadable.Idle
    Loadable.Loading -> Loadable.Loading
    is Loadable.Empty -> this
    is Loadable.Unsupported -> this
}
