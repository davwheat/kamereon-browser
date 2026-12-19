package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class StoredSessionsTest {
    @Test
    fun `the single-account shape decodes as one session`() {
        val sessions = decodeStoredSessions("""{"brand":"NISSAN","refreshToken":"rt","userId":"u"}""")

        assertEquals(listOf(Brand.NISSAN), sessions.map { it.brand })
        assertEquals(mapOf("refreshToken" to "rt", "userId" to "u"), sessions.single().values)
    }

    @Test
    fun `several sessions round-trip in maker order`() {
        val sessions = listOf(
            StoredSession(Brand.HYUNDAI, mapOf("refreshToken" to "h")),
            StoredSession(Brand.NISSAN, mapOf("refreshToken" to "n")),
        )

        val decoded = decodeStoredSessions(encodeStoredSessions(sessions))

        assertEquals(listOf(Brand.NISSAN, Brand.HYUNDAI), decoded.map { it.brand })
        assertEquals("h", decoded.last()["refreshToken"])
    }

    @Test
    fun `a session for an unknown brand is left out and the others still decode`() {
        val decoded = decodeStoredSessions("""{"sessions":[{"brand":"KIA","token":"k"},{"brand":"RENAULT","gigyaLoginToken":"t"}]}""")

        assertEquals(listOf(Brand.RENAULT), decoded.map { it.brand })
    }

    @Test
    fun `a value that isn't stored sessions throws`() {
        assertFailsWith<IllegalArgumentException> { decodeStoredSessions("""["NISSAN"]""") }
        assertFailsWith<IllegalArgumentException> { decodeStoredSessions("""{"sessions":"NISSAN"}""") }
    }
}
