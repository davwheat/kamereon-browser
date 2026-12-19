package dev.davwheat.kamereonbrowser.data.impl.net

import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal class HttpResult(
    val code: Int,
    val url: HttpUrl,
    val headers: Headers,
    val body: String,
) {
    val isSuccessful: Boolean
        get() = code in 200..299

    val isRedirect: Boolean
        get() = code in 300..399 && headers["Location"] != null
}

internal object SensitiveRequest

internal suspend fun OkHttpClient.fetch(request: Request): HttpResult {
    val response = newCall(request).await()
    return withContext(Dispatchers.IO) {
        response.use { HttpResult(it.code, it.request.url, it.headers, it.body.string()) }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, value, _ -> value.close() }
            }
        },
    )
}

internal fun HttpUrl.withPath(vararg segments: String): HttpUrl.Builder =
    newBuilder().apply { segments.forEach(::addPathSegment) }
