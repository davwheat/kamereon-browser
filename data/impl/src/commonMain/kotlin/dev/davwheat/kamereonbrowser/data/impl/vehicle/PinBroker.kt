package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.PinRequest
import dev.davwheat.kamereonbrowser.providers.api.PinPrompter
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Inject
@SingleIn(AppScope::class)
public class PinBroker : PinPrompter {
    private val mutex = Mutex()
    private val _request = MutableStateFlow<PinRequest?>(null)
    internal val request: StateFlow<PinRequest?> = _request.asStateFlow()

    private sealed interface Answer {
        data class Pin(val pin: String) : Answer

        data object Cancel : Answer

        data object TryAgain : Answer
    }

    private var answer: CompletableDeferred<Answer>? = null

    override suspend fun requestPin(brand: Brand, attemptsLeft: Int?, previousAttemptWrong: Boolean): String? =
        mutex.withLock { (ask(PinRequest(brand, attemptsLeft, previousAttemptWrong)) as? Answer.Pin)?.pin }

    override suspend fun reportStopped(brand: Brand, attemptsLeft: Int?): Boolean = mutex.withLock {
        ask(PinRequest(brand, attemptsLeft, previousAttemptWrong = true, stopped = true)) == Answer.TryAgain
    }

    internal fun submit(pin: String) {
        answer?.complete(Answer.Pin(pin))
    }

    internal fun cancel() {
        answer?.complete(Answer.Cancel)
    }

    /** Answers a stopped request: the owner accepts that one more wrong PIN locks it. */
    internal fun tryAgain() {
        if (_request.value?.stopped == true) answer?.complete(Answer.TryAgain)
    }

    private suspend fun ask(request: PinRequest): Answer {
        val deferred = CompletableDeferred<Answer>()
        answer = deferred
        _request.value = request
        return try {
            deferred.await()
        } finally {
            answer = null
            _request.value = null
        }
    }
}
