package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.PinPrompter
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the PIN attempts left are kept, with the account's session, so that a restart doesn't forget them. */
internal interface PinAttempts {
    /** The attempts left before Hyundai locks the PIN, or null when no wrong PIN is on record. */
    val left: Int?

    suspend fun record(left: Int?)
}

/**
 * Gets the control token that a CCS2 car's commands need, by asking the owner for the PIN.
 *
 * The PIN goes to Hyundai and is then forgotten. The control token stays in memory only, for at most 10 minutes, so
 * a run of commands needs the PIN once. Hyundai locks the PIN after 5 wrong attempts; the app stops asking while one
 * attempt is left, so it is never the one that locks it unless the owner, warned, chooses to try again.
 */
internal class HyundaiControl(
    private val prompter: PinPrompter,
    private val clock: Clock,
    private val attempts: PinAttempts,
    private val requestToken: suspend (pin: String) -> PinOutcome,
) {
    private val mutex = Mutex()
    private var cached: Pair<String, Instant>? = null

    suspend fun token(): String = mutex.withLock { tokenLocked() }

    private suspend fun tokenLocked(): String {
        cached?.takeIf { clock.now() < it.second }?.first?.let { return it }
        var previousWrong = false
        var riskAccepted = false
        while (true) {
            val left = attempts.left
            if (left != null && left <= 1 && !riskAccepted) {
                if (!prompter.reportStopped(Brand.HYUNDAI, left)) throw ApiException(ApiError(PIN, null, PIN_STOPPED))
                riskAccepted = true
            }
            val pin = prompter.requestPin(Brand.HYUNDAI, left, previousWrong || left != null)
                ?: throw ApiException(ApiError(PIN, null, "The command needs the car's PIN, and you didn't enter it."))
            when (val outcome = requestToken(pin)) {
                is PinOutcome.Accepted -> {
                    attempts.record(null)
                    val expiresAt = minOf(outcome.expiresAt, clock.now() + MAX_LIFETIME)
                    cached = outcome.controlToken to expiresAt
                    return outcome.controlToken
                }
                is PinOutcome.Wrong -> {
                    // Hyundai's own count wins over the app's, so a count that rose again lifts the stop.
                    attempts.record(outcome.attemptsLeft ?: ((left ?: ATTEMPTS_BEFORE_LOCK) - 1).coerceAtLeast(0))
                    previousWrong = true
                    riskAccepted = false
                }
            }
        }
    }

    /** Forgets the control token after Hyundai rejects it, so the next command asks for the PIN again. */
    suspend fun invalidate(rejected: String) = mutex.withLock {
        if (cached?.first == rejected) cached = null
    }

    private companion object {
        const val PIN = "ccapi/api/v1/user/pin"
        const val PIN_STOPPED =
            "One more wrong PIN would lock it, so the app stopped asking. Check the PIN in the Bluelink app."

        // HKC GspaApiEU.py: the server locks PIN entry after 5 wrong attempts, and remainCount counts down from 4.
        const val ATTEMPTS_BEFORE_LOCK = 5
        val MAX_LIFETIME = 10.minutes
    }
}
