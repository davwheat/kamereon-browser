package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.CODE
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.DEVICE_ID
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.EMAIL
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.PASSWORD
import dev.davwheat.kamereonbrowser.providers.net.queryParameter
import dev.davwheat.kamereonbrowser.providers.testing.BASE_INSTANT
import dev.davwheat.kamereonbrowser.providers.testing.MockResponse
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RecordedRequest
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.redirect
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import io.ktor.http.parseQueryString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.decodeHex

internal class HyundaiAuthTest {
    private val clock = MutableClock()

    private fun auth(route: (RecordedRequest) -> MockResponse?): Pair<HyundaiAuth, RoutingDispatcher> {
        val dispatcher = RoutingDispatcher { route(it) }
        val server = MockServer(dispatcher)
        return HyundaiAuth(testHttpClient(server), server.hyundaiHosts(), clock) to dispatcher
    }

    private fun signInRoute(signInAnswer: MockResponse, token: MockResponse = HyundaiFixtures.tokenResponse): (RecordedRequest) -> MockResponse? = { request ->
        HyundaiFixtures.identityRoute(request, signInAnswer) ?: when (request.url.encodedPath) {
            "/cci/auth/v1/token" -> token
            "/cci/auth/v1/token-exchange" -> HyundaiFixtures.exchangeResponse()
            else -> null
        }
    }

    @Test
    fun `a sign-in posts the RSA-encrypted password and exchanges the code for the CCS token`() = runTest {
        val (auth, dispatcher) = auth(signInRoute(HyundaiFixtures.codeRedirect))

        val result = auth.signIn(EMAIL, PASSWORD, DEVICE_ID)

        assertEquals(HyundaiSignIn.Success(HyundaiFixtures.tokens, CcsToken(HyundaiFixtures.CCS_TOKEN, BASE_INSTANT + 3240.seconds)), result)
        assertEquals(
            listOf(
                "GET /idp/auth/api/v2/user/oauth2/authorize",
                "GET /idp/login",
                "GET /idp/auth/api/v1/accounts/certs",
                "POST /idp/auth/account/signin",
                "POST /cci/auth/v1/token",
                "POST /cci/auth/v1/token-exchange",
            ),
            dispatcher.requests.map { "${it.method} ${it.url.encodedPath}" },
        )
        val authorize = dispatcher.requests.first()
        assertEquals("4f4953b5-02e1-4dbc-8599-87e983ee1be5", authorize.url.queryParameter("client_id"))
        assertEquals("https://oneapp.hyundai.com/redirect", authorize.url.queryParameter("redirect_uri"))
        assertTrue(authorize.headers["User-Agent"]!!.endsWith("_CCS_APP_AOS"))

        val form = parseQueryString(dispatcher.requests[3].body)
        assertEquals(EMAIL, form["username"])
        assertEquals("true", form["encryptedPassword"])
        assertEquals("kid-1", form["kid"])
        assertEquals("ccsp", form["state"])
        val encrypted = form["password"]!!.decodeHex().toByteArray()
        assertEquals(256, encrypted.size)
        assertEquals(PASSWORD, decryptWithTestKey(encrypted).decodeToString())

        val token = dispatcher.requests[4]
        assertEquals(CODE, token.url.queryParameter("code"))
        assertEquals("1797670800000", token.headers["X-Timestamp"])
        assertEquals(HyundaiFixtures.FINGERPRINT_EMPTY_BODY, token.headers["X-Fingerprint"])
        assertEquals("com.hyundai.oneapp.eu", token.headers["client-id"])
        assertEquals("HyundaiEU", token.headers["client-name"])
        assertEquals("1.4.0", token.headers["client-version"])
        assertEquals("android", token.headers["client-os-code"])
        assertEquals("14", token.headers["client-os-version"])
        assertEquals(DEVICE_ID, token.headers["client-device-id"])
        assertEquals("okhttp/4.12.0", token.headers["User-Agent"])
        assertTrue(Regex("[0-9A-F]{24}_0f1e2d3c4b5a49688776655443322110_AOS").matches(token.headers["App-Request-Id"]!!))

        val exchange = dispatcher.requests[5]
        assertEquals("CCS", exchange.url.queryParameter("serviceType"))
        assertEquals("Bearer cci-access-1", exchange.headers["authorization"])
        assertEquals("non-ccs-1", exchange.headers["Authentication"])
        assertEquals("exchangeable-access-1", exchange.headers["exchangeable-token"])
        assertEquals("non-ccs-1", exchange.headers["non-ccs-token"])
        assertEquals(HyundaiFixtures.FINGERPRINT_EMPTY_BODY, exchange.headers["X-Fingerprint"])
    }

    @Test
    fun `two encryptions of the same password differ as PKCS 1 padding is random`() {
        val modulus = TestRsaKey.modulus
        val first = dev.davwheat.kamereonbrowser.providers.hyundai.rsaPkcs1Encrypt(modulus, byteArrayOf(1, 0, 1), PASSWORD.encodeToByteArray())
        val second = dev.davwheat.kamereonbrowser.providers.hyundai.rsaPkcs1Encrypt(modulus, byteArrayOf(1, 0, 1), PASSWORD.encodeToByteArray())
        assertNotEquals(first.toList(), second.toList())
        assertEquals(PASSWORD, decryptWithTestKey(first).decodeToString())
        assertEquals(PASSWORD, decryptWithTestKey(second).decodeToString())
    }

    @Test
    fun `wrong credentials come back as an error or as a return to the sign-in page`() = runTest {
        val invalid = redirect("https://oneapp.hyundai.com/redirect?error=access_denied&error_description=Invalid%20Credentials&state=ccsp")
        assertEquals(HyundaiSignIn.WrongCredentials, auth(signInRoute(invalid)).first.signIn(EMAIL, "wrong", DEVICE_ID))

        val backToLogin = redirect("/idp/auth/api/v2/user/oauth2/authorize?client_id=x&state=ccsp")
        assertEquals(HyundaiSignIn.WrongCredentials, auth(signInRoute(backToLogin)).first.signIn(EMAIL, "wrong", DEVICE_ID))

        val other = redirect("https://oneapp.hyundai.com/redirect?error=server_error&error_description=Locked")
        val failed = auth(signInRoute(other)).first.signIn(EMAIL, "wrong", DEVICE_ID)
        assertIs<HyundaiSignIn.Failed>(failed)
        assertTrue("Locked" in failed.error.message)
    }

    @Test
    fun `a redirect to the terms page means that the account must accept them first`() = runTest {
        val consent = redirect("https://idpconnect-eu.hyundai.com/auth/api/v1/web/v1/user/authorization?lang=en")
        val (auth, dispatcher) = auth(signInRoute(consent))

        assertEquals(HyundaiSignIn.ConsentRequired, auth.signIn(EMAIL, PASSWORD, DEVICE_ID))
        assertTrue(dispatcher.requests.none { it.url.encodedPath.startsWith("/cci/") })
    }

    @Test
    fun `each fingerprint gate code ends the sign-in as an app update`() = runTest {
        for (code in listOf(9035, 9036, 9037)) {
            val result = auth(signInRoute(HyundaiFixtures.codeRedirect, token = HyundaiFixtures.gate(code))).first
                .signIn(EMAIL, PASSWORD, DEVICE_ID)
            assertIs<HyundaiSignIn.GateRejected>(result, "code $code")
        }
        val business = auth(signInRoute(HyundaiFixtures.codeRedirect, token = HyundaiFixtures.gate(9013))).first
            .signIn(EMAIL, PASSWORD, DEVICE_ID)
        assertIs<HyundaiSignIn.Failed>(business)
    }

    @Test
    fun `the web firewall page fails the sign-in before the password is sent`() = runTest {
        val (auth, dispatcher) = auth { request ->
            when (request.url.encodedPath) {
                "/idp/auth/api/v2/user/oauth2/authorize" -> dev.davwheat.kamereonbrowser.providers.testing.html("<p>abusing request</p>", 403)
                else -> null
            }
        }

        assertIs<HyundaiSignIn.Failed>(auth.signIn(EMAIL, PASSWORD, DEVICE_ID))
        assertEquals(1, dispatcher.requests.size)
    }

    @Test
    fun `a refresh signs the exact body and keeps old tokens that the answer leaves out`() = runTest {
        val (auth, dispatcher) = auth { request ->
            when (request.url.encodedPath) {
                "/cci/auth/v2/token-refresh" -> MockResponse(
                    200,
                    listOf("Content-Type" to "application/json", "Set-Cookie" to "t=cookie-exchangeable; Path=/; HttpOnly"),
                    """{"accessToken":"cci-access-2","refreshToken":"cci-refresh-2"}""",
                )
                else -> null
            }
        }

        val refreshed = auth.refresh(HyundaiFixtures.tokens, DEVICE_ID)

        assertEquals("cci-access-2", refreshed.accessToken)
        assertEquals("cci-refresh-2", refreshed.refreshToken)
        assertEquals("cookie-exchangeable", refreshed.exchangeableAccessToken)
        assertEquals("non-ccs-1", refreshed.nonCcsToken)
        val request = dispatcher.requests.single()
        assertEquals(
            """{"accessToken":"cci-access-1","refreshToken":"cci-refresh-1","exchangeableAccessToken":"exchangeable-access-1",""" +
                """"exchangeableRefreshToken":"exchangeable-refresh-1","nonCcsToken":"non-ccs-1","nonCcsRefreshToken":"non-ccs-refresh-1",""" +
                """"idToken":"id-token-1"}""",
            request.body,
        )
        assertTrue(request.headers["Content-Type"]!!.startsWith("application/json"))
        assertEquals(CciFingerprint.compute(BASE_INSTANT.toEpochMilliseconds(), request.body), request.headers["X-Fingerprint"])
    }

    @Test
    fun `an expired refresh token is a rejected session and a gate code is not`() = runTest {
        val expired = auth { hyundaiJson("""{"code":"4111","message":"credentials expired"}""", 401) }.first
        assertFailsWith<CciRejectedException> { expired.refresh(HyundaiFixtures.tokens, DEVICE_ID) }

        val gate = auth { HyundaiFixtures.gate(9036) }.first
        assertFailsWith<HyundaiGateException> { gate.refresh(HyundaiFixtures.tokens, DEVICE_ID) }

        val serverError = auth { hyundaiJson("""{"message":"oops"}""", 503) }.first
        val error = assertFailsWith<dev.davwheat.kamereonbrowser.providers.api.ApiException> { serverError.refresh(HyundaiFixtures.tokens, DEVICE_ID) }
        assertTrue(error !is CciRejectedException)
    }

    @Test
    fun `expiresTime reads as a lifetime or as a Unix time less HKC's refresh margin`() {
        assertEquals(BASE_INSTANT + 3240.seconds, HyundaiAuth.ccsExpiry(3600, BASE_INSTANT))
        assertEquals(BASE_INSTANT + 86040.seconds, HyundaiAuth.ccsExpiry(86400, BASE_INSTANT))
        assertEquals(BASE_INSTANT + 3240.seconds, HyundaiAuth.ccsExpiry(BASE_INSTANT.epochSeconds + 3600, BASE_INSTANT))
        assertEquals(BASE_INSTANT + 3240.seconds, HyundaiAuth.ccsExpiry(null, BASE_INSTANT))
        assertEquals(BASE_INSTANT + 300.seconds, HyundaiAuth.ccsExpiry(60, BASE_INSTANT))
    }

    @Test
    fun `the PIN answer gives a control token or the attempts left`() = runTest {
        val (accepted, dispatcher) = auth { hyundaiJson("""{"controlToken":"control-1","expiresTime":600}""") }
        assertEquals(PinOutcome.Accepted("control-1", BASE_INSTANT + 600.seconds), accepted.controlToken("1234", DEVICE_ID, "ccs-1"))
        val request = dispatcher.requests.single()
        assertEquals("PUT", request.method)
        assertEquals("/ccapi/api/v1/user/pin", request.url.encodedPath)
        assertEquals("", request.url.queryParameter("token"))
        assertEquals("Bearer ccs-1", request.headers["Authorization"])
        assertEquals("""{"deviceId":"$DEVICE_ID","pin":"1234"}""", request.body)

        val counted = auth { hyundaiJson("""{"isMatched":false,"remainCountOnFailedInfo":{"remainCount":3,"remainTime":300}}""") }.first
        assertEquals(PinOutcome.Wrong(3), counted.controlToken("0000", DEVICE_ID, "ccs-1"))

        val coded = auth { HyundaiFixtures.failure("4003") }.first
        assertEquals(PinOutcome.Wrong(null), coded.controlToken("0000", DEVICE_ID, "ccs-1"))
    }

    @Test
    fun `no request body or answer from the sign-in reaches the call log`() = runTest {
        val log = dev.davwheat.kamereonbrowser.providers.net.CallLog(dev.davwheat.kamereonbrowser.providers.net.Redactor(setOf(HyundaiRedaction)), clock)
        val dispatcher = RoutingDispatcher(signInRoute(HyundaiFixtures.codeRedirect))
        val server = MockServer(dispatcher)
        HyundaiAuth(testHttpClient(server, log), server.hyundaiHosts(), clock).signIn(EMAIL, PASSWORD, DEVICE_ID)

        val logged = log.entries.value
        assertEquals(6, logged.size)
        val text = logged.joinToString("\n") { "${it.maskedUrl} ${it.responseBody}" }
        for (secret in listOf(CODE, "cci-access-1", "cci-refresh-1", "non-ccs-1", "exchangeable-access-1", HyundaiFixtures.CCS_TOKEN, DEVICE_ID, EMAIL)) {
            assertTrue(secret !in text, "$secret is in the call log")
        }
        assertNull(logged.first { it.maskedUrl.startsWith("/cci/auth/v1/token?") }.responseBody)
    }
}
