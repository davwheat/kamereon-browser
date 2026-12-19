package dev.davwheat.kamereonbrowser.data.impl.net

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import java.io.IOException
import java.time.Clock
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

@Singleton
internal class CallLog @Inject constructor(
    private val redactor: Redactor,
    private val clock: Clock,
) {
    private val ids = AtomicLong()
    private val _entries = MutableStateFlow<List<ApiCall>>(emptyList())
    val entries: StateFlow<List<ApiCall>> = _entries.asStateFlow()

    fun record(
        method: String,
        url: HttpUrl,
        status: Int?,
        durationMs: Long,
        body: String?,
        contentType: String? = null,
        failure: String? = null,
    ) {
        val call = ApiCall(
            id = ids.incrementAndGet(),
            at = clock.instant(),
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

    fun clear() {
        _entries.value = emptyList()
    }

    private companion object {
        const val MAX_ENTRIES = 200
    }
}

internal class CallLogInterceptor @Inject constructor(private val log: CallLog) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.nanoTime()
        fun elapsedMs() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)

        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            log.record(request.method, request.url, null, elapsedMs(), null, failure = e.message ?: e.javaClass.simpleName)
            throw e
        }
        val body = if (request.tag(SensitiveRequest::class.java) != null) {
            null
        } else {
            response.peekBody(MAX_PEEK_BYTES).string()
        }
        log.record(request.method, request.url, response.code, elapsedMs(), body, response.header("Content-Type"))
        return response
    }

    private companion object {
        const val MAX_PEEK_BYTES = 1_000_000L
    }
}
