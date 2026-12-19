package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class NissanGateway(
    private val auth: NissanAuth,
    private val backends: NissanBackendFactory,
) : AccountGateway {
    override val brands: List<Brand> = listOf(Brand.NISSAN)

    override suspend fun signIn(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep =
        when (val result = auth.signIn(email, password)) {
            is NissanSignIn.Success -> SignInStep.SignedIn(
                backend = session(result.tokens, result.userId, hooks).api,
                stored = stored(result.tokens.refreshToken, result.userId),
            )
            NissanSignIn.WrongCredentials -> SignInStep.Ended(SignInResult.WrongCredentials)
            is NissanSignIn.Failed -> SignInStep.Ended(SignInResult.Failed(result.error))
        }

    override suspend fun restore(stored: StoredSession, hooks: SessionHooks): Restored {
        val refreshToken = stored[REFRESH_TOKEN] ?: return Restored.Expired
        val userId = stored[USER_ID] ?: return Restored.Expired
        val session = session(KamereonTokens(null, refreshToken, null), userId, hooks)
        return try {
            session.tokens.accessToken()
            Restored.Active(session.api)
        } catch (_: SessionExpiredException) {
            Restored.Expired
        } catch (_: ApiException) {
            // Offline or a server fault: keep the session and refresh again on the first call.
            Restored.Active(session.api)
        }
    }

    private fun session(tokens: KamereonTokens, userId: String, hooks: SessionHooks): NissanSession =
        backends.create(
            tokens = tokens,
            userId = userId,
            onRefreshTokenChanged = { refreshToken -> hooks.save(stored(refreshToken, userId)) },
            onSessionExpired = { hooks.expire() },
        )

    private fun stored(refreshToken: String, userId: String) =
        StoredSession(Brand.NISSAN, mapOf(REFRESH_TOKEN to refreshToken, USER_ID to userId))

    internal companion object {
        // The names that sessions stored before Renault support used, so those sessions still restore.
        const val REFRESH_TOKEN = "refreshToken"
        const val USER_ID = "userId"
    }
}
