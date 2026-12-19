package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.net.HttpResult
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.array
import dev.davwheat.kamereonbrowser.providers.net.formBody
import dev.davwheat.kamereonbrowser.providers.net.int
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.obj
import dev.davwheat.kamereonbrowser.providers.net.string
import dev.davwheat.kamereonbrowser.providers.net.toApiException
import dev.davwheat.kamereonbrowser.providers.net.withPath
import dev.zacsweers.metro.Inject
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

internal sealed interface GigyaLogin {
    data class Success(val loginToken: String, val personId: String) : GigyaLogin

    data object WrongCredentials : GigyaLogin

    data object Locked : GigyaLogin

    data class PendingTwoFactor(val regToken: String) : GigyaLogin

    data class Failed(val error: ApiError) : GigyaLogin
}

internal class GigyaJwt(val token: String, val expiresAt: Instant)

/** Gigya refused the login token: the owner has to sign in again. */
internal class GigyaRejectedException(error: ApiError) : ApiException(error)

/** The state of an emailed-code check, between sending the code and the owner typing it. */
internal class TwoFactorChallenge(
    val regToken: String,
    val deviceId: String?,
    val gigyaAssertion: String,
    val phvToken: String,
    val sentTo: String?,
)

internal sealed interface TwoFactorOutcome {
    /** Gigya finished the registration. [login] is null when its answer has no session, and a new login is needed. */
    data class Verified(val login: GigyaLogin.Success?) : TwoFactorOutcome

    data object WrongCode : TwoFactorOutcome

    data object TooManyAttempts : TwoFactorOutcome
}

/**
 * Gigya, the sign-in service of Renault, Dacia, and Alpine. Gigya answers HTTP `200` to almost everything and puts the
 * outcome in the JSON field `statusCode`.
 */
@Inject
public class RenaultAuth(
    private val http: HttpTransport,
    private val hosts: RenaultHosts,
    private val clock: Clock,
) {
    internal suspend fun login(email: String, password: String): GigyaLogin {
        val json = try {
            post(
                LOGIN,
                "accounts.login",
                listOf("loginID" to email, "password" to password, "include" to "data", "APIKey" to hosts.gigyaApiKey),
            )
        } catch (e: ApiException) {
            return GigyaLogin.Failed(e.error)
        }
        if (json.statusCode == 200) return successOf(json) ?: GigyaLogin.Failed(missing(LOGIN, "sessionInfo.cookieValue or data.personId"))
        val details = json.string("errorDetails")
        return when {
            details == PENDING_TFA || json.int("errorCode") == PENDING_TFA_CODE ->
                json.string("regToken")?.let(GigyaLogin::PendingTwoFactor) ?: GigyaLogin.Failed(missing(LOGIN, "regToken"))
            details == WRONG_CREDENTIALS || json.int("errorCode") == WRONG_CREDENTIALS_CODE -> GigyaLogin.WrongCredentials
            details == LOCKED || json.int("errorCode") == LOCKED_CODE -> GigyaLogin.Locked
            else -> GigyaLogin.Failed(gigyaError(LOGIN, json))
        }
    }

    /** Throws [GigyaRejectedException] when Gigya no longer accepts [loginToken]. */
    internal suspend fun jwt(loginToken: String): GigyaJwt {
        val json = post(
            GET_JWT,
            "accounts.getJWT",
            listOf(
                "login_token" to loginToken,
                "fields" to RenaultGatewayDefaults.JWT_FIELDS,
                "expiration" to RenaultGatewayDefaults.JWT_LIFETIME_SECONDS.toString(),
                "APIKey" to hosts.gigyaApiKey,
            ),
        )
        val status = json.statusCode
        if (status != 200) {
            val error = gigyaError(GET_JWT, json)
            if (json.string("errorDetails") == UNAUTHORIZED_USER || status in REJECTED_STATUSES) throw GigyaRejectedException(error)
            throw ApiException(error)
        }
        val token = json.string("id_token") ?: throw ApiException(missing(GET_JWT, "id_token"))
        val fallback = clock.now() + RenaultGatewayDefaults.JWT_LIFETIME_SECONDS.seconds
        return GigyaJwt(token, jwtExpiry(token) ?: fallback)
    }

    internal suspend fun startTwoFactor(regToken: String): TwoFactorChallenge {
        val deviceId = deviceId()
        val init = get(INIT_TFA, "accounts.tfa.initTFA", deviceId, "APIKey" to hosts.gigyaApiKey, "regToken" to regToken, "provider" to "gigyaEmail", "mode" to "verify")
        val assertion = init.requireOk(INIT_TFA).string("gigyaAssertion") ?: throw ApiException(missing(INIT_TFA, "gigyaAssertion"))
        val emails = get(GET_EMAILS, "accounts.tfa.email.getEmails", deviceId, "APIKey" to hosts.gigyaApiKey, "gigyaAssertion" to assertion)
        val email = emails.requireOk(GET_EMAILS).array("emails")?.firstOrNull() as? JsonObject
            ?: throw ApiException(ApiError(GET_EMAILS, 200, "The account has no address for codes"))
        val emailId = email.string("id") ?: throw ApiException(missing(GET_EMAILS, "emails[0].id"))
        val sent = get(SEND_CODE, "accounts.tfa.email.sendVerificationCode", deviceId, "APIKey" to hosts.gigyaApiKey, "gigyaAssertion" to assertion, "emailID" to emailId)
        val phvToken = sent.requireOk(SEND_CODE).string("phvToken") ?: throw ApiException(missing(SEND_CODE, "phvToken"))
        return TwoFactorChallenge(regToken, deviceId, assertion, phvToken, email.string("obfuscated"))
    }

    internal suspend fun completeTwoFactor(challenge: TwoFactorChallenge, code: String): TwoFactorOutcome {
        val key = "APIKey" to hosts.gigyaApiKey
        val verified = get(
            COMPLETE_VERIFICATION, "accounts.tfa.email.completeVerification", challenge.deviceId,
            key, "gigyaAssertion" to challenge.gigyaAssertion, "phvToken" to challenge.phvToken, "code" to code,
        )
        when (verified.string("errorDetails")) {
            WRONG_CODE -> return TwoFactorOutcome.WrongCode
            TOO_MANY_CODES -> return TwoFactorOutcome.TooManyAttempts
        }
        val providerAssertion = verified.requireOk(COMPLETE_VERIFICATION).string("providerAssertion")
            ?: throw ApiException(missing(COMPLETE_VERIFICATION, "providerAssertion"))
        get(
            FINALIZE_TFA, "accounts.tfa.finalizeTFA", challenge.deviceId,
            key, "gigyaAssertion" to challenge.gigyaAssertion, "providerAssertion" to providerAssertion, "regToken" to challenge.regToken,
        ).requireOk(FINALIZE_TFA)
        val registration = get(
            FINALIZE_REGISTRATION, "accounts.finalizeRegistration", challenge.deviceId,
            key, "regToken" to challenge.regToken, "include" to "profile,data", "includeUserInfo" to "true",
        ).requireOk(FINALIZE_REGISTRATION)
        return TwoFactorOutcome.Verified(successOf(registration))
    }

    private fun successOf(json: JsonObject): GigyaLogin.Success? {
        val loginToken = json.obj("sessionInfo")?.string("cookieValue") ?: return null
        val personId = json.obj("data")?.string("personId") ?: return null
        return GigyaLogin.Success(loginToken, personId)
    }

    // Gigya sets the device ID in the `gmid` cookie. Without it the later steps may still work, because some HTTP
    // stacks keep cookies themselves, so a missing cookie isn't an error here.
    private suspend fun deviceId(): String? {
        val request = request(HttpMethod.Get, "accounts.webSdkBootstrap", "apiKey" to hosts.gigyaApiKey)
        val result = execute(BOOTSTRAP, request)
        if (!result.isSuccessful) throw result.toApiException(BOOTSTRAP)
        return result.headers.getAll(HttpHeaders.SetCookie).orEmpty()
            .firstNotNullOfOrNull { GMID.find(it)?.groupValues?.get(1) }
    }

    private suspend fun get(endpoint: String, path: String, deviceId: String?, vararg query: Pair<String, String>): JsonObject {
        val request = request(HttpMethod.Get, path, *query).apply {
            deviceId?.let { header(HttpHeaders.Cookie, "gmid=$it") }
        }
        return json(endpoint, execute(endpoint, request))
    }

    private suspend fun post(endpoint: String, path: String, fields: List<Pair<String, String>>): JsonObject {
        val request = request(HttpMethod.Post, path).apply { setBody(formBody(fields)) }
        return json(endpoint, execute(endpoint, request))
    }

    private fun request(method: HttpMethod, path: String, vararg query: Pair<String, String>) = HttpRequestBuilder().apply {
        this.method = method
        url(hosts.gigya.withPath(path).apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }.build())
    }

    private suspend fun execute(endpoint: String, request: HttpRequestBuilder): HttpResult = try {
        http.fetch(request)
    } catch (e: IOException) {
        throw e.toApiException(endpoint)
    }

    private fun json(endpoint: String, result: HttpResult): JsonObject {
        if (!result.isSuccessful) throw result.toApiException(endpoint)
        return result.jsonOrThrow(endpoint) as? JsonObject
            ?: throw ApiException(ApiError(endpoint, result.code, "The response isn't a JSON object"))
    }

    private fun JsonObject.requireOk(endpoint: String): JsonObject {
        if (statusCode != 200) throw ApiException(gigyaError(endpoint, this))
        return this
    }

    private val JsonObject.statusCode: Int?
        get() = int("statusCode")

    private fun gigyaError(endpoint: String, json: JsonObject) = ApiError(
        endpoint = endpoint,
        status = json.statusCode,
        message = listOfNotNull(json.string("errorDetails") ?: json.string("errorMessage"), json.string("errorCode")?.let { "error code $it" })
            .joinToString(", ")
            .ifEmpty { "Gigya refused the request" },
    )

    private fun missing(endpoint: String, field: String) = ApiError(endpoint, 200, "The response has no $field")

    internal companion object {
        const val LOGIN = "gigya/accounts.login"
        const val GET_JWT = "gigya/accounts.getJWT"
        const val BOOTSTRAP = "gigya/accounts.webSdkBootstrap"
        const val INIT_TFA = "gigya/accounts.tfa.initTFA"
        const val GET_EMAILS = "gigya/accounts.tfa.email.getEmails"
        const val SEND_CODE = "gigya/accounts.tfa.email.sendVerificationCode"
        const val COMPLETE_VERIFICATION = "gigya/accounts.tfa.email.completeVerification"
        const val FINALIZE_TFA = "gigya/accounts.tfa.finalizeTFA"
        const val FINALIZE_REGISTRATION = "gigya/accounts.finalizeRegistration"

        private const val PENDING_TFA = "Pending Two-Factor Authentication"
        private const val WRONG_CREDENTIALS = "invalid loginID or password"
        private const val LOCKED = "Account temporarily locked out"
        private const val UNAUTHORIZED_USER = "Unauthorized user"
        private const val WRONG_CODE = "Wrong verification code"
        private const val TOO_MANY_CODES = "Maximum allowed tries exceeded"
        private const val PENDING_TFA_CODE = 403101
        private const val WRONG_CREDENTIALS_CODE = 403042
        private const val LOCKED_CODE = 403120
        private val REJECTED_STATUSES = setOf(401, 403)
        private val GMID = Regex("(?:^|[;,]\\s*)gmid=([^;,\\s]+)")
        private val BASE64_URL = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        /** The `exp` claim of a JWT, or null when the token can't be read. */
        fun jwtExpiry(token: String): Instant? {
            val payload = token.split('.').getOrNull(1) ?: return null
            return try {
                val claims = Json.parseToJsonElement(BASE64_URL.decode(payload).decodeToString()) as? JsonObject
                claims?.get("exp")?.jsonPrimitive?.long?.let(Instant::fromEpochSeconds)
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: SerializationException) {
                null
            }
        }
    }
}
