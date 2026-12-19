package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.providers.net.Redactor
import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class HyundaiRedactionTest {
    private val redactor = Redactor(setOf(HyundaiRedaction))

    @Test
    fun `Hyundai vehicle IDs codes and PIN tokens never reach the log`() {
        val vehicleId = "11111111-2222-4333-8444-555555555555"
        assertEquals(
            "/api/v1/spa/vehicles/[redacted]/ccs2/carstatus/latest",
            redactor.maskUrl(Url("https://host/api/v1/spa/vehicles/$vehicleId/ccs2/carstatus/latest")),
        )
        assertEquals(
            "/api/v1/spa/notifications/[redacted]/records",
            redactor.maskUrl(Url("https://host/api/v1/spa/notifications/$vehicleId/records")),
        )
        assertEquals("/auth/v1/token?code=[redacted]", redactor.maskUrl(Url("https://host/auth/v1/token?code=abc123")))
        assertEquals("/api/v1/user/pin?token=[redacted]", redactor.maskUrl(Url("https://host/api/v1/user/pin?token=")))

        val body = """{"accessToken":"a-1","refreshToken":"r-1","nonCcsToken":"n-1","nonCcsRefreshToken":"nr-1",
            "exchangeableAccessToken":"e-1","exchangeableRefreshToken":"er-1","idToken":"i-1","ccsAccessToken":"c-1",
            "controlToken":"ct-1","pin":"1234","deviceId":"d-1","vehicleId":"v-1","encryptedPassword":"ep-1",
            "stamp":"s-1","X-Fingerprint":"f-1","vin":"KMHKR81CPNU000001","email":"owner@example.com","msgId":"m-1"}"""
        val formatted = redactor.formatBody(body, "application/json")!!
        listOf("a-1", "r-1", "n-1", "nr-1", "e-1", "er-1", "i-1", "c-1", "ct-1", "1234", "d-1", "v-1", "ep-1", "s-1", "f-1",
            "KMHKR81CPNU000001", "owner@example.com").forEach { assertFalse(formatted.contains("\"$it\""), "$it leaked") }
        assertTrue(formatted.contains("m-1"))
        assertTrue(formatted.contains("0001"))
    }
}
