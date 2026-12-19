package dev.davwheat.kamereonbrowser.providers.net

import dev.davwheat.kamereonbrowser.providers.api.RedactionRules
import dev.zacsweers.metro.Inject
import io.ktor.http.Url
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Masks what each car group's [RedactionRules] name, and VINs, email addresses, and JWTs everywhere. */
@Inject
public class Redactor(rules: Set<RedactionRules>) {
    private val prettyJson = Json { prettyPrint = true }
    private val secretKeys = GENERIC_SECRET_KEYS + rules.flatMap { it.secretKeys }
    private val secretQueryParameters = GENERIC_SECRET_QUERY_PARAMETERS + rules.flatMap { it.secretQueryParameters }
    private val identifierPaths = rules.flatMap { it.identifierPaths }

    public fun maskUrl(url: Url): String {
        val pathSegments = url.decodedPathSegments
        val segments = pathSegments.mapIndexed { index, segment ->
            val previous = pathSegments.getOrNull(index - 1)
            val isIdentifier = identifierPaths.any { it.parent == previous && it.isIdentifier(segment) }
            if (isIdentifier) REDACTED else maskText(segment)
        }
        val query = url.decodedQuery.joinToString("&") { (name, rawValue) ->
            val value = rawValue.orEmpty()
            "$name=${if (name.lowercase() in secretQueryParameters) REDACTED else maskText(value)}"
        }
        val path = "/" + segments.joinToString("/")
        return if (query.isEmpty()) path else "$path?$query"
    }

    internal fun maskText(text: String): String =
        JWT.replace(EMAIL.replace(VIN.replace(text) { maskVin(it.value) }) { REDACTED }) { REDACTED }

    public fun formatBody(body: String?, contentType: String?): String? {
        if (body.isNullOrEmpty()) return null
        if (looksLikeHtml(body, contentType)) return "<html page, ${body.encodeToByteArray().size} bytes>"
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

    private fun redact(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.mapValues { (key, value) ->
                if (key.lowercase() in secretKeys && value !is JsonNull) JsonPrimitive(REDACTED) else redact(value)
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

    private companion object {
        const val REDACTED = "[redacted]"
        const val MAX_BODY_CHARS = 20_000

        private val VIN = Regex("(?<![A-Za-z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Za-z0-9])")
        private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val JWT = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")

        // Credential and personal-data names that any car group's servers might use. Each group's module adds its own.
        private val GENERIC_SECRET_QUERY_PARAMETERS = setOf("code", "token", "id_token", "access_token", "refresh_token", "password")
        private val GENERIC_SECRET_KEYS = setOf(
            "access_token", "refresh_token", "id_token", "accesstoken", "refreshtoken", "idtoken", "token",
            "userid", "user_id", "email", "emailaddress", "username", "firstname", "lastname", "nickname", "phonenumber",
            "password", "pin",
        )
    }
}
