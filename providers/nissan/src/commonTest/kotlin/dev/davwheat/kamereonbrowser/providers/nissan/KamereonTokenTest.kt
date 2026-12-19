package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.net.queryParameter
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.json
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalAtomicApi::class)
internal class KamereonTokenTest {
    private val clock = MutableClock()
    private val refreshes = AtomicInt(0)
    private var refreshAnswer = 200
    private var validToken = "at-1"
    private var sessionExpired = false
    private var storedRefreshToken: String? = null

    private val dispatcher = RoutingDispatcher { request ->
        when (request.url.encodedPath) {
            "/bff-web/v1/oauth2/refresh-token" -> {
                val n = refreshes.incrementAndFetch()
                delay(150)
                if (refreshAnswer != 200) {
                    json("""{"errors":[{"detail":"refresh token expired"}]}""", refreshAnswer)
                } else {
                    validToken = "at-${n + 1}"
                    json("""{"access_token":"$validToken","refresh_token":"rt-${n + 1}","expires_in":3600}""")
                }
            }
            "/car-adapter/v2/cars/VIN/cockpit" ->
                if (request.headers["Authorization"] == "Bearer $validToken") json("""{"data":{"attributes":{"totalMileage":10}}}""") else json("{}", 401)
            else -> null
        }
    }

    private val server = MockServer(dispatcher)

    private fun client(initial: KamereonTokens): KamereonClient {
        val hosts = server.nissanHosts()
        val http = testHttpClient(server)
        val auth = NissanAuth(http, hosts, clock)
        val manager = KamereonTokenManager(
            initial = initial,
            clock = clock,
            refresh = auth::refresh,
            onRefreshTokenChanged = { storedRefreshToken = it },
            onSessionExpired = { sessionExpired = true },
        )
        return KamereonClient(http, manager, hosts.bff)
    }

    private fun cockpitUrl() = server.url("/car-adapter/v2/cars/VIN/cockpit")

    @Test
    fun `a 401 refreshes once and replays with X-Token-Retry`() = runTest {
        validToken = "not-yet"
        val client = client(KamereonTokens("stale", "rt-0", clock.now + 600.seconds))

        client.get("cockpit", cockpitUrl())

        assertEquals(1, refreshes.load())
        val replay = dispatcher.requests.last()
        assertEquals("true", replay.headers["X-Token-Retry"])
        assertEquals("Bearer at-2", replay.headers["Authorization"])
        val refresh = dispatcher.requests.single { it.url.encodedPath.endsWith("refresh-token") }
        assertEquals("rt-0", refresh.headers["Authorization"])
        assertEquals("Android", refresh.url.queryParameter("platform"))
        assertEquals("rt-2", storedRefreshToken)
    }

    @Test
    fun `concurrent 401s share one refresh`() = runTest {
        validToken = "not-yet"
        val client = client(KamereonTokens("stale", "rt-0", clock.now + 600.seconds))

        (1..6).map { async { client.get("cockpit", cockpitUrl()) } }.awaitAll()

        assertEquals(1, refreshes.load())
    }

    @Test
    fun `an expiring token is refreshed before the call and once for concurrent callers`() = runTest {
        val client = client(KamereonTokens("at-1", "rt-0", clock.now + 600.seconds))
        clock.now = clock.now + 11.minutes

        (1..5).map { async { client.get("cockpit", cockpitUrl()) } }.awaitAll()

        assertEquals(1, refreshes.load())
        assertTrue(dispatcher.requests.none { it.headers["Authorization"] == "Bearer at-1" })
    }

    @Test
    fun `a refused refresh ends the session`() = runTest {
        validToken = "not-yet"
        refreshAnswer = 401
        val client = client(KamereonTokens("stale", "rt-0", clock.now + 600.seconds))

        try {
            client.get("cockpit", cockpitUrl())
            fail("Expected the session to expire")
        } catch (e: SessionExpiredException) {
            assertEquals(401, e.status)
        }
        assertTrue(sessionExpired)
    }

    @Test
    fun `a server fault during refresh keeps the session`() = runTest {
        validToken = "not-yet"
        refreshAnswer = 503
        val client = client(KamereonTokens("stale", "rt-0", clock.now + 600.seconds))

        try {
            client.get("cockpit", cockpitUrl())
            fail("Expected a failure")
        } catch (e: SessionExpiredException) {
            fail("A 503 must not end the session")
        } catch (e: Exception) {
            assertEquals(false, sessionExpired)
        }
    }
}
