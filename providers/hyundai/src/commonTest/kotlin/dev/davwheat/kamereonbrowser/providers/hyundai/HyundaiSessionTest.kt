package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.api.decodeStoredSession
import dev.davwheat.kamereonbrowser.providers.api.encodeStoredSession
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest

internal class HyundaiSessionTest {
    private val clock = MutableClock()
    private val events = mutableListOf<String>()

    private fun session(credentials: HyundaiCredentials, route: (RecordedRequest) -> MockResponse?): Pair<HyundaiSession, RoutingDispatcher> {
        val dispatcher = RoutingDispatcher { request ->
            events += "request ${request.url.encodedPath}"
            route(request)
        }
        val server = MockServer(dispatcher)
        val auth = HyundaiAuth(testHttpClient(server), server.hyundaiHosts(), clock)
        val session = HyundaiSession(
            credentials,
            auth,
            clock,
            save = { events += "save ${it.tokens.refreshToken} ${it.ccs?.token}" },
            onSessionExpired = { events += "expired" },
        )
        return session to dispatcher
    }

    private val rotating: (RecordedRequest) -> MockResponse? = { request ->
        when (request.url.encodedPath) {
            "/cci/auth/v2/token-refresh" -> hyundaiJson("""{"accessToken":"cci-access-2","refreshToken":"cci-refresh-2"}""")
            "/cci/auth/v1/token-exchange" -> HyundaiFixtures.exchangeResponse("ccs-token-2")
            else -> null
        }
    }

    @Test
    fun `a valid CCS token needs no call`() = runTest {
        val (session, dispatcher) = session(HyundaiFixtures.credentials(), rotating)

        assertEquals(HyundaiFixtures.CCS_TOKEN, session.ccsToken())
        assertTrue(dispatcher.requests.isEmpty())
    }

    @Test
    fun `a rotated refresh token is saved before the next call uses the new tokens`() = runTest {
        val (session, dispatcher) = session(HyundaiFixtures.credentials(ccsValid = false), rotating)

        assertEquals("ccs-token-2", session.ccsToken())

        assertEquals(
            listOf(
                "request /cci/auth/v2/token-refresh",
                "save cci-refresh-2 null",
                "request /cci/auth/v1/token-exchange",
                "save cci-refresh-2 ccs-token-2",
            ),
            events,
        )
        assertEquals("Bearer cci-access-2", dispatcher.requests.last().headers["authorization"])
        assertEquals(BASE_INSTANT + 3240.seconds, session.credentials.ccs?.expiresAt)
    }

    @Test
    fun `callers that need a token at once share one single-use refresh`() = runTest {
        val (session, dispatcher) = session(HyundaiFixtures.credentials(ccsValid = false), rotating)

        val tokens = List(5) { async { session.ccsToken() } }.awaitAll()

        assertEquals(List(5) { "ccs-token-2" }, tokens)
        assertEquals(1, dispatcher.count("/cci/auth/v2/token-refresh"))
    }

    @Test
    fun `a renewal after a 401 is skipped when another caller already renewed`() = runTest {
        val (session, dispatcher) = session(HyundaiFixtures.credentials(), rotating)

        assertEquals("ccs-token-2", session.renewAfterUnauthorized(HyundaiFixtures.CCS_TOKEN))
        assertEquals("ccs-token-2", session.renewAfterUnauthorized(HyundaiFixtures.CCS_TOKEN))
        assertEquals(1, dispatcher.count("/cci/auth/v2/token-refresh"))
    }

    @Test
    fun `credentials that expired with 4111 end the session`() = runTest {
        val (session, _) = session(HyundaiFixtures.credentials(ccsValid = false)) {
            hyundaiJson("""{"code":"4111","message":"credentials expired"}""", 401)
        }

        assertFailsWith<SessionExpiredException> { session.ccsToken() }
        assertEquals("expired", events.last())
    }

    @Test
    fun `a refresh refused with 400 401 or 403 ends the session`() = runTest {
        listOf(400, 401, 403).forEach { status ->
            events.clear()
            val (session, _) = session(HyundaiFixtures.credentials(ccsValid = false)) { hyundaiJson("""{"code":"4001","message":"no"}""", status) }

            assertFailsWith<SessionExpiredException> { session.ccsToken() }
            assertEquals("expired", events.last(), "HTTP $status")
        }
    }

    @Test
    fun `a rate limit another 4xx a server fault or a network failure keeps the session`() = runTest {
        listOf(429, 404, 500, 503).forEach { status ->
            events.clear()
            val (session, _) = session(HyundaiFixtures.credentials(ccsValid = false)) { hyundaiJson("""{"message":"busy"}""", status) }

            val error = assertFailsWith<ApiException> { session.ccsToken() }
            assertFalse(error is SessionExpiredException, "HTTP $status")
            assertFalse("expired" in events, "HTTP $status")
            assertEquals(HyundaiFixtures.tokens, session.credentials.tokens)
        }
    }

    @Test
    fun `a refused exchange after a refresh keeps the rotated tokens and retries only the exchange`() = runTest {
        var exchangeRefused = true
        val (session, dispatcher) = session(HyundaiFixtures.credentials(ccsValid = false)) { request ->
            when (request.url.encodedPath) {
                "/cci/auth/v1/token-exchange" -> if (exchangeRefused) hyundaiJson("""{"message":"no"}""", 400) else HyundaiFixtures.exchangeResponse("ccs-token-2")
                else -> rotating(request)
            }
        }

        val error = assertFailsWith<ApiException> { session.ccsToken() }
        assertFalse(error is SessionExpiredException)
        assertFalse("expired" in events)
        assertEquals("save cci-refresh-2 null", events.last { it.startsWith("save") })

        exchangeRefused = false
        assertEquals("ccs-token-2", session.ccsToken())
        assertEquals(1, dispatcher.count("/cci/auth/v2/token-refresh"))
        assertEquals("save cci-refresh-2 ccs-token-2", events.last())
    }

    @Test
    fun `the stored session keeps the tokens and the device ID and nothing else`() {
        val credentials = HyundaiFixtures.credentials()
        val json = encodeStoredSession(HyundaiGateway.stored(credentials))
        val decoded = decodeStoredSession(json)

        assertEquals(Brand.HYUNDAI, decoded.brand)
        assertEquals(credentials, HyundaiGateway.credentials(decoded))
        assertEquals(
            setOf(
                "cciAccessToken", "cciRefreshToken", "cciExchangeableAccessToken", "cciExchangeableRefreshToken",
                "cciNonCcsToken", "cciNonCcsRefreshToken", "cciIdToken", "ccsToken", "ccsExpiresAt", "deviceId",
            ),
            decoded.values.keys,
        )
        assertTrue("pin" !in json.lowercase() && "password" !in json.lowercase())
    }

    @Test
    fun `a stored session without a refresh token or device ID can't be restored`() {
        val values = HyundaiGateway.stored(HyundaiFixtures.credentials()).values
        assertNull(HyundaiGateway.credentials(decodeStoredSession(encodeStoredSession(storedWithout(values, "cciRefreshToken")))))
        assertNull(HyundaiGateway.credentials(decodeStoredSession(encodeStoredSession(storedWithout(values, "deviceId")))))
    }

    private fun storedWithout(values: Map<String, String>, key: String) =
        decodeStoredSession(
            kotlinx.serialization.json.JsonObject(
                (values - key).mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) } +
                    ("brand" to kotlinx.serialization.json.JsonPrimitive("HYUNDAI")),
            ).toString(),
        )
}
