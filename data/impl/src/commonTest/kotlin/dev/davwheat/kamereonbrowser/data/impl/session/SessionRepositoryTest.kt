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
import dev.davwheat.kamereonbrowser.providers.api.decodeStoredSession
import dev.davwheat.kamereonbrowser.providers.api.encodeStoredSession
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

        override suspend fun load(): StoredSession? {
            if (failLoad) throw IllegalStateException("The store can't be read")
            return encoded?.let(::decodeStoredSession)
        }

        override suspend fun save(session: StoredSession) {
            if (failSave) throw IllegalStateException("The store can't be written")
            saveGate?.await()
            encoded = encodeStoredSession(session)
        }

        override suspend fun clear() {
            encoded = null
        }
    }

    private class FakeBackend(override val brand: Brand) : VehicleBackend {
        override suspend fun vehicles() = listOf(
            Vehicle(
                vin = "VF1AAAAA555000001", brand = brand, modelCode = null, modelName = "ZOE", nickname = null, modelYear = null,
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

    private suspend fun TestScope.repository(store: TokenStore): SessionRepositoryImpl {
        vehicles = VehicleRepositoryImpl(InMemorySettingsStore(), log, clock, backgroundScope, CommandFollowUpFactory(CommandTiming()), PinBroker())
        val repository = SessionRepositoryImpl(
            store, InMemorySettingsStore(), vehicles, linkedSetOf(hyundai, renault, nissan),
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

        assertEquals(SessionState.SignedIn(Brand.RENAULT), repository.session.value)
        assertEquals(listOf("owner@example.com"), renault.emails)
        assertEquals(renaultSession().values, store.load()!!.values)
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

        assertNull(store.load())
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
        assertNull(store.load())
        assertEquals(SignInResult.WrongCode, repository.submitCode("111111"))
        assertEquals(SignInResult.Success, repository.submitCode(" 222222 "))

        assertEquals(SessionState.SignedIn(Brand.RENAULT), repository.session.value)
        assertEquals(listOf("111111", "222222"), codes)
        assertEquals(Brand.RENAULT, store.load()!!.brand)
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
        assertEquals(SessionState.SignedIn(Brand.DACIA), restored.session.value)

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
        assertEquals(SessionState.SignedIn(Brand.RENAULT), repository.session.value)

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
        assertEquals("rt-2", store.load()!!["refreshToken"])

        repository.signOut()
        hooks.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-3")))
        assertNull(store.load())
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
        assertEquals(SessionState.SignedIn(Brand.RENAULT), restored.session.value)

        nissan.signInAnswer = { brand, _ -> SignInStep.SignedIn(FakeBackend(brand), StoredSession(brand, mapOf("refreshToken" to "rt-1"))) }
        assertEquals(SignInResult.Success, restored.signIn(Brand.NISSAN, "owner@example.com", "pw"))
        nissan.hooks!!.save(StoredSession(Brand.NISSAN, mapOf("refreshToken" to "rt-2")))
        assertEquals(SessionState.SignedIn(Brand.NISSAN), restored.session.value)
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
        val signingOut = launch { repository.signOut() }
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
        assertEquals(SessionState.SignedIn(Brand.DEMO), repository.session.value)
        assertEquals(Brand.DEMO, store.load()!!.brand)

        val restored = repository(MemoryTokenStore(store.encoded))
        assertEquals(SessionState.SignedIn(Brand.DEMO), restored.session.value)
    }
}
