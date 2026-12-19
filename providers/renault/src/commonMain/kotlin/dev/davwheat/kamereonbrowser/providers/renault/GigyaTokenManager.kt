package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Holds the long-lived Gigya login token and the short-lived JWT that the gateway wants. Shares one renewal between
 * callers that load at the same time.
 */
internal class GigyaTokenManager(
    val loginToken: String,
    private val clock: Clock,
    private val renew: suspend (loginToken: String) -> GigyaJwt,
    private val onSessionExpired: suspend () -> Unit,
) {
    private val mutex = Mutex()

    @Volatile
    private var current: GigyaJwt? = null

    /** Throws [SessionExpiredException] when Gigya no longer accepts the login token. */
    suspend fun jwt(): String = mutex.withLock {
        current?.takeUnless { isExpiring(it) }?.token ?: renewLocked()
    }

    /** Renews unless another caller already replaced [rejected] while this one waited for the lock. */
    suspend fun renewAfterUnauthorized(rejected: String): String = mutex.withLock {
        val jwt = current
        if (jwt != null && jwt.token != rejected && !isExpiring(jwt)) jwt.token else renewLocked()
    }

    private fun isExpiring(jwt: GigyaJwt): Boolean = clock.now() >= jwt.expiresAt - RENEW_MARGIN

    private suspend fun renewLocked(): String {
        val jwt = try {
            renew(loginToken)
        } catch (e: GigyaRejectedException) {
            current = null
            onSessionExpired()
            throw SessionExpiredException(e.error, e)
        }
        current = jwt
        return jwt.token
    }

    private companion object {
        // Renew a little early, so a token doesn't expire between the check and the gateway reading it.
        val RENEW_MARGIN = 60.seconds
    }
}
