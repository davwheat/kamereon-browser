package dev.davwheat.kamereonbrowser.providers.api

import dev.davwheat.kamereonbrowser.data.model.ApiError

public open class ApiException(public val error: ApiError, cause: Throwable? = null) :
    Exception("${error.endpoint}: ${error.status ?: "no status"} ${error.message}", cause) {
    public val status: Int?
        get() = error.status
}

public class SessionExpiredException(error: ApiError, cause: Throwable? = null) : ApiException(error, cause)

public class NoDataException(public val detail: String?) : Exception(detail)

/** The car doesn't offer the feature. Raised where the status alone doesn't say so, such as a `400` from the gateway. */
public class FeatureUnsupportedException(error: ApiError) : ApiException(error)
