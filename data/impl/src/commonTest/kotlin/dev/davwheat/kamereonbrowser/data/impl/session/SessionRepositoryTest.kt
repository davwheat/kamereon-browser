package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.impl.InMemorySettingsStore
import dev.davwheat.kamereonbrowser.data.impl.vehicle.CommandFollowUpFactory
import dev.davwheat.kamereonbrowser.data.impl.vehicle.CommandTiming
import dev.davwheat.kamereonbrowser.data.impl.vehicle.PinBroker
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.CodeVerification
import dev.davwheat.kamereonbrowser.providers.api.DemoBackendFactory
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.Redactor
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

// Each car group's own sign-in and restore are tested in its module, for example RenaultGatewayTest.
internal class SessionRepositoryTest {
    private class MemoryTokenStore(initial: String? = null) : TokenStore {
        var encoded: String? = initial
        var failLoad = false
        var failSave = false

        /** While set, a save waits for it before it writes. */
        var saveGate: CompletableDeferred<Unit>? = null

        override suspend fun load(): List<StoredSession> {
            if (failLoad) throw IllegalStateException("The store can't be read")
            return encoded?.let(::decodeStoredSessions).orEmpty()
        }

        override suspend fun save(sessions: List<StoredSession>) {
            if (failSave) throw IllegalStateException("The store can't be written")
            saveGate?.await()
            encoded = if (sessions.isEmpty()) null else encodeStoredSessions(sessions)
        }

        fun stored(brand: Brand): StoredSession? = encoded?.let(::decodeStoredSessions)?.firstOrNull { it.brand == brand }

        val brands: List<Brand>
            get() = encoded?.let(::decodeStoredSessions).orEmpty().map { it.brand }
    }

    private class FakeBackend(override val brand: Brand, private val vin: String = "VF1AAAAA555000001") : VehicleBackend {
        var signedOut = false

        override suspend fun vehicles() = listOf(
            Vehicle(
                vin = vin, brand = brand, modelCode = null, modelName = "ZOE", nickname = null, modelYear = null,
                color = null, pictureUrl = null, registrationNumber = null, canGeneration = null, ccsGen = null,
                crossBadged = false, isElectric = true, activeServiceIds = emptySet(),
            ),
        )

        override suspend fun battery(vehicle: Vehicle): BatteryStatus = error("not read")

        override suspend fun cockpit(vehicle: Vehicle): Cockpit = error("not read")

        override suspend fun location(vehicle: Vehicle): VehicleLocation = error("not read")

        override suspend fun climate(vehicle: Vehicle): ClimateStatus = error("not read")

        override suspend fun charges(vehicle: Vehicle): List<ChargeSession> = error("not read")

        override suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit = error("not read")

        override suspend fun send(vehicle: Vehicle, command: VehicleCommand): String? = error("not sent")

        override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState = error("not polled")

        override suspend fun signOut() {
            signedOut = true
        }
    }

    /** A car group whose answers each test scripts. It records what the session passes it. */
    private class FakeGateway(override val brands: List<Brand>) : AccountGateway {
        var signInAnswer: suspend (Brand, SessionHooks) -> SignInStep = { _, _ -> SignInStep.Ended(SignInResult.WrongCredentials) }
        var restoreAnswer: suspend (StoredSession, SessionHooks) -> Restored = { _, _ -> Restored.Expired }
        val emails = mutableListOf<String>()
        var hooks: SessionHooks? = null

        override suspend fun signIn(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep {
            emails += email
            this.hooks = hooks
            return signInAnswer(brand, hooks)
        }

        override suspend fun restore(stored: StoredSession, hooks: SessionHooks): Restored {
            this.hooks = hooks
            return restoreAnswer(stored, hooks)
        }
    }

    private val clock = MutableClock()
    private val log = CallLog(Redactor(emptySet()), clock)
    private lateinit var vehicles: VehicleRepositoryImpl

    private val nissan = FakeGateway(listOf(Brand.NISSAN))
    private val renault = FakeGateway(listOf(Brand.RENAULT, Brand.DACIA, Brand.ALPINE))
    private val hyundai = FakeGateway(listOf(Brand.HYUNDAI))

    private val settings = InMemorySettingsStore()

    private suspend fun TestScope.repository(store: TokenStore): SessionRepositoryImpl {
        vehicles = VehicleRepositoryImpl(settings, log, clock, backgroundScope, CommandFollowUpFactory(CommandTiming()), PinBroker())
        val repository = SessionRepositoryImpl(
            store, settings, vehicles, linkedSetOf(hyundai, renault, nissan),
            DemoBackendFactory { FakeBackend(Brand.DEMO) }, log, backgroundScope,
        )
        repository.session.first { it != SessionState.Restoring }
        return repository
    }

    private fun renaultSession(brand: Brand = Brand.RENAULT) = StoredSession(brand, mapOf("gigyaLoginToken" to "t", "accountId" to "a"))

    @Test
    fun `offers Nissan the three Renault group makers and Hyundai`() = runTest {
        val repository = repository(MemoryTokenStore())
        assertEquals(listOf(Brand.NISSAN, Brand.RENAULT, Brand.DACIA, Brand.ALPINE, Brand.HYUNDAI), repository.signInBrands)
    }

    @Test
    fun `a sign-in stores what the gateway returns and sends a trimmed address and attaches the cars`() = runTest {
        val store = MemoryTokenStore()
        renault.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand), renaultSession(brand)) }
        val repository = repository(store)

        assertEquals(SignInResult.Success, repository.signIn(Brand.RENAULT, "  owner@example.com ", "pw"))

        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), repository.session.value)
        assertEquals(listOf("owner@example.com"), renault.emails)
        assertEquals(renaultSession().values, store.stored(Brand.RENAULT)!!.values)
        vehicles.refreshVehicles()
        assertEquals(1, (vehicles.vehicles.first { it is Loadable.Ready } as Loadable.Ready).value.size)
    }

    @Test
    fun `a sign-in that ends stores nothing and stays signed out`() = runTest {
        val store = MemoryTokenStore()
        val repository = repository(store)

        renault.signInAnswer = { brand, _ -> SignInStep.Ended(SignInResult.NoAccountForBrand(brand)) }
        assertEquals(SignInResult.NoAccountForBrand(Brand.ALPINE), repository.signIn(Brand.ALPINE, "owner@example.com", "x"))
        renault.signInAnswer = { _, _ -> SignInStep.Ended(SignInResult.AccountLocked) }
        assertEquals(SignInResult.AccountLocked, repository.signIn(Brand.RENAULT, "owner@example.com", "x"))

        assertNull(store.encoded)
        assertEquals(SessionState.SignedOut, repository.session.value)
    }

    @Test
    fun `an emailed code survives a wrong code and finishes the sign-in with the trimmed code`() = runTest {
        val store = MemoryTokenStore()
        val codes = mutableListOf<String>()
        renault.signInAnswer = { brand, _ ->
            SignInStep.CodeRequired(
                "o***@e***.com",
                CodeVerification { code ->
                    codes += code
                    if (code == "111111") SignInStep.Ended(SignInResult.WrongCode) else SignInStep.SignedIn(FakeBackend(brand), renaultSession(brand))
                },
            )
        }
        val repository = repository(store)

        assertEquals(SignInResult.CodeRequired("o***@e***.com"), repository.signIn(Brand.RENAULT, "owner@example.com", "pw"))
        assertNull(store.encoded)
        assertEquals(SignInResult.WrongCode, repository.submitCode("111111"))
        assertEquals(SignInResult.Success, repository.submitCode(" 222222 "))

        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), repository.session.value)
        assertEquals(listOf("111111", "222222"), codes)
        assertEquals(listOf(Brand.RENAULT), store.brands)
    }

    @Test
    fun `too many codes and a cancel both drop the pending sign-in`() = runTest {
        renault.signInAnswer = { _, _ ->
            SignInStep.CodeRequired(null, CodeVerification { SignInStep.Ended(SignInResult.CodeAttemptsExceeded) })
        }
        val repository = repository(MemoryTokenStore())

        assertEquals(SignInResult.CodeRequired(null), repository.signIn(Brand.RENAULT, "owner@example.com", "pw"))
        assertEquals(SignInResult.CodeAttemptsExceeded, repository.submitCode("1"))
        assertTrue(repository.submitCode("2") is SignInResult.Failed)

        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")
        repository.cancelSignIn()
        assertTrue(repository.submitCode("3") is SignInResult.Failed)
    }

    @Test
    fun `a stored session restores through its brand's gateway and an expired one is cleared`() = runTest {
        val stored = """{"brand":"DACIA","gigyaLoginToken":"t","personId":"p","accountId":"a"}"""
        renault.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand)) }
        val restored = repository(MemoryTokenStore(stored))
        assertEquals(SessionState.SignedIn.of(Brand.DACIA), restored.session.value)

        renault.restoreAnswer = { _, _ -> Restored.Expired }
        val store = MemoryTokenStore(stored)
        val expired = repository(store)
        assertEquals(SessionState.SignedOut, expired.session.value)
        assertNull(store.encoded)
    }

    @Test
    fun `a restored session that its backend later expires signs out`() = runTest {
        val store = MemoryTokenStore("""{"brand":"RENAULT","gigyaLoginToken":"t","personId":"p","accountId":"a"}""")
        renault.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand)) }
        val repository = repository(store)
        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), repository.session.value)

        renault.hooks!!.expire()

        assertEquals(SessionState.SignedOut, repository.session.first { it == SessionState.SignedOut })
        assertNull(store.encoded)
    }

    @Test
    fun `a backend saves its rotated credentials only while its session is active`() = runTest {
        val store = MemoryTokenStore()
        nissan.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand), StoredSession(brand, mapOf("refreshToken" to "rt-1"))) }
        val repository = repository(store)
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        val hooks = nissan.hooks!!

        hooks.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-2")))
        assertEquals("rt-2", store.stored(Brand.NISSAN)!!["refreshToken"])

        repository.signOut(Brand.NISSAN)
        hooks.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-3")))
        assertNull(store.encoded)
    }

    @Test
    fun `a store that can't be read starts signed out instead of crashing`() = runTest {
        val store = MemoryTokenStore("""{"brand":"RENAULT","gigyaLoginToken":"t","accountId":"a"}""").apply { failLoad = true }

        val repository = repository(store)

        assertEquals(SessionState.SignedOut, repository.session.value)
    }

    @Test
    fun `a store that can't save keeps a restored or new session active`() = runTest {
        val store = MemoryTokenStore("""{"brand":"RENAULT","gigyaLoginToken":"t","accountId":"a"}""").apply { failSave = true }
        renault.restoreAnswer = { session, hooks ->
            hooks.save(StoredSession(session.brand, mapOf("gigyaLoginToken" to "t2", "accountId" to "a")))
            Restored.Active(FakeBackend(session.brand))
        }
        val restored = repository(store)
        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), restored.session.value)

        nissan.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand), StoredSession(brand, mapOf("refreshToken" to "rt-1"))) }
        assertEquals(SignInResult.Success, restored.signIn(Brand.NISSAN, "owner@example.com", "pw"))
        nissan.hooks!!.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-2")))
        assertEquals(SessionState.SignedIn.of(Brand.NISSAN, Brand.RENAULT), restored.session.value)
    }

    @Test
    fun `a gateway that fails unexpectedly while restoring never leaves the session restoring`() = runTest {
        val store = MemoryTokenStore("""{"brand":"RENAULT","gigyaLoginToken":"t","accountId":"a"}""")
        renault.restoreAnswer = { _, _ -> throw IllegalStateException("unexpected") }

        val repository = repository(store)

        assertEquals(SessionState.SignedOut, repository.session.value)
    }

    @Test
    fun `a save that began before a sign-out leaves nothing stored after it`() = runTest {
        val store = MemoryTokenStore()
        nissan.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand), StoredSession(brand, mapOf("refreshToken" to "rt-1"))) }
        val repository = repository(store)
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        val hooks = nissan.hooks!!

        val gate = CompletableDeferred<Unit>()
        store.saveGate = gate
        val saving = launch { hooks.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-2"))) }
        runCurrent()
        val signingOut = launch { repository.signOut(Brand.NISSAN) }
        runCurrent()
        gate.complete(Unit)
        saving.join()
        signingOut.join()

        assertEquals(SessionState.SignedOut, repository.session.value)
        assertNull(store.encoded)
    }

    @Test
    fun `the demo still works`() = runTest {
        val store = MemoryTokenStore()
        val repository = repository(store)
        repository.startDemo()
        assertEquals(SessionState.SignedIn.of(Brand.DEMO), repository.session.value)
        assertEquals(listOf(Brand.DEMO), store.brands)

        val restored = repository(MemoryTokenStore(store.encoded))
        assertEquals(SessionState.SignedIn.of(Brand.DEMO), restored.session.value)
    }

    private fun nissanSignsIn(token: String = "rt-1", vin: String = NISSAN_VIN) {
        nissan.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand, vin), StoredSession(brand, mapOf("refreshToken" to token))) }
    }

    private fun renaultSignsIn() {
        renault.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand, RENAULT_VIN), renaultSession(brand)) }
    }

    /** Waits until the car list shows exactly [vins]; a test that never sees them times out. */
    private suspend fun assertCars(vararg vins: String) {
        vehicles.vehicles.first { it is Loadable.Ready && !it.refreshing && it.value.map(Vehicle::vin) == vins.toList() }
    }

    @Test
    fun `two accounts stay signed in together and both restore at the next launch`() = runTest {
        val store = MemoryTokenStore()
        nissanSignsIn()
        renaultSignsIn()
        val repository = repository(store)

        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN, Brand.RENAULT), repository.session.value)
        assertEquals(listOf(Brand.NISSAN, Brand.RENAULT), store.brands)
        assertCars(NISSAN_VIN, RENAULT_VIN)

        nissan.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand, NISSAN_VIN)) }
        renault.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand, RENAULT_VIN)) }
        val restored = repository(MemoryTokenStore(store.encoded))
        assertEquals(SessionState.SignedIn.of(Brand.NISSAN, Brand.RENAULT), restored.session.value)
        assertCars(NISSAN_VIN, RENAULT_VIN)
    }

    @Test
    fun `a session stored by the single-account version restores as one account and is kept in the new shape`() = runTest {
        val store = MemoryTokenStore("""{"brand":"RENAULT","gigyaLoginToken":"t","accountId":"a"}""")
        renault.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand)) }

        val repository = repository(store)

        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), repository.session.value)
        assertEquals("t", store.stored(Brand.RENAULT)!!["gigyaLoginToken"])
        assertTrue(store.encoded!!.contains("\"sessions\""))
    }

    @Test
    fun `signing in to a maker that's already signed in replaces only that account`() = runTest {
        val store = MemoryTokenStore()
        renaultSignsIn()
        val repository = repository(store)
        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")
        nissanSignsIn("rt-1")
        repository.signIn(Brand.NISSAN, "first@example.com", "pw")
        nissanSignsIn("rt-9")
        repository.signIn(Brand.NISSAN, "second@example.com", "pw")

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN, Brand.RENAULT), repository.session.value)
        assertEquals("rt-9", store.stored(Brand.NISSAN)!!["refreshToken"])
        assertEquals(renaultSession().values, store.stored(Brand.RENAULT)!!.values)
    }

    @Test
    fun `signing out of one account keeps the other account its store entry its cars and its settings`() = runTest {
        val store = MemoryTokenStore()
        nissanSignsIn()
        renaultSignsIn()
        val repository = repository(store)
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")
        assertCars(NISSAN_VIN, RENAULT_VIN)
        vehicles.renameVehicle(NISSAN_VIN, "Leaf")
        vehicles.renameVehicle(RENAULT_VIN, "Zoe")
        vehicles.selectVehicle(RENAULT_VIN)
        log.record("GET", io.ktor.http.Url("https://example.com/a"), 200, 1, null)

        repository.signOut(Brand.RENAULT)

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN), repository.session.value)
        assertEquals(listOf(Brand.NISSAN), store.brands)
        assertCars(NISSAN_VIN)
        assertEquals(mapOf(NISSAN_VIN to "Leaf"), settings.customNamesNow)
        assertEquals(NISSAN_VIN, vehicles.selectedVin.value)
        assertEquals(1, log.entries.value.size)

        repository.signOut(Brand.NISSAN)
        assertEquals(SessionState.SignedOut, repository.session.value)
        assertNull(store.encoded)
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun `signing out of everything revokes every account and clears the store`() = runTest {
        val store = MemoryTokenStore()
        val backends = mutableListOf<FakeBackend>()
        nissan.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand, NISSAN_VIN).also(backends::add), StoredSession(brand)) }
        renault.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand, RENAULT_VIN).also(backends::add), renaultSession(brand)) }
        val repository = repository(store)
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")

        repository.signOutOfEverything()

        assertEquals(SessionState.SignedOut, repository.session.value)
        assertTrue(backends.all { it.signedOut })
        assertNull(store.encoded)
    }

    @Test
    fun `an expired account goes on its own and leaves a notice until the owner acknowledges it`() = runTest {
        val store = MemoryTokenStore()
        nissanSignsIn()
        renaultSignsIn()
        val repository = repository(store)
        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")
        val renaultHooks = renault.hooks!!
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")

        renaultHooks.expire()
        repository.session.first { it == SessionState.SignedIn.of(Brand.NISSAN) }

        assertEquals(listOf(Brand.RENAULT), repository.endedSignIns.value)
        assertEquals(listOf(Brand.NISSAN), store.brands)
        assertCars(NISSAN_VIN)

        repository.acknowledgeEndedSignIn(Brand.RENAULT)
        assertEquals(emptyList(), repository.endedSignIns.value)
    }

    @Test
    fun `signing in again to a maker whose sign-in ended clears its notice`() = runTest {
        nissanSignsIn()
        renaultSignsIn()
        val repository = repository(MemoryTokenStore())
        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")
        val renaultHooks = renault.hooks!!
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        renaultHooks.expire()
        repository.endedSignIns.first { it.isNotEmpty() }

        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")

        assertEquals(emptyList(), repository.endedSignIns.value)
    }

    @Test
    fun `an old account's late expiry doesn't end the account that replaced it`() = runTest {
        nissanSignsIn("rt-1")
        val repository = repository(MemoryTokenStore())
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        val oldHooks = nissan.hooks!!
        nissanSignsIn("rt-2")
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")

        oldHooks.expire()
        runCurrent()

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN), repository.session.value)
        assertEquals(emptyList(), repository.endedSignIns.value)
    }

    @Test
    fun `two accounts that save at once both keep their rotated tokens`() = runTest {
        val store = MemoryTokenStore()
        nissanSignsIn()
        hyundai.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand, "KMHAAAAA555000001"), StoredSession(brand, mapOf("refreshToken" to "h-1"))) }
        val repository = repository(store)
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        repository.signIn(Brand.HYUNDAI, "owner@example.com", "pw")

        val gate = CompletableDeferred<Unit>()
        store.saveGate = gate
        val first = launch { nissan.hooks!!.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-2"))) }
        val second = launch { hyundai.hooks!!.save(StoredSession(Brand.HYUNDAI, mapOf("refreshToken" to "h-2"))) }
        runCurrent()
        gate.complete(Unit)
        first.join()
        second.join()

        assertEquals("rt-2", store.stored(Brand.NISSAN)!!["refreshToken"])
        assertEquals("h-2", store.stored(Brand.HYUNDAI)!!["refreshToken"])
    }

    @Test
    fun `a save that began before one account's sign-out doesn't bring it back or touch the other account`() = runTest {
        val store = MemoryTokenStore()
        nissanSignsIn()
        renaultSignsIn()
        val repository = repository(store)
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        val nissanHooks = nissan.hooks!!
        repository.signIn(Brand.RENAULT, "owner@example.com", "pw")

        val gate = CompletableDeferred<Unit>()
        store.saveGate = gate
        val saving = launch { nissanHooks.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-2"))) }
        runCurrent()
        val signingOut = launch { repository.signOut(Brand.NISSAN) }
        runCurrent()
        gate.complete(Unit)
        saving.join()
        signingOut.join()
        nissanHooks.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-3")))

        assertEquals(listOf(Brand.RENAULT), store.brands)
        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), repository.session.value)
    }

    @Test
    fun `at launch an expired account and a failing account don't stop the other from restoring`() = runTest {
        val stored = StoredSessionsFixture.of(
            StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt")),
            renaultSession(),
            StoredSession(Brand.HYUNDAI, mapOf("refreshToken" to "h")),
        )
        nissan.restoreAnswer = { _, _ -> Restored.Expired }
        renault.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand, RENAULT_VIN)) }
        hyundai.restoreAnswer = { _, _ -> throw IllegalStateException("no network") }
        val store = MemoryTokenStore(stored)

        val repository = repository(store)

        assertEquals(SessionState.SignedIn.of(Brand.RENAULT), repository.session.value)
        assertEquals(listOf(Brand.NISSAN), repository.endedSignIns.value)
        assertEquals(listOf(Brand.RENAULT, Brand.HYUNDAI), store.brands)
        assertCars(RENAULT_VIN)
    }

    @Test
    fun `accounts restore at the same time`() = runTest {
        val stored = StoredSessionsFixture.of(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt")), renaultSession())
        val bothStarted = CompletableDeferred<Unit>()
        var started = 0
        val waitForBoth: suspend (StoredSession, SessionHooks) -> Restored = { session, _ ->
            if (++started == 2) bothStarted.complete(Unit)
            bothStarted.await()
            Restored.Active(FakeBackend(session.brand, if (session.brand == Brand.NISSAN) NISSAN_VIN else RENAULT_VIN))
        }
        nissan.restoreAnswer = waitForBoth
        renault.restoreAnswer = waitForBoth

        val repository = repository(MemoryTokenStore(stored))

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN, Brand.RENAULT), repository.session.value)
    }

    @Test
    fun `the demo is offered only alone and a real sign-in ends it`() = runTest {
        val store = MemoryTokenStore()
        nissanSignsIn()
        val repository = repository(store)
        repository.startDemo()
        assertEquals(SessionState.SignedIn.of(Brand.DEMO), repository.session.value)

        val seen = mutableListOf<SessionState>()
        val watching = launch { repository.session.collect { seen += it } }
        runCurrent()
        repository.signIn(Brand.NISSAN, "owner@example.com", "pw")
        runCurrent()
        watching.cancel()

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN), repository.session.value)
        assertTrue(SessionState.SignedOut !in seen)
        assertEquals(listOf(Brand.NISSAN), store.brands)
        assertCars(NISSAN_VIN)

        repository.startDemo()
        assertEquals(SessionState.SignedIn.of(Brand.NISSAN), repository.session.value)
        assertEquals(listOf(Brand.NISSAN), store.brands)
    }

    @Test
    fun `a stored demo beside a real account isn't restored`() = runTest {
        val stored = StoredSessionsFixture.of(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt")), StoredSession(Brand.DEMO))
        nissan.restoreAnswer = { session, _ -> Restored.Active(FakeBackend(session.brand, NISSAN_VIN)) }
        val store = MemoryTokenStore(stored)

        val repository = repository(store)

        assertEquals(SessionState.SignedIn.of(Brand.NISSAN), repository.session.value)
        assertEquals(listOf(Brand.NISSAN), store.brands)
    }

    private object StoredSessionsFixture {
        fun of(vararg sessions: StoredSession) = encodeStoredSessions(sessions.toList())
    }

    private companion object {
        const val NISSAN_VIN = "SJNFAAZE1U0000001"
        const val RENAULT_VIN = "VF1AAAAA555000001"
    }
}
