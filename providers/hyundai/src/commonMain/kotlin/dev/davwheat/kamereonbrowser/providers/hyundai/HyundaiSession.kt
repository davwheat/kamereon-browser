package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the app keeps of a Hyundai sign-in. Never the password or the PIN. */
internal data class HyundaiCredentials(
    val tokens: CciTokens,
    val ccs: CcsToken?,
    val deviceId: String,
    /** The PIN attempts left before Hyundai locks it, after a wrong PIN; null once a PIN is accepted. */
    val pinAttemptsLeft: Int? = null,
)

/**
 * Holds the CCI tokens and the CCS token that the vehicle API wants, and renews them.
 *
 * Hyundai's refresh token works once: a second refresh with the same token fails, and so would the session. So one
 * caller at a time renews, and the new tokens are saved before anything uses them.
 */
internal class HyundaiSession(
    initial: HyundaiCredentials,
    private val auth: HyundaiAuth,
    private val clock: Clock,
    private val save: suspend (HyundaiCredentials) -> Unit,
    private val onSessionExpired: suspend () -> Unit,
) {
    private val mutex = Mutex()

    @Volatile
    var credentials: HyundaiCredentials = initial
        private set

    val deviceId: String
        get() = credentials.deviceId

    /** Keeps the PIN attempts left with the stored session, beside the tokens. */
    val pinAttempts: PinAttempts = object : PinAttempts {
        override val left: Int?
            get() = credentials.pinAttemptsLeft

        override suspend fun record(left: Int?) = mutex.withLock {
            if (credentials.pinAttemptsLeft != left) {
                credentials = credentials.copy(pinAttemptsLeft = left)
                save(credentials)
            }
        }
    }

    /** Throws [SessionExpiredException] when Hyundai no longer accepts the stored tokens. */
    suspend fun ccsToken(): String = mutex.withLock {
        credentials.ccs?.takeIf { clock.now() < it.expiresAt }?.token ?: renewLocked()
    }

    /** Renews unless another caller already replaced [rejected] while this one waited for the lock. */
    suspend fun renewAfterUnauthorized(rejected: String): String = mutex.withLock {
        val ccs = credentials.ccs
        if (ccs != null && ccs.token != rejected && clock.now() < ccs.expiresAt) ccs.token else renewLocked()
    }

    // Set between a refresh and the exchange that follows it, so a failed exchange is retried without spending another
    // single-use refresh token.
    private var exchangePending = false

    private suspend fun renewLocked(): String {
        try {
            if (!exchangePending) {
                val refreshed = credentials.copy(tokens = auth.refresh(credentials.tokens, deviceId), ccs = null)
                credentials = refreshed
                exchangePending = true
                save(refreshed)
            }
            val ccs = auth.exchangeForCcs(credentials.tokens, deviceId)
            exchangePending = false
            credentials = credentials.copy(ccs = ccs)
            save(credentials)
            return ccs.token
        } catch (e: CciRejectedException) {
            onSessionExpired()
            throw SessionExpiredException(e.error, e)
        }
    }
}
