package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.ApplicationScope
import dev.davwheat.kamereonbrowser.providers.api.CodeVerification
import dev.davwheat.kamereonbrowser.providers.api.DemoBackendFactory
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

// The app graph creates this at launch, so restoring the stored session starts straight away.
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class SessionRepositoryImpl(
    private val tokenStore: TokenStore,
    private val settings: SettingsStore,
    private val vehicles: VehicleRepositoryImpl,
    allGateways: Set<AccountGateway>,
    private val demoBackends: DemoBackendFactory,
    private val callLog: CallLog,
    @param:ApplicationScope private val scope: CoroutineScope,
) : SessionRepository {
    private val mutex = Mutex()
    private val _session = MutableStateFlow<SessionState>(SessionState.Restoring)
    override val session: StateFlow<SessionState> = _session.asStateFlow()

    private val gateways = GatewayDirectory(allGateways)

    override val signInBrands: List<Brand> = gateways.brands

    private var active: Active? = null

    // Every write to the token store holds this lock and names the session it writes for. A sign-out changes the
    // owner under the same lock, so a backend's save that began before it can't put the session back afterwards.
    // It's separate from [mutex] because a backend saves while restore() holds [mutex].
    private val storeMutex = Mutex()
    private var storeOwner: SessionToken? = null

    // Lives only between a sign-in that asked for a code and the code; it's never stored.
    private var pendingCode: PendingCode? = null

    /** The backend in use, with the token that its [SessionHooks] check before they act. */
    private class Active(val backend: VehicleBackend, val token: SessionToken)

    private class SessionToken

    private class PendingCode(val verification: CodeVerification, val token: SessionToken)

    init {
        scope.launch { restore() }
    }

    private suspend fun restore() = mutex.withLock {
        try {
            restoreLocked()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Signed out for now, with the stored session kept for the next launch to try again.
        } finally {
            if (_session.value == SessionState.Restoring) _session.value = SessionState.SignedOut
        }
    }

    private suspend fun restoreLocked() {
        val stored = loadStored()
        val gateway = stored?.let { gateways.forBrand(it.brand) }
        when {
            stored == null -> _session.value = SessionState.SignedOut
            stored.brand == Brand.DEMO -> {
                val token = SessionToken()
                storeMutex.withLock { storeOwner = token }
                activate(demoBackends.create(), token)
            }
            gateway == null -> clearLocked()
            else -> {
                val token = SessionToken()
                storeMutex.withLock { storeOwner = token }
                when (val restored = gateway.restore(stored, hooks(token))) {
                    is Restored.Active -> activate(restored.backend, token)
                    Restored.Expired -> clearLocked()
                }
            }
        }
    }

    // TokenStore.load forgets a value that it can't read; a store that throws instead is treated the same way.
    private suspend fun loadStored(): StoredSession? = try {
        tokenStore.load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        storeMutex.withLock { clearStore() }
        null
    }

    override suspend fun signIn(brand: Brand, email: String, password: String): SignInResult {
        val gateway = gateways.forBrand(brand)
            ?: return SignInResult.Failed(ApiError("sign-in", null, "This app can't sign in to ${brand.maker} accounts"))
        val token = SessionToken()
        pendingCode = null
        return finish(gateway.signIn(brand, email.trim(), password, hooks(token)), token)
    }

    override suspend fun submitCode(code: String): SignInResult {
        val pending = pendingCode
            ?: return SignInResult.Failed(ApiError("two-factor authentication", null, "No sign-in is waiting for a code"))
        return finish(pending.verification.submit(code.trim()), pending.token)
    }

    override suspend fun cancelSignIn() {
        pendingCode = null
    }

    private suspend fun finish(step: SignInStep, token: SessionToken): SignInResult = when (step) {
        is SignInStep.SignedIn -> mutex.withLock {
            pendingCode = null
            clearLocked()
            storeMutex.withLock {
                storeOwner = token
                saveStore(step.stored)
            }
            activate(step.backend, token)
            SignInResult.Success
        }
        is SignInStep.CodeRequired -> {
            pendingCode = PendingCode(step.verification, token)
            SignInResult.CodeRequired(step.sentTo)
        }
        is SignInStep.Ended -> {
            if (step.result != SignInResult.WrongCode) pendingCode = null
            step.result
        }
    }

    override suspend fun startDemo() = mutex.withLock {
        pendingCode = null
        clearLocked()
        val token = SessionToken()
        storeMutex.withLock {
            storeOwner = token
            saveStore(StoredSession(Brand.DEMO))
        }
        activate(demoBackends.create(), token)
    }

    override suspend fun signOut() = mutex.withLock {
        active?.backend?.let { backend ->
            withTimeoutOrNull(REVOKE_TIMEOUT_MS) {
                try {
                    backend.signOut()
                } catch (_: ApiException) {
                    // Revocation is a courtesy; the local tokens are deleted either way.
                }
            }
        }
        clearLocked()
    }

    private suspend fun activate(backend: VehicleBackend, token: SessionToken) {
        active = Active(backend, token)
        vehicles.attach(backend)
        _session.value = SessionState.SignedIn(backend.brand)
    }

    private suspend fun clearLocked() {
        active = null
        storeMutex.withLock {
            storeOwner = null
            clearStore()
        }
        vehicles.reset()
        settings.clear()
        callLog.clear()
        _session.value = SessionState.SignedOut
    }

    private fun hooks(token: SessionToken) = SessionHooks(
        save = { stored -> storeMutex.withLock { if (storeOwner === token) saveStore(stored) } },
        expire = { scope.launch { expire(token) } },
    )

    private suspend fun expire(token: SessionToken) = mutex.withLock {
        if (active?.token === token) clearLocked()
    }

    // A store that can't save leaves the session working until the app stops; the owner then signs in again.
    private suspend fun saveStore(stored: StoredSession) {
        try {
            tokenStore.save(stored)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun clearStore() {
        try {
            tokenStore.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val REVOKE_TIMEOUT_MS = 5_000L
    }
}
