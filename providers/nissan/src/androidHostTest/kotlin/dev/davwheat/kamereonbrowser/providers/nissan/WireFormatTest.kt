package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.Redactor
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.di.AndroidNetProviders
import dev.davwheat.kamereonbrowser.providers.net.kamereonHttpClient
import dev.davwheat.kamereonbrowser.providers.net.withPath
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import io.ktor.http.Url
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf

/**
 * Sends the sign-in flow and Kamereon calls through the real OkHttp engine, and compares what reaches the socket with
 * what the OkHttp-only app sent, captured before the move to Ktor. Header order isn't compared.
 */
internal class WireFormatTest {
    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()
    private var batteryCalls = 0
    private val defaultLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.UK)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(requests) { requests += request }
                return route(request)
            }
        }
        server.start()
    }

    @AfterTest
    fun tearDown() {
        server.close()
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `requests reach the server exactly as OkHttp sent them`() = runBlocking {
        val clock = MutableClock()
        val engine = object : AndroidNetProviders {}.provideHttpClientEngine()
        val http = HttpTransport(kamereonHttpClient(engine), CallLog(Redactor(setOf(NissanRedaction)), clock))
        val hosts = NissanHosts(
            oneId = Url(server.url("/oneid/").toString()),
            bff = Url(server.url("/bff-web/").toString()),
            car = Url(server.url("/car-adapter/").toString()),
            user = Url(server.url("/user-adapter/").toString()),
            poll = Url(server.url("/poll/").toString()),
        )
        val auth = NissanAuth(http, hosts, clock)
        assertTrue(auth.signIn("owner+x@example.com", "p@ss word&=+%\u00e9") is NissanSignIn.Success)
        auth.refresh("rt")
        auth.revoke("rt2")
        val tokens = KamereonTokenManager(KamereonTokens("at", "rt", clock.now + 3000.seconds), clock, auth::refresh, {}, {})
        val client = KamereonClient(http, tokens, hosts.bff)
        val battery = hosts.bff.withPath("v3", "cars", "VIN1", "battery-status").apply {
            addQueryParameter("canGen", "C1A_HS EVO")
            addQueryParameter("x", "a+b/c:d \u00e9~*'!")
        }.build()
        client.get("battery", battery)
        client.post("hvac", hosts.car.withPath("v1", "cars", "VIN1", "actions", "hvac-start").build(), buildJsonObject { put("data", "x") })

        assertEquals(EXPECTED, describe(requests))
    }

    private fun route(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
        "/oneid/oauth2/authorize" ->
            if (request.url.queryParameter("sessionDataKey") == null) {
                html(LOGIN_PAGE).newBuilder().addHeader("Set-Cookie", "JSESSIONID=abc; Path=/").build()
            } else {
                html("""<form method="post" action="com://wso2.service.nci"><input type="hidden" name="code"value="code-1"/></form>""")
            }
        "/oneid/commonauth" -> MockResponse(302, headersOf("Location", "/oneid/oauth2/authorize?sessionDataKey=sdk-123"), "")
        "/oneid/oauth2/token" -> json("""{"id_token":"id.token"}""")
        "/bff-web/v1/oauth2/access_token" -> json("""{"access_token":"at","refresh_token":"rt","expires_in":3600}""")
        "/bff-web/v1/oauth2/refresh-token" -> json("""{"access_token":"at2","refresh_token":"rt2","expires_in":3600}""")
        "/bff-web/v1/oauth2/revoke/refresh-token" -> json("{}")
        "/user-adapter/v1/users/current" -> json("""{"userId":"u"}""")
        "/bff-web/v3/cars/VIN1/battery-status" ->
            if (++batteryCalls == 1) json("{}", 401) else json("""{"data":{"attributes":{"batteryLevel":1}}}""")
        "/car-adapter/v1/cars/VIN1/actions/hvac-start" -> json("""{"data":{"id":"a1"}}""")
        else -> json("{}", 404)
    }

    private fun describe(requests: List<RecordedRequest>): String = requests.joinToString("\n\n") { request ->
        val headers = request.headers.map { (name, value) -> "$name: $value" }.sorted()
        (listOf(request.requestLine) + headers + "BODY: ${request.body?.utf8().orEmpty()}").joinToString("\n")
    }.replace(":${server.port}", ":PORT").replace(RANDOM_PARAMETER, "$1=X") + "\n"

    private fun json(body: String, code: Int = 200) = MockResponse(code, headersOf("Content-Type", "application/vnd.api+json"), body)

    private fun html(body: String) = MockResponse(200, headersOf("Content-Type", "text/html"), body)

    private companion object {
        val RANDOM_PARAMETER = Regex("(state|code_challenge|code_verifier)=[A-Za-z0-9_-]+")

        const val LOGIN_PAGE = """<html><body><form id="loginForm" action="../commonauth" method="post">
            <input type="hidden" name='sessionDataKey' value='sdk 1+2/3'><input type="hidden" name="regionCode" value="EU">
            </form></body></html>"""

        val EXPECTED = """
GET /oneid/oauth2/authorize?response_type=code&client_id=ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a&redirect_uri=com%3A%2F%2Fwso2.service.nci&state=X&scope=openid%20name%20profile%20email%20offline_access&code_challenge=X&code_challenge_method=S256&locale=en_GB&brand=Nissan&client=mynissanapp&response_mode=form_post&prompt=login HTTP/1.1
Accept-Encoding: gzip
Connection: Keep-Alive
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: 

POST /oneid/commonauth HTTP/1.1
Accept-Encoding: gzip
Connection: Keep-Alive
Content-Length: 152
Content-Type: application/x-www-form-urlencoded
Cookie: JSESSIONID=abc
Host: localhost:PORT
Origin: http://localhost
Referer: http://localhost:PORT/oneid/oauth2/authorize?response_type=code&client_id=ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a&redirect_uri=com%3A%2F%2Fwso2.service.nci&state=X&scope=openid%20name%20profile%20email%20offline_access&code_challenge=X&code_challenge_method=S256&locale=en_GB&brand=Nissan&client=mynissanapp&response_mode=form_post&prompt=login
User-Agent: okhttp/5.5.1
BODY: sessionDataKey=sdk+1%2B2%2F3&regionCode=EU&userName=owner%2Bx%40example.com&username=EU%2Fowner%2Bx%40example.com&password=p%40ss+word%26%3D%2B%25%C3%A9

GET /oneid/oauth2/authorize?sessionDataKey=sdk-123 HTTP/1.1
Accept-Encoding: gzip
Connection: Keep-Alive
Cookie: JSESSIONID=abc
Host: localhost:PORT
Referer: http://localhost:PORT/oneid/commonauth
User-Agent: okhttp/5.5.1
BODY: 

POST /oneid/oauth2/token HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Connection: Keep-Alive
Content-Length: 180
Content-Type: application/x-www-form-urlencoded
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: grant_type=authorization_code&client_id=ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a&redirect_uri=com%3A%2F%2Fwso2.service.nci&code=code-1&code_verifier=X

POST /bff-web/v1/oauth2/access_token?platform=Android HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: id.token
Connection: Keep-Alive
Content-Length: 0
Content-Type: application/vnd.api+json
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: 

GET /user-adapter/v1/users/current HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: Bearer at
Connection: Keep-Alive
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: 

POST /bff-web/v1/oauth2/refresh-token?platform=Android HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: rt
Connection: Keep-Alive
Content-Length: 35
Content-Type: application/vnd.api+json; charset=utf-8
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: {"scope":"openid profile vehicles"}

POST /bff-web/v1/oauth2/revoke/refresh-token?platform=Android HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: rt2
Connection: Keep-Alive
Content-Length: 0
Content-Type: application/vnd.api+json
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: 

GET /bff-web/v3/cars/VIN1/battery-status?canGen=C1A_HS%20EVO&x=a%2Bb%2Fc%3Ad%20%C3%A9%7E*%27%21 HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: Bearer at
Connection: Keep-Alive
Content-Type: application/vnd.api+json
Host: localhost:PORT
User-Agent: okhttp/5.5.1
isNewKMREnvironment: TRUE
BODY: 

POST /bff-web/v1/oauth2/refresh-token?platform=Android HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: rt
Connection: Keep-Alive
Content-Length: 35
Content-Type: application/vnd.api+json; charset=utf-8
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: {"scope":"openid profile vehicles"}

GET /bff-web/v3/cars/VIN1/battery-status?canGen=C1A_HS%20EVO&x=a%2Bb%2Fc%3Ad%20%C3%A9%7E*%27%21 HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: Bearer at2
Connection: Keep-Alive
Content-Type: application/vnd.api+json
Host: localhost:PORT
User-Agent: okhttp/5.5.1
X-Token-Retry: true
isNewKMREnvironment: TRUE
BODY: 

POST /car-adapter/v1/cars/VIN1/actions/hvac-start HTTP/1.1
Accept-Encoding: gzip
Accept: */*
Authorization: Bearer at2
Connection: Keep-Alive
Content-Length: 12
Content-Type: application/vnd.api+json; charset=utf-8
Host: localhost:PORT
User-Agent: okhttp/5.5.1
BODY: {"data":"x"}
""".trimStart('\n')
    }
}
