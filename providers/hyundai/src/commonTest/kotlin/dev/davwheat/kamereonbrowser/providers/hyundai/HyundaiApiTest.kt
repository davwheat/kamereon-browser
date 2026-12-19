package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.CCS2_ID
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.CCS2_VIN
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.CONTROL_TOKEN
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.DEVICE_ID
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.LEGACY_ID
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.LEGACY_VIN
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.PETROL_VIN
import dev.davwheat.kamereonbrowser.providers.testing.BASE_INSTANT
import dev.davwheat.kamereonbrowser.providers.testing.MockResponse
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RecordedRequest
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest

internal class HyundaiApiTest {
    private val clock = MutableClock()

    private class Setup(val api: HyundaiApi, val dispatcher: RoutingDispatcher, val pins: ScriptedPins, val saved: MutableList<HyundaiCredentials>)

    private suspend fun setup(
        pins: ScriptedPins = ScriptedPins(),
        credentials: HyundaiCredentials = HyundaiFixtures.credentials(),
        route: (RecordedRequest) -> MockResponse?,
    ): Setup {
        val dispatcher = RoutingDispatcher { request ->
            route(request) ?: when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles" -> HyundaiFixtures.vehicles
                else -> null
            }
        }
        val server = MockServer(dispatcher)
        val http = testHttpClient(server)
        val hosts = server.hyundaiHosts()
        val auth = HyundaiAuth(http, hosts, clock)
        val saved = mutableListOf<HyundaiCredentials>()
        val session = HyundaiSession(credentials, auth, clock, save = { saved += it }, onSessionExpired = {})
        val client = HyundaiClient(http, hosts, session, clock)
        val control = HyundaiControl(pins, clock, session.pinAttempts) { pin -> auth.controlToken(pin, DEVICE_ID, client.ccsToken()) }
        return Setup(HyundaiApi(client, control, clock), dispatcher, pins, saved)
    }

    private suspend fun Setup.car(vin: String): Vehicle = api.vehicles().first { it.vin == vin }

    private fun RoutingDispatcher.paths() = requests.map { "${it.method} ${it.url.encodedPath}" }

    private val pinAccepted = hyundaiJson("""{"controlToken":"$CONTROL_TOKEN","expiresTime":3600}""")

    @Test
    fun `the sections of one car share one status call sent with Hyundai's headers`() = runTest {
        val setup = setup { if (it.url.encodedPath.endsWith("/ccs2/carstatus/latest")) HyundaiFixtures.ccs2Status else null }
        val car = setup.car(CCS2_VIN)

        listOf(
            async { setup.api.battery(car) },
            async { setup.api.cockpit(car) },
            async { setup.api.climate(car) },
            async { setup.api.chargeLimit(car) },
        ).awaitAll()

        val statusCalls = setup.dispatcher.requests.filter { it.url.encodedPath == "/ccapi/api/v1/spa/vehicles/$CCS2_ID/ccs2/carstatus/latest" }
        assertEquals(1, statusCalls.size)
        val headers = statusCalls.single().headers
        assertEquals("Bearer ${HyundaiFixtures.CCS_TOKEN}", headers["Authorization"])
        assertEquals("6d477c38-3ca4-4cf3-9557-2a1929a94654", headers["ccsp-service-id"])
        assertEquals("014d2225-8495-4735-812d-2616334fd15d", headers["ccsp-application-id"])
        assertEquals(HyundaiStamp.at(BASE_INSTANT), headers["Stamp"])
        assertEquals(DEVICE_ID, headers["ccsp-device-id"])
        assertEquals("1", headers["Ccuccs2protocolsupport"])
        assertEquals("okhttp/3.12.0", headers["User-Agent"])
    }

    @Test
    fun `an older car's status falls back to status latest when the CCS2 endpoint has none`() = runTest {
        val setup = setup { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$LEGACY_ID/ccs2/carstatus/latest" -> HyundaiFixtures.failure("5031", 200)
                "/ccapi/api/v2/spa/vehicles/$LEGACY_ID/status/latest" -> HyundaiFixtures.legacyStatus
                else -> null
            }
        }

        val battery = setup.api.battery(setup.car(LEGACY_VIN))

        assertEquals(64, battery.levelPercent)
        assertEquals("0", setup.dispatcher.requests.last().headers["Ccuccs2protocolsupport"])
    }

    @Test
    fun `a combustion car has no battery or charge limit and no car has a charge history`() = runTest {
        val setup = setup { null }
        val petrol = setup.car(PETROL_VIN)

        assertFailsWith<FeatureUnsupportedException> { setup.api.battery(petrol) }
        assertFailsWith<FeatureUnsupportedException> { setup.api.chargeLimit(petrol) }
        assertFailsWith<FeatureUnsupportedException> { setup.api.charges(setup.car(CCS2_VIN)) }
    }

    @Test
    fun `the location comes from the parked location on the region's clock`() = runTest {
        val setup = setup { if (it.url.encodedPath.endsWith("/location/park")) HyundaiFixtures.parkedLocation else null }

        val location = setup.api.location(setup.car(CCS2_VIN))

        assertEquals(48.1, location.latitude)
        assertEquals(kotlin.time.Instant.parse("2026-12-19T08:30:00Z"), location.updatedAt)
    }

    @Test
    fun `an older car's commands use the CCS token and HKC's legacy bodies without a PIN`() = runTest {
        val setup = setup { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$LEGACY_ID/control/temperature", "/ccapi/api/v1/spa/vehicles/$LEGACY_ID/control/charge" ->
                    HyundaiFixtures.accepted("msg-1")
                else -> null
            }
        }
        val kona = setup.car(LEGACY_VIN)

        assertEquals("msg-1", setup.api.send(kona, VehicleCommand.StartClimate(21.5)))
        setup.api.send(kona, VehicleCommand.StopClimate)
        setup.api.send(kona, VehicleCommand.StartCharge)

        val bodies = setup.dispatcher.requests.filter { it.method == "POST" }.map { it.body }
        assertEquals(
            listOf(
                """{"action":"start","hvacType":0,"options":{"defrost":false,"heating1":0,"igniOnDuration":5},"tempCode":"0FH","unit":"C"}""",
                """{"action":"stop","hvacType":0,"options":{"defrost":true,"heating1":1},"tempCode":"10H","unit":"C"}""",
                """{"action":"start","deviceId":"$DEVICE_ID"}""",
            ),
            bodies,
        )
        assertTrue(setup.pins.prompts.isEmpty())
        assertTrue(setup.dispatcher.requests.filter { it.method == "POST" }.all { it.headers["Authorization"] == "Bearer ${HyundaiFixtures.CCS_TOKEN}" })
    }

    @Test
    fun `a CCS2 car's commands ask for the PIN once and send the control token for ten minutes`() = runTest {
        val setup = setup(ScriptedPins("1234", "1234")) { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/user/pin" -> pinAccepted
                "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/temperature", "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/charge" ->
                    HyundaiFixtures.accepted("msg-2")
                else -> null
            }
        }
        val ioniq = setup.car(CCS2_VIN)

        assertEquals("msg-2", setup.api.send(ioniq, VehicleCommand.StartClimate(22.0)))
        setup.api.send(ioniq, VehicleCommand.StopCharge)
        assertEquals(1, setup.pins.prompts.size)
        clock.now += 11.minutes
        setup.api.send(ioniq, VehicleCommand.StopClimate)
        assertEquals(listOf<Pair<Int?, Boolean>>(null to false, null to false), setup.pins.prompts)

        val commands = setup.dispatcher.requests.filter { it.method == "POST" }
        assertEquals(
            """{"command":"start","ignitionDuration":5,"strgWhlHeating":null,"hvacTempType":1,"hvacTemp":22.0,""" +
                """"sideRearMirrorHeating":0,"drvSeatLoc":"L","seatClimateInfo":{"drvSeatClimateState":null,""" +
                """"psgSeatClimateState":null,"rrSeatClimateState":null,"rlSeatClimateState":null},"tempUnit":"C",""" +
                """"windshieldFrontDefogState":false}""",
            commands[0].body,
        )
        assertEquals("""{"command":"stop"}""", commands[1].body)
        assertEquals("""{"command":"stop"}""", commands[2].body)
        assertTrue(commands.all { it.headers["Authorization"] == "Bearer $CONTROL_TOKEN" && it.headers["AuthorizationCCSP"] == "Bearer $CONTROL_TOKEN" })
        assertEquals(2, setup.dispatcher.requests.count { it.method == "PUT" })
    }

    @Test
    fun `a wrong PIN shows the attempts left and the app stops before the attempt that would lock it`() = runTest {
        val pinAnswers = ArrayDeque(
            listOf(
                hyundaiJson("""{"isMatched":false,"remainCountOnFailedInfo":{"remainCount":2}}"""),
                pinAccepted,
            ),
        )
        val setup = setup(ScriptedPins("0000", "1234")) { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/user/pin" -> pinAnswers.removeFirst()
                "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/charge" -> HyundaiFixtures.accepted("msg-3")
                else -> null
            }
        }
        setup.api.send(setup.car(CCS2_VIN), VehicleCommand.StartCharge)
        assertEquals(listOf<Pair<Int?, Boolean>>(null to false, 2 to true), setup.pins.prompts)

        val stopping = setup(ScriptedPins("0000", "1111")) { request ->
            if (request.url.encodedPath == "/ccapi/api/v1/user/pin") hyundaiJson("""{"isMatched":false,"remainCountOnFailedInfo":{"remainCount":1}}""") else null
        }
        val error = assertFailsWith<ApiException> { stopping.api.send(stopping.car(CCS2_VIN), VehicleCommand.StartCharge) }
        assertTrue("Bluelink app" in error.error.message)
        assertEquals(1, stopping.pins.prompts.size)
        assertEquals(1, stopping.pins.stoppedWith)
        assertEquals(1, stopping.dispatcher.requests.count { it.method == "PUT" })
        assertTrue(stopping.dispatcher.requests.none { it.method == "POST" })
    }

    @Test
    fun `without a count from Hyundai the app allows four wrong PINs out of five`() = runTest {
        val setup = setup(ScriptedPins("0000", "0001", "0002", "0003", "0004")) { request ->
            if (request.url.encodedPath == "/ccapi/api/v1/user/pin") HyundaiFixtures.failure("4003") else null
        }

        assertFailsWith<ApiException> { setup.api.send(setup.car(CCS2_VIN), VehicleCommand.StopCharge) }

        assertEquals(listOf<Pair<Int?, Boolean>>(null to false, 4 to true, 3 to true, 2 to true), setup.pins.prompts)
        assertEquals(4, setup.dispatcher.requests.count { it.method == "PUT" })
        assertTrue(setup.pins.stopped)
    }

    @Test
    fun `a car that reports miles gets the driver's seat on the right`() = runTest {
        val milesStatus = hyundaiJson(HyundaiFixtures.ccs2Status.body.replace(""""Unit":1}}}""", """"Unit":2}}}"""))
        val setup = setup(ScriptedPins("1234")) { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$CCS2_ID/ccs2/carstatus/latest" -> milesStatus
                "/ccapi/api/v1/user/pin" -> pinAccepted
                "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/temperature" -> HyundaiFixtures.accepted("msg-9")
                else -> null
            }
        }
        val ioniq = setup.car(CCS2_VIN)

        setup.api.battery(ioniq)
        setup.api.send(ioniq, VehicleCommand.StartClimate(21.0))
        setup.api.send(ioniq, VehicleCommand.StartClimate(21.0))

        val climates = setup.dispatcher.requests.filter { it.url.encodedPath.endsWith("/ccs2/control/temperature") }
        assertEquals(2, climates.size)
        assertTrue(climates.all { """"drvSeatLoc":"R"""" in it.body })
    }

    @Test
    fun `the attempts left survive a restart in the stored session and stop the app before the locking attempt`() = runTest {
        val wrongOnce = setup(ScriptedPins("0000", "1234")) { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/user/pin" -> if (request.body.contains("0000")) HyundaiFixtures.failure("4003") else pinAccepted
                "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/charge" -> HyundaiFixtures.accepted("msg-7")
                else -> null
            }
        }
        wrongOnce.api.send(wrongOnce.car(CCS2_VIN), VehicleCommand.StartCharge)
        assertEquals(listOf<Int?>(4, null), wrongOnce.saved.map { it.pinAttemptsLeft })
        val restored = HyundaiGateway.credentials(HyundaiGateway.stored(wrongOnce.saved.first()))!!
        assertEquals(4, restored.pinAttemptsLeft)

        val afterRestart = setup(ScriptedPins("1111"), credentials = HyundaiFixtures.credentials(pinAttemptsLeft = 1)) { null }
        assertFailsWith<ApiException> { afterRestart.api.send(afterRestart.car(CCS2_VIN), VehicleCommand.StartCharge) }
        assertEquals(1, afterRestart.pins.stoppedWith)
        assertTrue(afterRestart.pins.prompts.isEmpty())
        assertTrue(afterRestart.dispatcher.requests.none { it.method == "PUT" })
    }

    @Test
    fun `Hyundai's count overrides the app's and a higher count lifts the stop`() = runTest {
        val setup = setup(ScriptedPins("0000"), credentials = HyundaiFixtures.credentials(pinAttemptsLeft = 2)) { request ->
            if (request.url.encodedPath == "/ccapi/api/v1/user/pin") {
                hyundaiJson("""{"isMatched":false,"remainCountOnFailedInfo":{"remainCount":4}}""")
            } else {
                null
            }
        }

        assertFailsWith<ApiException> { setup.api.send(setup.car(CCS2_VIN), VehicleCommand.StartCharge) }

        assertEquals(4, setup.saved.last().pinAttemptsLeft)
        assertEquals(listOf<Pair<Int?, Boolean>>(2 to true, 4 to true), setup.pins.prompts)
        assertTrue(!setup.pins.stopped)
    }

    @Test
    fun `after the warning the owner can try once more and a right PIN clears the stop`() = runTest {
        val pins = ScriptedPins("1234").apply { tryAgainWhenStopped = true }
        val setup = setup(pins, credentials = HyundaiFixtures.credentials(pinAttemptsLeft = 1)) { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/user/pin" -> pinAccepted
                "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/charge" -> HyundaiFixtures.accepted("msg-8")
                else -> null
            }
        }

        assertEquals("msg-8", setup.api.send(setup.car(CCS2_VIN), VehicleCommand.StartCharge))

        assertEquals(1, pins.stoppedWith)
        assertEquals(listOf<Pair<Int?, Boolean>>(1 to true), pins.prompts)
        assertEquals(1, setup.dispatcher.requests.count { it.method == "PUT" })
        assertNull(setup.saved.last().pinAttemptsLeft)
    }

    @Test
    fun `cancelling the PIN fails the command without sending it`() = runTest {
        val setup = setup(ScriptedPins(null)) { null }

        assertFailsWith<ApiException> { setup.api.send(setup.car(CCS2_VIN), VehicleCommand.StartCharge) }

        assertTrue(setup.dispatcher.requests.none { it.method == "PUT" || it.method == "POST" })
    }

    @Test
    fun `a rejected control token asks for the PIN again and resends`() = runTest {
        val commandAnswers = ArrayDeque(listOf(HyundaiFixtures.failure("4032"), HyundaiFixtures.accepted("msg-4")))
        val setup = setup(ScriptedPins("1234", "1234")) { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/user/pin" -> pinAccepted
                "/ccapi/api/v2/spa/vehicles/$CCS2_ID/ccs2/control/charge" -> commandAnswers.removeFirst()
                else -> null
            }
        }

        assertEquals("msg-4", setup.api.send(setup.car(CCS2_VIN), VehicleCommand.StartCharge))
        assertEquals(2, setup.pins.prompts.size)
    }

    @Test
    fun `charge limits go out for both plug types in one call`() = runTest {
        val setup = setup { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$CCS2_ID/charge/target" -> HyundaiFixtures.accepted("msg-5")
                else -> null
            }
        }
        val ioniq = setup.car(CCS2_VIN)

        setup.api.send(ioniq, VehicleCommand.SetChargeLimit(80, fastPercent = 90))
        setup.api.send(ioniq, VehicleCommand.SetChargeLimit(70))

        val bodies = setup.dispatcher.requests.filter { it.method == "POST" }.map { it.body }
        assertEquals(
            listOf(
                """{"targetSOClist":[{"plugType":0,"targetSOClevel":90},{"plugType":1,"targetSOClevel":80}]}""",
                """{"targetSOClist":[{"plugType":0,"targetSOClevel":70},{"plugType":1,"targetSOClevel":70}]}""",
            ),
            bodies,
        )
        assertTrue(setup.pins.prompts.isEmpty())
    }

    @Test
    fun `an AC limit alone keeps the DC limit that the car just reported`() = runTest {
        val setup = setup { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$CCS2_ID/ccs2/carstatus/latest" -> HyundaiFixtures.ccs2Status
                "/ccapi/api/v1/spa/vehicles/$CCS2_ID/charge/target" -> HyundaiFixtures.accepted("msg-5")
                else -> null
            }
        }
        val ioniq = setup.car(CCS2_VIN)
        assertEquals(90, setup.api.chargeLimit(ioniq).fastStopAtPercent)

        setup.api.send(ioniq, VehicleCommand.SetChargeLimit(70))

        assertEquals(
            """{"targetSOClist":[{"plugType":0,"targetSOClevel":90},{"plugType":1,"targetSOClevel":70}]}""",
            setup.dispatcher.requests.single { it.method == "POST" }.body,
        )
    }

    @Test
    fun `refreshes wake the car and leave confirmation to a re-read`() = runTest {
        val setup = setup { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$CCS2_ID/ccs2/carstatus", "/ccapi/api/v1/spa/vehicles/$LEGACY_ID/status",
                "/ccapi/api/v1/spa/vehicles/$LEGACY_ID/location" -> HyundaiFixtures.accepted("msg-6")
                else -> null
            }
        }

        assertNull(setup.api.send(setup.car(CCS2_VIN), VehicleCommand.RefreshBattery))
        assertNull(setup.api.send(setup.car(LEGACY_VIN), VehicleCommand.RefreshBattery))
        assertNull(setup.api.send(setup.car(LEGACY_VIN), VehicleCommand.RefreshLocation))
        assertEquals(
            listOf(
                "GET /ccapi/api/v1/spa/vehicles/$CCS2_ID/ccs2/carstatus",
                "GET /ccapi/api/v1/spa/vehicles/$LEGACY_ID/status",
                "GET /ccapi/api/v1/spa/vehicles/$LEGACY_ID/location",
            ),
            setup.dispatcher.paths().filterNot { it.endsWith("/spa/vehicles") },
        )
    }

    @Test
    fun `action status reads the notification record whose ID is the message ID`() = runTest {
        val records = """{"retCode":"S","resCode":"0000","resMsg":[
            {"recordId":"a","result":"success"},{"recordId":"b","result":"fail"},
            {"recordId":"c","result":"non-response"},{"recordId":"d","result":null}]}"""
        val setup = setup { if (it.url.encodedPath == "/ccapi/api/v1/spa/notifications/$CCS2_ID/records") hyundaiJson(records) else null }
        val ioniq = setup.car(CCS2_VIN)

        assertEquals(ActionState.Succeeded, setup.api.actionStatus(ioniq, "a"))
        assertTrue(setup.api.actionStatus(ioniq, "b") is ActionState.Failed)
        assertEquals(ActionState.Failed("The car didn't respond"), setup.api.actionStatus(ioniq, "c"))
        assertEquals(ActionState.InProgress, setup.api.actionStatus(ioniq, "d"))
        assertEquals(ActionState.InProgress, setup.api.actionStatus(ioniq, "missing"))
    }

    @Test
    fun `an expired CCS token is renewed saved and the call replayed`() = runTest {
        val statusAnswers = ArrayDeque(listOf(hyundaiJson("""{"error":"Key not authorized: Token is expired"}""", 401), HyundaiFixtures.ccs2Status))
        val setup = setup { request ->
            when (request.url.encodedPath) {
                "/ccapi/api/v1/spa/vehicles/$CCS2_ID/ccs2/carstatus/latest" -> statusAnswers.removeFirst()
                "/cci/auth/v2/token-refresh" -> hyundaiJson("""{"accessToken":"cci-access-2","refreshToken":"cci-refresh-2"}""")
                "/cci/auth/v1/token-exchange" -> HyundaiFixtures.exchangeResponse("ccs-token-2")
                else -> null
            }
        }

        assertEquals(73, setup.api.battery(setup.car(CCS2_VIN)).levelPercent)

        assertEquals("Bearer ccs-token-2", setup.dispatcher.requests.last().headers["Authorization"])
        assertEquals(listOf("cci-refresh-2", "cci-refresh-2"), setup.saved.map { it.tokens.refreshToken })
        assertEquals("ccs-token-2", setup.saved.last().ccs?.token)
    }

    @Test
    fun `a rate limit says so`() = runTest {
        val setup = setup { if (it.url.encodedPath.endsWith("/ccs2/carstatus/latest")) HyundaiFixtures.failure("5091", 200) else null }

        val error = assertFailsWith<HyundaiApiException> { setup.api.battery(setup.car(CCS2_VIN)) }

        assertEquals("5091", error.resCode)
        assertTrue("limits how many requests" in error.error.message)
    }
}
