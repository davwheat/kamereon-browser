package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.net.HttpResult
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.SensitiveRequest
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.errorMessage
import dev.davwheat.kamereonbrowser.providers.net.formBody
import dev.davwheat.kamereonbrowser.providers.net.jsonBody
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.obj
import dev.davwheat.kamereonbrowser.providers.net.parseJsonOrNull
import dev.davwheat.kamereonbrowser.providers.net.platform.deviceLocale
import dev.davwheat.kamereonbrowser.providers.net.platform.secureRandomBytes
import dev.davwheat.kamereonbrowser.providers.net.primitive
import dev.davwheat.kamereonbrowser.providers.net.queryParameter
import dev.davwheat.kamereonbrowser.providers.net.resolve
import dev.davwheat.kamereonbrowser.providers.net.string
import dev.davwheat.kamereonbrowser.providers.net.toApiException
import dev.davwheat.kamereonbrowser.providers.net.toHttpUrlOrNull
import dev.davwheat.kamereonbrowser.providers.net.withPath
import dev.zacsweers.metro.Inject
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.offsetIn
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okio.ByteString.Companion.toByteString

/** The seven tokens that Hyundai's CCI sign-in service hands out. Every refresh can replace any of them. */
internal data class CciTokens(
    val accessToken: String,
    val refreshToken: String,
    val exchangeableAccessToken: String,
    val exchangeableRefreshToken: String,
    val nonCcsToken: String,
    val nonCcsRefreshToken: String,
    val idToken: String,
)

/** The token that the vehicle API accepts, exchanged from the CCI tokens. */
internal data class CcsToken(val token: String, val expiresAt: Instant)

internal sealed interface HyundaiSignIn {
    data class Success(val tokens: CciTokens, val ccs: CcsToken) : HyundaiSignIn

    data object WrongCredentials : HyundaiSignIn

    data object ConsentRequired : HyundaiSignIn

    data class GateRejected(val error: ApiError) : HyundaiSignIn

    data class Failed(val error: ApiError) : HyundaiSignIn
}

internal sealed interface PinOutcome {
    data class Accepted(val controlToken: String, val expiresAt: Instant) : PinOutcome

    data class Wrong(val attemptsLeft: Int?) : PinOutcome
}

/** The fingerprint gate refused a request: Hyundai changed the sign-in and the app needs an update. */
internal class HyundaiGateException(error: ApiError) : ApiException(error)

/** The CCI service no longer accepts the stored tokens, so the owner has to sign in again. */
internal class CciRejectedException(error: ApiError) : ApiException(error)

@Inject
public class HyundaiAuth(
    private val http: HttpTransport,
    private val hosts: HyundaiHosts,
    private val clock: Clock,
) {
    internal suspend fun signIn(email: String, password: String, deviceId: String): HyundaiSignIn = try {
        val code = when (val outcome = http.withSignInClient { client -> authorizationCode(client, email, password) }) {
            is CodeOutcome.Code -> outcome.code
            is CodeOutcome.Ended -> return outcome.result
        }
        val tokens = exchangeCode(code, deviceId)
        HyundaiSignIn.Success(tokens, exchangeForCcs(tokens, deviceId))
    } catch (e: HyundaiGateException) {
        HyundaiSignIn.GateRejected(e.error)
    } catch (e: ApiException) {
        HyundaiSignIn.Failed(e.error)
    }

    /**
     * Swaps the tokens for new ones. Hyundai's refresh token works once, so the caller saves the result before it
     * makes another call. Throws [CciRejectedException] when the service no longer accepts them.
     */
    internal suspend fun refresh(tokens: CciTokens, deviceId: String): CciTokens {
        val body = buildJsonObject {
            put("accessToken", tokens.accessToken)
            put("refreshToken", tokens.refreshToken)
            put("exchangeableAccessToken", tokens.exchangeableAccessToken)
            put("exchangeableRefreshToken", tokens.exchangeableRefreshToken)
            put("nonCcsToken", tokens.nonCcsToken)
            put("nonCcsRefreshToken", tokens.nonCcsRefreshToken)
            put("idToken", tokens.idToken)
        }.toString()
        val request = cciRequest(HttpMethod.Post, hosts.cci.withPath("auth", "v2", "token-refresh").build(), deviceId, body)
        val result = authCall(TOKEN_REFRESH, request, rejectingStatuses = REFRESH_REJECTING_STATUSES)
        val fields = result.jsonOrThrow(TOKEN_REFRESH) as? JsonObject ?: JsonObject(emptyMap())
        fun field(key: String, old: String) = fields.string(key) ?: old
        // HKC reads a rotated exchangeable token from the `t` cookie as well.
        val cookieToken = result.headers.getAll(HttpHeaders.SetCookie).orEmpty()
            .firstNotNullOfOrNull { COOKIE_T.find(it)?.groupValues?.get(1)?.takeIf(String::isNotEmpty) }
        return CciTokens(
            accessToken = field("accessToken", tokens.accessToken),
            refreshToken = field("refreshToken", tokens.refreshToken),
            exchangeableAccessToken = cookieToken ?: field("exchangeableAccessToken", tokens.exchangeableAccessToken),
            exchangeableRefreshToken = field("exchangeableRefreshToken", tokens.exchangeableRefreshToken),
            nonCcsToken = field("nonCcsToken", tokens.nonCcsToken),
            nonCcsRefreshToken = field("nonCcsRefreshToken", tokens.nonCcsRefreshToken),
            idToken = field("idToken", tokens.idToken),
        )
    }

    internal suspend fun exchangeForCcs(tokens: CciTokens, deviceId: String): CcsToken {
        val url = hosts.cci.withPath("auth", "v1", "token-exchange").apply { addQueryParameter("serviceType", "CCS") }.build()
        val request = cciRequest(HttpMethod.Post, url, deviceId).apply {
            header("authorization", "Bearer ${tokens.accessToken}")
            header("Authentication", tokens.nonCcsToken)
            if (tokens.exchangeableAccessToken.isNotEmpty()) {
                header("exchangeable-token", tokens.exchangeableAccessToken)
                header("non-ccs-token", tokens.nonCcsToken)
            }
        }
        val result = authCall(TOKEN_EXCHANGE, request)
        val fields = result.jsonOrThrow(TOKEN_EXCHANGE) as? JsonObject ?: JsonObject(emptyMap())
        val token = fields.string("accessToken") ?: fields.string("ccsAccessToken")
            ?: throw ApiException(ApiError(TOKEN_EXCHANGE, result.code, "The token exchange has no accessToken"))
        val expiresTime = fields.primitive("expiresTime")?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
        return CcsToken(token, ccsExpiry(expiresTime, clock.now()))
    }

    /** Asks for a control token, which the vehicle API wants before a CCS2 car's commands. */
    internal suspend fun controlToken(pin: String, deviceId: String, ccsToken: String): PinOutcome {
        val request = HttpRequestBuilder().apply {
            method = HttpMethod.Put
            url(hosts.vehicleApi.withPath("api", "v1", "user", "pin").apply { addQueryParameter("token", "") }.build())
            header("Authorization", "Bearer $ccsToken")
            header(HttpHeaders.UserAgent, HyundaiConstants.VEHICLE_USER_AGENT)
            attributes.put(SensitiveRequest, Unit)
            setBody(
                jsonBody(
                    buildJsonObject {
                        put("deviceId", deviceId)
                        put("pin", pin)
                    }.toString(),
                ),
            )
        }
        val result = execute(PIN, http, request)
        val root = parseJsonOrNull(result.body) as? JsonObject ?: JsonObject(emptyMap())
        root.string("controlToken")?.let { token ->
            val seconds = root.primitive("expiresTime")?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
            return PinOutcome.Accepted(token, clock.now() + (seconds ?: DEFAULT_CONTROL_TOKEN_SECONDS).seconds)
        }
        val failure = (root.obj("resMsg") ?: root).obj("remainCountOnFailedInfo")
        val remaining = failure?.primitive("remainCount")?.contentOrNull?.toIntOrNull()
        val code = root.string("resCode") ?: root.string("errCode")
        if (failure != null || code == INVALID_PIN || root.primitive("isMatched")?.contentOrNull == "false") {
            return PinOutcome.Wrong(remaining)
        }
        if (result.code == 401) throw CciRejectedException(ApiError(PIN, result.code, errorMessage(result.body, result.code)))
        throw ApiException(ApiError(PIN, result.code, HyundaiErrors.message(result.body) ?: errorMessage(result.body, result.code)))
    }

    private sealed interface CodeOutcome {
        data class Code(val code: String) : CodeOutcome

        data class Ended(val result: HyundaiSignIn) : CodeOutcome
    }

    private suspend fun authorizationCode(client: HttpTransport, email: String, password: String): CodeOutcome {
        val authorizeUrl = hosts.identity.withPath("auth", "api", "v2", "user", "oauth2", "authorize").apply {
            addQueryParameter("response_type", "code")
            addQueryParameter("client_id", HyundaiConstants.ONEAPP_CLIENT_ID)
            addQueryParameter("redirect_uri", HyundaiConstants.ONEAPP_REDIRECT_URI)
            addQueryParameter("lang", "en")
            addQueryParameter("state", "ccsp")
            addQueryParameter("country", "de")
        }.build()
        val page = followRedirects(client, authorizeUrl)
        if (page.code >= 500) throw page.toApiException(AUTHORIZE)
        if (page.body.contains("abusing", ignoreCase = true) || page.url.toString().contains("/error?status=400")) {
            return ended(AUTHORIZE, page.code, "Hyundai's web firewall blocked the sign-in page")
        }

        val certs = execute(CERTS, client, webRequest(HttpMethod.Get, hosts.identity.withPath("auth", "api", "v1", "accounts", "certs").build()))
        if (!certs.isSuccessful) throw certs.toApiException(CERTS)
        val key = (certs.jsonOrThrow(CERTS) as? JsonObject)?.obj("retValue")
        val modulus = key?.string("n")?.let(::decodeBase64Url)
        val exponent = key?.string("e")?.let(::decodeBase64Url)
        if (modulus == null || exponent == null) return ended(CERTS, certs.code, "The sign-in service sent no public key")

        val encrypted = rsaPkcs1Encrypt(modulus, exponent, password.encodeToByteArray()).toByteString().hex()
        val post = webRequest(HttpMethod.Post, hosts.identity.withPath("auth", "account", "signin").build()).apply {
            attributes.put(SensitiveRequest, Unit)
            setBody(
                formBody(
                    listOf(
                        "client_id" to HyundaiConstants.ONEAPP_CLIENT_ID,
                        "encryptedPassword" to "true",
                        "password" to encrypted,
                        "redirect_uri" to HyundaiConstants.ONEAPP_REDIRECT_URI,
                        "scope" to "",
                        "nonce" to "",
                        "state" to "ccsp",
                        "username" to email,
                        "connector_session_key" to "",
                        "kid" to key.string("kid").orEmpty(),
                        "_csrf" to "",
                    ),
                ),
            )
        }
        val signedIn = execute(SIGN_IN, client, post)
        if (signedIn.code >= 500) throw signedIn.toApiException(SIGN_IN)
        if (signedIn.code != 302) return ended(SIGN_IN, signedIn.code, "The sign-in service answered HTTP ${signedIn.code} instead of a redirect")
        return signInRedirect(signedIn.headers[HttpHeaders.Location].orEmpty(), signedIn.url)
    }

    private fun signInRedirect(location: String, from: Url): CodeOutcome {
        val target = from.resolve(location) ?: location.toHttpUrlOrNull()
        target?.queryParameter("code")?.takeIf { it.isNotEmpty() }?.let { return CodeOutcome.Code(it) }
        val error = target?.queryParameter("error")
        return when {
            error != null -> {
                val description = target.queryParameter("error_description")
                if (description?.trim().equals("invalid credentials", ignoreCase = true)) {
                    CodeOutcome.Ended(HyundaiSignIn.WrongCredentials)
                } else {
                    ended(SIGN_IN, 302, "The sign-in service refused: ${description ?: error}")
                }
            }
            "/web/v1/user/authorization" in location -> CodeOutcome.Ended(HyundaiSignIn.ConsentRequired)
            "authorize" in location -> CodeOutcome.Ended(HyundaiSignIn.WrongCredentials)
            else -> ended(SIGN_IN, 302, "The sign-in service redirected somewhere unexpected")
        }
    }

    private suspend fun followRedirects(client: HttpTransport, start: Url): HttpResult {
        var url = start
        repeat(MAX_REDIRECTS) {
            val result = execute(AUTHORIZE, client, webRequest(HttpMethod.Get, url))
            if (!result.isRedirect) return result
            url = result.url.resolve(result.headers[HttpHeaders.Location]!!) ?: return result
        }
        throw ApiException(ApiError(AUTHORIZE, null, "Too many redirects"))
    }

    private suspend fun exchangeCode(code: String, deviceId: String): CciTokens {
        val url = hosts.cci.withPath("auth", "v1", "token").apply { addQueryParameter("code", code) }.build()
        val result = authCall(TOKEN, cciRequest(HttpMethod.Post, url, deviceId))
        val fields = result.jsonOrThrow(TOKEN) as? JsonObject ?: JsonObject(emptyMap())
        fun required(key: String) = fields.string(key) ?: throw ApiException(ApiError(TOKEN, result.code, "The token response has no $key"))
        return CciTokens(
            accessToken = required("accessToken"),
            refreshToken = required("refreshToken"),
            exchangeableAccessToken = fields.string("exchangeableAccessToken").orEmpty(),
            exchangeableRefreshToken = fields.string("exchangeableRefreshToken").orEmpty(),
            nonCcsToken = fields.string("nonCcsToken").orEmpty(),
            nonCcsRefreshToken = fields.string("nonCcsRefreshToken").orEmpty(),
            idToken = fields.string("idToken").orEmpty(),
        )
    }

    /**
     * Throws [CciRejectedException] only for Hyundai's credential-expiry code, or for one of [rejectingStatuses]. Every
     * other failure, such as a `429` or a server fault, is temporary and keeps the session.
     */
    private suspend fun authCall(endpoint: String, request: HttpRequestBuilder, rejectingStatuses: Set<Int> = emptySet()): HttpResult {
        val result = execute(endpoint, http, request)
        if (result.isSuccessful) return result
        val code = HyundaiErrors.code(result.body)
        val error = ApiError(endpoint, result.code, HyundaiErrors.message(result.body) ?: errorMessage(result.body, result.code))
        when {
            result.code in 400..499 && code in GATE_CODES -> throw HyundaiGateException(error)
            code == CREDENTIALS_EXPIRED || result.code in rejectingStatuses -> throw CciRejectedException(error)
            else -> throw ApiException(error)
        }
    }

    private fun webRequest(method: HttpMethod, url: Url) = HttpRequestBuilder().apply {
        this.method = method
        url(url)
        header(HttpHeaders.UserAgent, HyundaiConstants.WEB_USER_AGENT)
    }

    private fun cciRequest(method: HttpMethod, url: Url, deviceId: String, body: String = "") = HttpRequestBuilder().apply {
        val now = clock.now()
        val language = deviceLocale().language.ifEmpty { "en" }
        this.method = method
        url(url)
        attributes.put(SensitiveRequest, Unit)
        header("client-id", HyundaiConstants.PACKAGE_ID)
        header("client-name", HyundaiConstants.CLIENT_NAME)
        header("client-version", HyundaiConstants.CLIENT_VERSION)
        header("client-os-code", HyundaiConstants.CLIENT_OS_CODE)
        header("client-os-version", HyundaiConstants.CLIENT_OS_VERSION)
        header("client-device-id", deviceId)
        header("client-device-model", HyundaiConstants.CLIENT_DEVICE_MODEL)
        header("client-notification-provider-type", HyundaiConstants.NOTIFICATION_PROVIDER)
        header("locale", language.uppercase())
        header("timezone", now.offsetIn(TimeZoneContext.System.currentTimeZone()).toString().let { if (it == "Z") "+00:00" else it })
        header("App-Request-Id", "${secureRandomBytes(12).toByteString().hex().uppercase()}_${deviceId.replace("-", "")}_AOS")
        header("X-Brand", HyundaiConstants.BRAND_LABEL)
        header("X-Region", HyundaiConstants.REGION)
        header(HttpHeaders.UserAgent, HyundaiConstants.CCI_USER_AGENT)
        header(HttpHeaders.Accept, "*/*")
        header(HttpHeaders.AcceptLanguage, language.lowercase())
        val timestamp = now.toEpochMilliseconds()
        header("X-Timestamp", timestamp.toString())
        header("X-Fingerprint", CciFingerprint.compute(timestamp, body))
        if (body.isNotEmpty()) setBody(jsonBody(body))
    }

    private suspend fun execute(endpoint: String, client: HttpTransport, request: HttpRequestBuilder): HttpResult = try {
        client.fetch(request)
    } catch (e: IOException) {
        throw e.toApiException(endpoint)
    }

    private fun ended(endpoint: String, status: Int?, message: String) =
        CodeOutcome.Ended(HyundaiSignIn.Failed(ApiError(endpoint, status, message)))

    internal companion object {
        const val AUTHORIZE = "idpconnect/oauth2/authorize"
        const val CERTS = "idpconnect/accounts/certs"
        const val SIGN_IN = "idpconnect/account/signin"
        const val TOKEN = "cci/auth/v1/token"
        const val TOKEN_EXCHANGE = "cci/auth/v1/token-exchange"
        const val TOKEN_REFRESH = "cci/auth/v2/token-refresh"
        const val PIN = "ccapi/api/v1/user/pin"
        const val INVALID_PIN = "4003"

        private const val MAX_REDIRECTS = 10
        private const val DEFAULT_CONTROL_TOKEN_SECONDS = 600L

        // HKC cci_fingerprint.py: 9035 is a missing header, 9036 a wrong signature, 9037 a timestamp out of range.
        val GATE_CODES = setOf("9035", "9036", "9037")

        // HKC GspaApiEU.py: 4111 means that the credentials expired and only a new sign-in helps.
        const val CREDENTIALS_EXPIRED = "4111"
        private val REFRESH_REJECTING_STATUSES = setOf(400, 401, 403)

        private val COOKIE_T = Regex("(?:^|[;,]\\s*)t=([^;]+)")

        // HKC's refresh margin and floor (const.py: CCI_TOKEN_REFRESH_MARGIN_SECONDS, CCI_TOKEN_ROTATION_FLOOR_SECONDS).
        private const val REFRESH_MARGIN_SECONDS = 360L
        private const val MINIMUM_LIFETIME_SECONDS = 300L
        private const val DEFAULT_LIFETIME_SECONDS = 3600L

        // HKC reads expiresTime as a lifetime in seconds (3600 and 86400 seen); evcc reads it as a Unix time. A value
        // after 2001 can only be a Unix time, so both readings work.
        private const val EARLIEST_UNIX_TIME = 1_000_000_000L

        fun ccsExpiry(expiresTime: Long?, now: Instant): Instant {
            val lifetime = when {
                expiresTime == null || expiresTime <= 0 -> DEFAULT_LIFETIME_SECONDS
                expiresTime >= EARLIEST_UNIX_TIME -> expiresTime - now.epochSeconds
                else -> expiresTime
            }
            return now + maxOf(lifetime - REFRESH_MARGIN_SECONDS, MINIMUM_LIFETIME_SECONDS).seconds
        }

        private fun decodeBase64Url(value: String): ByteArray? = try {
            Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(value)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
