package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.net.HttpResult
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.SensitiveRequest
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.attributes
import dev.davwheat.kamereonbrowser.providers.net.emptyJsonApi
import dev.davwheat.kamereonbrowser.providers.net.formBody
import dev.davwheat.kamereonbrowser.providers.net.jsonApiText
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.platform.deviceLocale
import dev.davwheat.kamereonbrowser.providers.net.platform.secureRandomBytes
import dev.davwheat.kamereonbrowser.providers.net.resolve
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
import io.ktor.http.Url
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlinx.io.IOException
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okio.ByteString.Companion.encodeUtf8

internal sealed interface NissanSignIn {
    data class Success(val tokens: KamereonTokens, val userId: String) : NissanSignIn

    data object WrongCredentials : NissanSignIn

    data class Failed(val error: ApiError) : NissanSignIn
}

@Inject
public class NissanAuth(
    private val http: HttpTransport,
    private val hosts: NissanHosts,
    private val clock: Clock,
) {
    internal suspend fun signIn(email: String, password: String): NissanSignIn = try {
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

    internal suspend fun refresh(refreshToken: String): TokenGrant {
        val request = HttpRequestBuilder().apply {
            method = HttpMethod.Post
            url(hosts.bff.withPath("v1", "oauth2", "refresh-token").apply { addQueryParameter("platform", "Android") }.build())
            header("Authorization", refreshToken)
            header("Accept", "*/*")
            setBody(jsonApiText(NissanClient.KAMEREON_REFRESH_SCOPE))
        }
        return grant(REFRESH_TOKEN, call(REFRESH_TOKEN, http, request))
    }

    internal suspend fun revoke(refreshToken: String) {
        val request = HttpRequestBuilder().apply {
            method = HttpMethod.Post
            url(hosts.bff.withPath("v1", "oauth2", "revoke", "refresh-token").apply { addQueryParameter("platform", "Android") }.build())
            header("Authorization", refreshToken)
            header("Accept", "*/*")
            setBody(emptyJsonApi())
        }
        call(REVOKE, http, request)
    }

    private sealed interface AuthorizeStep {
        data class Code(val code: String, val verifier: String) : AuthorizeStep

        data class Done(val result: NissanSignIn) : AuthorizeStep
    }

    private suspend fun authorize(email: String, password: String): AuthorizeStep =
        http.withSignInClient { client -> authorize(client, email, password) }

    private suspend fun authorize(client: HttpTransport, email: String, password: String): AuthorizeStep {
        val verifier = randomUrlSafe(32)
        val authorizeUrl = hosts.oneId.withPath("oauth2", "authorize").apply {
            addQueryParameter("response_type", "code")
            addQueryParameter("client_id", NissanClient.CLIENT_ID)
            addQueryParameter("redirect_uri", NissanClient.REDIRECT_URI)
            addQueryParameter("state", randomUrlSafe(12))
            addQueryParameter("scope", NissanClient.SCOPE)
            addQueryParameter("code_challenge", codeChallenge(verifier))
            addQueryParameter("code_challenge_method", "S256")
            addQueryParameter("locale", localeTag())
            addQueryParameter("brand", "Nissan")
            addQueryParameter("client", "mynissanapp")
            addQueryParameter("response_mode", "form_post")
            addQueryParameter("prompt", "login")
        }.build()

        val signInPage = followRedirects(client, get(authorizeUrl), AUTHORIZE)
        authorizationResult(signInPage, verifier)?.let { return it }
        val page = signInPage as Landing.Page
        val form = OneIdPages.loginForm(page.result.body, page.result.url, hosts.oneId.resolve("commonauth")!!)
            ?: return failed(AUTHORIZE, page.result.code, "The sign-in page has no loginForm")

        val fields = form.hiddenFields + listOf(
            "userName" to email,
            "username" to (form.regionCode?.let { "$it/$email" } ?: email),
            "password" to password,
        )
        val post = HttpRequestBuilder().apply {
            method = HttpMethod.Post
            url(form.action)
            header("Origin", "${hosts.oneId.protocol.name}://${hosts.oneId.host}")
            header("Referer", page.result.url.toString())
            attributes.put(SensitiveRequest, Unit)
            setBody(formBody(fields))
        }
        val afterPost = followRedirects(client, post, COMMONAUTH)
        authorizationResult(afterPost, verifier)?.let { return it }
        val result = (afterPost as Landing.Page).result
        return when {
            OneIdPages.loginForm(result.body, result.url, form.action) != null -> AuthorizeStep.Done(NissanSignIn.WrongCredentials)
            !result.isSuccessful -> AuthorizeStep.Done(NissanSignIn.Failed(result.toApiException(COMMONAUTH).error))
            else -> failed(COMMONAUTH, result.code, "OneID answered with a page that has neither a code nor the sign-in form")
        }
    }

    private fun get(url: Url, referer: String? = null) = HttpRequestBuilder().apply {
        method = HttpMethod.Get
        url(url)
        referer?.let { header("Referer", it) }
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

    // Redirects are followed by hand: an HTTP client can't follow the final com:// redirect, which carries the code.
    private suspend fun followRedirects(client: HttpTransport, first: HttpRequestBuilder, endpoint: String): Landing {
        var request = first
        repeat(MAX_REDIRECTS) {
            val result = call(endpoint, client, request, requireSuccess = false)
            if (!result.isRedirect) return Landing.Page(result)
            val location = result.headers[HttpHeaders.Location]!!
            val next = result.url.resolve(location) ?: return Landing.AppRedirect(location, result.code)
            request = get(next, referer = result.url.toString())
        }
        throw ApiException(ApiError(endpoint, null, "Too many redirects"))
    }

    private suspend fun exchangeCode(code: String, verifier: String): String {
        val request = HttpRequestBuilder().apply {
            method = HttpMethod.Post
            url(hosts.oneId.withPath("oauth2", "token").build())
            header("Accept", "*/*")
            setBody(
                formBody(
                    listOf(
                        "grant_type" to "authorization_code",
                        "client_id" to NissanClient.CLIENT_ID,
                        "redirect_uri" to NissanClient.REDIRECT_URI,
                        "code" to code,
                        "code_verifier" to verifier,
                    ),
                ),
            )
        }
        val json = call(TOKEN, http, request).jsonOrThrow(TOKEN)
        return json.attributes().string("id_token")
            ?: throw ApiException(ApiError(TOKEN, 200, "The OneID token response has no id_token"))
    }

    private suspend fun kamereonToken(idToken: String): TokenGrant {
        val request = HttpRequestBuilder().apply {
            method = HttpMethod.Post
            url(hosts.bff.withPath("v1", "oauth2", "access_token").apply { addQueryParameter("platform", "Android") }.build())
            header("Authorization", idToken)
            header("Accept", "*/*")
            setBody(emptyJsonApi())
        }
        return grant(ACCESS_TOKEN, call(ACCESS_TOKEN, http, request))
    }

    private suspend fun currentUserId(accessToken: String): String {
        val request = HttpRequestBuilder().apply {
            method = HttpMethod.Get
            url(hosts.user.withPath("v1", "users", "current").build())
            header("Authorization", "Bearer $accessToken")
            header("Accept", "*/*")
        }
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
        client: HttpTransport,
        request: HttpRequestBuilder,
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

    private fun randomUrlSafe(bytes: Int): String = URL_SAFE.encode(secureRandomBytes(bytes))

    private fun localeTag(): String {
        val locale = deviceLocale()
        return if (locale.language.isNotEmpty() && locale.country.isNotEmpty()) "${locale.language}_${locale.country}" else "en_GB"
    }

    internal companion object {
        const val AUTHORIZE = "oneid/oauth2/authorize"
        const val COMMONAUTH = "oneid/commonauth"
        const val TOKEN = "oneid/oauth2/token"
        const val ACCESS_TOKEN = "bff-web/v1/oauth2/access_token"
        const val REFRESH_TOKEN = "bff-web/v1/oauth2/refresh-token"
        const val REVOKE = "bff-web/v1/oauth2/revoke/refresh-token"
        const val USERS_CURRENT = "user-adapter/v1/users/current"
        private const val MAX_REDIRECTS = 10
        private val URL_SAFE = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        fun codeChallenge(verifier: String): String = URL_SAFE.encode(verifier.encodeUtf8().sha256().toByteArray())
    }
}
