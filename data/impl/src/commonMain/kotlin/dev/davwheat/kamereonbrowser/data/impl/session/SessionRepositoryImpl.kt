package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.data.model.SignedInAccount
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

// The app graph creates this at launch, so restoring the stored sessions starts straight away.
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
    // Held while the set of accounts changes. [restore] holds it throughout, so an expiry raised while an account
    // restores waits until that account is active, and then ends it.
    private val mutex = Mutex()
    private val _session = MutableStateFlow<SessionState>(SessionState.Restoring)
    override val session: StateFlow<SessionState> = _session.asStateFlow()

    private val _endedSignIns = MutableStateFlow<List<Brand>>(emptyList())
    override val endedSignIns: StateFlow<List<Brand>> = _endedSignIns.asStateFlow()

    private val gateways = GatewayDirectory(allGateways)

    override val signInBrands: List<Brand> = gateways.brands

    private val active = mutableMapOf<Brand, Active>()

    // Every write to the token store holds this lock, writes the whole set of [stored] sessions, and names the session
    // that it writes for. A sign-out changes that brand's owner under the same lock, so a backend's save that began
    // before it can't put the session back afterwards. Writing the whole set under one lock also means that two
    // accounts that save at once can't lose each other's rotated tokens; Hyundai's refresh tokens work only once.
    // It's separate from [mutex] because a backend saves while restore() holds [mutex].
    private val storeMutex = Mutex()
    private val owners = mutableMapOf<Brand, SessionToken>()
    private val stored = mutableMapOf<Brand, StoredSession>()

    // Lives only between a sign-in that asked for a code and the code; it's never stored.
    private var pendingCode: PendingCode? = null

    /** A backend in use, with the token that its [SessionHooks] check before they act. */
    private class Active(val backend: VehicleBackend, val token: SessionToken)

    private class SessionToken

    private class PendingCode(val brand: Brand, val verification: CodeVerification, val token: SessionToken)

    init {
        scope.launch { restore() }
    }

    private suspend fun restore() = mutex.withLock {
        try {
            val sessions = loadStored().let { all ->
                if (all.any { it.brand != Brand.DEMO }) all.filter { it.brand != Brand.DEMO } else all
            }
            storeMutex.withLock {
                stored.putAll(sessions.associateBy { it.brand })
                persistLocked()
            }
            val restored = coroutineScope { sessions.map { session -> async { restoreOne(session) } }.awaitAll() }
            restored.filterNotNull().sortedBy { it.backend.brand.ordinal }.forEach { account ->
                active[account.backend.brand] = account
                vehicles.attach(account.backend)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Whatever didn't restore stays stored for the next launch to try again.
        } finally {
            if (active.isEmpty()) _endedSignIns.value = emptyList()
            publishLocked()
        }
    }

    // One account's failure never stops the others. A transient failure keeps its stored session for the next launch.
    private suspend fun restoreOne(session: StoredSession): Active? {
        val brand = session.brand
        val token = SessionToken()
        storeMutex.withLock { owners[brand] = token }
        val restored = try {
            if (brand == Brand.DEMO) {
                Restored.Active(demoBackends.create())
            } else {
                gateways.forBrand(brand)?.restore(session, hooks(brand, token)) ?: Restored.Expired
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            storeMutex.withLock { if (owners[brand] === token) owners.remove(brand) }
            return null
        }
        return when (restored) {
            is Restored.Active -> Active(restored.backend, token)
            Restored.Expired -> {
                forgetStored(brand, token)
                noteEnded(brand)
                null
            }
        }
    }

    private fun noteEnded(brand: Brand) {
        if (brand != Brand.DEMO) _endedSignIns.update { (it + brand).distinct().sortedBy(Brand::ordinal) }
    }

    // TokenStore.load forgets a value that it can't read; a store that throws instead is treated the same way.
    private suspend fun loadStored(): List<StoredSession> = try {
        tokenStore.load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        storeMutex.withLock { writeStore(emptyList()) }
        emptyList()
    }

    override fun acknowledgeEndedSignIn(brand: Brand) {
        _endedSignIns.update { it - brand }
    }

    override suspend fun signIn(brand: Brand, email: String, password: String): SignInResult {
        val gateway = gateways.forBrand(brand)
            ?: return SignInResult.Failed(ApiError("sign-in", null, "This app can't sign in to ${brand.maker} accounts"))
        val token = SessionToken()
        pendingCode = null
        return finish(brand, gateway.signIn(brand, email.trim(), password, hooks(brand, token)), token)
    }

    override suspend fun submitCode(code: String): SignInResult {
        val pending = pendingCode
            ?: return SignInResult.Failed(ApiError("two-factor authentication", null, "No sign-in is waiting for a code"))
        return finish(pending.brand, pending.verification.submit(code.trim()), pending.token)
    }

    override suspend fun cancelSignIn() {
        pendingCode = null
    }

    private suspend fun finish(brand: Brand, step: SignInStep, token: SessionToken): SignInResult = when (step) {
        is SignInStep.SignedIn -> mutex.withLock {
            pendingCode = null
            // Stored before the old account goes, so the store never lacks this brand; the old token then no longer
            // owns the entry, so removing the old account leaves the new session in place.
            storeMutex.withLock {
                owners[brand] = token
                stored[brand] = step.stored
                persistLocked()
            }
            // Replaced without publishing, so the shell never sees a moment with no account and leaves the app.
            if (Brand.DEMO in active) {
                removeLocked(Brand.DEMO, publish = false)
                callLog.clear()
            }
            if (brand in active) removeLocked(brand, publish = false)
            active[brand] = Active(step.backend, token)
            vehicles.attach(step.backend, selectFirstCar = active.size > 1)
            _endedSignIns.update { it - brand }
            publishLocked()
            SignInResult.Success
        }
        is SignInStep.CodeRequired -> {
            pendingCode = PendingCode(brand, step.verification, token)
            SignInResult.CodeRequired(step.sentTo)
        }
        is SignInStep.Ended -> {
            if (step.result != SignInResult.WrongCode) pendingCode = null
            step.result
        }
    }

    override suspend fun startDemo() = mutex.withLock {
        if (active.isNotEmpty()) return@withLock
        pendingCode = null
        val token = SessionToken()
        val demo = StoredSession(Brand.DEMO)
        storeMutex.withLock {
            owners[Brand.DEMO] = token
            stored[Brand.DEMO] = demo
            persistLocked()
        }
        val backend = demoBackends.create()
        active[Brand.DEMO] = Active(backend, token)
        vehicles.attach(backend)
        publishLocked()
    }

    override suspend fun signOut(brand: Brand) = mutex.withLock {
        val account = active[brand] ?: return@withLock
        revoke(account.backend)
        removeLocked(brand)
    }

    override suspend fun signOutOfEverything() = mutex.withLock {
        coroutineScope {
            active.values.forEach { account -> launch { revoke(account.backend) } }
        }
        active.clear()
        storeMutex.withLock {
            owners.clear()
            stored.clear()
            persistLocked()
        }
        pendingCode = null
        endEverythingLocked()
    }

    private suspend fun revoke(backend: VehicleBackend) {
        withTimeoutOrNull(REVOKE_TIMEOUT_MS) {
            try {
                backend.signOut()
            } catch (_: ApiException) {
                // Revocation is a courtesy; the local tokens are deleted either way.
            }
        }
    }

    private suspend fun removeLocked(brand: Brand, publish: Boolean = true) {
        val account = active.remove(brand) ?: return
        forgetStored(brand, account.token)
        vehicles.detach(brand)
        if (active.isEmpty() && publish) endEverythingLocked() else if (publish) publishLocked()
    }

    private suspend fun endEverythingLocked() {
        vehicles.reset()
        settings.clear()
        callLog.clear()
        _endedSignIns.value = emptyList()
        publishLocked()
    }

    private fun publishLocked() {
        _session.value = if (active.isEmpty()) {
            SessionState.SignedOut
        } else {
            SessionState.SignedIn(active.keys.sortedBy(Brand::ordinal).map(::SignedInAccount))
        }
    }

    private suspend fun forgetStored(brand: Brand, token: SessionToken) = storeMutex.withLock {
        if (owners[brand] === token) owners.remove(brand)
        if (brand !in owners) {
            stored.remove(brand)
            persistLocked()
        }
    }

    private fun hooks(brand: Brand, token: SessionToken) = SessionHooks(
        save = { session ->
            storeMutex.withLock {
                if (owners[brand] === token) {
                    stored[brand] = session
                    persistLocked()
                }
            }
        },
        expire = { scope.launch { expire(brand, token) } },
    )

    private suspend fun expire(brand: Brand, token: SessionToken) = mutex.withLock {
        if (active[brand]?.token !== token) return@withLock
        noteEnded(brand)
        removeLocked(brand)
    }

    private suspend fun persistLocked() {
        writeStore(stored.values.sortedBy { it.brand.ordinal })
    }

    // A store that can't save leaves the sessions working until the app stops; the owner then signs in again.
    private suspend fun writeStore(sessions: List<StoredSession>) {
        try {
            tokenStore.save(sessions)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val REVOKE_TIMEOUT_MS = 5_000L
    }
}
