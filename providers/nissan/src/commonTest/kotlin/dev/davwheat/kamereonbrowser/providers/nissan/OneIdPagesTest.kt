package dev.davwheat.kamereonbrowser.providers.nissan

import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class OneIdPagesTest {
    private val pageUrl = Url("https://login.mynissan-account.com/oauth2/authorize?client_id=x")
    private val defaultAction = Url("https://login.mynissan-account.com/commonauth")

    @Test
    fun `reads a single-quoted sessionDataKey and every hidden input`() {
        val html = """
            <html><body>
            <form id="loginForm" action="../commonauth" method="post">
              <input type="hidden" name='sessionDataKey' value='a1b2-c3d4'>
              <input type="hidden" name="regionCode" value="EU">
              <input type="hidden" name="tenantDomain" value="carbon.super"/>
              <input type="text" name="userName">
              <input type="password" name="password">
            </form>
            </body></html>
        """.trimIndent()

        val form = requireNotNull(OneIdPages.loginForm(html, pageUrl, defaultAction))

        assertEquals(
            listOf("sessionDataKey" to "a1b2-c3d4", "regionCode" to "EU", "tenantDomain" to "carbon.super"),
            form.hiddenFields,
        )
        assertEquals("EU", form.regionCode)
        assertEquals("https://login.mynissan-account.com/commonauth", form.action.toString())
    }

    @Test
    fun `falls back to commonauth when the form has no action`() {
        val html = """<form name="loginForm"><input type="hidden" name="sessionDataKey" value="k"></form>"""

        assertEquals(defaultAction, OneIdPages.loginForm(html, pageUrl, defaultAction)!!.action)
    }

    @Test
    fun `reads the code when there is no space between the attributes`() {
        val html = """<html><body onload="document.forms[0].submit()"><form method="post" action="com://wso2.service.nci">""" +
            """<input type="hidden" name="code"value="5f0e-77aa-code"/><input type="hidden" name="state"value="request_0"/>""" +
            """</form></body></html>"""

        assertEquals(AuthorizationOutcome.Code("5f0e-77aa-code"), OneIdPages.outcome(html, pageUrl))
    }

    @Test
    fun `reads an error instead of a code`() {
        val html = """<form><input type="hidden" name="error" value="access_denied"/><input type="hidden" name="error_description" value="User denied"/></form>"""

        assertEquals(AuthorizationOutcome.Error("access_denied", "User denied"), OneIdPages.outcome(html, pageUrl))
    }

    @Test
    fun `a sign-in page has no outcome`() {
        assertNull(OneIdPages.outcome("""<form id="loginForm"><input name="password"></form>""", pageUrl))
    }

    @Test
    fun `reads the code from the custom-scheme redirect`() {
        assertEquals(
            AuthorizationOutcome.Code("abc123"),
            OneIdPages.redirectOutcome("com://wso2.service.nci?code=abc123&state=request_0&session_state=x"),
        )
    }

    @Test
    fun `a stray percent sign in the redirect keeps the code readable`() {
        assertEquals(
            AuthorizationOutcome.Code("abc123"),
            OneIdPages.redirectOutcome("com://wso2.service.nci?code=abc123&error_description=100%"),
        )
        assertEquals(
            AuthorizationOutcome.Error("server_error", "50%zz off"),
            OneIdPages.redirectOutcome("com://wso2.service.nci?error=server_error&error_description=50%zz+off"),
        )
    }

    @Test
    fun `an unparseable redirect has no outcome`() {
        assertNull(OneIdPages.redirectOutcome("com://wso2.service.nci:99999?code=abc123"))
    }

    @Test
    fun `a stray percent sign in the form action still resolves`() {
        val html = """<form id="loginForm" action="../commonauth?note=100%"><input type="hidden" name="k" value="v"></form>"""

        val form = requireNotNull(OneIdPages.loginForm(html, pageUrl, defaultAction))

        assertEquals("login.mynissan-account.com", form.action.host)
        assertEquals("/commonauth", form.action.encodedPath)
    }
}
