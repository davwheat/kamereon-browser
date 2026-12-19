package dev.davwheat.kamereonbrowser.data.impl.nissan

import java.time.Clock
import javax.inject.Inject
import okhttp3.OkHttpClient

internal class NissanSession(val api: NissanApi, val tokens: KamereonTokenManager)

internal class NissanBackendFactory @Inject constructor(
    private val http: OkHttpClient,
    private val hosts: NissanHosts,
    private val auth: NissanAuth,
    private val clock: Clock,
) {
    fun create(
        tokens: KamereonTokens,
        userId: String,
        onRefreshTokenChanged: suspend (String) -> Unit,
        onSessionExpired: suspend () -> Unit,
    ): NissanSession {
        val manager = KamereonTokenManager(tokens, clock, auth::refresh, onRefreshTokenChanged, onSessionExpired)
        val client = KamereonClient(http, manager, hosts.bff)
        return NissanSession(NissanApi(client, hosts, userId, manager, auth), manager)
    }
}
