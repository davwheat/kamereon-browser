package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.api.encodeStoredSession
import dev.davwheat.kamereonbrowser.providers.renault.RenaultFixtures.gigya
import dev.davwheat.kamereonbrowser.providers.testing.MockResponse
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

// The session's part of each sign-in, such as storing the session and trimming the address, is tested in :data:impl.
internal class RenaultGatewayTest {
    private val clock = MutableClock()
    private var expired = false
    private val saved = mutableListOf<StoredSession>()
    private val hooks = SessionHooks(save = { saved += it }, expire = { expired = true })

    /** Answers Gigya and the gateway. [gigyaRoute] gets the Gigya method name, such as `accounts.login`. */
    private class Routes {
        var gigyaRoute: (String) -> MockResponse? = { null }
        var gatewayRoute: (String) -> MockResponse? = { null }
    }

    private fun gateway(routes: Routes): Pair<RenaultGateway, RoutingDispatcher> {
        val dispatcher = RoutingDispatcher { request ->
            val path = request.url.encodedPath
            when {
                path.startsWith("/gigya/") -> routes.gigyaRoute(path.removePrefix("/gigya/"))
                else -> routes.gatewayRoute(path)
            }
        }
        val server = MockServer(dispatcher)
        val http = testHttpClient(server)
        val hosts = server.renaultHosts()
        val auth = RenaultAuth(http, hosts, clock)
        return RenaultGateway(auth, RenaultBackendFactory(http, hosts, auth, clock)) to dispatcher
    }

    private fun Routes.signedInGateway() {
        gigyaRoute = { method ->
            when (method) {
                "accounts.login" -> RenaultFixtures.loginOk
                "accounts.getJWT" -> gigya("""{"statusCode":200,"id_token":"jwt-1"}""")
                else -> null
            }
        }
        gatewayRoute = { path ->
            when {
                path.endsWith("/persons/${RenaultFixtures.PERSON_ID}") -> RenaultFixtures.person
                path.endsWith("/connected-vehicles") -> RenaultFixtures.vehicles
                else -> null
            }
        }
    }

    @Test
    fun `a Renault sign-in stores only the login token and the person and account IDs and loads the cars`() = runTest {
        val (gateway, _) = gateway(Routes().apply { signedInGateway() })

        val step = assertIs<SignInStep.SignedIn>(gateway.signIn(Brand.RENAULT, RenaultFixtures.EMAIL, RenaultFixtures.PASSWORD, hooks))

        assertEquals(Brand.RENAULT, step.stored.brand)
        assertEquals(
            mapOf(
                RenaultGateway.LOGIN_TOKEN to RenaultFixtures.LOGIN_TOKEN,
                RenaultGateway.PERSON_ID to RenaultFixtures.PERSON_ID,
                RenaultGateway.ACCOUNT_ID to RenaultFixtures.ACCOUNT_ID,
            ),
            step.stored.values,
        )
        assertFalse(encodeStoredSession(step.stored).contains(RenaultFixtures.PASSWORD))
        assertEquals(Brand.RENAULT, step.backend.brand)
        assertTrue(step.backend.vehicles().isNotEmpty())
    }

    @Test
    fun `a Dacia sign-in picks the Dacia account and a missing Alpine account is a clear error`() = runTest {
        val (gateway, _) = gateway(Routes().apply { signedInGateway() })

        assertEquals(
            SignInStep.Ended(SignInResult.NoAccountForBrand(Brand.ALPINE)),
            gateway.signIn(Brand.ALPINE, RenaultFixtures.EMAIL, "x", hooks),
        )

        val dacia = assertIs<SignInStep.SignedIn>(gateway.signIn(Brand.DACIA, RenaultFixtures.EMAIL, "x", hooks))
        assertEquals(RenaultFixtures.DACIA_ACCOUNT_ID, dacia.stored[RenaultGateway.ACCOUNT_ID])
    }

    @Test
    fun `wrong credentials and a locked account end the sign-in`() = runTest {
        val routes = Routes()
        val (gateway, _) = gateway(routes)

        routes.gigyaRoute = { RenaultFixtures.wrongPassword }
        assertEquals(SignInStep.Ended(SignInResult.WrongCredentials), gateway.signIn(Brand.RENAULT, RenaultFixtures.EMAIL, "wrong", hooks))
        routes.gigyaRoute = { RenaultFixtures.locked }
        assertEquals(SignInStep.Ended(SignInResult.AccountLocked), gateway.signIn(Brand.RENAULT, RenaultFixtures.EMAIL, "wrong", hooks))
    }

    @Test
    fun `an emailed code completes the sign-in after a wrong code and signs in again when finalizeRegistration has no session`() =
        runTest {
            val routes = Routes().apply { signedInGateway() }
            var logins = 0
            var codeAnswer = gigya("""{"statusCode":400,"errorDetails":"Wrong verification code"}""")
            routes.gigyaRoute = { method ->
                when (method) {
                    "accounts.login" -> if (++logins == 1) RenaultFixtures.pendingTfa else RenaultFixtures.loginOk
                    "accounts.getJWT" -> gigya("""{"statusCode":200,"id_token":"jwt-1"}""")
                    "accounts.webSdkBootstrap" -> gigya("""{"statusCode":200}""")
                    "accounts.tfa.initTFA" -> gigya("""{"statusCode":200,"gigyaAssertion":"assertion-1"}""")
                    "accounts.tfa.email.getEmails" -> gigya("""{"statusCode":200,"emails":[{"id":"e-1","obfuscated":"o***@e***.com"}]}""")
                    "accounts.tfa.email.sendVerificationCode" -> gigya("""{"statusCode":200,"phvToken":"phv-1"}""")
                    "accounts.tfa.email.completeVerification" -> codeAnswer
                    "accounts.tfa.finalizeTFA", "accounts.finalizeRegistration" -> gigya("""{"statusCode":200}""")
                    else -> null
                }
            }
            val (gateway, dispatcher) = gateway(routes)

            val pending = assertIs<SignInStep.CodeRequired>(gateway.signIn(Brand.RENAULT, RenaultFixtures.EMAIL, "pw", hooks))
            assertEquals("o***@e***.com", pending.sentTo)
            assertEquals(SignInStep.Ended(SignInResult.WrongCode), pending.verification.submit("111111"))

            codeAnswer = gigya("""{"statusCode":200,"providerAssertion":"provider-1"}""")
            val signedIn = assertIs<SignInStep.SignedIn>(pending.verification.submit("222222"))

            assertEquals(Brand.RENAULT, signedIn.stored.brand)
            assertEquals(2, logins)
            assertEquals("222222", dispatcher.requests.last { it.url.encodedPath.endsWith("completeVerification") }.url.parameters["code"])
        }

    @Test
    fun `too many codes end the sign-in`() = runTest {
        val routes = Routes()
        routes.gigyaRoute = { method ->
            when (method) {
                "accounts.login" -> RenaultFixtures.pendingTfa
                "accounts.webSdkBootstrap" -> gigya("""{"statusCode":200}""")
                "accounts.tfa.initTFA" -> gigya("""{"statusCode":200,"gigyaAssertion":"a"}""")
                "accounts.tfa.email.getEmails" -> gigya("""{"statusCode":200,"emails":[{"id":"e-1"}]}""")
                "accounts.tfa.email.sendVerificationCode" -> gigya("""{"statusCode":200,"phvToken":"p"}""")
                "accounts.tfa.email.completeVerification" -> gigya("""{"statusCode":403,"errorDetails":"Maximum allowed tries exceeded"}""")
                else -> null
            }
        }
        val (gateway, _) = gateway(routes)

        val pending = assertIs<SignInStep.CodeRequired>(gateway.signIn(Brand.RENAULT, RenaultFixtures.EMAIL, "pw", hooks))
        assertEquals(null, pending.sentTo)
        assertEquals(SignInStep.Ended(SignInResult.CodeAttemptsExceeded), pending.verification.submit("1"))
    }

    @Test
    fun `a stored Renault session restores and a rejected login token signs out`() = runTest {
        val stored = StoredSession(
            Brand.DACIA,
            mapOf(RenaultGateway.LOGIN_TOKEN to "t", RenaultGateway.PERSON_ID to "p", RenaultGateway.ACCOUNT_ID to "a"),
        )
        val routes = Routes()
        val (gateway, _) = gateway(routes)

        routes.gigyaRoute = { gigya("""{"statusCode":200,"id_token":"jwt-1"}""") }
        assertEquals(Brand.DACIA, assertIs<Restored.Active>(gateway.restore(stored, hooks)).backend.brand)

        routes.gigyaRoute = { RenaultFixtures.jwtRejected }
        assertEquals(Restored.Expired, gateway.restore(stored, hooks))
    }

    @Test
    fun `a stored Renault session survives being offline at launch and expires when Gigya later rejects it`() = runTest {
        val stored = StoredSession(
            Brand.RENAULT,
            mapOf(RenaultGateway.LOGIN_TOKEN to "t", RenaultGateway.PERSON_ID to "p", RenaultGateway.ACCOUNT_ID to "a"),
        )
        val routes = Routes()
        routes.gigyaRoute = { gigya("""{"statusCode":500,"errorDetails":"General Server Error"}""") }
        val (gateway, _) = gateway(routes)
        val restored = assertIs<Restored.Active>(gateway.restore(stored, hooks))
        assertFalse(expired)

        routes.gigyaRoute = { RenaultFixtures.jwtRejected }
        runCatching { restored.backend.vehicles() }

        assertTrue(expired)
    }
}
