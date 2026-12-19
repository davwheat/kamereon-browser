package dev.davwheat.kamereonbrowser.data.impl.nissan

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

internal data class NissanHosts(
    val oneId: HttpUrl,
    val bff: HttpUrl,
    val car: HttpUrl,
    val user: HttpUrl,
    val poll: HttpUrl,
) {
    companion object {
        val Production = NissanHosts(
            oneId = "https://login.mynissan-account.com/".toHttpUrl(),
            bff = "https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/".toHttpUrl(),
            car = "https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter/".toHttpUrl(),
            user = "https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter/".toHttpUrl(),
            poll = "https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io/".toHttpUrl(),
        )
    }
}

internal object NissanClient {
    const val CLIENT_ID = "ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a"
    const val REDIRECT_URI = "com://wso2.service.nci"
    const val SCOPE = "openid name profile email offline_access"
    const val KAMEREON_REFRESH_SCOPE = """{"scope":"openid profile vehicles"}"""
    const val JSON_API = "application/vnd.api+json"
}
