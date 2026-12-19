package dev.davwheat.kamereonbrowser.providers.api

import dev.davwheat.kamereonbrowser.data.model.Brand
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * What a brand's backend needs to restore its session, as named strings. Each backend chooses its own names, so a
 * new brand needs no change here. Never a password.
 */
public class StoredSession(
    public val brand: Brand,
    public val values: Map<String, String> = emptyMap(),
) {
    public operator fun get(name: String): String? = values[name]
}

private const val BRAND_KEY = "brand"

// One flat JSON object of strings. Sessions stored before Renault support, `{"brand":"NISSAN","refreshToken":…,"userId":…}`,
// have the same shape, so they still decode.

/** Throws `SerializationException` or `IllegalArgumentException` when [json] isn't a stored session. */
public fun decodeStoredSession(json: String): StoredSession {
    val root = Json.parseToJsonElement(json) as? JsonObject
        ?: throw IllegalArgumentException("A stored session is a JSON object")
    val brand = (root[BRAND_KEY] as? JsonPrimitive)?.contentOrNull
        ?: throw IllegalArgumentException("A stored session has a brand")
    val values = root
        .filterKeys { it != BRAND_KEY }
        .mapNotNull { (name, value) -> (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { name to it } }
        .toMap()
    return StoredSession(Brand.valueOf(brand), values)
}

public fun encodeStoredSession(session: StoredSession): String {
    val fields = session.values.filterKeys { it != BRAND_KEY }.mapValues { JsonPrimitive(it.value) }
    return JsonObject(mapOf(BRAND_KEY to JsonPrimitive(session.brand.name)) + fields).toString()
}
