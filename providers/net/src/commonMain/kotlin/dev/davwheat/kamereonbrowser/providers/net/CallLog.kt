package dev.davwheat.kamereonbrowser.providers.net

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.http.Url
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@OptIn(ExperimentalAtomicApi::class)
@Inject
@SingleIn(AppScope::class)
public class CallLog(
    private val redactor: Redactor,
    private val clock: Clock,
) {
    private val ids = AtomicLong(0L)
    private val _entries = MutableStateFlow<List<ApiCall>>(emptyList())
    public val entries: StateFlow<List<ApiCall>> = _entries.asStateFlow()

    public fun record(
        method: String,
        url: Url,
        status: Int?,
        durationMs: Long,
        body: String?,
        contentType: String? = null,
        failure: String? = null,
    ) {
        val call = ApiCall(
            id = ids.incrementAndFetch(),
            at = clock.now(),
            method = method,
            maskedUrl = redactor.maskUrl(url),
            host = url.host,
            status = status,
            durationMs = durationMs,
            responseBody = redactor.formatBody(body, contentType),
            failure = failure?.let(redactor::maskText),
        )
        _entries.update { (listOf(call) + it).take(MAX_ENTRIES) }
    }

    public fun clear() {
        _entries.value = emptyList()
    }

    private companion object {
        const val MAX_ENTRIES = 200
    }
}
