package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.net.HttpTransport
import dev.zacsweers.metro.Inject
import kotlin.time.Clock

internal class NissanSession(val api: NissanApi, val tokens: KamereonTokenManager)

@Inject
public class NissanBackendFactory(
    private val http: HttpTransport,
    private val hosts: NissanHosts,
    private val auth: NissanAuth,
    private val clock: Clock,
) {
    internal fun create(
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
