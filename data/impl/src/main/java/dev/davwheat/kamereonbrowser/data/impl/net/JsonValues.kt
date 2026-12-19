package dev.davwheat.kamereonbrowser.data.impl.net

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

internal fun JsonObject.string(key: String): String? = primitive(key)?.contentOrNull?.takeIf { it.isNotBlank() }

internal fun JsonObject.double(key: String): Double? =
    primitive(key)?.contentOrNull?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }

internal fun JsonObject.int(key: String): Int? = double(key)?.roundToInt()

internal fun JsonObject.boolean(key: String): Boolean? =
    when (primitive(key)?.contentOrNull?.trim()?.lowercase()) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> null
    }

internal fun JsonObject.instant(key: String): Instant? = string(key)?.let(::parseIsoInstant)

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

/** The `attributes` of a JSON:API resource, or the object itself when the response isn't wrapped. */
internal fun JsonElement.attributes(): JsonObject {
    val root = this as? JsonObject ?: return JsonObject(emptyMap())
    val data = root["data"]
    if (data is JsonObject) return data.obj("attributes") ?: data
    return root
}

internal fun JsonElement.resourceId(): String? = ((this as? JsonObject)?.obj("data"))?.string("id")

internal fun parseIsoInstant(raw: String): Instant? {
    val text = raw.trim().let { if (it.length > 10 && it[10] == ' ') it.replaceRange(10, 11, "T") else it }
    return tryParse { OffsetDateTime.parse(text).toInstant() }
        ?: tryParse { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC) }
        ?: tryParse { LocalDate.parse(text).atStartOfDay().toInstant(ZoneOffset.UTC) }
}

private inline fun tryParse(parse: () -> Instant): Instant? =
    try {
        parse()
    } catch (_: DateTimeParseException) {
        null
    }
