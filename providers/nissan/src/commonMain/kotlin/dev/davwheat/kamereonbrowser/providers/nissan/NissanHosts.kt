package dev.davwheat.kamereonbrowser.providers.nissan

import io.ktor.http.Url

public class NissanHosts internal constructor(
    internal val oneId: Url,
    public val bff: Url,
    public val car: Url,
    public val user: Url,
    public val poll: Url,
) {
    public companion object {
        public val Production: NissanHosts = NissanHosts(
            oneId = Url("https://login.mynissan-account.com/"),
            bff = Url("https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/"),
            car = Url("https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter/"),
            user = Url("https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter/"),
            poll = Url("https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io/"),
        )
    }
}

internal object NissanClient {
    const val CLIENT_ID = "ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a"
    const val REDIRECT_URI = "com://wso2.service.nci"
    const val SCOPE = "openid name profile email offline_access"
    const val KAMEREON_REFRESH_SCOPE = """{"scope":"openid profile vehicles"}"""
}
