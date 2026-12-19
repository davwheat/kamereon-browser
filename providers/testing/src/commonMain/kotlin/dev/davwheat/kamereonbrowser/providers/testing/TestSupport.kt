package dev.davwheat.kamereonbrowser.providers.testing

import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.Redactor
import dev.davwheat.kamereonbrowser.providers.net.kamereonHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headers
import io.ktor.http.headersOf
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.test.TestScope

public val BASE_INSTANT: Instant = Instant.parse("2026-12-19T09:00:00Z")

public class MutableClock(var now: Instant = BASE_INSTANT) : Clock {
    override fun now(): Instant = now
}

/** Follows the test scheduler, so `delay` in demo code moves the clock too. */
public fun TestScope.virtualClock(): Clock = object : Clock {
    override fun now(): Instant = BASE_INSTANT + testScheduler.currentTime.milliseconds
}

/** A request as the engine received it, with the body's `Content-Type` among the headers. */
public class RecordedRequest(val method: String, val url: Url, val headers: Headers, val body: String)

public class MockResponse(val code: Int, val headers: List<Pair<String, String>>, val body: String) {
    fun newBuilder() = Builder(code, headers.toMutableList(), body)

    class Builder(private val code: Int, private val headers: MutableList<Pair<String, String>>, private val body: String) {
        fun addHeader(name: String, value: String) = apply { headers += name to value }

        fun build() = MockResponse(code, headers, body)
    }
}

public fun json(body: String, code: Int = 200) =
    MockResponse(code, listOf("Content-Type" to "application/vnd.api+json"), body)

public fun html(body: String, code: Int = 200) = MockResponse(code, listOf("Content-Type" to "text/html"), body)

public fun redirect(location: String) = MockResponse(302, listOf("Location" to location), "")

/** Answers every request through [route], records it, and answers `404` when [route] has nothing. */
@OptIn(ExperimentalAtomicApi::class)
public class RoutingDispatcher(private val route: suspend (RecordedRequest) -> MockResponse?) {
    private val recorded = AtomicReference(emptyList<RecordedRequest>())

    val requests: List<RecordedRequest>
        get() = recorded.load()

    val engine = MockEngine { data ->
        val request = RecordedRequest(
            method = data.method.value,
            url = data.url,
            headers = headers {
                appendAll(data.headers)
                data.body.contentType?.let { append(HttpHeaders.ContentType, it.toString()) }
            },
            body = (data.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty(),
        )
        while (true) {
            val current = recorded.load()
            if (recorded.compareAndSet(current, current + request)) break
        }
        val response = route(request) ?: json("""{"error":"no route for ${request.url.encodedPath}"}""", 404)
        respond(
            content = response.body,
            status = HttpStatusCode.fromValue(response.code),
            headers = headersOf(*response.headers.groupBy({ it.first }, { it.second }).map { it.key to it.value }.toTypedArray()),
        )
    }

    fun count(path: String) = requests.count { it.url.encodedPath == path }
}

/** Stands in for MockWebServer: one host, with each service under its own path. */
public class MockServer(val dispatcher: RoutingDispatcher) {
    fun url(path: String) = Url("https://kamereon.test$path")
}

public fun testHttpClient(server: MockServer, log: CallLog = CallLog(Redactor(emptySet()), MutableClock())): HttpTransport =
    HttpTransport(kamereonHttpClient(server.dispatcher.engine), log)
