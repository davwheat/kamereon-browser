package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.MutableClock
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

// The session clears an expired session from the store; :data:impl tests that part.
internal class NissanGatewayTest {
    @Test
    fun `a stored Nissan session without its refresh token is cleared`() = runTest {
        val server = MockServer(RoutingDispatcher { null })
        val http = testHttpClient(server)
        val hosts = server.nissanHosts()
        val clock = MutableClock()
        val auth = NissanAuth(http, hosts, clock)
        val gateway = NissanGateway(auth, NissanBackendFactory(http, hosts, auth, clock))

        val restored = gateway.restore(StoredSession(Brand.NISSAN, mapOf(NissanGateway.USER_ID to "user-1")), SessionHooks({}, {}))

        assertEquals(Restored.Expired, restored)
        assertEquals(0, server.dispatcher.requests.size)
    }
}
