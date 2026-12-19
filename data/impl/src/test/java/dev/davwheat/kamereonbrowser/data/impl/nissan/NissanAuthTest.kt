package dev.davwheat.kamereonbrowser.data.impl.nissan

import dev.davwheat.kamereonbrowser.data.impl.MutableClock
import dev.davwheat.kamereonbrowser.data.impl.RoutingDispatcher
import dev.davwheat.kamereonbrowser.data.impl.html
import dev.davwheat.kamereonbrowser.data.impl.json
import dev.davwheat.kamereonbrowser.data.impl.net.CallLog
import dev.davwheat.kamereonbrowser.data.impl.net.Redactor
import dev.davwheat.kamereonbrowser.data.impl.nissanHosts
import dev.davwheat.kamereonbrowser.data.impl.redirect
import dev.davwheat.kamereonbrowser.data.impl.testHttpClient
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NissanAuthTest {
    private val server = MockWebServer()
    private val log = CallLog(Redactor(), MutableClock())
    private var correctPassword = "hunter2"
    private var codeByRedirect = false

    private val loginPage = """
        <html><body>
        <form id="loginForm" action="../commonauth" method="post">
          <input type="hidden" name='sessionDataKey' value='sdk-123'>
          <input type="hidden" name="regionCode" value="EU">
          <input type="text" name="userName"><input type="password" name="password">
        </form></body></html>
    """.trimIndent()

    private val dispatcher = RoutingDispatcher { request ->
        when (request.url.encodedPath) {
            "/oneid/oauth2/authorize" -> when {
                request.url.queryParameter("sessionDataKey") == null ->
                    html(loginPage).newBuilder().addHeader("Set-Cookie", "JSESSIONID=abc; Path=/").build()
                codeByRedirect -> redirect("com://wso2.service.nci?code=code-from-redirect&state=s")
                else -> html("""<form method="post" action="com://wso2.service.nci"><input type="hidden" name="code"value="code-from-page"/></form>""")
            }
            "/oneid/commonauth" -> {
                val form = formFields(request)
                val accepted = form["password"] == correctPassword &&
                    form["username"] == "EU/owner@example.com" &&
                    form["userName"] == "owner@example.com" &&
                    form["sessionDataKey"] == "sdk-123" &&
                    request.headers["Cookie"]?.contains("JSESSIONID=abc") == true
                if (accepted) {
                    redirect("/oneid/oauth2/authorize?sessionDataKey=sdk-123")
                } else {
                    redirect("/oneid/authenticationendpoint/login.do?authFailure=true&sessionDataKey=sdk-123")
                }
            }
            "/oneid/authenticationendpoint/login.do" -> html(loginPage)
            "/oneid/oauth2/token" -> {
                val form = formFields(request)
                val expectedCode = if (codeByRedirect) "code-from-redirect" else "code-from-page"
                if (form["code"] == expectedCode && form["code_verifier"]?.length == 43) {
                    json("""{"access_token":"oneid-at","refresh_token":"oneid-rt","id_token":"id.token.jwt","expires_in":3600}""")
                } else {
                    json("""{"error":"invalid_grant"}""", 400)
                }
            }
            "/bff-web/v1/oauth2/access_token" ->
                if (request.headers["Authorization"] == "id.token.jwt") {
                    json("""{"access_token":"kam-at","refresh_token":"kam-rt","expires_in":"3600"}""")
                } else {
                    json("""{"errors":[{"detail":"bad id token"}]}""", 401)
                }
            "/user-adapter/v1/users/current" ->
                if (request.headers["Authorization"] == "Bearer kam-at") json("""{"userId":"user-42"}""") else json("{}", 401)
            else -> null
        }
    }

    @Before
    fun setUp() {
        server.dispatcher = dispatcher
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun auth() = NissanAuth(testHttpClient(log), server.nissanHosts(), MutableClock())

    @Test
    fun `signs in with form_post and exchanges the tokens`() = runTest {
        val result = auth().signIn(" owner@example.com ", "hunter2")

        assertEquals(NissanSignIn.Success::class, result::class)
        result as NissanSignIn.Success
        assertEquals("kam-at", result.tokens.accessToken)
        assertEquals("kam-rt", result.tokens.refreshToken)
        assertEquals("user-42", result.userId)

        val authorize = dispatcher.requests.first()
        assertEquals("form_post", authorize.url.queryParameter("response_mode"))
        assertEquals("login", authorize.url.queryParameter("prompt"))
        assertEquals("S256", authorize.url.queryParameter("code_challenge_method"))
        val commonauth = dispatcher.requests.single { it.url.encodedPath == "/oneid/commonauth" }
        assertTrue(commonauth.headers["Referer"]!!.contains("/oneid/oauth2/authorize"))
    }

    @Test
    fun `signs in when the code arrives as a custom-scheme redirect`() = runTest {
        codeByRedirect = true

        val result = auth().signIn("owner@example.com", "hunter2")

        assertEquals("user-42", (result as NissanSignIn.Success).userId)
    }

    @Test
    fun `reports wrong credentials when the form comes back`() = runTest {
        val result = auth().signIn("owner@example.com", "wrong")

        assertEquals(NissanSignIn.WrongCredentials, result)
        assertEquals(0, dispatcher.count("/oneid/oauth2/token"))
    }

    @Test
    fun `never logs the credentials post or the tokens`() = runTest {
        auth().signIn("owner@example.com", "hunter2")

        val logged = log.entries.value
        val commonauth = logged.single { it.maskedUrl.startsWith("/oneid/commonauth") }
        assertEquals(null, commonauth.responseBody)
        val everything = logged.joinToString { "${it.maskedUrl} ${it.responseBody}" }
        listOf("hunter2", "kam-at", "kam-rt", "id.token.jwt", "oneid-rt", "user-42", "owner@example.com", "code-from-page")
            .forEach { assertFalse("$it leaked into the log", everything.contains(it)) }
    }

    @Test
    fun `the PKCE challenge is the S256 of the verifier`() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            NissanAuth.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    private fun formFields(request: RecordedRequest): Map<String, String> =
        request.body?.utf8().orEmpty().split("&").filter { it.contains("=") }.associate {
            val (name, value) = it.split("=", limit = 2)
            java.net.URLDecoder.decode(name, "UTF-8") to java.net.URLDecoder.decode(value, "UTF-8")
        }
}
