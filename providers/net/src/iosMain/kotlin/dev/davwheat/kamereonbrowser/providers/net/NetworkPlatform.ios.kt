package dev.davwheat.kamereonbrowser.providers.net

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import io.ktor.client.network.sockets.SocketTimeoutException
import kotlinx.io.IOException

// The same User-Agent as the Android app, so that the servers see one client. Keep it in step with the OkHttp version
// in the version catalog.
internal actual val platformUserAgent: String = "okhttp/5.5.1"

// Ktor's messages for Darwin failures carry the whole NSError, including the URL and so the VIN.
internal actual fun networkFailureMessage(e: IOException): String = when (e) {
    is DarwinHttpRequestException -> e.origin.localizedDescription
    is SocketTimeoutException -> "The request timed out."
    else -> e.message ?: e::class.simpleName ?: "IOException"
}
