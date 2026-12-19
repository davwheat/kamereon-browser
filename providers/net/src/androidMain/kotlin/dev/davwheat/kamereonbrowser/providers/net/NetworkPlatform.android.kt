package dev.davwheat.kamereonbrowser.providers.net

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import kotlinx.io.IOException
import okhttp3.OkHttp

internal actual val platformUserAgent: String = "okhttp/${OkHttp.VERSION}"

// Ktor wraps OkHttp's timeouts in its own exceptions, whose messages carry the URL. The original keeps the message
// the app showed before.
internal actual fun networkFailureMessage(e: IOException): String {
    val origin = if (e is ConnectTimeoutException || e is SocketTimeoutException) e.cause ?: e else e
    return origin.message ?: origin.javaClass.simpleName
}
