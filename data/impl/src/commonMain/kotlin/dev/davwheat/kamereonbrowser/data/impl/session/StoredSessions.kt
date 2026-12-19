package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.api.decodeStoredSession
import dev.davwheat.kamereonbrowser.providers.api.encodeStoredSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

private const val SESSIONS_KEY = "sessions"

// Versions with one account stored one flat object with a `brand` field, so that shape still decodes as one session.

/**
 * Throws `SerializationException` or `IllegalArgumentException` when [json] holds no stored sessions. A session that
 * this version can't read, such as one for a brand that it doesn't know, is left out, so the others still restore.
 */
internal fun decodeStoredSessions(json: String): List<StoredSession> {
    val root = Json.parseToJsonElement(json) as? JsonObject
        ?: throw IllegalArgumentException("Stored sessions are a JSON object")
    val sessions = root[SESSIONS_KEY] ?: return listOf(decodeStoredSession(json))
    val entries = sessions as? JsonArray ?: throw IllegalArgumentException("Stored sessions are a list")
    return entries
        .mapNotNull { entry ->
            try {
                decodeStoredSession(entry.toString())
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        .associateBy { it.brand }
        .values
        .sortedBy { it.brand.ordinal }
}

internal fun encodeStoredSessions(sessions: List<StoredSession>): String =
    JsonObject(mapOf(SESSIONS_KEY to JsonArray(sessions.map { Json.parseToJsonElement(encodeStoredSession(it)) }))).toString()
