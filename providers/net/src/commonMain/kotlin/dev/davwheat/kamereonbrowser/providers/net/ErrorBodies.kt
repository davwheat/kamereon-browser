package dev.davwheat.kamereonbrowser.providers.net

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

public fun parseJsonOrNull(body: String): JsonElement? =
    if (body.isBlank()) {
        null
    } else {
        try {
            Json.parseToJsonElement(body)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

/**
 * Kamereon errors come as JSON:API `errors`, Spring error objects, or OAuth `error` fields. The Renault gateway puts
 * `errorCode` and `errorMessage` in each item of `errors`.
 */
public fun errorMessage(body: String, status: Int): String {
    val root = parseJsonOrNull(body) as? JsonObject
    val firstError = root?.array("errors")?.firstOrNull() as? JsonObject
    return firstError?.string("detail")
        ?: firstError?.string("title")
        ?: firstError?.let { listOfNotNull(it.string("errorCode"), it.string("errorMessage")).joinToString(": ").ifEmpty { null } }
        ?: root?.string("error_description")
        ?: root?.string("message")
        ?: root?.string("error")
        ?: "The server answered HTTP $status"
}

public fun HttpResult.toApiException(endpoint: String): ApiException =
    ApiException(ApiError(endpoint, code, errorMessage(body, code)))

public fun IOException.toApiException(endpoint: String): ApiException =
    ApiException(ApiError(endpoint, null, "Network error: ${networkFailureMessage(this)}"), this)

public fun HttpResult.jsonOrThrow(endpoint: String): JsonElement {
    if (body.isBlank()) return JsonObject(emptyMap())
    return parseJsonOrNull(body)
        ?: throw ApiException(ApiError(endpoint, code, "The response isn't valid JSON (${body.length} characters)"))
}

/** The `errorCode` of the first JSON:API error, as the Renault gateway sends it. */
public fun errorCode(body: String): String? {
    val root = parseJsonOrNull(body) as? JsonObject
    return (root?.array("errors")?.firstOrNull() as? JsonObject)?.string("errorCode")
}
