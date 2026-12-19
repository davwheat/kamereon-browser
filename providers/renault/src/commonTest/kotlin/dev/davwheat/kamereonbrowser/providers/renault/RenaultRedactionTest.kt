package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.providers.net.Redactor
import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class RenaultRedactionTest {
    private val redactor = Redactor(setOf(RenaultRedaction))

    @Test
    fun `masks the Renault person and account IDs and the VIN in gateway URLs`() {
        val url = Url("https://host/commerce/v1/accounts/acc-123/kamereon/kca/car-adapter/v2/cars/VF1AAAAA555000001/battery-status?country=FR")
        assertEquals(
            "/commerce/v1/accounts/[redacted]/kamereon/kca/car-adapter/v2/cars/*************0001/battery-status?country=FR",
            redactor.maskUrl(url),
        )
        assertEquals("/commerce/v1/persons/[redacted]", redactor.maskUrl(Url("https://host/commerce/v1/persons/person-9")))
    }

    @Test
    fun `masks Gigya tokens and the code in Gigya URLs but keeps the public API key`() {
        val url = Url(
            "https://host/accounts.tfa.email.completeVerification?APIKey=public-key&gigyaAssertion=ga&phvToken=pt&code=123456" +
                "&regToken=rt&providerAssertion=pa&login_token=lt&emailID=e1",
        )
        val masked = redactor.maskUrl(url)
        listOf("ga", "pt", "123456", "rt", "pa", "lt", "e1").forEach { assertFalse(masked.contains("=$it"), "$it leaked") }
        assertTrue(masked.contains("APIKey=public-key"))
    }

    @Test
    fun `redacts Gigya sessions and Renault person data in bodies`() {
        val body = """{"statusCode":200,"sessionInfo":{"cookieValue":"cookie-secret"},"id_token":"eyJhbGciOi.eyJleHAi.sig",
            |"regToken":"reg-secret","gigyaAssertion":"assert-secret","phvToken":"phv-secret","providerAssertion":"prov-secret",
            |"UID":"uid-secret","UIDSignature":"sig-secret","profile":{"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com"},
            |"data":{"personId":"person-secret"},"accounts":[{"accountId":"acc-secret","accountType":"MYRENAULT"}],
            |"emails":[{"emailValue":"ada@example.com","obfuscated":"a**@e******.com"}],"phones":[{"phoneValue":"+440000000000"}],
            |"note":"token eyJabc.eyJdef.ghi in text"}""".trimMargin()

        val formatted = redactor.formatBody(body, "application/json")!!

        listOf(
            "cookie-secret", "eyJhbGciOi", "reg-secret", "assert-secret", "phv-secret", "prov-secret", "uid-secret", "sig-secret",
            "Ada", "Lovelace", "ada@example.com", "person-secret", "acc-secret", "+440000000000", "eyJabc",
        ).forEach { assertFalse(formatted.contains(it), "$it leaked") }
        assertTrue(formatted.contains("MYRENAULT"))
    }

    @Test
    fun `redacts the addresses birth dates phones and other personal fields of a Gigya profile and a person record`() {
        val body = """{"profile":{"firstName":"Ada","lastName":"Lovelace","nickname":"ada-nick","birthDay":10,"birthMonth":12,
            |"birthYear":1815,"age":211,"gender":"f","address":"12 Example Street","city":"Exampleton","zip":"EX1 2MP",
            |"phones":[{"type":"mobile","number":"+440000000001"}],"photoURL":"https://example.com/ada.jpg"},
            |"data":{"civility":"MRS","birthDate":"1815-12-10","mobilePhone":"+440000000002","landlinePhone":"+440000000003",
            |"addresses":[{"addressLine1":"Flat 1","addressLine2":"Example House","postalCode":"EX3 4MP","country":"GB"}]},
            |"vehicle":{"name":"ZOE","state":"ok"}}""".trimMargin()

        val formatted = redactor.formatBody(body, "application/json")!!

        listOf(
            "Ada", "Lovelace", "ada-nick", "1815", "211", "\"f\"", "12 Example Street", "Exampleton", "EX1 2MP", "+440000000001",
            "ada.jpg", "MRS", "+440000000002", "+440000000003", "Flat 1", "Example House", "EX3 4MP",
        ).forEach { assertFalse(formatted.contains(it), "$it leaked") }
        assertTrue(formatted.contains("ZOE"))
    }
}
