package dev.davwheat.kamereonbrowser

import dev.davwheat.kamereonbrowser.data.model.Brand
import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Checks what every car group's module contributes, through the same contributions that the app graphs collect. */
internal class AppGraphContributionsTest {
    private val graph = createTestAppGraph()

    @Test
    fun `every brand but the demo has exactly one gateway`() {
        val claims = graph.accountGateways.flatMap { gateway -> gateway.brands.map { it to gateway } }

        assertEquals(Brand.entries - Brand.DEMO, claims.map { it.first }.sorted())
        assertTrue(claims.none { it.first == Brand.DEMO })
    }

    @Test
    fun `the sign-in screen offers Nissan then the three Renault group makers then Hyundai`() {
        val offered = Brand.entries.filter { brand -> graph.accountGateways.any { brand in it.brands } }

        assertEquals(listOf(Brand.NISSAN, Brand.RENAULT, Brand.DACIA, Brand.ALPINE, Brand.HYUNDAI), offered)
    }

    @Test
    fun `the demo opens without a sign-in`() = runTest {
        val demo = graph.demoBackends.create()

        assertEquals(Brand.DEMO, demo.brand)
        assertEquals(3, demo.vehicles().size)
    }

    @Test
    fun `the vehicle repository is one instance under both of its types`() {
        assertSame(graph.vehicleRepository, graph.vehicleRepositoryImpl)
    }

    @Test
    fun `backends ask for the PIN through the broker that the PIN sheet watches`() {
        assertSame(graph.pinBroker, graph.pinPrompter)
    }

    @Test
    fun `the call log redacts every car group's secrets`() {
        val keys = listOf(
            "access_token", "refresh_token", "id_token", "accesstoken", "refreshtoken", "idtoken",
            "userid", "user_id", "customerid", "uuid", "email", "username", "firstname", "lastname",
            "mobilenumber", "registrationnumber", "sessiondatakey",
            "cookievalue", "sessiontoken", "sessionsecret", "regtoken", "gigyaassertion", "phvtoken", "providerassertion",
            "login_token", "logintoken", "personid", "accountid", "uid", "uidsignature", "gmid", "ucid",
            "nickname", "emailaddress", "phonenumber", "loginid", "password", "radiocode", "phonevalue", "idpid",
            "token", "nonccstoken", "nonccsrefreshtoken", "exchangeableaccesstoken", "exchangeablerefreshtoken",
            "ccsaccesstoken", "controltoken", "pin", "deviceid", "vehicleid", "stamp", "fingerprint",
            "x-fingerprint", "encryptedpassword", "regid",
        )
        val parameters = listOf(
            "code", "sessionDataKey", "token", "id_token", "access_token", "refresh_token",
            "login_token", "regToken", "gigyaAssertion", "phvToken", "providerAssertion", "emailID", "loginID", "password",
        )
        val vehicleId = "11111111-2222-4333-8444-555555555555"
        val paths = mapOf(
            "/bff-web/v1/users/user-secret/vehicle" to "/bff-web/v1/users/[redacted]/vehicle",
            "/user-adapter/v1/users/current" to "/user-adapter/v1/users/current",
            "/commerce/v1/persons/person-secret" to "/commerce/v1/persons/[redacted]",
            "/commerce/v1/accounts/account-secret/kamereon" to "/commerce/v1/accounts/[redacted]/kamereon",
            "/api/v1/spa/vehicles/$vehicleId/ccs2" to "/api/v1/spa/vehicles/[redacted]/ccs2",
            "/api/v1/spa/notifications/$vehicleId/records" to "/api/v1/spa/notifications/[redacted]/records",
            "/api/v1/spa/vehicles/not-a-uuid/status" to "/api/v1/spa/vehicles/not-a-uuid/status",
        )
        val body = JsonObject(keys.associate { key -> key to JsonPrimitive("secret-$key") } + ("msgId" to JsonPrimitive("kept"))).toString()
        val query = parameters.joinToString("&") { "$it=secret-$it" } + "&APIKey=public-key"

        graph.callLog.record("GET", Url("https://host/oauth?$query"), 200, 1, body, "application/json")
        paths.keys.forEach { path -> graph.callLog.record("GET", Url("https://host$path"), 200, 1, null) }

        val entries = graph.callLog.entries.value.reversed()
        val secrets = entries.first()
        (keys + parameters).forEach { name ->
            assertFalse(secrets.maskedUrl.contains("secret-$name") || secrets.responseBody!!.contains("secret-$name"), "$name leaked")
        }
        assertTrue(secrets.maskedUrl.endsWith("APIKey=public-key"))
        assertTrue(secrets.responseBody!!.contains("kept"))
        assertEquals(paths.values.toList(), entries.drop(1).map { it.maskedUrl })
    }
}
