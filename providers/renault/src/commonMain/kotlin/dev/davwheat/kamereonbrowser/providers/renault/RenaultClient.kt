package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.net.HttpResult
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.errorCode
import dev.davwheat.kamereonbrowser.providers.net.jsonApiText
import dev.davwheat.kamereonbrowser.providers.net.jsonContentTypeOnly
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.toApiException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Calls the Renault gateway and the MyRenault API with the Gigya JWT. Adds the country to every URL, and renews the
 * JWT once and replays the call on `401`.
 */
internal class RenaultClient(
    private val http: HttpTransport,
    private val hosts: RenaultHosts,
    private val tokens: GigyaTokenManager,
) {
    suspend fun get(endpoint: String, url: URLBuilder): JsonElement =
        send(endpoint, url) {
            method = HttpMethod.Get
            setBody(jsonContentTypeOnly())
        }.orThrow(endpoint)

    /** Like [get], but hands back any answer instead of throwing, for a caller that reads statuses by its own rules. */
    suspend fun getResult(endpoint: String, url: URLBuilder): HttpResult =
        send(endpoint, url) {
            method = HttpMethod.Get
            setBody(jsonContentTypeOnly())
        }

    suspend fun post(endpoint: String, url: URLBuilder, body: JsonObject): JsonElement =
        send(endpoint, url) {
            method = HttpMethod.Post
            setBody(jsonApiText(body.toString()))
        }.orThrow(endpoint)

    private suspend fun send(endpoint: String, url: URLBuilder, configure: HttpRequestBuilder.() -> Unit): HttpResult {
        val target = URLBuilder(url.build()).apply { addQueryParameter("country", RenaultGatewayDefaults.COUNTRY) }.build()
        fun request(jwt: String) = HttpRequestBuilder().apply {
            url(target)
            header("x-gigya-id_token", jwt)
            header("apikey", hosts.kamereonApiKey)
            configure()
        }
        val jwt = tokens.jwt()
        val first = execute(endpoint, request(jwt))
        if (first.code != 401) return first
        return execute(endpoint, request(tokens.renewAfterUnauthorized(jwt)))
    }

    private suspend fun execute(endpoint: String, request: HttpRequestBuilder): HttpResult = try {
        http.fetch(request)
    } catch (e: IOException) {
        throw e.toApiException(endpoint)
    }

    private fun HttpResult.orThrow(endpoint: String): JsonElement {
        if (isSuccessful) return jsonOrThrow(endpoint)
        val error = toApiException(endpoint)
        // The gateway refuses a feature that a model doesn't have with these codes, whatever the HTTP status.
        if (errorCode(body) in UNSUPPORTED_CODES) throw FeatureUnsupportedException(error.error)
        throw error
    }

    private companion object {
        val UNSUPPORTED_CODES = setOf("err.func.wired.forbidden", "err.func.403", "err.tech.501", "err.func.wired.methodNotAllowed")
    }
}
