package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.net.queryParameter
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.json
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

internal class NissanApiTest {
    private val clock = MutableClock()

    // The vehicle repository turns the location's 404 into Empty; :data:impl tests that part.
    @Test
    fun `404 on charges is an empty list and 404 on location is Empty`() = runTest {
        val server = MockServer(
            RoutingDispatcher { request ->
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
            },
        )
        val api = nissanApi(server)

        assertEquals(emptyList<ChargeSession>(), api.charges(vehicle()))
        val missing = assertFailsWith<ApiException> { api.location(vehicle()) }
        assertEquals(404, missing.status)
        assertEquals("There is no data for this vin", missing.error.message)
    }

    @Test
    fun `canGen is URL-encoded on the battery call`() = runTest {
        val server = MockServer(
            RoutingDispatcher { request ->
                if (request.url.encodedPath == "/bff-web/v3/cars/$VIN/battery-status") {
                    assertEquals("canGen=C1A_HS%20EVO", request.url.encodedQuery)
                    json("""{"data":{"attributes":{"batteryLevel":70}}}""")
                } else {
                    null
                }
            },
        )
        assertEquals(70, nissanApi(server).battery(vehicle()).levelPercent)
    }

    private fun nissanApi(server: MockServer): NissanApi {
        val hosts = server.nissanHosts()
        val http = testHttpClient(server)
        val auth = NissanAuth(http, hosts, clock)
        val tokens = KamereonTokenManager(KamereonTokens("at", "rt", clock.now + 3000.seconds), clock, auth::refresh, {}, {})
        return NissanApi(KamereonClient(http, tokens, hosts.bff), hosts, "user-1", tokens, auth)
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
