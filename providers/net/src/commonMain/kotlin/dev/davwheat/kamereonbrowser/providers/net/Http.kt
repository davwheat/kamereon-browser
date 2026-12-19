package dev.davwheat.kamereonbrowser.providers.net

import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.SendCountExceedException
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.URLDecodeException
import io.ktor.http.URLParserException
import io.ktor.http.Url
import io.ktor.http.charset
import io.ktor.http.content.OutgoingContent
import io.ktor.util.AttributeKey
import io.ktor.utils.io.charsets.Charset
import io.ktor.utils.io.charsets.Charsets
import io.ktor.utils.io.charsets.decode
import kotlin.time.TimeSource
import kotlinx.io.Buffer
import kotlinx.io.IOException

public class HttpResult(
    public val code: Int,
    public val url: Url,
    public val headers: Headers,
    public val body: String,
) {
    public val isSuccessful: Boolean
        get() = code in 200..299

    public val isRedirect: Boolean
        get() = code in 300..399 && headers[HttpHeaders.Location] != null
}

/** Marks a request whose response must stay out of the call log, such as the credentials post. */
public val SensitiveRequest = AttributeKey<Unit>("SensitiveRequest")

public fun kamereonHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    install(OkHttpWireFormat)
}

private val ImplicitAccept = AttributeKey<Unit>("ImplicitAccept")

// The servers have only seen OkHttp's requests: no `Accept` unless the request sets one, and OkHttp's User-Agent.
private val OkHttpWireFormat = createClientPlugin("OkHttpWireFormat") {
    onRequest { request, _ ->
        if (request.headers[HttpHeaders.Accept] == null) request.attributes.put(ImplicitAccept, Unit)
        if (request.headers[HttpHeaders.UserAgent] == null) request.headers[HttpHeaders.UserAgent] = platformUserAgent
    }
    on(SendingRequest) { request, _ ->
        if (ImplicitAccept in request.attributes) request.headers.remove(HttpHeaders.Accept)
    }
}

/** Sends requests and records each one in the [CallLog]. */
@Inject
public class HttpTransport(private val client: HttpClient, private val log: CallLog) {
    /** Throws [IOException] when the request can't be completed. */
    public suspend fun fetch(request: HttpRequestBuilder): HttpResult {
        val method = request.method.value
        val url = request.url.build()
        val started = TimeSource.Monotonic.markNow()
        try {
            val response = client.request(request)
            val bytes = response.bodyAsBytes()
            val charset = response.charset() ?: Charsets.UTF_8
            val body = bytes.decode(charset)
            val logged = when {
                SensitiveRequest in request.attributes -> null
                bytes.size > MAX_PEEK_BYTES -> bytes.decode(charset, MAX_PEEK_BYTES)
                else -> body
            }
            log.record(
                method = method,
                url = url,
                status = response.status.value,
                durationMs = started.elapsedNow().inWholeMilliseconds,
                body = logged,
                contentType = response.headers[HttpHeaders.ContentType],
            )
            return HttpResult(response.status.value, response.call.request.url, response.headers, body)
        } catch (e: SendCountExceedException) {
            throw recordFailure(method, url, started, IOException(e.message, e))
        } catch (e: URLDecodeException) {
            // A redirect to a location that Ktor can't parse. OkHttp failed such calls with an IOException, or followed them.
            throw recordFailure(method, url, started, IOException(e.message, e))
        } catch (e: URLParserException) {
            throw recordFailure(method, url, started, IOException(e.message, e))
        } catch (e: IOException) {
            throw recordFailure(method, url, started, e)
        }
    }

    /**
     * Runs [block] with a client that doesn't follow redirects and keeps cookies only for this sign-in attempt.
     */
    public suspend fun <T> withSignInClient(block: suspend (HttpTransport) -> T): T {
        val signInClient = client.config {
            followRedirects = false
            install(HttpCookies) { storage = AcceptAllCookiesStorage() }
        }
        return try {
            block(HttpTransport(signInClient, log))
        } finally {
            signInClient.close()
        }
    }

    private fun recordFailure(method: String, url: Url, started: TimeSource.Monotonic.ValueTimeMark, e: IOException): IOException {
        log.record(method, url, null, started.elapsedNow().inWholeMilliseconds, null, failure = networkFailureMessage(e))
        return e
    }

    private companion object {
        const val MAX_PEEK_BYTES = 1_000_000
    }
}

private fun ByteArray.decode(charset: Charset, length: Int = size): String =
    if (charset == Charsets.UTF_8) {
        decodeToString(0, length)
    } else {
        charset.newDecoder().decode(Buffer().apply { write(this@decode, 0, length) })
    }

internal const val JSON_API = "application/vnd.api+json"

private val JSON_API_TYPE = ContentType.parse(JSON_API)

// OkHttp added `charset=utf-8` to bodies built from text but not to those built from bytes, and the servers saw both.
private val JSON_API_UTF8_TYPE = JSON_API_TYPE.withParameter("charset", "utf-8")

private val FORM_TYPE = ContentType.Application.FormUrlEncoded

/** A JSON:API body sent as text, with `; charset=utf-8` in its content type. */
public fun jsonApiText(json: String): OutgoingContent = BytesContent(json.encodeToByteArray(), JSON_API_UTF8_TYPE)

/** An empty JSON:API body, without a charset in its content type. */
public fun emptyJsonApi(): OutgoingContent = BytesContent(ByteArray(0), JSON_API_TYPE)

/** No body, but a JSON:API `Content-Type` header, as the Kamereon GET requests always had. */
public fun jsonApiContentTypeOnly(): OutgoingContent = ContentTypeOnly(JSON_API_TYPE)

/** No body, but a JSON `Content-Type` header, as the Renault gateway's clients send on reads. */
public fun jsonContentTypeOnly(): OutgoingContent = ContentTypeOnly(ContentType.Application.Json)

/** A JSON body sent byte for byte as [json], as a request signature over the body needs. */
public fun jsonBody(json: String): OutgoingContent = BytesContent(json.encodeToByteArray(), ContentType.Application.Json)

public fun formBody(fields: List<Pair<String, String>>): OutgoingContent =
    BytesContent(formUrlEncode(fields).encodeToByteArray(), FORM_TYPE)

private class BytesContent(private val bytes: ByteArray, override val contentType: ContentType) :
    OutgoingContent.ByteArrayContent() {
    override val contentLength: Long
        get() = bytes.size.toLong()

    override fun bytes(): ByteArray = bytes
}

private class ContentTypeOnly(override val contentType: ContentType) : OutgoingContent.NoContent()
