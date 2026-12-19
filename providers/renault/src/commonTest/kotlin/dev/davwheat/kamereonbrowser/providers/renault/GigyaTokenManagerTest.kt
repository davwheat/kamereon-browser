package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

internal class GigyaTokenManagerTest {
    private val clock = MutableClock()
    private var renewals = 0
    private var expired = 0

    private fun manager(renew: suspend (String) -> GigyaJwt = { GigyaJwt("jwt-${++renewals}", clock.now + 1800.seconds) }) =
        GigyaTokenManager("login-token", clock, renew) { expired++ }

    @Test
    fun `keeps the JWT until shortly before it expires and then renews it`() = runTest {
        val tokens = manager()

        assertEquals("jwt-1", tokens.jwt())
        clock.now += 1700.seconds
        assertEquals("jwt-1", tokens.jwt())
        clock.now += 60.seconds
        assertEquals("jwt-2", tokens.jwt())
        assertEquals(2, renewals)
    }

    @Test
    fun `renews after a 401 unless another caller already replaced the rejected token`() = runTest {
        val tokens = manager()
        val first = tokens.jwt()

        assertEquals("jwt-2", tokens.renewAfterUnauthorized(first))
        assertEquals("jwt-2", tokens.renewAfterUnauthorized(first))
        assertEquals(2, renewals)
    }

    @Test
    fun `a rejected login token expires the session once and throws SessionExpiredException`() = runTest {
        val tokens = manager { throw GigyaRejectedException(ApiError(RenaultAuth.GET_JWT, 403, "Unauthorized user")) }

        assertFailsWith<SessionExpiredException> { tokens.jwt() }
        assertEquals(1, expired)
    }

    @Test
    fun `a network failure while renewing keeps the session`() = runTest {
        val tokens = manager { throw ApiException(ApiError(RenaultAuth.GET_JWT, null, "offline")) }

        assertFailsWith<ApiException> { tokens.jwt() }
        assertEquals(0, expired)
    }
}
