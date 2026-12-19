package dev.davwheat.kamereonbrowser.providers.net

import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.RoutingDispatcher
import dev.davwheat.kamereonbrowser.providers.testing.redirect
import dev.davwheat.kamereonbrowser.providers.testing.testHttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.url
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

internal class HttpTransportTest {
    private fun redirectingTo(location: String): Pair<MockServer, HttpRequestBuilder> {
        val server = MockServer(RoutingDispatcher { request -> if (request.url.encodedPath == "/start") redirect(location) else null })
        return server to HttpRequestBuilder().apply { url(server.url("/start")) }
    }

    // The callers turn an IOException into an ApiException; anything else escapes them.
    @Test
    fun `a redirect to a location that can't be parsed fails as an IOException`() = runTest {
        for (location in listOf("/next?note=100%", "https://kamereon.test:99999/next")) {
            val (server, request) = redirectingTo(location)

            assertFailsWith<IOException>(location) { testHttpClient(server).fetch(request) }
        }
    }
}
