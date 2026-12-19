package dev.davwheat.kamereonbrowser.data.impl.net

import dev.davwheat.kamereonbrowser.data.model.ApiError

internal open class ApiException(val error: ApiError, cause: Throwable? = null) :
    Exception("${error.endpoint}: ${error.status ?: "no status"} ${error.message}", cause) {
    val status: Int?
        get() = error.status
}

internal class SessionExpiredException(error: ApiError, cause: Throwable? = null) : ApiException(error, cause)

internal class NoDataException(val detail: String?) : Exception(detail)
