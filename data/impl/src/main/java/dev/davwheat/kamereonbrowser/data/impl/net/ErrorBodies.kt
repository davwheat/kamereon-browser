package dev.davwheat.kamereonbrowser.data.impl.net

import dev.davwheat.kamereonbrowser.data.model.ApiError
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal fun parseJsonOrNull(body: String): JsonElement? =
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

/** Kamereon errors come as JSON:API `errors`, Spring error objects, or OAuth `error` fields. */
internal fun errorMessage(body: String, status: Int): String {
    val root = parseJsonOrNull(body) as? JsonObject
    val firstError = root?.array("errors")?.firstOrNull() as? JsonObject
    return firstError?.string("detail")
        ?: firstError?.string("title")
        ?: root?.string("error_description")
        ?: root?.string("message")
        ?: root?.string("error")
        ?: "The server answered HTTP $status"
}

internal fun HttpResult.toApiException(endpoint: String): ApiException =
    ApiException(ApiError(endpoint, code, errorMessage(body, code)))

internal fun IOException.toApiException(endpoint: String): ApiException =
    ApiException(ApiError(endpoint, null, "Network error: ${message ?: javaClass.simpleName}"), this)

internal fun HttpResult.jsonOrThrow(endpoint: String): JsonElement {
    if (body.isBlank()) return JsonObject(emptyMap())
    return parseJsonOrNull(body)
        ?: throw ApiException(ApiError(endpoint, code, "The response isn't valid JSON (${body.length} characters)"))
}
