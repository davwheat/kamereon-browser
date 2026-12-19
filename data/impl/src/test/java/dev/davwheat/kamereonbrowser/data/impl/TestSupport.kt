package dev.davwheat.kamereonbrowser.data.impl

import dev.davwheat.kamereonbrowser.data.impl.net.CallLog
import dev.davwheat.kamereonbrowser.data.impl.net.CallLogInterceptor
import dev.davwheat.kamereonbrowser.data.impl.net.Redactor
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanHosts
import dev.davwheat.kamereonbrowser.data.impl.session.SettingsStore
import dev.davwheat.kamereonbrowser.data.model.Section
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient

internal val BASE_INSTANT: Instant = Instant.parse("2026-12-19T09:00:00Z")

internal class MutableClock(var now: Instant = BASE_INSTANT) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this
}

/** Follows the test scheduler, so `delay` in demo code moves the clock too. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun TestScope.virtualClock(): Clock = object : Clock() {
    override fun instant(): Instant = BASE_INSTANT.plusMillis(testScheduler.currentTime)

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this
}

internal fun MockWebServer.nissanHosts() = NissanHosts(
    oneId = url("/oneid/"),
    bff = url("/bff-web/"),
    car = url("/car-adapter/"),
    user = url("/user-adapter/"),
    poll = url("/poll/"),
)

internal fun testHttpClient(log: CallLog = CallLog(Redactor(), MutableClock())): OkHttpClient =
    OkHttpClient.Builder().addInterceptor(CallLogInterceptor(log)).build()

internal fun json(body: String, code: Int = 200) =
    MockResponse(code, headersOf("Content-Type", "application/vnd.api+json"), body)

internal fun html(body: String, code: Int = 200) = MockResponse(code, headersOf("Content-Type", "text/html"), body)

internal fun redirect(location: String) = MockResponse(302, headersOf("Location", location), "")

internal class RoutingDispatcher(private val route: (RecordedRequest) -> MockResponse?) : Dispatcher() {
    val requests = java.util.concurrent.CopyOnWriteArrayList<RecordedRequest>()

    override fun dispatch(request: RecordedRequest): MockResponse {
        requests += request
        return route(request) ?: json("""{"error":"no route for ${request.url.encodedPath}"}""", 404)
    }

    fun count(path: String) = requests.count { it.url.encodedPath == path }
}

internal class InMemorySettingsStore : SettingsStore {
    private var selected: String? = null
    private val limits = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unsupported = mutableMapOf<String, MutableSet<Section>>()

    override suspend fun selectedVin(): String? = selected

    override suspend fun setSelectedVin(vin: String?) {
        selected = vin
    }

    override fun assumedChargeLimit(vin: String): Flow<Int?> = limits.map { it[vin] }

    override suspend fun setAssumedChargeLimit(vin: String, percent: Int?) {
        limits.value = if (percent == null) limits.value - vin else limits.value + (vin to percent)
    }

    private val names = MutableStateFlow<Map<String, String>>(emptyMap())

    override fun customNames(): Flow<Map<String, String>> = names

    override suspend fun setCustomName(vin: String, name: String?) {
        names.value = if (name == null) names.value - vin else names.value + (vin to name)
    }

    override suspend fun unsupportedSections(vin: String): Set<Section> = unsupported[vin].orEmpty().toSet()

    override suspend fun setUnsupported(vin: String, section: Section, unsupported: Boolean) {
        val set = this.unsupported.getOrPut(vin) { mutableSetOf() }
        if (unsupported) set += section else set -= section
    }

    override suspend fun clear() {
        selected = null
        limits.value = emptyMap()
        names.value = emptyMap()
        unsupported.clear()
    }
}
