package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.impl.demo.DemoBackend
import dev.davwheat.kamereonbrowser.data.impl.di.ApplicationScope
import dev.davwheat.kamereonbrowser.data.impl.net.ApiException
import dev.davwheat.kamereonbrowser.data.impl.net.CallLog
import dev.davwheat.kamereonbrowser.data.impl.net.SessionExpiredException
import dev.davwheat.kamereonbrowser.data.impl.nissan.KamereonTokens
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanAuth
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanBackendFactory
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanSession
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanSignIn
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleBackend
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

@Singleton
internal class SessionRepositoryImpl @Inject constructor(
    private val tokenStore: TokenStore,
    private val settings: SettingsStore,
    private val vehicles: VehicleRepositoryImpl,
    private val nissanAuth: NissanAuth,
    private val nissanBackends: NissanBackendFactory,
    private val demoBackends: DemoBackend.Factory,
    private val callLog: CallLog,
    @param:ApplicationScope private val scope: CoroutineScope,
) : SessionRepository {
    private val mutex = Mutex()
    private val _session = MutableStateFlow<SessionState>(SessionState.Restoring)
    override val session: StateFlow<SessionState> = _session.asStateFlow()

    private var active: VehicleBackend? = null

    init {
        scope.launch { restore() }
    }

    private suspend fun restore() = mutex.withLock {
        val stored = tokenStore.load()
        when {
            stored == null -> _session.value = SessionState.SignedOut
            stored.brand == Brand.DEMO -> activate(demoBackends.create())
            stored.refreshToken == null || stored.userId == null -> clearLocked()
            else -> {
                val backend = nissanBackend(KamereonTokens(null, stored.refreshToken, null), stored.userId)
                try {
                    backend.tokens.accessToken()
                    activate(backend.api)
                } catch (_: SessionExpiredException) {
                    clearLocked()
                } catch (_: ApiException) {
                    // Offline or a server fault: keep the session and refresh again on the first call.
                    activate(backend.api)
                }
            }
        }
    }

    override suspend fun signInNissan(email: String, password: String): SignInResult {
        return when (val result = nissanAuth.signIn(email, password)) {
            is NissanSignIn.Success -> mutex.withLock {
                clearLocked()
                tokenStore.save(StoredSession(Brand.NISSAN, result.tokens.refreshToken, result.userId))
                activate(nissanBackend(result.tokens, result.userId).api)
                SignInResult.Success
            }
            NissanSignIn.WrongCredentials -> SignInResult.WrongCredentials
            is NissanSignIn.Failed -> SignInResult.Failed(result.error)
        }
    }

    override suspend fun startDemo() = mutex.withLock {
        clearLocked()
        tokenStore.save(StoredSession(Brand.DEMO))
        activate(demoBackends.create())
    }

    override suspend fun signOut() = mutex.withLock {
        active?.let { backend ->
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

    private suspend fun activate(backend: VehicleBackend) {
        active = backend
        vehicles.attach(backend)
        _session.value = SessionState.SignedIn(backend.brand)
    }

    private suspend fun clearLocked() {
        active = null
        vehicles.reset()
        tokenStore.clear()
        settings.clear()
        callLog.clear()
        _session.value = SessionState.SignedOut
    }

    private fun nissanBackend(tokens: KamereonTokens, userId: String): NissanSession {
        lateinit var session: NissanSession
        session = nissanBackends.create(
            tokens = tokens,
            userId = userId,
            onRefreshTokenChanged = { refreshToken -> tokenStore.save(StoredSession(Brand.NISSAN, refreshToken, userId)) },
            onSessionExpired = { scope.launch { expire(session.api) } },
        )
        return session
    }

    private suspend fun expire(backend: VehicleBackend) = mutex.withLock {
        if (active === backend) clearLocked()
    }

    private companion object {
        const val REVOKE_TIMEOUT_MS = 5_000L
    }
}
