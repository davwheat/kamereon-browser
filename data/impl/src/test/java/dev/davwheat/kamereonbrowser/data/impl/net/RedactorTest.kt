package dev.davwheat.kamereonbrowser.data.impl.net

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorTest {
    private val redactor = Redactor()

    @Test
    fun `masks the VIN and user ID in URLs but keeps the last four VIN characters`() {
        val url = "https://host/bff-web/v1/users/0c2d5e8f-7a13/vehicle".toHttpUrl()
        assertEquals("/bff-web/v1/users/[redacted]/vehicle", redactor.maskUrl(url))

        val battery = "https://host/bff-web/v3/cars/VNVHTBEV3S0410271/battery-status?canGen=C1A_HS%20EVO".toHttpUrl()
        assertEquals("/bff-web/v3/cars/*************0271/battery-status?canGen=C1A_HS EVO", redactor.maskUrl(battery))

        assertEquals("/user-adapter/v1/users/current", redactor.maskUrl("https://host/user-adapter/v1/users/current".toHttpUrl()))
    }

    @Test
    fun `masks secrets in query parameters`() {
        val url = "https://host/oauth2/authorize?sessionDataKey=abc&client_id=xyz".toHttpUrl()
        assertEquals("/oauth2/authorize?sessionDataKey=[redacted]&client_id=xyz", redactor.maskUrl(url))
    }

    @Test
    fun `redacts tokens, IDs, emails, and VINs in JSON bodies and keeps coordinates`() {
        val body = """{"access_token":"eyJhbGciOi.secret","refresh_token":"rt","id_token":"id-token-value","expires_in":3600,
            |"userId":"u-1","data":{"id":"SJNFAAZE2U7124590","attributes":{"gpsLatitude":53.4808,"gpsLongitude":-2.2426,
            |"note":"owner@example.com drives SJNFAAZE2U7124590"}}}""".trimMargin()

        val formatted = redactor.formatBody(body, "application/json")!!

        listOf("eyJhbGciOi", "\"rt\"", "id-token-value", "u-1", "owner@example.com", "SJNFAAZE2U7124590")
            .forEach { assertFalse("$it leaked", formatted.contains(it)) }
        assertTrue(formatted.contains("*************4590"))
        assertTrue(formatted.contains("53.4808"))
        assertTrue(formatted.contains("3600"))
        assertTrue("pretty-printed", formatted.contains("\n    "))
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
