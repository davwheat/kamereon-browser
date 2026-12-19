package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.PinPrompter
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Inject
public class HyundaiBackendFactory(
    private val http: HttpTransport,
    private val hosts: HyundaiHosts,
    private val auth: HyundaiAuth,
    private val pins: PinPrompter,
    private val clock: Clock,
) {
    internal fun session(credentials: HyundaiCredentials, hooks: SessionHooks) = HyundaiSession(
        initial = credentials,
        auth = auth,
        clock = clock,
        save = { hooks.save(HyundaiGateway.stored(it)) },
        onSessionExpired = { hooks.expire() },
    )

    internal fun api(session: HyundaiSession): HyundaiApi {
        val client = HyundaiClient(http, hosts, session, clock)
        val control = HyundaiControl(pins, clock, session.pinAttempts) { pin -> auth.controlToken(pin, session.deviceId, client.ccsToken()) }
        return HyundaiApi(client, control, clock)
    }

    @OptIn(ExperimentalUuidApi::class)
    internal fun newDeviceId(): String = Uuid.random().toString()
}

/** Hyundai Bluelink Europe: the OneApp's CCI sign-in, then the vehicle API with the exchanged CCS token. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class HyundaiGateway(
    private val auth: HyundaiAuth,
    private val backends: HyundaiBackendFactory,
) : AccountGateway {
    override val brands: List<Brand> = listOf(Brand.HYUNDAI)

    // HKC registers a device for notifications first, and falls back to a random ID when that fails. The app has no
    // use for Hyundai's notifications, so it always uses a random ID, kept with the session.
    override suspend fun signIn(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep {
        val deviceId = backends.newDeviceId()
        return when (val result = auth.signIn(email, password, deviceId)) {
            is HyundaiSignIn.Success -> {
                val credentials = HyundaiCredentials(result.tokens, result.ccs, deviceId)
                SignInStep.SignedIn(backends.api(backends.session(credentials, hooks)), stored(credentials))
            }
            HyundaiSignIn.WrongCredentials -> SignInStep.Ended(SignInResult.WrongCredentials)
            HyundaiSignIn.ConsentRequired -> SignInStep.Ended(SignInResult.ConsentRequired)
            is HyundaiSignIn.GateRejected -> SignInStep.Ended(SignInResult.AppUpdateRequired)
            is HyundaiSignIn.Failed -> SignInStep.Ended(SignInResult.Failed(result.error))
        }
    }

    override suspend fun restore(stored: StoredSession, hooks: SessionHooks): Restored {
        if (stored.brand !in brands) return Restored.Expired
        val credentials = credentials(stored) ?: return Restored.Expired
        val session = backends.session(credentials, hooks)
        return try {
            session.ccsToken()
            Restored.Active(backends.api(session))
        } catch (_: SessionExpiredException) {
            Restored.Expired
        } catch (_: ApiException) {
            // Offline, a server fault, or the fingerprint gate: keep the session, and try again on the first call.
            Restored.Active(backends.api(session))
        }
    }

    internal companion object {
        const val ACCESS_TOKEN = "cciAccessToken"
        const val REFRESH_TOKEN = "cciRefreshToken"
        const val EXCHANGEABLE_ACCESS_TOKEN = "cciExchangeableAccessToken"
        const val EXCHANGEABLE_REFRESH_TOKEN = "cciExchangeableRefreshToken"
        const val NON_CCS_TOKEN = "cciNonCcsToken"
        const val NON_CCS_REFRESH_TOKEN = "cciNonCcsRefreshToken"
        const val ID_TOKEN = "cciIdToken"
        const val CCS_TOKEN = "ccsToken"
        const val CCS_EXPIRES_AT = "ccsExpiresAt"
        const val DEVICE_ID = "deviceId"
        const val PIN_ATTEMPTS_LEFT = "pinAttemptsLeft"

        fun stored(credentials: HyundaiCredentials): StoredSession {
            val tokens = credentials.tokens
            val values = buildMap {
                put(ACCESS_TOKEN, tokens.accessToken)
                put(REFRESH_TOKEN, tokens.refreshToken)
                put(EXCHANGEABLE_ACCESS_TOKEN, tokens.exchangeableAccessToken)
                put(EXCHANGEABLE_REFRESH_TOKEN, tokens.exchangeableRefreshToken)
                put(NON_CCS_TOKEN, tokens.nonCcsToken)
                put(NON_CCS_REFRESH_TOKEN, tokens.nonCcsRefreshToken)
                put(ID_TOKEN, tokens.idToken)
                put(DEVICE_ID, credentials.deviceId)
                credentials.pinAttemptsLeft?.let { put(PIN_ATTEMPTS_LEFT, it.toString()) }
                credentials.ccs?.let {
                    put(CCS_TOKEN, it.token)
                    put(CCS_EXPIRES_AT, it.expiresAt.toString())
                }
            }
            return StoredSession(Brand.HYUNDAI, values)
        }

        fun credentials(stored: StoredSession): HyundaiCredentials? {
            val tokens = CciTokens(
                accessToken = stored[ACCESS_TOKEN] ?: return null,
                refreshToken = stored[REFRESH_TOKEN] ?: return null,
                exchangeableAccessToken = stored[EXCHANGEABLE_ACCESS_TOKEN].orEmpty(),
                exchangeableRefreshToken = stored[EXCHANGEABLE_REFRESH_TOKEN].orEmpty(),
                nonCcsToken = stored[NON_CCS_TOKEN].orEmpty(),
                nonCcsRefreshToken = stored[NON_CCS_REFRESH_TOKEN].orEmpty(),
                idToken = stored[ID_TOKEN].orEmpty(),
            )
            val ccs = stored[CCS_TOKEN]?.let { token ->
                stored[CCS_EXPIRES_AT]?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { CcsToken(token, it) }
            }
            return HyundaiCredentials(tokens, ccs, stored[DEVICE_ID] ?: return null, stored[PIN_ATTEMPTS_LEFT]?.toIntOrNull())
        }
    }
}
