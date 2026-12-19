package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.net.queryParameter
import dev.davwheat.kamereonbrowser.providers.testing.MockResponse
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RecordedRequest
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.json
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

internal class RenaultApiTest {
    private val clock = MutableClock()
    private var jwtCalls = 0

    private fun api(route: (RecordedRequest) -> MockResponse?): Pair<RenaultApi, RoutingDispatcher> {
        val dispatcher = RoutingDispatcher { request ->
            if (request.url.encodedPath == "/gigya/accounts.getJWT") {
                jwtCalls++
                RenaultFixtures.gigya("""{"statusCode":200,"id_token":"jwt-$jwtCalls"}""")
            } else {
                route(request)
            }
        }
        val server = MockServer(dispatcher)
        val hosts = server.renaultHosts()
        val http = testHttpClient(server)
        val auth = RenaultAuth(http, hosts, clock)
        val tokens = GigyaTokenManager(RenaultFixtures.LOGIN_TOKEN, clock, auth::jwt) {}
        return RenaultApi(RenaultClient(http, hosts, tokens), hosts, Brand.RENAULT, RenaultFixtures.ACCOUNT_ID) to dispatcher
    }

    private fun car(model: String) = Vehicle(
        vin = RenaultFixtures.VIN, brand = Brand.RENAULT, modelCode = model, modelName = null, nickname = null, modelYear = null,
        color = null, pictureUrl = null, registrationNumber = null, canGeneration = null, ccsGen = null, crossBadged = false,
        isElectric = true, activeServiceIds = emptySet(), capabilities = RenaultModel.of(model).capabilities(true),
    )

    private val gatewayCalls: (RoutingDispatcher) -> List<RecordedRequest> = { d -> d.requests.filterNot { it.url.encodedPath.startsWith("/gigya/") } }

    private fun RecordedRequest.bodyJson() = Json.parseToJsonElement(body).toString()

    private val account = "/gateway/commerce/v1/accounts/${RenaultFixtures.ACCOUNT_ID}/kamereon"
    private val kca = "$account/kca/car-adapter"
    private val kcm = "$account/kcm/v1/vehicles/${RenaultFixtures.VIN}"

    @Test
    fun `reads the vehicle list from MyRenault with the JWT and the API key and the country`() = runTest {
        val (api, dispatcher) = api { if (it.url.encodedPath.startsWith("/myr/")) RenaultFixtures.vehicles else null }

        assertEquals(3, api.vehicles().size)

        val request = gatewayCalls(dispatcher).single()
        assertEquals("/myr/accounts/${RenaultFixtures.ACCOUNT_ID}/connected-vehicles", request.url.encodedPath)
        assertEquals("FR", request.url.queryParameter("country"))
        assertEquals("jwt-1", request.headers["x-gigya-id_token"])
        assertEquals("test-kamereon-key", request.headers["apikey"])
    }

    @Test
    fun `reads the battery from v2 and renews the JWT once after a 401`() = runTest {
        var batteryCalls = 0
        val (api, dispatcher) = api {
            batteryCalls++
            if (batteryCalls == 1) json("""{"errors":[{"errorCode":"err.func.401"}]}""", 401) else RenaultFixtures.battery()
        }

        assertEquals(64, api.battery(car("XBG1VE")).levelPercent)

        val calls = gatewayCalls(dispatcher)
        assertEquals(listOf("jwt-1", "jwt-2"), calls.map { it.headers["x-gigya-id_token"] })
        assertEquals("$kca/v2/cars/${RenaultFixtures.VIN}/battery-status", calls.last().url.encodedPath)
    }

    @Test
    fun `a gateway code for a missing feature is FeatureUnsupportedException and a missing position is NoDataException`() = runTest {
        val (api, _) = api {
            when {
                it.url.encodedPath.endsWith("/hvac-status") ->
                    json("""{"errors":[{"errorCode":"err.func.wired.forbidden","errorMessage":"forbidden"}]}""", 403)
                it.url.encodedPath.endsWith("/location") -> json("""{"data":{"attributes":{}}}""")
                else -> null
            }
        }
        assertFailsWith<FeatureUnsupportedException> { api.climate(car("XBG1VE")) }
        assertFailsWith<NoDataException> { api.location(car("XBG1VE")) }
    }

    @Test
    fun `charge history asks for the whole range and a 404 is an empty history`() = runTest {
        val (api, dispatcher) = api { json("""{"errors":[{"errorCode":"err.func.404"}]}""", 404) }

        assertEquals(emptyList(), api.charges(car("XBG1VE")))
        val url = gatewayCalls(dispatcher).single().url
        assertEquals("2000-01-01", url.queryParameter("start"))
        assertEquals("2040-12-31", url.queryParameter("end"))
    }

    @Test
    fun `the charge limit follows the soc-levels rules`() = runTest {
        var answer: MockResponse = json("""{"data":{"attributes":{"socTarget":80}}}""")
        val (api, dispatcher) = api { answer }
        val vehicle = car("XBG1VE")

        assertEquals(80, api.chargeLimit(vehicle).stopAtPercent)
        assertEquals("$kcm/ev/soc-levels", gatewayCalls(dispatcher).last().url.encodedPath)

        answer = json("""{"errors":[]}""", 404)
        assertFailsWith<FeatureUnsupportedException> { api.chargeLimit(vehicle) }
        answer = json("""{"data":{"attributes":{"socTarget":0}}}""")
        assertFailsWith<FeatureUnsupportedException> { api.chargeLimit(vehicle) }
        listOf(429, 408, 500, 503).forEach { status ->
            answer = json("""{"errors":[]}""", status)
            val error = assertFailsWith<ApiException> { api.chargeLimit(vehicle) }
            assertFalse(error is FeatureUnsupportedException, "$status")
        }
    }

    @Test
    fun `starts the climate with the target temperature`() = runTest {
        val (api, dispatcher) = api { RenaultFixtures.accepted("HvacStart") }

        assertEquals("guid-1", api.send(car("XBG1VE"), VehicleCommand.StartClimate(21)))

        val request = gatewayCalls(dispatcher).single()
        assertEquals("POST", request.method)
        assertEquals("$kca/v1/cars/${RenaultFixtures.VIN}/actions/hvac-start", request.url.encodedPath)
        assertEquals("""{"data":{"type":"HvacStart","attributes":{"action":"start","targetTemperature":21}}}""", request.bodyJson())
        assertTrue(request.headers["Content-Type"]!!.startsWith("application/vnd.api+json"))
    }

    @Test
    fun `stops the climate with stop and then cancel`() = runTest {
        val (api, dispatcher) = api { RenaultFixtures.accepted("HvacStart") }

        api.send(car("XBG1VE"), VehicleCommand.StopClimate)

        assertEquals(
            listOf("stop", "cancel").map { """{"data":{"type":"HvacStart","attributes":{"action":"$it"}}}""" },
            gatewayCalls(dispatcher).map { it.bodyJson() },
        )
    }

    @Test
    fun `a climate stop fails only when both stop and cancel fail`() = runTest {
        var calls = 0
        val (api, _) = api { if (++calls == 1) json("""{"errors":[]}""", 500) else RenaultFixtures.accepted("HvacStart") }
        assertEquals("guid-1", api.send(car("XBG1VE"), VehicleCommand.StopClimate))

        val (failing, _) = api { json("""{"errors":[{"errorCode":"err.tech.500"}]}""", 500) }
        assertFailsWith<ApiException> { failing.send(car("XBG1VE"), VehicleCommand.StopClimate) }
    }

    @Test
    fun `charge commands take each model's route`() = runTest {
        val (api, dispatcher) = api { request ->
            val type = when {
                request.url.encodedPath.endsWith("/pause-resume") -> "ChargePauseResume"
                else -> "ChargingStart"
            }
            RenaultFixtures.accepted(type)
        }

        api.send(car("XBG1VE"), VehicleCommand.StartCharge)
        api.send(car("XBG1VE"), VehicleCommand.StopCharge)
        api.send(car("X101VE"), VehicleCommand.StartCharge)
        api.send(car("XCB1VE"), VehicleCommand.StartCharge)

        val calls = gatewayCalls(dispatcher)
        assertEquals("$kcm/charge/pause-resume", calls[0].url.encodedPath)
        assertEquals("""{"data":{"type":"ChargePauseResume","attributes":{"action":"resume"}}}""", calls[0].bodyJson())
        assertEquals("""{"data":{"type":"ChargePauseResume","attributes":{"action":"pause"}}}""", calls[1].bodyJson())
        assertEquals("$kca/v1/cars/${RenaultFixtures.VIN}/actions/charging-start", calls[2].url.encodedPath)
        assertEquals("""{"data":{"type":"ChargingStart","attributes":{"action":"start"}}}""", calls[2].bodyJson())
        assertEquals("$kcm/charge/start", calls[3].url.encodedPath)
    }

    @Test
    fun `horn and lights and position requests use the car adapter actions`() = runTest {
        val (api, dispatcher) = api { request ->
            RenaultFixtures.accepted(if (request.url.encodedPath.endsWith("/refresh-location")) "RefreshLocation" else "HornLights")
        }

        api.send(car("X101VE"), VehicleCommand.HornLights(HornLightsTarget.LIGHTS))
        api.send(car("X101VE"), VehicleCommand.RefreshLocation)

        val calls = gatewayCalls(dispatcher)
        assertEquals("$kca/v1/cars/${RenaultFixtures.VIN}/actions/horn-lights", calls[0].url.encodedPath)
        assertEquals("""{"data":{"type":"HornLights","attributes":{"action":"start","target":"lights"}}}""", calls[0].bodyJson())
        assertEquals("""{"data":{"type":"RefreshLocation"}}""", calls[1].bodyJson())
    }

    @Test
    fun `commands that the gateway doesn't have are refused without a call`() = runTest {
        val (api, dispatcher) = api { RenaultFixtures.accepted("ChargingStart") }

        listOf(
            car("XBG1VE") to VehicleCommand.RefreshBattery,
            car("XBG1VE") to VehicleCommand.RefreshClimate,
            car("XBG1VE") to VehicleCommand.SetChargeLimit(80),
            car("XCB1SE") to VehicleCommand.StartCharge,
            car("TWE1VE") to VehicleCommand.StopCharge,
        ).forEach { (vehicle, command) -> assertFailsWith<ApiException>("$command") { api.send(vehicle, command) } }
        assertEquals(emptyList(), gatewayCalls(dispatcher))
        assertFalse(api.hasActionStatus)
    }

    @Test
    fun `an answer without the command's type and ID is not an accepted command`() = runTest {
        val (api, _) = api { json("""{"data":{"type":"Other"}}""") }
        assertFailsWith<ApiException> { api.send(car("XBG1VE"), VehicleCommand.StartClimate(20)) }
    }

    @Test
    fun `the JWT is reused across calls until it nears expiry`() = runTest {
        val (api, _) = api { RenaultFixtures.battery() }
        api.battery(car("XBG1VE"))
        api.battery(car("XBG1VE"))
        assertEquals(1, jwtCalls)
        clock.now += 1800.seconds
        api.battery(car("XBG1VE"))
        assertEquals(2, jwtCalls)
    }
}
