package dev.davwheat.kamereonbrowser.providers.net

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class RedactorTest {
    private val redactor = Redactor(emptySet())

    @Test
    fun `redacts tokens and IDs and emails and VINs in JSON bodies but keeps coordinates`() {
        val body = """{"access_token":"eyJhbGciOi.secret","refresh_token":"rt","id_token":"id-token-value","expires_in":3600,
            |"userId":"u-1","data":{"id":"SJNFAAZE2U7124590","attributes":{"gpsLatitude":53.4808,"gpsLongitude":-2.2426,
            |"note":"owner@example.com drives SJNFAAZE2U7124590"}}}""".trimMargin()

        val formatted = redactor.formatBody(body, "application/json")!!

        listOf("eyJhbGciOi", "\"rt\"", "id-token-value", "u-1", "owner@example.com", "SJNFAAZE2U7124590")
            .forEach { assertFalse(formatted.contains(it), "$it leaked") }
        assertTrue(formatted.contains("*************4590"))
        assertTrue(formatted.contains("53.4808"))
        assertTrue(formatted.contains("3600"))
        assertTrue(formatted.contains("\n    "), "pretty-printed")
    }

    @Test
    fun `keeps the error code of a failed call`() {
        val body = """{"errors":[{"status":"Not Found","code":"404","detail":"No action(s) found for this vin"}]}"""

        val formatted = redactor.formatBody(body, "application/json")!!

        assertTrue(formatted.contains("\"404\""))
    }

    @Test
    fun `stores only a marker for HTML pages`() {
        val page = "<!DOCTYPE html><html><input name=\"code\"value=\"secret\"/></html>"
        assertEquals("<html page, ${page.length} bytes>", redactor.formatBody(page, "text/html;charset=UTF-8"))
        assertEquals("<html page, ${page.length} bytes>", redactor.formatBody(page, null))
    }

    @Test
    fun `truncates long bodies`() {
        val long = "x".repeat(50_000)
        val formatted = redactor.formatBody(long, "text/plain")!!
        assertTrue(formatted.length < 20_100)
        assertTrue(formatted.contains("truncated"))
    }

    @Test
    fun `leaves non-VIN identifiers alone`() {
        assertEquals("action 3f1c9e52-7d4b-4a8e", redactor.maskText("action 3f1c9e52-7d4b-4a8e"))
        assertEquals("ABCDEFGHJKLMNPRST", redactor.maskText("ABCDEFGHJKLMNPRST"))
    }
}
