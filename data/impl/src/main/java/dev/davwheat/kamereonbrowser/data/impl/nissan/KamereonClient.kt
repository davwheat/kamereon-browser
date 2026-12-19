package dev.davwheat.kamereonbrowser.data.impl.nissan

import dev.davwheat.kamereonbrowser.data.impl.net.HttpResult
import dev.davwheat.kamereonbrowser.data.impl.net.fetch
import dev.davwheat.kamereonbrowser.data.impl.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.data.impl.net.toApiException
import java.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal class KamereonClient(
    private val http: OkHttpClient,
    private val tokens: KamereonTokenManager,
    private val bffBase: HttpUrl,
) {
    suspend fun get(endpoint: String, url: HttpUrl, replayOnUnauthorized: Boolean = true): JsonElement =
        send(endpoint, replayOnUnauthorized) { builder -> builder.url(url).get() }

    suspend fun post(endpoint: String, url: HttpUrl, body: JsonObject): JsonElement =
        send(endpoint, replayOnUnauthorized = true) { builder ->
            builder.url(url).post(body.toString().toRequestBody(JSON_API_TYPE))
        }

    private suspend fun send(
        endpoint: String,
        replayOnUnauthorized: Boolean,
        configure: (Request.Builder) -> Request.Builder,
    ): JsonElement {
        val token = tokens.accessToken()
        var result = execute(endpoint, configure(authorized(token)).build())
        if (result.code == 401 && replayOnUnauthorized) {
            val fresh = tokens.refreshAfterUnauthorized(token)
            result = execute(endpoint, configure(authorized(fresh)).header("X-Token-Retry", "true").build())
        }
        if (!result.isSuccessful) throw result.toApiException(endpoint)
        return result.jsonOrThrow(endpoint)
    }

    private fun authorized(accessToken: String): Request.Builder =
        Request.Builder()
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", NissanClient.JSON_API)
            .header("Accept", "*/*")

    private suspend fun execute(endpoint: String, request: Request): HttpResult {
        val finalRequest = if (request.url.toString().startsWith(bffBase.toString())) {
            request.newBuilder().header("isNewKMREnvironment", "TRUE").build()
        } else {
            request
        }
        return try {
            http.fetch(finalRequest)
        } catch (e: IOException) {
            throw e.toApiException(endpoint)
        }
    }

    private companion object {
        val JSON_API_TYPE = NissanClient.JSON_API.toMediaType()
    }
}
