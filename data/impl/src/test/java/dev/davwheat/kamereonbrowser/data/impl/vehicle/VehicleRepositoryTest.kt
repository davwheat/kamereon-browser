package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.impl.InMemorySettingsStore
import dev.davwheat.kamereonbrowser.data.impl.MutableClock
import dev.davwheat.kamereonbrowser.data.impl.RoutingDispatcher
import dev.davwheat.kamereonbrowser.data.impl.json
import dev.davwheat.kamereonbrowser.data.impl.net.ApiException
import dev.davwheat.kamereonbrowser.data.impl.net.CallLog
import dev.davwheat.kamereonbrowser.data.impl.net.Redactor
import dev.davwheat.kamereonbrowser.data.impl.nissan.KamereonClient
import dev.davwheat.kamereonbrowser.data.impl.nissan.KamereonTokenManager
import dev.davwheat.kamereonbrowser.data.impl.nissan.KamereonTokens
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanApi
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanAuth
import dev.davwheat.kamereonbrowser.data.impl.nissanHosts
import dev.davwheat.kamereonbrowser.data.impl.testHttpClient
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import dev.davwheat.kamereonbrowser.data.collectFinishedCommands
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleRepositoryTest {
    private val settings = InMemorySettingsStore()
    private val clock = MutableClock()
    private val log = CallLog(Redactor(), clock)

    private fun TestScope.repository() =
        VehicleRepositoryImpl(settings, log, clock, backgroundScope, CommandFollowUp.Factory(CommandTiming()))

    @Test
    fun `a custom name replaces the car's own name, is tidied and capped, and a blank name removes it`() = runTest {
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
    fun `403 becomes Unsupported, is remembered, and is asked again only on retry`() = runTest {
        val backend = FakeBackend()
        val repository = repository()
        repository.attach(backend)
        repository.refreshVehicles()

        repository.refresh(VIN, setOf(Section.LOCATION, Section.BATTERY))
        assertEquals(Loadable.Unsupported(403), repository.snapshot(VIN).value.location)
        assertTrue(repository.snapshot(VIN).value.battery is Loadable.Ready)
        assertEquals(setOf(Section.LOCATION), settings.unsupported[VIN])

        repository.refresh(VIN, setOf(Section.LOCATION))
        assertEquals(1, backend.locationCalls)
        assertEquals(Loadable.Unsupported(403), repository.snapshot(VIN).value.location)

        backend.locationAnswer = { VehicleLocation(51.5, -0.12, null, null) }
        repository.refresh(VIN, setOf(Section.LOCATION), retryUnsupported = true)
        assertEquals(2, backend.locationCalls)
        assertTrue(repository.snapshot(VIN).value.location is Loadable.Ready)
        assertEquals(emptySet<Section>(), settings.unsupported[VIN])
    }

    @Test
    fun `a failure keeps the previous value as stale, and a reload of a Ready value is Ready refreshing`() = runTest {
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
    fun `404 on charges is an empty list, and 404 on location is Empty`() = runTest {
        val server = MockWebServer()
        server.dispatcher = RoutingDispatcher { request ->
            when (request.url.encodedPath) {
                "/bff-web/v1/cars/$VIN/charges" -> {
                    assertEquals("20000101", request.url.queryParameter("start"))
                    assertEquals("*/*", request.headers["Accept"])
                    assertEquals("TRUE", request.headers["isNewKMREnvironment"])
                    json("""{"errors":[{"status":"Not Found","code":"404","detail":"No charge history"}]}""", 404)
                }
                "/car-adapter/v1/cars/$VIN/location" -> {
                    assertEquals(null, request.headers["isNewKMREnvironment"])
                    json("""{"errors":[{"status":"Not Found","code":"404","detail":"There is no data for this vin"}]}""", 404)
                }
                else -> null
            }
        }
        server.start()
        try {
            val api = nissanApi(server)
            val repository = repository()
            repository.attach(StaticVehicles(api))
            repository.refreshVehicles()

            repository.refresh(VIN, setOf(Section.CHARGES, Section.LOCATION))

            val snapshot = repository.snapshot(VIN).value
            assertEquals(emptyList<ChargeSession>(), (snapshot.charges as Loadable.Ready).value)
            assertEquals(Loadable.Empty("There is no data for this vin"), snapshot.location)
        } finally {
            server.close()
        }
    }

    @Test
    fun `canGen is URL-encoded on the battery call`() = runTest {
        val server = MockWebServer()
        server.dispatcher = RoutingDispatcher { request ->
            if (request.url.encodedPath == "/bff-web/v3/cars/$VIN/battery-status") {
                assertEquals("canGen=C1A_HS%20EVO", request.url.encodedQuery)
                json("""{"data":{"attributes":{"batteryLevel":70}}}""")
            } else {
                null
            }
        }
        server.start()
        try {
            assertEquals(70, nissanApi(server).battery(vehicle()).levelPercent)
        } finally {
            server.close()
        }
    }

    @Test
    fun `when the action status endpoint is refused, a command is confirmed by re-reading the state`() = runTest {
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

    private fun nissanApi(server: MockWebServer): NissanApi {
        val hosts = server.nissanHosts()
        val http = testHttpClient(log)
        val auth = NissanAuth(http, hosts, clock)
        val tokens = KamereonTokenManager(KamereonTokens("at", "rt", clock.now.plusSeconds(3000)), clock, auth::refresh, {}, {})
        return NissanApi(KamereonClient(http, tokens, hosts.bff), hosts, "user-1", tokens, auth)
    }

    private class StaticVehicles(private val delegate: VehicleBackend) : VehicleBackend by delegate {
        override suspend fun vehicles() = listOf(vehicle())
    }

    private class FakeBackend(
        private val statusAnswer: suspend () -> ActionState = { ActionState.Succeeded },
        private val advanceOnRefresh: Boolean = false,
    ) : VehicleBackend {
        override val brand = Brand.NISSAN
        var locationCalls = 0
        var statusCalls = 0
        private var climateOn = false
        private var batteryTime = Instant.parse("2026-12-19T08:00:00Z")
        var locationAnswer: suspend () -> VehicleLocation = { throw ApiException(ApiError("car-adapter/v1/cars/{vin}/location", 403, "Access is denied")) }
        var batteryAnswer: suspend () -> BatteryStatus = {
            BatteryStatus(50, 200, null, 10, PlugState.PLUGGED_IN, ChargingState.CHARGING, 60, null, null, null, null, batteryTime)
        }
        var sendAnswer: suspend () -> String? = { "action-1" }

        override suspend fun vehicles() = listOf(vehicle())

        override suspend fun battery(vehicle: Vehicle) = batteryAnswer()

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
            val id = sendAnswer()
            if (command is VehicleCommand.StartClimate) climateOn = true
            if (command is VehicleCommand.RefreshBattery && advanceOnRefresh) batteryTime = batteryTime.plusSeconds(600)
            return id
        }

        override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState {
            statusCalls++
            return statusAnswer()
        }
    }

    private companion object {
        const val VIN = "VNVHTBEV3S0410271"

        fun vehicle() = Vehicle(
            vin = VIN, brand = Brand.NISSAN, modelCode = "HTB", modelName = "MICRA", nickname = null, modelYear = null,
            color = null, pictureUrl = null, registrationNumber = null, canGeneration = "C1A_HS EVO", ccsGen = "1",
            crossBadged = true, isElectric = true, activeServiceIds = emptySet(),
        )
    }
}
