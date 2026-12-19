package dev.davwheat.kamereonbrowser.providers.api

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SignInResult

/**
 * Signs in to one car group's accounts and restores their sessions. Each car group's module contributes one gateway
 * to the app graph with `@ContributesIntoSet(AppScope::class)`; nothing else in the session code knows about brands.
 *
 * Every brand except [Brand.DEMO] needs exactly one gateway, and the app refuses to start otherwise.
 */
public interface AccountGateway {
    /** The brands that this gateway signs in to. The sign-in screen offers them in [Brand]'s declaration order. */
    public val brands: List<Brand>

    public suspend fun signIn(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep

    public suspend fun restore(stored: StoredSession, hooks: SessionHooks): Restored
}

/** What a backend tells the session about its own lifetime. */
public class SessionHooks(
    /** Saves a new version of the stored session, for example after a token rotates. */
    public val save: suspend (StoredSession) -> Unit,
    /** Ends the session because the sign-in service no longer accepts its credentials. */
    public val expire: () -> Unit,
)

public sealed interface SignInStep {
    public data class SignedIn(val backend: VehicleBackend, val stored: StoredSession) : SignInStep

    /** The sign-in service emailed a code. [verification] finishes the sign-in. */
    public data class CodeRequired(val sentTo: String?, val verification: CodeVerification) : SignInStep

    /** Ended without a session. [result] is never [SignInResult.Success] or [SignInResult.CodeRequired]. */
    public data class Ended(val result: SignInResult) : SignInStep
}

public fun interface CodeVerification {
    /** Returns [SignInStep.Ended] with [SignInResult.WrongCode] when the owner can try another code. */
    public suspend fun submit(code: String): SignInStep
}

public sealed interface Restored {
    public data class Active(val backend: VehicleBackend) : Restored

    /** The stored credentials no longer work, or the stored session is incomplete. */
    public data object Expired : Restored
}

/** Opens the demo account, which needs no sign-in. The demo module contributes the one implementation. */
public fun interface DemoBackendFactory {
    public fun create(): VehicleBackend
}
