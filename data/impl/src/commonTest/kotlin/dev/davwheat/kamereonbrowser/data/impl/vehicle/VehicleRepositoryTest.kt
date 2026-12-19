package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.collectFinishedCommands
import dev.davwheat.kamereonbrowser.data.impl.InMemorySettingsStore
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.Redactor
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

internal class VehicleRepositoryTest {
    private val settings = InMemorySettingsStore()
    private val clock = MutableClock()
    private val log = CallLog(Redactor(emptySet()), clock)

    private fun TestScope.repository() =
        VehicleRepositoryImpl(settings, log, clock, backgroundScope, CommandFollowUpFactory(CommandTiming()), PinBroker())

    @Test
    fun `a custom name replaces the car's own name and is tidied and capped while a blank name removes it`() = runTest {
        val repository = repository()
        repository.attach(FakeBackend())
        repository.refreshVehicles()
        val ownName = repository.vehicles.first { it is Loadable.Ready }.valueOrNull!!.single().displayName

        repository.renameVehicle(VIN, "  The   very long name of my little electric car  ")
        val renamed = repository.vehicles.first { it.valueOrNull?.single()?.customName != null }.valueOrNull!!.single()
        assertEquals("The very long name of my", renamed.displayName)

        repository.renameVehicle(VIN, "   ")
        val restored = repository.vehicles.first { it.valueOrNull?.single()?.customName == null }.valueOrNull!!.single()
        assertEquals(ownName, restored.displayName)
    }

    @Test
    fun `a command that the car doesn't offer fails without reaching the backend`() = runTest {
        val backend = FakeBackend(capabilities = VehicleCapabilities(commands = setOf(CommandKind.CLIMATE_START), climateTemperatures = ClimateTemperatures(17.0, 27.0)))
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        val refused = repository.send(VIN, VehicleCommand.RefreshBattery)
        val outOfRange = repository.send(VIN, VehicleCommand.StartClimate(30))

        assertTrue(refused is CommandProgress.Failed)
        assertTrue(outOfRange is CommandProgress.Failed)
        assertEquals(0, backend.sendCalls)
    }

    @Test
    fun `a backend without an action status confirms a command by reading the car again`() = runTest {
        val backend = FakeBackend(hasActionStatus = false)
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        val job = backgroundScope.launch { repository.send(VIN, VehicleCommand.StartClimate(21)) }
        testScheduler.advanceUntilIdle()
        job.join()

        assertEquals(0, backend.statusCalls)
        assertEquals(1, backend.sendCalls)
    }

    @Test
    fun `FeatureUnsupportedException becomes Unsupported`() = runTest {
        val backend = FakeBackend()
        backend.locationAnswer = {
            throw FeatureUnsupportedException(ApiError("kca/v1/cars/{vin}/location", 400, "err.func.wired.forbidden"))
        }
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        repository.refresh(VIN, setOf(Section.LOCATION))

        assertEquals(Loadable.Unsupported(400), repository.snapshot(VIN).value.location)
    }

    @Test
    fun `403 becomes Unsupported and is remembered and is asked again only on retry`() = runTest {
        val backend = FakeBackend()
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        repository.refresh(VIN, setOf(Section.LOCATION, Section.BATTERY))
        assertEquals(Loadable.Unsupported(403), repository.snapshot(VIN).value.location)
        assertTrue(repository.snapshot(VIN).value.battery is Loadable.Ready)
        assertEquals<Set<Section>?>(setOf(Section.LOCATION), settings.unsupported[VIN])

        repository.refresh(VIN, setOf(Section.LOCATION))
        assertEquals(1, backend.locationCalls)
        assertEquals(Loadable.Unsupported(403), repository.snapshot(VIN).value.location)

        backend.locationAnswer = { VehicleLocation(51.5, -0.12, null, null) }
        repository.refresh(VIN, setOf(Section.LOCATION), retryUnsupported = true)
        assertEquals(2, backend.locationCalls)
        assertTrue(repository.snapshot(VIN).value.location is Loadable.Ready)
        assertEquals<Set<Section>?>(emptySet(), settings.unsupported[VIN])
    }

    @Test
    fun `a failure keeps the previous value as stale and a reload of a Ready value is Ready refreshing`() = runTest {
        val backend = FakeBackend()
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()
        repository.refresh(VIN, setOf(Section.BATTERY))
        val ready = repository.snapshot(VIN).value.battery as Loadable.Ready

        val states = mutableListOf<Loadable<BatteryStatus>>()
        backgroundScope.launch { repository.snapshot(VIN).collect { states += it.battery } }
        testScheduler.runCurrent()
        backend.batteryAnswer = {
            delay(10)
            throw ApiException(ApiError("bff-web/v3/cars/{vin}/battery-status", 500, "Internal error"))
        }
        repository.refresh(VIN, setOf(Section.BATTERY))
        testScheduler.runCurrent()

        assertTrue(states.any { it is Loadable.Ready && it.refreshing })
        assertTrue(states.none { it is Loadable.Loading })
        val failed = repository.snapshot(VIN).value.battery as Loadable.Failed
        assertEquals(500, failed.error.status)
        assertEquals("bff-web/v3/cars/{vin}/battery-status", failed.error.endpoint)
        assertEquals("Internal error", failed.error.message)
        assertEquals(ready.value, failed.stale)
    }

    @Test
    fun `404 on location is Empty and an empty charge history is an empty list`() = runTest {
        val backend = FakeBackend()
        backend.locationAnswer = { throw ApiException(ApiError("car-adapter/v1/cars/{vin}/location", 404, "There is no data for this vin")) }
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        repository.refresh(VIN, setOf(Section.CHARGES, Section.LOCATION))

        val snapshot = repository.snapshot(VIN).value
        assertEquals(emptyList<ChargeSession>(), (snapshot.charges as Loadable.Ready).value)
        assertEquals(Loadable.Empty("There is no data for this vin"), snapshot.location)
    }

    @Test
    fun `when the action status endpoint is refused a command is confirmed by re-reading the state`() = runTest {
        val backend = FakeBackend(statusAnswer = { throw ApiException(ApiError("polling/v1/cars/{vin}/actions/status", 403, "Forbidden")) })
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        val result = repository.send(VIN, VehicleCommand.StartClimate(21))

        assertEquals(CommandProgress.Confirmed, result)
        assertEquals(ClimateState.ON, (repository.snapshot(VIN).value.climate as Loadable.Ready).value.state)
        assertEquals(1, backend.statusCalls)
    }

    @Test
    fun `a command is followed to its end and keeps its outcome when the sender goes away`() = runTest {
        val backend = FakeBackend()
        backend.sendAnswer = {
            delay(1_000)
            "action-1"
        }
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        val sender = launch { repository.send(VIN, VehicleCommand.StartClimate(21)) }
        runCurrent()
        assertEquals(CommandProgress.Sending, repository.commands(VIN).value[CommandKind.CLIMATE_START])
        sender.cancel()

        val outcome = repository.commands(VIN).first { it[CommandKind.CLIMATE_START] == CommandProgress.Confirmed }
        assertEquals(CommandProgress.Confirmed, outcome[CommandKind.CLIMATE_START])

        var collected: CommandProgress? = null
        val collector = launch {
            repository.collectFinishedCommands(setOf(CommandKind.CLIMATE_START)) { _, progress -> collected = progress }
        }
        runCurrent()
        collector.cancel()
        assertEquals(CommandProgress.Confirmed, collected)
        assertEquals(null, repository.commands(VIN).value[CommandKind.CLIMATE_START])
    }

    @Test
    fun `a refresh command without a newer reading is Unconfirmed`() = runTest {
        val backend = FakeBackend(statusAnswer = { ActionState.Succeeded }, advanceOnRefresh = false)
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()
        repository.refresh(VIN, setOf(Section.BATTERY))

        assertEquals(CommandProgress.Unconfirmed, repository.send(VIN, VehicleCommand.RefreshBattery))
    }

    @Test
    fun `a refresh command with a newer reading is Confirmed`() = runTest {
        val backend = FakeBackend(statusAnswer = { ActionState.Succeeded }, advanceOnRefresh = true)
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()
        repository.refresh(VIN, setOf(Section.BATTERY))

        assertEquals(CommandProgress.Confirmed, repository.send(VIN, VehicleCommand.RefreshBattery))
    }

    @Test
    fun `a refused command is Failed with the server's detail`() = runTest {
        val backend = FakeBackend()
        backend.sendAnswer = { throw ApiException(ApiError("car-adapter/v1/cars/{vin}/actions/charging-start", 403, "Access is denied for this resource")) }
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        val progress = mutableListOf<CommandProgress?>()
        backgroundScope.launch { repository.commands(VIN).collect { progress += it[CommandKind.CHARGE_START] } }
        val result = repository.send(VIN, VehicleCommand.StartCharge)

        assertEquals(403, (result as CommandProgress.Failed).error.status)
        repository.dismissCommand(VIN, CommandKind.CHARGE_START)
        assertEquals(emptyMap<CommandKind, CommandProgress>(), repository.commands(VIN).value)
    }

    @Test
    fun `the first car is selected and a command goes through sending then waiting then confirmed`() = runTest {
        val backend = FakeBackend()
        backend.sendAnswer = {
            delay(1_000)
            "action-1"
        }
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()
        assertEquals(VIN, repository.selectedVin.value)

        val seen = mutableListOf<CommandProgress>()
        backgroundScope.launch {
            repository.commands(VIN).collect { map -> map[CommandKind.CLIMATE_START]?.let { if (seen.lastOrNull() != it) seen += it } }
        }
        runCurrent()
        val result = repository.send(VIN, VehicleCommand.StartClimate(21))
        runCurrent()

        assertEquals(CommandProgress.Confirmed, result)
        assertEquals(listOf(CommandProgress.Sending, CommandProgress.WaitingForCar("action-1"), CommandProgress.Confirmed), seen)
    }

    @Test
    fun `signing out ends a command that waits for the PIN so the next session can ask for one`() = runTest {
        val pins = PinBroker()
        val repository = VehicleRepositoryImpl(settings, log, clock, backgroundScope, CommandFollowUpFactory(CommandTiming()), pins)
        val backend = FakeBackend()
        var pinReachedBackend: String? = null
        backend.sendAnswer = {
            pinReachedBackend = pins.requestPin(Brand.HYUNDAI, attemptsLeft = null, previousAttemptWrong = false)
            "action-1"
        }
        repository.attach(backend)
        repository.refreshVehicles()

        val sender = backgroundScope.launch { repository.send(VIN, VehicleCommand.StartCharge) }
        runCurrent()
        assertTrue(pins.request.value != null)

        repository.reset()
        runCurrent()
        assertEquals(null, pins.request.value)
        assertTrue(sender.isCompleted)

        val nextSession = backgroundScope.launch { pins.requestPin(Brand.HYUNDAI, attemptsLeft = null, previousAttemptWrong = false) }
        runCurrent()
        assertTrue(pins.request.value != null)
        pins.submit("1234")
        runCurrent()
        assertTrue(nextSession.isCompleted)
        assertEquals(null, pinReachedBackend)
    }

    @Test
    fun `cars from every account appear in one list in maker order and each call reaches the car's own account`() = runTest {
        val nissan = FakeBackend()
        val renault = FakeBackend(brand = Brand.RENAULT, vin = OTHER_VIN)
        val repository = repository()
        repository.attach(renault)
        repository.attach(nissan)
        repository.refreshVehicles()

        val cars = repository.vehicles.first { it is Loadable.Ready && it.value.size == 2 }.valueOrNull!!
        assertEquals(listOf(Brand.NISSAN, Brand.RENAULT), cars.map { it.brand })

        repository.refresh(OTHER_VIN, setOf(Section.BATTERY))
        assertEquals(1, renault.batteryCalls)
        assertEquals(0, nissan.batteryCalls)

        assertEquals(CommandProgress.Confirmed, repository.send(VIN, VehicleCommand.StartClimate(21)))
        assertEquals(1, nissan.sendCalls)
        assertEquals(0, renault.sendCalls)
    }

    @Test
    fun `one account's car list failing still shows the other account's cars and reports the failure`() = runTest {
        val nissan = FakeBackend()
        val renault = FakeBackend(brand = Brand.RENAULT, vin = OTHER_VIN)
        val error = ApiError("vehicles", 500, "Internal error")
        renault.vehiclesAnswer = { throw ApiException(error) }
        val repository = repository()
        repository.attach(nissan)
        repository.attach(renault)
        repository.refreshVehicles()

        val cars = repository.vehicles.first { it is Loadable.Ready && !it.refreshing } as Loadable.Ready
        assertEquals(listOf(VIN), cars.value.map { it.vin })
        assertEquals(mapOf(Brand.RENAULT to error), repository.vehicleListErrors.first { it.isNotEmpty() })
    }

    @Test
    fun `the merged list fails only when no account has cars to show`() {
        val now = Instant.parse("2026-12-19T08:00:00Z")
        val error = ApiError("vehicles", 500, "Internal error")
        val car = vehicle()

        assertEquals(Loadable.Idle, mergeVehicleLists(emptyMap()))
        assertEquals(Loadable.Loading, mergeVehicleLists(mapOf(Brand.NISSAN to Loadable.Loading, Brand.RENAULT to Loadable.Failed(error))))
        assertEquals(Loadable.Failed(error), mergeVehicleLists(mapOf(Brand.NISSAN to Loadable.Ready(emptyList(), now), Brand.RENAULT to Loadable.Failed(error))))
        assertEquals(
            Loadable.Ready(listOf(car), now, refreshing = true),
            mergeVehicleLists(mapOf(Brand.NISSAN to Loadable.Ready(listOf(car), now), Brand.RENAULT to Loadable.Loading)),
        )
        assertEquals(Loadable.Failed(error, listOf(car)), mergeVehicleLists(mapOf(Brand.NISSAN to Loadable.Failed(error, listOf(car)))))
    }

    @Test
    fun `a stored selection waits for every account's list before it moves`() = runTest {
        settings.setSelectedVin(OTHER_VIN)
        val nissan = FakeBackend()
        val renault = FakeBackend(brand = Brand.RENAULT, vin = OTHER_VIN)
        val renaultList = kotlinx.coroutines.CompletableDeferred<Unit>()
        renault.vehiclesAnswer = {
            renaultList.await()
            listOf(vehicle().copy(vin = OTHER_VIN, brand = Brand.RENAULT))
        }
        val repository = repository()
        repository.attach(nissan)
        repository.attach(renault)
        runCurrent()
        assertEquals(OTHER_VIN, repository.selectedVin.value)

        renaultList.complete(Unit)
        runCurrent()
        assertEquals(OTHER_VIN, repository.selectedVin.value)
    }

    @Test
    fun `an account added by the owner selects its first car once its list arrives`() = runTest {
        val repository = repository()
        repository.attach(FakeBackend())
        repository.refreshVehicles()
        assertEquals(VIN, repository.selectedVin.value)

        repository.attach(FakeBackend(brand = Brand.RENAULT, vin = OTHER_VIN), selectFirstCar = true)
        runCurrent()

        assertEquals(OTHER_VIN, repository.selectedVin.value)
    }

    @Test
    fun `removing one account drops its cars and settings and moves the selection but leaves the other's command running`() = runTest {
        val nissan = FakeBackend()
        nissan.sendAnswer = {
            delay(1_000)
            "action-1"
        }
        val renault = FakeBackend(brand = Brand.RENAULT, vin = OTHER_VIN)
        val repository = repository()
        repository.attach(nissan)
        repository.attach(renault)
        repository.refreshVehicles()
        repository.renameVehicle(OTHER_VIN, "Zoe")
        repository.setAssumedChargeLimit(OTHER_VIN, 80)
        repository.selectVehicle(OTHER_VIN)

        val sending = backgroundScope.launch { repository.send(VIN, VehicleCommand.StartClimate(21)) }
        runCurrent()

        assertEquals(setOf(OTHER_VIN), repository.detach(Brand.RENAULT))
        runCurrent()

        assertEquals(VIN, repository.selectedVin.value)
        assertEquals(listOf(VIN), repository.vehicles.first { it.valueOrNull?.size == 1 }.valueOrNull!!.map { it.vin })
        assertEquals(emptyMap(), settings.customNamesNow)
        assertEquals(null, repository.assumedChargeLimit(OTHER_VIN).value)
        sending.join()
        assertEquals(CommandProgress.Confirmed, repository.commands(VIN).value[CommandKind.CLIMATE_START])
    }

    @Test
    fun `a removed account's command that waits for the PIN can't send while the other account still can ask`() = runTest {
        val pins = PinBroker()
        val repository = VehicleRepositoryImpl(settings, log, clock, backgroundScope, CommandFollowUpFactory(CommandTiming()), pins)
        val hyundai = FakeBackend(brand = Brand.HYUNDAI, vin = OTHER_VIN)
        var pinReachedHyundai: String? = null
        hyundai.sendAnswer = {
            pinReachedHyundai = pins.requestPin(Brand.HYUNDAI, attemptsLeft = null, previousAttemptWrong = false)
            "action-1"
        }
        val nissan = FakeBackend()
        var pinReachedNissan: String? = null
        nissan.sendAnswer = {
            pinReachedNissan = pins.requestPin(Brand.NISSAN, attemptsLeft = null, previousAttemptWrong = false)
            "action-2"
        }
        repository.attach(nissan)
        repository.attach(hyundai)
        repository.refreshVehicles()

        var hyundaiResult: CommandProgress? = null
        backgroundScope.launch { hyundaiResult = repository.send(OTHER_VIN, VehicleCommand.StartCharge) }
        runCurrent()
        assertTrue(pins.request.value != null)
        val nissanSending = backgroundScope.launch { repository.send(VIN, VehicleCommand.StartCharge) }
        runCurrent()

        repository.detach(Brand.HYUNDAI)
        runCurrent()
        assertTrue(hyundaiResult is CommandProgress.Failed)

        assertTrue(pins.request.value != null)
        pins.submit("1234")
        runCurrent()
        assertEquals(null, pinReachedHyundai)
        assertEquals("1234", pinReachedNissan)
        nissanSending.cancel()
    }

    private class FakeBackend(
        private val statusAnswer: suspend () -> ActionState = { ActionState.Succeeded },
        private val advanceOnRefresh: Boolean = false,
        private val capabilities: VehicleCapabilities = VehicleCapabilities(),
        override val hasActionStatus: Boolean = true,
        override val brand: Brand = Brand.NISSAN,
        private val vin: String = VIN,
    ) : VehicleBackend {
        var vehiclesAnswer: suspend () -> List<Vehicle> = { listOf(vehicle().copy(vin = vin, brand = brand, capabilities = capabilities)) }
        var batteryCalls = 0
        var locationCalls = 0
        var sendCalls = 0
        var statusCalls = 0
        private var climateOn = false
        private var batteryTime = Instant.parse("2026-12-19T08:00:00Z")
        var locationAnswer: suspend () -> VehicleLocation = { throw ApiException(ApiError("car-adapter/v1/cars/{vin}/location", 403, "Access is denied")) }
        var batteryAnswer: suspend () -> BatteryStatus = {
            BatteryStatus(50, 200, null, 10, PlugState.PLUGGED_IN, ChargingState.CHARGING, 60, null, null, null, null, batteryTime)
        }
        var sendAnswer: suspend () -> String? = { "action-1" }

        override suspend fun vehicles() = vehiclesAnswer()

        override suspend fun battery(vehicle: Vehicle): BatteryStatus {
            check(vehicle.vin == vin) { "${vehicle.vin} reached the backend for $vin" }
            batteryCalls++
            return batteryAnswer()
        }

        override suspend fun cockpit(vehicle: Vehicle) = Cockpit(1000.0, null, 0.0)

        override suspend fun location(vehicle: Vehicle): VehicleLocation {
            locationCalls++
            return locationAnswer()
        }

        override suspend fun climate(vehicle: Vehicle) =
            ClimateStatus(if (climateOn) ClimateState.ON else ClimateState.OFF, 12.0, null, null, null)

        override suspend fun charges(vehicle: Vehicle) = emptyList<ChargeSession>()

        override suspend fun chargeLimit(vehicle: Vehicle) = ChargeLimit(80, 20)

        override suspend fun send(vehicle: Vehicle, command: VehicleCommand): String? {
            check(vehicle.vin == vin) { "${vehicle.vin} reached the backend for $vin" }
            sendCalls++
            val id = sendAnswer()
            if (command is VehicleCommand.StartClimate) climateOn = true
            if (command is VehicleCommand.RefreshBattery && advanceOnRefresh) batteryTime = batteryTime + 600.seconds
            return id
        }

        override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState {
            statusCalls++
            return statusAnswer()
        }
    }

    private companion object {
        const val VIN = "VNVHTBEV3S0410271"
        const val OTHER_VIN = "VF1AAAAA555000002"

        fun vehicle() = Vehicle(
            vin = VIN, brand = Brand.NISSAN, modelCode = "HTB", modelName = "MICRA", nickname = null, modelYear = null,
            color = null, pictureUrl = null, registrationNumber = null, canGeneration = "C1A_HS EVO", ccsGen = "1",
            crossBadged = true, isElectric = true, activeServiceIds = emptySet(),
        )
    }
}
