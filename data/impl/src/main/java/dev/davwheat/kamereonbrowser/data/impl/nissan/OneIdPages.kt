package dev.davwheat.kamereonbrowser.data.impl.nissan

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

internal data class LoginForm(val action: HttpUrl, val hiddenFields: List<Pair<String, String>>) {
    val regionCode: String?
        get() = hiddenFields.firstOrNull { it.first == "regionCode" }?.second?.takeIf { it.isNotBlank() }
}

internal sealed interface AuthorizationOutcome {
    data class Code(val code: String) : AuthorizationOutcome

    data class Error(val error: String, val description: String?) : AuthorizationOutcome
}

/** Parses OneID pages with an HTML parser: attributes there use both quote styles and sometimes no separating space. */
internal object OneIdPages {
    private val CREDENTIAL_FIELDS = setOf("userName", "username", "password")

    fun loginForm(html: String, pageUrl: HttpUrl, defaultAction: HttpUrl): LoginForm? {
        val form = parse(html, pageUrl).selectFirst("form#loginForm, form[name=loginForm]") ?: return null
        val action = form.attr("action").takeIf { it.isNotBlank() }?.let { pageUrl.resolve(it) } ?: defaultAction
        val hidden = form.select("input[type=hidden]")
            .map { it.attr("name") to it.attr("value") }
            .filter { (name, _) -> name.isNotBlank() && name !in CREDENTIAL_FIELDS }
        return LoginForm(action, hidden)
    }

    fun outcome(html: String, pageUrl: HttpUrl): AuthorizationOutcome? {
        val document = parse(html, pageUrl)
        fun field(name: String) = document.selectFirst("input[name=$name]")?.attr("value")?.takeIf { it.isNotBlank() }
        field("code")?.let { return AuthorizationOutcome.Code(it) }
        field("error")?.let { return AuthorizationOutcome.Error(it, field("error_description")) }
        return null
    }

    fun redirectOutcome(location: String): AuthorizationOutcome? {
        val url = location.replaceFirst(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "https://").toHttpUrlOrNull() ?: return null
        url.queryParameter("code")?.takeIf { it.isNotBlank() }?.let { return AuthorizationOutcome.Code(it) }
        url.queryParameter("error")?.let { return AuthorizationOutcome.Error(it, url.queryParameter("error_description")) }
        return null
    }

    private fun parse(html: String, pageUrl: HttpUrl): Document = Jsoup.parse(html, pageUrl.toString())
}
