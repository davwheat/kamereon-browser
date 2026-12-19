package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.CodeVerification
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.withPath
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlin.time.Clock

@Inject
public class RenaultBackendFactory(
    private val http: HttpTransport,
    private val hosts: RenaultHosts,
    private val auth: RenaultAuth,
    private val clock: Clock,
) {
    internal fun tokens(loginToken: String, onSessionExpired: suspend () -> Unit) =
        GigyaTokenManager(loginToken, clock, auth::jwt, onSessionExpired)

    internal fun client(tokens: GigyaTokenManager) = RenaultClient(http, hosts, tokens)

    internal fun api(client: RenaultClient, brand: Brand, accountId: String) = RenaultApi(client, hosts, brand, accountId)

    internal val personEndpoint: String = PERSON

    internal fun personUrl(personId: String) = hosts.gateway.withPath("commerce", "v1", "persons", personId)

    internal companion object {
        const val PERSON = "commerce/v1/persons/{personId}"
    }
}

/** Renault, Dacia, and Alpine: one Gigya sign-in, then the account of the chosen brand on the Renault gateway. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class RenaultGateway(
    private val auth: RenaultAuth,
    private val backends: RenaultBackendFactory,
) : AccountGateway {
    override val brands: List<Brand> = listOf(Brand.RENAULT, Brand.DACIA, Brand.ALPINE)

    override suspend fun signIn(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep =
        when (val login = auth.login(email, password)) {
            is GigyaLogin.Success -> connect(brand, login, hooks)
            GigyaLogin.WrongCredentials -> SignInStep.Ended(SignInResult.WrongCredentials)
            GigyaLogin.Locked -> SignInStep.Ended(SignInResult.AccountLocked)
            is GigyaLogin.Failed -> SignInStep.Ended(SignInResult.Failed(login.error))
            is GigyaLogin.PendingTwoFactor -> try {
                val challenge = auth.startTwoFactor(login.regToken)
                SignInStep.CodeRequired(challenge.sentTo, verification(brand, email, password, challenge, hooks))
            } catch (e: ApiException) {
                SignInStep.Ended(SignInResult.Failed(e.error))
            }
        }

    // The password stays in memory only while Gigya waits for the code, in case it has to sign in again afterwards.
    private fun verification(
        brand: Brand,
        email: String,
        password: String,
        challenge: TwoFactorChallenge,
        hooks: SessionHooks,
    ) = CodeVerification { code ->
        try {
            when (val outcome = auth.completeTwoFactor(challenge, code)) {
                TwoFactorOutcome.WrongCode -> SignInStep.Ended(SignInResult.WrongCode)
                TwoFactorOutcome.TooManyAttempts -> SignInStep.Ended(SignInResult.CodeAttemptsExceeded)
                is TwoFactorOutcome.Verified -> outcome.login?.let { connect(brand, it, hooks) } ?: signInAgain(brand, email, password, hooks)
            }
        } catch (e: ApiException) {
            SignInStep.Ended(SignInResult.Failed(e.error))
        }
    }

    private suspend fun signInAgain(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep =
        when (val login = auth.login(email, password)) {
            is GigyaLogin.Success -> connect(brand, login, hooks)
            is GigyaLogin.Failed -> SignInStep.Ended(SignInResult.Failed(login.error))
            GigyaLogin.Locked -> SignInStep.Ended(SignInResult.AccountLocked)
            GigyaLogin.WrongCredentials -> SignInStep.Ended(SignInResult.WrongCredentials)
            is GigyaLogin.PendingTwoFactor ->
                SignInStep.Ended(SignInResult.Failed(ApiError(RenaultAuth.LOGIN, 403, "Gigya still asks for a code after the code was accepted")))
        }

    private suspend fun connect(brand: Brand, login: GigyaLogin.Success, hooks: SessionHooks): SignInStep {
        val tokens = backends.tokens(login.loginToken) { hooks.expire() }
        val client = backends.client(tokens)
        return try {
            val person = client.get(backends.personEndpoint, backends.personUrl(login.personId))
            val accountId = RenaultParsers.accountId(person, brand) ?: return SignInStep.Ended(SignInResult.NoAccountForBrand(brand))
            SignInStep.SignedIn(backends.api(client, brand, accountId), stored(brand, login.loginToken, login.personId, accountId))
        } catch (e: ApiException) {
            SignInStep.Ended(SignInResult.Failed(e.error))
        }
    }

    override suspend fun restore(stored: StoredSession, hooks: SessionHooks): Restored {
        val loginToken = stored[LOGIN_TOKEN] ?: return Restored.Expired
        val accountId = stored[ACCOUNT_ID] ?: return Restored.Expired
        if (stored.brand !in brands) return Restored.Expired
        val tokens = backends.tokens(loginToken) { hooks.expire() }
        val api = backends.api(backends.client(tokens), stored.brand, accountId)
        return try {
            tokens.jwt()
            Restored.Active(api)
        } catch (_: SessionExpiredException) {
            Restored.Expired
        } catch (_: ApiException) {
            // Offline or a server fault: keep the session and ask Gigya again on the first call.
            Restored.Active(api)
        }
    }

    private fun stored(brand: Brand, loginToken: String, personId: String, accountId: String) =
        StoredSession(brand, mapOf(LOGIN_TOKEN to loginToken, PERSON_ID to personId, ACCOUNT_ID to accountId))

    internal companion object {
        const val LOGIN_TOKEN = "gigyaLoginToken"
        const val PERSON_ID = "personId"
        const val ACCOUNT_ID = "accountId"
    }
}
