package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.net.HttpResult
import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.davwheat.kamereonbrowser.providers.net.errorMessage
import dev.davwheat.kamereonbrowser.providers.net.jsonBody
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.string
import dev.davwheat.kamereonbrowser.providers.net.toApiException
import dev.davwheat.kamereonbrowser.providers.net.withPath
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlin.time.Clock
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonObject

/**
 * Calls Hyundai's vehicle API with the CCS token, or with a control token for commands that need the PIN. Renews the
 * CCS token once and replays the call when the API says that it has expired.
 */
internal class HyundaiClient(
    private val http: HttpTransport,
    private val hosts: HyundaiHosts,
    private val session: HyundaiSession,
    private val clock: Clock,
) {
    val deviceId: String
        get() = session.deviceId

    suspend fun ccsToken(): String = session.ccsToken()

    /** Returns the whole envelope: `retCode`, `resCode`, `resMsg`, and `msgId`. */
    suspend fun call(
        endpoint: String,
        method: HttpMethod,
        path: List<String>,
        ccs2Support: Int,
        body: JsonObject? = null,
        controlToken: String? = null,
    ): JsonObject {
        val url = hosts.vehicleApi.withPath(*path.toTypedArray()).build()
        fun request(ccs: String) = HttpRequestBuilder().apply {
            this.method = method
            url(url)
            val authorization = "Bearer ${controlToken ?: ccs}"
            header(HttpHeaders.Authorization, authorization)
            if (controlToken != null) header("AuthorizationCCSP", authorization)
            header("ccsp-service-id", HyundaiConstants.CCSP_SERVICE_ID)
            header("ccsp-application-id", HyundaiConstants.CCSP_APPLICATION_ID)
            header("Stamp", HyundaiStamp.at(clock.now()))
            header("ccsp-device-id", session.deviceId)
            header("Ccuccs2protocolsupport", ccs2Support.toString())
            header(HttpHeaders.UserAgent, HyundaiConstants.VEHICLE_USER_AGENT)
            if (body != null) setBody(jsonBody(body.toString()))
        }
        val ccs = session.ccsToken()
        val first = execute(endpoint, request(ccs))
        val result = if (controlToken == null && first.isTokenExpired()) {
            execute(endpoint, request(session.renewAfterUnauthorized(ccs)))
        } else {
            first
        }
        return result.envelope(endpoint)
    }

    private fun HttpResult.isTokenExpired(): Boolean =
        code == 401 || HyundaiErrors.code(body) == HyundaiErrors.AUTHENTICATION ||
            body.contains("Token is expired", ignoreCase = true)

    private fun HttpResult.envelope(endpoint: String): JsonObject {
        val code = HyundaiErrors.code(body)
        if (isSuccessful) {
            val root = jsonOrThrow(endpoint) as? JsonObject ?: JsonObject(emptyMap())
            if (root.string("retCode") != "F") return root
        }
        val message = HyundaiErrors.message(body) ?: errorMessage(body, this.code)
        if (code == HyundaiErrors.NO_DATA) throw NoDataException(message)
        if (code == null && !isSuccessful) throw toApiException(endpoint)
        throw HyundaiApiException(ApiError(endpoint, this.code, message), code)
    }

    private suspend fun execute(endpoint: String, request: HttpRequestBuilder): HttpResult = try {
        http.fetch(request)
    } catch (e: IOException) {
        throw e.toApiException(endpoint)
    }
}
