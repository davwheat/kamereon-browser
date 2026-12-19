package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.providers.net.queryParameter
import dev.davwheat.kamereonbrowser.providers.renault.RenaultFixtures.gigya
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

internal class RenaultAuthTest {
    private val clock = MutableClock()

    private fun auth(route: (String) -> dev.davwheat.kamereonbrowser.providers.testing.MockResponse?): Pair<RenaultAuth, RoutingDispatcher> {
        val dispatcher = RoutingDispatcher { route(it.url.encodedPath.removePrefix("/gigya/")) }
        val server = MockServer(dispatcher)
        return RenaultAuth(testHttpClient(server), server.renaultHosts(), clock) to dispatcher
    }

    @Test
    fun `a successful login returns the login token and the person ID and posts the form with the API key`() = runTest {
        val (auth, dispatcher) = auth { RenaultFixtures.loginOk }

        val login = auth.login(RenaultFixtures.EMAIL, RenaultFixtures.PASSWORD)

        assertEquals(GigyaLogin.Success(RenaultFixtures.LOGIN_TOKEN, RenaultFixtures.PERSON_ID), login)
        val request = dispatcher.requests.single()
        assertEquals("POST", request.method)
        assertEquals("/gigya/accounts.login", request.url.encodedPath)
        assertTrue(request.body.contains("loginID=owner%40example.com"))
        assertTrue(request.body.contains("APIKey=test-gigya-key"))
        assertTrue(request.body.contains("include=data"))
    }

    @Test
    fun `wrong credentials and a locked account and a pending code are told apart`() = runTest {
        assertEquals(GigyaLogin.WrongCredentials, auth { RenaultFixtures.wrongPassword }.first.login("a@example.com", "x"))
        assertEquals(GigyaLogin.Locked, auth { RenaultFixtures.locked }.first.login("a@example.com", "x"))
        assertEquals(GigyaLogin.PendingTwoFactor("reg-1"), auth { RenaultFixtures.pendingTfa }.first.login("a@example.com", "x"))
        val failed = auth { gigya("""{"statusCode":500,"errorCode":500001,"errorDetails":"General Server Error"}""") }
            .first.login("a@example.com", "x")
        assertTrue(failed is GigyaLogin.Failed)
    }

    @Test
    fun `getJWT asks for the person ID and a 30-minute token and reads the expiry from the token`() = runTest {
        val expiry = clock.now + 1800.seconds
        val (auth, dispatcher) = auth { RenaultFixtures.jwtOk(expiry) }

        val jwt = auth.jwt(RenaultFixtures.LOGIN_TOKEN)

        assertEquals(expiry, jwt.expiresAt)
        val body = dispatcher.requests.single().body
        assertTrue(body.contains("login_token=${RenaultFixtures.LOGIN_TOKEN}"))
        assertTrue(body.contains("expiration=1800"))
        assertTrue(body.contains("fields=data.personId%2Cdata.gigyaDataCenter"))
    }

    @Test
    fun `getJWT throws GigyaRejectedException when Gigya no longer accepts the login token`() = runTest {
        val (auth, _) = auth { RenaultFixtures.jwtRejected }
        assertFailsWith<GigyaRejectedException> { auth.jwt(RenaultFixtures.LOGIN_TOKEN) }
    }

    @Test
    fun `the emailed code flow runs the seven steps with the device cookie and returns the new session`() = runTest {
        val (auth, dispatcher) = auth { path ->
            when (path) {
                "accounts.webSdkBootstrap" -> RenaultFixtures.gigya("""{"statusCode":200}""").newBuilder()
                    .addHeader("Set-Cookie", "gmid=device-1; Path=/; Secure").build()
                "accounts.tfa.initTFA" -> gigya("""{"statusCode":200,"gigyaAssertion":"assertion-1"}""")
                "accounts.tfa.email.getEmails" ->
                    gigya("""{"statusCode":200,"emails":[{"id":"email-id-1","obfuscated":"o****@e******.com"}]}""")
                "accounts.tfa.email.sendVerificationCode" -> gigya("""{"statusCode":200,"phvToken":"phv-1"}""")
                "accounts.tfa.email.completeVerification" -> gigya("""{"statusCode":200,"providerAssertion":"provider-1"}""")
                "accounts.tfa.finalizeTFA" -> gigya("""{"statusCode":200}""")
                "accounts.finalizeRegistration" -> RenaultFixtures.loginOk
                else -> null
            }
        }

        val challenge = auth.startTwoFactor("reg-1")
        assertEquals("o****@e******.com", challenge.sentTo)
        val outcome = auth.completeTwoFactor(challenge, "123456")

        assertEquals(TwoFactorOutcome.Verified(GigyaLogin.Success(RenaultFixtures.LOGIN_TOKEN, RenaultFixtures.PERSON_ID)), outcome)
        val requests = dispatcher.requests
        assertEquals(7, requests.size)
        requests.drop(1).forEach { assertEquals("gmid=device-1", it.headers["Cookie"], it.url.encodedPath) }
        assertEquals("reg-1", requests[1].url.queryParameter("regToken"))
        assertEquals("gigyaEmail", requests[1].url.queryParameter("provider"))
        assertEquals("email-id-1", requests[3].url.queryParameter("emailID"))
        assertEquals("123456", requests[4].url.queryParameter("code"))
        assertEquals("phv-1", requests[4].url.queryParameter("phvToken"))
        assertEquals("provider-1", requests[5].url.queryParameter("providerAssertion"))
        assertEquals("profile,data", requests[6].url.queryParameter("include"))
    }

    @Test
    fun `a wrong code and too many codes are reported without finishing the flow`() = runTest {
        val challenge = TwoFactorChallenge("reg-1", null, "assertion-1", "phv-1", null)

        val (wrong, wrongCalls) = auth {
            gigya("""{"statusCode":400,"errorCode":400006,"errorDetails":"Wrong verification code"}""")
        }
        assertEquals(TwoFactorOutcome.WrongCode, wrong.completeTwoFactor(challenge, "000000"))
        assertEquals(1, wrongCalls.requests.size)
        assertNull(wrongCalls.requests.single().headers["Cookie"])

        val (tooMany, _) = auth {
            gigya("""{"statusCode":403,"errorCode":403120,"errorDetails":"Maximum allowed tries exceeded"}""")
        }
        assertEquals(TwoFactorOutcome.TooManyAttempts, tooMany.completeTwoFactor(challenge, "000000"))
    }

    @Test
    fun `reads the expiry of a JWT and gives null for a token that isn't one`() {
        val expiry = clock.now + 600.seconds
        assertEquals(expiry, RenaultAuth.jwtExpiry(RenaultFixtures.jwt(expiry)))
        assertNull(RenaultAuth.jwtExpiry("not-a-jwt"))
        assertNull(RenaultAuth.jwtExpiry("a.%%%.c"))
    }
}
