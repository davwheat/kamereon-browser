package dev.davwheat.kamereonbrowser.data.impl.net

import javax.inject.Inject
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl

internal class Redactor @Inject constructor() {
    private val prettyJson = Json { prettyPrint = true }

    fun maskUrl(url: HttpUrl): String {
        val segments = url.pathSegments.mapIndexed { index, segment ->
            val previous = url.pathSegments.getOrNull(index - 1)
            if (previous == "users" && segment !in PUBLIC_USER_SEGMENTS) REDACTED else maskText(segment)
        }
        val query = (0 until url.querySize).joinToString("&") { index ->
            val name = url.queryParameterName(index)
            val value = url.queryParameterValue(index).orEmpty()
            "$name=${if (name.lowercase() in SECRET_QUERY_PARAMETERS) REDACTED else maskText(value)}"
        }
        val path = "/" + segments.joinToString("/")
        return if (query.isEmpty()) path else "$path?$query"
    }

    fun maskText(text: String): String =
        EMAIL.replace(VIN.replace(text) { maskVin(it.value) }) { REDACTED }

    fun formatBody(body: String?, contentType: String?): String? {
        if (body.isNullOrEmpty()) return null
        if (looksLikeHtml(body, contentType)) return "<html page, ${body.toByteArray().size} bytes>"
        val formatted = try {
            prettyJson.encodeToString(JsonElement.serializer(), redact(Json.parseToJsonElement(body)))
        } catch (_: SerializationException) {
            maskText(body)
        } catch (_: IllegalArgumentException) {
            maskText(body)
        }
        return if (formatted.length > MAX_BODY_CHARS) {
            formatted.take(MAX_BODY_CHARS) + "\n… truncated, ${formatted.length} characters in total"
        } else {
            formatted
        }
    }

    fun redact(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.mapValues { (key, value) ->
                if (key.lowercase() in SECRET_KEYS && value !is JsonNull) JsonPrimitive(REDACTED) else redact(value)
            },
        )
        is JsonArray -> JsonArray(element.map(::redact))
        is JsonPrimitive -> if (element.isString) JsonPrimitive(maskText(element.content)) else element
    }

    private fun looksLikeHtml(body: String, contentType: String?): Boolean {
        if (contentType?.contains("html", ignoreCase = true) == true) return true
        val start = body.trimStart().take(15).lowercase()
        return start.startsWith("<!doctype html") || start.startsWith("<html")
    }

    private fun maskVin(vin: String): String =
        if (vin.any(Char::isDigit) && vin.any(Char::isLetter)) "*".repeat(vin.length - 4) + vin.takeLast(4) else vin

    companion object {
        const val REDACTED = "[redacted]"
        const val MAX_BODY_CHARS = 20_000

        private val VIN = Regex("(?<![A-Za-z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Za-z0-9])")
        private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val PUBLIC_USER_SEGMENTS = setOf("current", "garage")
        private val SECRET_QUERY_PARAMETERS = setOf("code", "sessiondatakey", "token", "id_token", "access_token", "refresh_token")
        private val SECRET_KEYS = setOf(
            "access_token", "refresh_token", "id_token", "accesstoken", "refreshtoken", "idtoken",
            "userid", "user_id", "customerid", "uuid", "email", "username", "firstname", "lastname",
            "mobilenumber", "registrationnumber", "sessiondatakey",
        )
    }
}
