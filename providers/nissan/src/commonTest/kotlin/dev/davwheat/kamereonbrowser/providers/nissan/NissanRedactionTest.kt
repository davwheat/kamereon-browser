package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.net.Redactor
import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals

internal class NissanRedactionTest {
    private val redactor = Redactor(setOf(NissanRedaction))

    @Test
    fun `masks the VIN and user ID in URLs but keeps the last four VIN characters`() {
        val url = Url("https://host/bff-web/v1/users/0c2d5e8f-7a13/vehicle")
        assertEquals("/bff-web/v1/users/[redacted]/vehicle", redactor.maskUrl(url))

        val battery = Url("https://host/bff-web/v3/cars/VNVHTBEV3S0410271/battery-status?canGen=C1A_HS%20EVO")
        assertEquals("/bff-web/v3/cars/*************0271/battery-status?canGen=C1A_HS EVO", redactor.maskUrl(battery))

        assertEquals("/user-adapter/v1/users/current", redactor.maskUrl(Url("https://host/user-adapter/v1/users/current")))
    }

    @Test
    fun `masks secrets in query parameters`() {
        val url = Url("https://host/oauth2/authorize?sessionDataKey=abc&client_id=xyz")
        assertEquals("/oauth2/authorize?sessionDataKey=[redacted]&client_id=xyz", redactor.maskUrl(url))
    }
}
