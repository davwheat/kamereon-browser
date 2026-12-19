package dev.davwheat.kamereonbrowser.data.impl.nissan

import dev.davwheat.kamereonbrowser.data.impl.net.ApiException
import dev.davwheat.kamereonbrowser.data.impl.net.HttpResult
import dev.davwheat.kamereonbrowser.data.impl.net.SensitiveRequest
import dev.davwheat.kamereonbrowser.data.impl.net.attributes
import dev.davwheat.kamereonbrowser.data.impl.net.fetch
import dev.davwheat.kamereonbrowser.data.impl.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.data.impl.net.string
import dev.davwheat.kamereonbrowser.data.impl.net.toApiException
import dev.davwheat.kamereonbrowser.data.impl.net.withPath
import dev.davwheat.kamereonbrowser.data.model.ApiError
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

internal sealed interface NissanSignIn {
    data class Success(val tokens: KamereonTokens, val userId: String) : NissanSignIn

    data object WrongCredentials : NissanSignIn

    data class Failed(val error: ApiError) : NissanSignIn
}

internal class NissanAuth @Inject constructor(
    private val http: OkHttpClient,
    private val hosts: NissanHosts,
    private val clock: Clock,
) {
    private val random = SecureRandom()

    suspend fun signIn(email: String, password: String): NissanSignIn = try {
        val authorized = when (val step = authorize(email.trim(), password)) {
            is AuthorizeStep.Code -> step
            is AuthorizeStep.Done -> return step.result
        }
        val idToken = exchangeCode(authorized.code, authorized.verifier)
        val grant = kamereonToken(idToken)
        val refreshToken = grant.refreshToken
            ?: throw ApiException(ApiError(ACCESS_TOKEN, 200, "The Kamereon token response has no refresh_token"))
        val userId = currentUserId(grant.accessToken)
        NissanSignIn.Success(
            KamereonTokens(grant.accessToken, refreshToken, KamereonTokenManager.expiryFor(grant.expiresInSeconds, clock)),
            userId,
        )
    } catch (e: ApiException) {
        NissanSignIn.Failed(e.error)
    }

    suspend fun refresh(refreshToken: String): TokenGrant {
        val url = hosts.bff.withPath("v1", "oauth2", "refresh-token").addQueryParameter("platform", "Android").build()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", refreshToken)
            .header("Accept", "*/*")
            .post(NissanClient.KAMEREON_REFRESH_SCOPE.toRequestBody(JSON_API_TYPE))
            .build()
        return grant(REFRESH_TOKEN, call(REFRESH_TOKEN, http, request))
    }

    suspend fun revoke(refreshToken: String) {
        val url = hosts.bff.withPath("v1", "oauth2", "revoke", "refresh-token").addQueryParameter("platform", "Android").build()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", refreshToken)
            .header("Accept", "*/*")
            .post(ByteArray(0).toRequestBody(JSON_API_TYPE))
            .build()
        call(REVOKE, http, request)
    }

    private sealed interface AuthorizeStep {
        data class Code(val code: String, val verifier: String) : AuthorizeStep

        data class Done(val result: NissanSignIn) : AuthorizeStep
    }

    private suspend fun authorize(email: String, password: String): AuthorizeStep {
        val client = http.newBuilder()
            .cookieJar(SignInCookieJar())
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val verifier = randomUrlSafe(32)
        val authorizeUrl = hosts.oneId.withPath("oauth2", "authorize")
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", NissanClient.CLIENT_ID)
            .addQueryParameter("redirect_uri", NissanClient.REDIRECT_URI)
            .addQueryParameter("state", randomUrlSafe(12))
            .addQueryParameter("scope", NissanClient.SCOPE)
            .addQueryParameter("code_challenge", codeChallenge(verifier))
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("locale", localeTag())
            .addQueryParameter("brand", "Nissan")
            .addQueryParameter("client", "mynissanapp")
            .addQueryParameter("response_mode", "form_post")
            .addQueryParameter("prompt", "login")
            .build()

        val signInPage = followRedirects(client, Request.Builder().url(authorizeUrl).get().build(), AUTHORIZE)
        authorizationResult(signInPage, verifier)?.let { return it }
        val page = signInPage as Landing.Page
        val form = OneIdPages.loginForm(page.result.body, page.result.url, hosts.oneId.resolve("commonauth")!!)
            ?: return failed(AUTHORIZE, page.result.code, "The sign-in page has no loginForm")

        val body = FormBody.Builder().apply {
            form.hiddenFields.forEach { (name, value) -> add(name, value) }
            add("userName", email)
            add("username", form.regionCode?.let { "$it/$email" } ?: email)
            add("password", password)
        }.build()
        val post = Request.Builder()
            .url(form.action)
            .header("Origin", "${hosts.oneId.scheme}://${hosts.oneId.host}")
            .header("Referer", page.result.url.toString())
            .tag(SensitiveRequest::class.java, SensitiveRequest)
            .post(body)
            .build()
        val afterPost = followRedirects(client, post, COMMONAUTH)
        authorizationResult(afterPost, verifier)?.let { return it }
        val result = (afterPost as Landing.Page).result
        return when {
            OneIdPages.loginForm(result.body, result.url, form.action) != null -> AuthorizeStep.Done(NissanSignIn.WrongCredentials)
            !result.isSuccessful -> AuthorizeStep.Done(NissanSignIn.Failed(result.toApiException(COMMONAUTH).error))
            else -> failed(COMMONAUTH, result.code, "OneID answered with a page that has neither a code nor the sign-in form")
        }
    }

    private fun authorizationResult(landing: Landing, verifier: String): AuthorizeStep? {
        val outcome = when (landing) {
            is Landing.AppRedirect -> OneIdPages.redirectOutcome(landing.location)
                ?: return failed(AUTHORIZE, landing.status, "The app redirect has neither a code nor an error")
            is Landing.Page -> OneIdPages.outcome(landing.result.body, landing.result.url) ?: return null
        }
        return when (outcome) {
            is AuthorizationOutcome.Code -> AuthorizeStep.Code(outcome.code, verifier)
            is AuthorizationOutcome.Error -> failed(AUTHORIZE, null, listOfNotNull(outcome.error, outcome.description).joinToString(": "))
        }
    }

    private fun failed(endpoint: String, status: Int?, message: String) =
        AuthorizeStep.Done(NissanSignIn.Failed(ApiError(endpoint, status, message)))

    private sealed interface Landing {
        data class Page(val result: HttpResult) : Landing

        data class AppRedirect(val location: String, val status: Int) : Landing
    }

    // Redirects are followed by hand: OkHttp can't follow the final com:// redirect, which carries the code.
    private suspend fun followRedirects(client: OkHttpClient, first: Request, endpoint: String): Landing {
        var request = first
        repeat(MAX_REDIRECTS) {
            val result = call(endpoint, client, request, requireSuccess = false)
            if (!result.isRedirect) return Landing.Page(result)
            val location = result.headers["Location"]!!
            val next = result.url.resolve(location) ?: return Landing.AppRedirect(location, result.code)
            request = Request.Builder().url(next).header("Referer", result.url.toString()).get().build()
        }
        throw ApiException(ApiError(endpoint, null, "Too many redirects"))
    }

    private suspend fun exchangeCode(code: String, verifier: String): String {
        val request = Request.Builder()
            .url(hosts.oneId.withPath("oauth2", "token").build())
            .header("Accept", "*/*")
            .post(
                FormBody.Builder()
                    .add("grant_type", "authorization_code")
                    .add("client_id", NissanClient.CLIENT_ID)
                    .add("redirect_uri", NissanClient.REDIRECT_URI)
                    .add("code", code)
                    .add("code_verifier", verifier)
                    .build(),
            )
            .build()
        val json = call(TOKEN, http, request).jsonOrThrow(TOKEN)
        return json.attributes().string("id_token")
            ?: throw ApiException(ApiError(TOKEN, 200, "The OneID token response has no id_token"))
    }

    private suspend fun kamereonToken(idToken: String): TokenGrant {
        val url = hosts.bff.withPath("v1", "oauth2", "access_token").addQueryParameter("platform", "Android").build()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", idToken)
            .header("Accept", "*/*")
            .post(EMPTY_JSON_API)
            .build()
        return grant(ACCESS_TOKEN, call(ACCESS_TOKEN, http, request))
    }

    private suspend fun currentUserId(accessToken: String): String {
        val request = Request.Builder()
            .url(hosts.user.withPath("v1", "users", "current").build())
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "*/*")
            .get()
            .build()
        return NissanParsers.userId(call(USERS_CURRENT, http, request).jsonOrThrow(USERS_CURRENT))
            ?: throw ApiException(ApiError(USERS_CURRENT, 200, "The response has no userId"))
    }

    private fun grant(endpoint: String, result: HttpResult): TokenGrant {
        val fields = result.jsonOrThrow(endpoint).attributes()
        return TokenGrant(
            accessToken = fields.string("access_token")
                ?: throw ApiException(ApiError(endpoint, result.code, "The token response has no access_token")),
            refreshToken = fields.string("refresh_token"),
            idToken = fields.string("id_token"),
            expiresInSeconds = fields["expires_in"]?.jsonPrimitive?.let { it.longOrNull ?: it.content.toLongOrNull() },
        )
    }

    private suspend fun call(
        endpoint: String,
        client: OkHttpClient,
        request: Request,
        requireSuccess: Boolean = true,
    ): HttpResult {
        val result = try {
            client.fetch(request)
        } catch (e: IOException) {
            throw e.toApiException(endpoint)
        }
        if (requireSuccess && !result.isSuccessful) throw result.toApiException(endpoint)
        return result
    }

    private fun randomUrlSafe(bytes: Int): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))

    private fun localeTag(): String {
        val locale = Locale.getDefault()
        return if (locale.language.isNotEmpty() && locale.country.isNotEmpty()) "${locale.language}_${locale.country}" else "en_GB"
    }

    companion object {
        const val AUTHORIZE = "oneid/oauth2/authorize"
        const val COMMONAUTH = "oneid/commonauth"
        const val TOKEN = "oneid/oauth2/token"
        const val ACCESS_TOKEN = "bff-web/v1/oauth2/access_token"
        const val REFRESH_TOKEN = "bff-web/v1/oauth2/refresh-token"
        const val REVOKE = "bff-web/v1/oauth2/revoke/refresh-token"
        const val USERS_CURRENT = "user-adapter/v1/users/current"
        private const val MAX_REDIRECTS = 10
        private val JSON_API_TYPE = NissanClient.JSON_API.toMediaType()
        private val EMPTY_JSON_API: RequestBody = ByteArray(0).toRequestBody(JSON_API_TYPE)

        fun codeChallenge(verifier: String): String =
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
    }
}

private class SignInCookieJar : CookieJar {
    private val cookies = ConcurrentHashMap<String, Cookie>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { this.cookies["${it.domain}|${it.path}|${it.name}"] = it }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookies.values.filter { it.expiresAt > now && it.matches(url) }
    }
}
