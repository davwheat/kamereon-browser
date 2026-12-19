package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.net.HttpResult
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.jsonApiContentTypeOnly
import dev.davwheat.kamereonbrowser.providers.net.jsonApiText
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.toApiException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal class KamereonClient(
    private val http: HttpTransport,
    private val tokens: KamereonTokenManager,
    private val bffBase: Url,
) {
    suspend fun get(endpoint: String, url: Url, replayOnUnauthorized: Boolean = true): JsonElement =
        send(endpoint, replayOnUnauthorized) {
            method = HttpMethod.Get
            url(url)
            setBody(jsonApiContentTypeOnly())
        }

    suspend fun post(endpoint: String, url: Url, body: JsonObject): JsonElement =
        send(endpoint, replayOnUnauthorized = true) {
            method = HttpMethod.Post
            url(url)
            setBody(jsonApiText(body.toString()))
        }

    private suspend fun send(
        endpoint: String,
        replayOnUnauthorized: Boolean,
        configure: HttpRequestBuilder.() -> Unit,
    ): JsonElement {
        val token = tokens.accessToken()
        var result = execute(endpoint, authorized(token).apply(configure))
        if (result.code == 401 && replayOnUnauthorized) {
            val fresh = tokens.refreshAfterUnauthorized(token)
            result = execute(endpoint, authorized(fresh).apply(configure).apply { header("X-Token-Retry", "true") })
        }
        if (!result.isSuccessful) throw result.toApiException(endpoint)
        return result.jsonOrThrow(endpoint)
    }

    private fun authorized(accessToken: String): HttpRequestBuilder =
        HttpRequestBuilder().apply {
            header("Authorization", "Bearer $accessToken")
            header("Accept", "*/*")
        }

    private suspend fun execute(endpoint: String, request: HttpRequestBuilder): HttpResult {
        if (request.url.buildString().startsWith(bffBase.toString())) request.header("isNewKMREnvironment", "TRUE")
        return try {
            http.fetch(request)
        } catch (e: IOException) {
            throw e.toApiException(endpoint)
        }
    }
}
