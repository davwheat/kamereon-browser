package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class KamereonTokens(
    val accessToken: String?,
    val refreshToken: String,
    val expiresAt: Instant?,
)

internal data class TokenGrant(
    val accessToken: String,
    val refreshToken: String?,
    val idToken: String?,
    val expiresInSeconds: Long?,
)

internal class KamereonTokenManager(
    initial: KamereonTokens,
    private val clock: Clock,
    private val refresh: suspend (refreshToken: String) -> TokenGrant,
    private val onRefreshTokenChanged: suspend (String) -> Unit,
    private val onSessionExpired: suspend () -> Unit,
) {
    private val mutex = Mutex()

    @Volatile
    var tokens: KamereonTokens = initial
        private set

    suspend fun accessToken(): String = mutex.withLock {
        tokens.accessToken?.takeUnless { isExpiring() } ?: refreshLocked()
    }

    /** Refreshes unless another caller already replaced [rejected] while this one waited for the lock. */
    suspend fun refreshAfterUnauthorized(rejected: String): String = mutex.withLock {
        val current = tokens.accessToken
        if (current != null && current != rejected && !isExpiring()) current else refreshLocked()
    }

    private fun isExpiring(): Boolean = tokens.expiresAt?.let { clock.now() >= it } ?: false

    private suspend fun refreshLocked(): String {
        val grant = try {
            refresh(tokens.refreshToken)
        } catch (e: ApiException) {
            if (e.status in AUTH_FAILURES) {
                onSessionExpired()
                throw SessionExpiredException(e.error, e)
            }
            throw e
        }
        val previousRefreshToken = tokens.refreshToken
        tokens = KamereonTokens(
            accessToken = grant.accessToken,
            refreshToken = grant.refreshToken ?: previousRefreshToken,
            expiresAt = expiryFor(grant.expiresInSeconds, clock),
        )
        if (tokens.refreshToken != previousRefreshToken) onRefreshTokenChanged(tokens.refreshToken)
        return grant.accessToken
    }

    companion object {
        private const val DEFAULT_LIFETIME_SECONDS = 3600L
        private val AUTH_FAILURES = setOf(400, 401, 403)

        // The official app refreshes at 90% of the lifetime.
        fun expiryFor(expiresInSeconds: Long?, clock: Clock): Instant {
            val lifetime = (expiresInSeconds?.takeIf { it > 0 } ?: DEFAULT_LIFETIME_SECONDS).seconds
            return clock.now() + lifetime * 9 / 10
        }
    }
}
