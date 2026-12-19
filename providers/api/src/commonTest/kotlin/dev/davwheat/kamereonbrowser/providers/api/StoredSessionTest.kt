package dev.davwheat.kamereonbrowser.providers.api

import dev.davwheat.kamereonbrowser.data.model.Brand
import kotlin.test.Test
import kotlin.test.assertEquals

internal class StoredSessionTest {
    @Test
    fun `a session stored by the Nissan-only version still decodes`() {
        val old = """{"brand":"NISSAN","refreshToken":"rt-1","userId":"user-1"}"""

        val stored = decodeStoredSession(old)

        assertEquals(Brand.NISSAN, stored.brand)
        assertEquals("rt-1", stored["refreshToken"])
        assertEquals("user-1", stored["userId"])
        assertEquals(old, encodeStoredSession(stored))
        assertEquals(Brand.DEMO, decodeStoredSession("""{"brand":"DEMO"}""").brand)
    }
}
