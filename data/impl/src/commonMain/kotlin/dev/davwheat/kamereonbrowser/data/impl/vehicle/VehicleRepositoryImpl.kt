package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.impl.session.SettingsStore
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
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
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    // A command outlives its screen but not its account. Left running after that account's sign-out, one that waits
    // for the PIN would hold the PIN prompt, and a PIN typed later would send the old account's command. So each
    // account's commands and loads run in [work], which its removal cancels without touching the other accounts.
    private class Account(val brand: Brand, val backend: VehicleBackend, val work: CoroutineScope, var selectFirstCar: Boolean) {
        val listMutex = Mutex()
    }

    private class Owner(val account: Account, val vehicle: Vehicle)

    private val accounts = MutableStateFlow<Map<Brand, Account>>(emptyMap())
    private val lists = MutableStateFlow<Map<Brand, Loadable<List<Vehicle>>>>(emptyMap())

    override val vehicles: StateFlow<Loadable<List<Vehicle>>> =
        combine(lists, settings.customNames()) { lists, names -> mergeVehicleLists(lists).withCustomNames(names) }
            .stateIn(scope, SharingStarted.Eagerly, Loadable.Idle)

    override val vehicleListErrors: StateFlow<Map<Brand, ApiError>> =
        lists.map { lists -> lists.mapNotNull { (brand, list) -> (list as? Loadable.Failed)?.let { brand to it.error } }.toMap() }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private val _selectedVin = MutableStateFlow<String?>(null)
    override val selectedVin: StateFlow<String?> = _selectedVin.asStateFlow()

    override val callLog: StateFlow<List<ApiCall>> = log.entries

    private val snapshots = AtomicMap<String, MutableStateFlow<VehicleSnapshot>>()
    private val commandProgress = AtomicMap<String, MutableStateFlow<Map<CommandKind, CommandProgress>>>()
    private val assumedLimits = AtomicMap<String, StateFlow<Int?>>()

    /**
     * Adds [backend]'s account, replacing any account of the same brand, and starts loading its cars. With
     * [selectFirstCar], its first car becomes the selected one once the list arrives, as after the owner adds an account.
     */
    internal suspend fun attach(backend: VehicleBackend, selectFirstCar: Boolean = false) {
        detach(backend.brand)
        if (accounts.value.isEmpty() && _selectedVin.value == null) _selectedVin.value = settings.selectedVin()
        val work = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
        val account = Account(backend.brand, backend, work, selectFirstCar)
        lists.update { it + (account.brand to Loadable.Idle) }
        accounts.update { it + (account.brand to account) }
        work.launch { refreshAccount(account) }
    }

    /**
     * Removes [brand]'s account: ends its commands and loads, drops its cars, and forgets their settings. Moves the
     * selection when the selected car was one of them. Returns the removed cars' VINs.
     */
    internal suspend fun detach(brand: Brand): Set<String> {
        val account = accounts.value[brand] ?: return emptySet()
        accounts.update { it - brand }
        account.work.cancel()
        val vins = lists.getAndUpdate { it - brand }[brand]?.valueOrNull.orEmpty().map { it.vin }.toSet()
        snapshots.removeAll(vins)
        commandProgress.removeAll(vins)
        assumedLimits.removeAll(vins)
        settings.forget(vins)
        if (_selectedVin.value in vins) {
            _selectedVin.value = null
            fixSelection()
        }
        return vins
    }

    /** Removes every account. The caller clears the settings. */
    internal fun reset() {
        accounts.getAndUpdate { emptyMap() }.values.forEach { it.work.cancel() }
        lists.value = emptyMap()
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
        coroutineScope {
            accounts.value.values.forEach { account -> launch { refreshAccount(account) } }
        }
    }

    private suspend fun refreshAccount(account: Account) {
        if (!account.listMutex.tryLock()) {
            account.listMutex.withLock {}
            return
        }
        try {
            loadVehicles(account)
        } finally {
            account.listMutex.unlock()
        }
    }

    private suspend fun loadVehicles(account: Account) {
        val previous = lists.value[account.brand] ?: return
        publishList(account, if (previous is Loadable.Ready) previous.copy(refreshing = true) else Loadable.Loading)
        val next: Loadable<List<Vehicle>> = try {
            Loadable.Ready(account.backend.vehicles(), clock.now())
        } catch (e: CancellationException) {
            publishList(account, previous)
            throw e
        } catch (e: ApiException) {
            Loadable.Failed(e.error, previous.valueOrNull)
        } catch (e: RuntimeException) {
            Loadable.Failed(unexpected(VEHICLE_LIST, e), previous.valueOrNull)
        }
        if (!publishList(account, next)) return
        val first = (next as? Loadable.Ready)?.value?.firstOrNull()
        if (account.selectFirstCar && first != null) {
            account.selectFirstCar = false
            selectVehicle(first.vin)
        } else {
            fixSelection()
        }
    }

    /** Returns false, and publishes nothing, when [account] has been removed. */
    private fun publishList(account: Account, list: Loadable<List<Vehicle>>): Boolean {
        var published = false
        lists.update { current ->
            published = accounts.value[account.brand] === account
            if (published) current + (account.brand to list) else current
        }
        return published
    }

    // Waits for every account's list before it moves away from a stored selection, because the selected car might
    // belong to an account whose list hasn't arrived yet.
    private fun fixSelection() {
        val all = lists.value.ordered()
        val cars = all.flatMap { it.valueOrNull.orEmpty() }
        val selected = _selectedVin.value
        if (selected != null && cars.any { it.vin == selected }) return
        val pending = all.any { it is Loadable.Idle || it is Loadable.Loading }
        if (selected != null && pending) return
        val next = cars.firstOrNull()?.vin
        if (next != null) selectVehicle(next) else if (!pending) _selectedVin.value = null
    }

    override suspend fun refresh(vin: String, sections: Set<Section>, retryUnsupported: Boolean) {
        val owner = ownerOf(vin) ?: run {
            val error = ApiError(VEHICLE_LIST, null, NOT_LISTED)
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
                    launch { load(owner.account, owner.vehicle, section) }
                }
            }
        }
    }

    private suspend fun load(account: Account, vehicle: Vehicle, section: Section) {
        if (accounts.value[account.brand] !== account) return
        val source = account.backend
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
        if (accounts.value[account.brand] !== account) return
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

    // Runs in the owning account's scope, not the caller's: a command that the car has accepted must be followed to its
    // end, and its outcome kept in [commands], even when the screen that sent it has gone.
    override suspend fun send(vin: String, command: VehicleCommand): CommandProgress {
        val flow = commandFlow(vin)
        fun publish(progress: CommandProgress) = flow.update { it + (command.kind to progress) }
        val endpoint = command.kind.name.lowercase()
        val owner = ownerOf(vin)
            ?: return CommandProgress.Failed(ApiError(VEHICLE_LIST, null, NOT_LISTED)).also(::publish)
        if (!owner.vehicle.capabilities.supports(command)) {
            return CommandProgress.Failed(ApiError(endpoint, null, "This car doesn't offer this command")).also(::publish)
        }
        val account = owner.account
        val running = account.work.async {
            publish(CommandProgress.Sending)
            val followUp = commands.create(account.backend, owner.vehicle, command, snapshotFlow(vin)) { section ->
                load(account, owner.vehicle, section)
            }
            followUp.run(::publish)
        }
        return try {
            running.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            if (!running.isCancelled) throw e
            CommandProgress.Failed(ApiError(endpoint, null, "Signed out before the command finished"))
        }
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

    private fun findOwner(vin: String): Owner? {
        val current = accounts.value
        lists.value.forEach { (brand, list) ->
            val vehicle = list.valueOrNull?.firstOrNull { it.vin == vin } ?: return@forEach
            current[brand]?.let { return Owner(it, vehicle) }
        }
        return null
    }

    private suspend fun ownerOf(vin: String): Owner? = findOwner(vin) ?: run {
        refreshVehicles()
        findOwner(vin)
    }

    private fun snapshotFlow(vin: String) = snapshots.getOrPut(vin) { MutableStateFlow(VehicleSnapshot()) }

    private fun commandFlow(vin: String) = commandProgress.getOrPut(vin) { MutableStateFlow(emptyMap()) }

    private fun unexpected(endpoint: String, e: RuntimeException) =
        ApiError(endpoint, null, "Unexpected failure: ${e.message ?: e::class.simpleName}")

    private companion object {
        const val VEHICLE_LIST = "vehicle list"
        const val NOT_LISTED = "This vehicle isn't in a signed-in account's vehicle list"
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

private fun Map<Brand, Loadable<List<Vehicle>>>.ordered(): List<Loadable<List<Vehicle>>> =
    entries.sortedBy { it.key.ordinal }.map { it.value }

/**
 * One list from every account's list, in [Brand]'s order. An account that fails doesn't hide the others' cars: the
 * merged list fails only when no account has cars to show, or when every account with cars failed.
 */
internal fun mergeVehicleLists(lists: Map<Brand, Loadable<List<Vehicle>>>): Loadable<List<Vehicle>> {
    val all = lists.ordered()
    if (all.all { it is Loadable.Idle }) return Loadable.Idle
    val cars = all.flatMap { it.valueOrNull.orEmpty() }
    val pending = all.any { it is Loadable.Idle || it is Loadable.Loading || (it is Loadable.Ready && it.refreshing) }
    val failure = all.firstNotNullOfOrNull { it as? Loadable.Failed }
    val ready = all.filterIsInstance<Loadable.Ready<List<Vehicle>>>()
    return when {
        cars.isEmpty() && pending -> Loadable.Loading
        failure != null && (cars.isEmpty() || ready.isEmpty()) -> Loadable.Failed(failure.error, cars.takeIf { it.isNotEmpty() })
        else -> Loadable.Ready(cars, ready.maxOf { it.fetchedAt }, refreshing = pending)
    }
}

private fun Loadable<List<Vehicle>>.withCustomNames(names: Map<String, String>): Loadable<List<Vehicle>> {
    if (names.isEmpty()) return this
    fun List<Vehicle>.named() = map { it.copy(customName = names[it.vin]) }
    return when (this) {
        is Loadable.Ready -> copy(value = value.named())
        is Loadable.Failed -> copy(stale = stale?.named())
        else -> this
    }
}
