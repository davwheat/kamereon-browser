package dev.davwheat.kamereonbrowser.providers.net

import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.alternativeParsing
import kotlinx.datetime.format.char
import kotlinx.datetime.format.optional
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

public fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

public fun JsonObject.string(key: String): String? = primitive(key)?.contentOrNull?.takeIf { it.isNotBlank() }

public fun JsonObject.double(key: String): Double? =
    primitive(key)?.contentOrNull?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }

public fun JsonObject.int(key: String): Int? = double(key)?.roundToInt()

public fun JsonObject.boolean(key: String): Boolean? =
    when (primitive(key)?.contentOrNull?.trim()?.lowercase()) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> null
    }

public fun JsonObject.instant(key: String): Instant? = string(key)?.let(::parseIsoInstant)

public fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

public fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

/** The `attributes` of a JSON:API resource, or the object itself when the response isn't wrapped. */
public fun JsonElement.attributes(): JsonObject {
    val root = this as? JsonObject ?: return JsonObject(emptyMap())
    val data = root["data"]
    if (data is JsonObject) return data.obj("attributes") ?: data
    return root
}

public fun JsonElement.resourceId(): String? = ((this as? JsonObject)?.obj("data"))?.string("id")

/**
 * Reads an ISO 8601 date-time with an offset, a local date-time (taken as UTC), or a date (taken as the start of its
 * UTC day). Seconds and their fraction are optional, and a space can stand in for the `T`.
 */
public fun parseIsoInstant(raw: String): Instant? {
    val text = raw.trim().let { if (it.length > 10 && it[10] == ' ') it.replaceRange(10, 11, "T") else it }
    return tryParse { OFFSET_DATE_TIME.parse(text).toInstantUsingOffset() }
        ?: tryParse { LOCAL_DATE_TIME.parse(text).toInstant(TimeZone.UTC) }
        ?: tryParse { LocalDate.Formats.ISO.parse(text).atStartOfDayIn(TimeZone.UTC) }
}

private val LOCAL_DATE_TIME = LocalDateTime.Format {
    date(LocalDate.Formats.ISO)
    alternativeParsing({ char('t') }) { char('T') }
    hour()
    char(':')
    minute()
    optional {
        char(':')
        second()
        optional {
            char('.')
            secondFraction(1, 9)
        }
    }
}

private val OFFSET_DATE_TIME = DateTimeComponents.Format {
    dateTime(LOCAL_DATE_TIME)
    offset(UtcOffset.Formats.ISO)
}

private inline fun tryParse(parse: () -> Instant): Instant? =
    try {
        parse()
    } catch (_: IllegalArgumentException) {
        null
    }
