package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.impl.session.SettingsStore
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PinRequest
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.ApplicationScope
import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.util.AtomicMap
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ExposeImplBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(ExperimentalAtomicApi::class)
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@ExposeImplBinding
public class VehicleRepositoryImpl(
    private val settings: SettingsStore,
    private val log: CallLog,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val commands: CommandFollowUpFactory,
    private val pins: PinBroker,
) : VehicleRepository {
    private val backend = MutableStateFlow<VehicleBackend?>(null)
    private val generation = AtomicLong(0L)
    private val vehicleListMutex = Mutex()

    private val _vehicles = MutableStateFlow<Loadable<List<Vehicle>>>(Loadable.Idle)
    override val vehicles: StateFlow<Loadable<List<Vehicle>>> =
        combine(_vehicles, settings.customNames()) { list, names -> list.withCustomNames(names) }
            .stateIn(scope, SharingStarted.Eagerly, Loadable.Idle)

    private val _selectedVin = MutableStateFlow<String?>(null)
    override val selectedVin: StateFlow<String?> = _selectedVin.asStateFlow()

    override val callLog: StateFlow<List<ApiCall>> = log.entries

    private val snapshots = AtomicMap<String, MutableStateFlow<VehicleSnapshot>>()
    private val commandProgress = AtomicMap<String, MutableStateFlow<Map<CommandKind, CommandProgress>>>()
    private val assumedLimits = AtomicMap<String, StateFlow<Int?>>()

    // A command outlives its screen but not its session. Left running after a sign-out, one that waits for the PIN
    // would hold the PIN prompt, and a PIN typed later would send the old account's command.
    private val sessionCommands = AtomicReference(newSessionCommands())

    private fun newSessionCommands() = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))

    internal suspend fun attach(newBackend: VehicleBackend) {
        reset()
        _selectedVin.value = settings.selectedVin()
        backend.value = newBackend
    }

    internal fun reset() {
        sessionCommands.exchange(newSessionCommands()).cancel()
        generation.incrementAndFetch()
        backend.value = null
        _vehicles.value = Loadable.Idle
        _selectedVin.value = null
        snapshots.clear()
        commandProgress.clear()
        assumedLimits.clear()
    }

    override fun selectVehicle(vin: String) {
        _selectedVin.value = vin
        scope.launch { settings.setSelectedVin(vin) }
    }

    override fun snapshot(vin: String): StateFlow<VehicleSnapshot> = snapshotFlow(vin).asStateFlow()

    override fun commands(vin: String): StateFlow<Map<CommandKind, CommandProgress>> = commandFlow(vin).asStateFlow()

    override suspend fun renameVehicle(vin: String, name: String?) {
        val cleaned = name?.trim()?.replace(WHITESPACE_RUN, " ")?.take(Vehicle.MAX_CUSTOM_NAME_LENGTH)?.trim()
        settings.setCustomName(vin, cleaned?.takeIf { it.isNotEmpty() })
    }

    override fun assumedChargeLimit(vin: String): StateFlow<Int?> =
        assumedLimits.getOrPut(vin) { settings.assumedChargeLimit(vin).stateIn(scope, SharingStarted.Eagerly, null) }

    override suspend fun setAssumedChargeLimit(vin: String, percent: Int?) {
        settings.setAssumedChargeLimit(vin, percent?.coerceIn(1, 100))
    }

    override suspend fun refreshVehicles() {
        if (!vehicleListMutex.tryLock()) {
            vehicleListMutex.withLock {}
            return
        }
        try {
            loadVehicles()
        } finally {
            vehicleListMutex.unlock()
        }
    }

    private suspend fun loadVehicles() {
        val source = backend.value ?: return
        val started = generation.load()
        val previous = _vehicles.value
        _vehicles.value = if (previous is Loadable.Ready) previous.copy(refreshing = true) else Loadable.Loading
        val next: Loadable<List<Vehicle>> = try {
            Loadable.Ready(source.vehicles(), clock.now())
        } catch (e: CancellationException) {
            if (generation.load() == started) _vehicles.value = previous
            throw e
        } catch (e: ApiException) {
            Loadable.Failed(e.error, previous.valueOrNull)
        } catch (e: RuntimeException) {
            Loadable.Failed(unexpected(VEHICLE_LIST, e), previous.valueOrNull)
        }
        if (generation.load() != started) return
        _vehicles.value = next
        val list = (next as? Loadable.Ready)?.value ?: return
        val selected = _selectedVin.value
        if (selected == null || list.none { it.vin == selected }) {
            list.firstOrNull()?.vin?.let(::selectVehicle)
        }
    }

    override suspend fun refresh(vin: String, sections: Set<Section>, retryUnsupported: Boolean) {
        val vehicle = vehicleFor(vin) ?: run {
            val error = ApiError(VEHICLE_LIST, null, "This vehicle isn't in the account's vehicle list")
            snapshotFlow(vin).update { snapshot ->
                sections.fold(snapshot) { acc, section -> acc.with(section, Loadable.Failed<Any>(error, acc[section].valueOrNull)) }
            }
            return
        }
        val remembered = settings.unsupportedSections(vin)
        coroutineScope {
            sections.forEach { section ->
                if (section in remembered && !retryUnsupported) {
                    snapshotFlow(vin).update { it.with(section, Loadable.Unsupported(403)) }
                } else {
                    launch { load(vehicle, section) }
                }
            }
        }
    }

    internal suspend fun load(vehicle: Vehicle, section: Section) {
        val source = backend.value ?: return
        val flow = snapshotFlow(vehicle.vin)
        val previous = flow.value[section]
        flow.update {
            it.with(section, if (previous is Loadable.Ready<*>) previous.copy(refreshing = true) else Loadable.Loading)
        }
        val next: Loadable<*> = try {
            Loadable.Ready(fetch(source, vehicle, section), clock.now())
        } catch (e: CancellationException) {
            flow.update { it.with(section, previous) }
            throw e
        } catch (e: NoDataException) {
            Loadable.Empty(e.detail)
        } catch (e: FeatureUnsupportedException) {
            Loadable.Unsupported(e.status ?: 403)
        } catch (e: ApiException) {
            when (e.status) {
                403 -> Loadable.Unsupported(403)
                404 -> Loadable.Empty(e.error.message)
                else -> Loadable.Failed(e.error, previous.valueOrNull)
            }
        } catch (e: RuntimeException) {
            Loadable.Failed(unexpected(section.name.lowercase(), e), previous.valueOrNull)
        }
        flow.update { it.with(section, next) }
        when (next) {
            is Loadable.Unsupported -> settings.setUnsupported(vehicle.vin, section, true)
            is Loadable.Ready<*>, is Loadable.Empty -> if (previous is Loadable.Unsupported || section in settings.unsupportedSections(vehicle.vin)) {
                settings.setUnsupported(vehicle.vin, section, false)
            }
            else -> Unit
        }
    }

    private suspend fun fetch(source: VehicleBackend, vehicle: Vehicle, section: Section): Any = when (section) {
        Section.BATTERY -> source.battery(vehicle)
        Section.COCKPIT -> source.cockpit(vehicle)
        Section.LOCATION -> source.location(vehicle)
        Section.CLIMATE -> source.climate(vehicle)
        Section.CHARGES -> source.charges(vehicle)
        Section.CHARGE_LIMIT -> source.chargeLimit(vehicle)
    }

    // Runs in the application scope: a command that the car has accepted must be followed to its end, and its
    // outcome kept in [commands], even when the screen that sent it has gone.
    override suspend fun send(vin: String, command: VehicleCommand): CommandProgress {
        val running = sessionCommands.load().async { sendAndFollow(vin, command) }
        return try {
            running.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            if (!running.isCancelled) throw e
            CommandProgress.Failed(ApiError(command.kind.name.lowercase(), null, "Signed out before the command finished"))
        }
    }

    private suspend fun sendAndFollow(vin: String, command: VehicleCommand): CommandProgress {
        val flow = commandFlow(vin)
        fun publish(progress: CommandProgress) = flow.update { it + (command.kind to progress) }
        publish(CommandProgress.Sending)
        val source = backend.value
            ?: return CommandProgress.Failed(ApiError(command.kind.name.lowercase(), null, "Not signed in")).also(::publish)
        val vehicle = vehicleFor(vin)
            ?: return CommandProgress.Failed(ApiError(VEHICLE_LIST, null, "This vehicle isn't in the account's vehicle list")).also(::publish)
        if (!vehicle.capabilities.supports(command)) {
            return CommandProgress.Failed(ApiError(command.kind.name.lowercase(), null, "This car doesn't offer this command")).also(::publish)
        }
        val followUp = commands.create(source, vehicle, command, snapshotFlow(vin), reread = { section -> load(vehicle, section) })
        return followUp.run(::publish)
    }

    override fun dismissCommand(vin: String, kind: CommandKind) {
        commandFlow(vin).update { it - kind }
    }

    override fun clearCallLog() {
        log.clear()
    }

    override val pinRequest: StateFlow<PinRequest?> = pins.request

    override fun submitPin(pin: String) = pins.submit(pin)

    override fun cancelPin() = pins.cancel()

    override fun tryPinAgain() = pins.tryAgain()

    private suspend fun vehicleFor(vin: String): Vehicle? {
        (_vehicles.value.valueOrNull)?.firstOrNull { it.vin == vin }?.let { return it }
        refreshVehicles()
        return _vehicles.value.valueOrNull?.firstOrNull { it.vin == vin }
    }

    private fun snapshotFlow(vin: String) = snapshots.getOrPut(vin) { MutableStateFlow(VehicleSnapshot()) }

    private fun commandFlow(vin: String) = commandProgress.getOrPut(vin) { MutableStateFlow(emptyMap()) }

    private fun unexpected(endpoint: String, e: RuntimeException) =
        ApiError(endpoint, null, "Unexpected failure: ${e.message ?: e::class.simpleName}")

    private companion object {
        const val VEHICLE_LIST = "vehicle list"
    }
}

internal operator fun VehicleSnapshot.get(section: Section): Loadable<*> = when (section) {
    Section.BATTERY -> battery
    Section.COCKPIT -> cockpit
    Section.LOCATION -> location
    Section.CLIMATE -> climate
    Section.CHARGES -> charges
    Section.CHARGE_LIMIT -> chargeLimit
}

@Suppress("UNCHECKED_CAST")
internal fun VehicleSnapshot.with(section: Section, value: Loadable<*>): VehicleSnapshot = when (section) {
    Section.BATTERY -> copy(battery = value as Loadable<Nothing>)
    Section.COCKPIT -> copy(cockpit = value as Loadable<Nothing>)
    Section.LOCATION -> copy(location = value as Loadable<Nothing>)
    Section.CLIMATE -> copy(climate = value as Loadable<Nothing>)
    Section.CHARGES -> copy(charges = value as Loadable<Nothing>)
    Section.CHARGE_LIMIT -> copy(chargeLimit = value as Loadable<Nothing>)
}

private val WHITESPACE_RUN = Regex("\\s+")

private fun Loadable<List<Vehicle>>.withCustomNames(names: Map<String, String>): Loadable<List<Vehicle>> {
    if (names.isEmpty()) return this
    fun List<Vehicle>.named() = map { it.copy(customName = names[it.vin]) }
    return when (this) {
        is Loadable.Ready -> copy(value = value.named())
        is Loadable.Failed -> copy(stale = stale?.named())
        else -> this
    }
}
