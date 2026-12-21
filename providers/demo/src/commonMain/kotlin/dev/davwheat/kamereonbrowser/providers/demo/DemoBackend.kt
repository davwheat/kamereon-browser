package dev.davwheat.kamereonbrowser.providers.demo

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.ApplicationScope
import dev.davwheat.kamereonbrowser.providers.api.DemoBackendFactory
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.addPathSegment
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.decodedPathSegments
import dev.davwheat.kamereonbrowser.providers.net.util.AtomicMap
import dev.davwheat.kamereonbrowser.providers.nissan.NissanHosts
import dev.davwheat.kamereonbrowser.providers.nissan.NissanParsers
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * An in-memory account with three cars modelled on the generations in docs/nissan-vehicles.md. Responses are built in the
 * Nissan wire format and read back with the real parsers, so demo mode exercises the same code paths.
 */
internal class DemoBackend(
    private val log: CallLog,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val random: Random,
    private val hosts: NissanHosts = NissanHosts.Production,
) : VehicleBackend {
    override val brand = Brand.DEMO

    private val mutex = Mutex()
    private val cars: Map<String, DemoCar> = DemoFleet.create(clock.now()).associateBy { it.vin }
    private val actions = AtomicMap<String, String>()

    override suspend fun vehicles(): List<Vehicle> {
        respond("GET", hosts.user, listOf("v1", "users", "current")) { buildJsonObject { put("userId", DEMO_USER_ID) } }
        val json = respond("GET", hosts.bff, listOf("v1", "users", DEMO_USER_ID, "vehicle")) {
            buildJsonObject {
                putJsonArray("data") { cars.values.forEach { add(it.vehicleJson()) } }
                put("driverSeatPosition", 0)
                put("refreshToken", false)
            }
        }
        return NissanParsers.vehicles(json).map { it.copy(brand = Brand.DEMO) }
    }

    override suspend fun battery(vehicle: Vehicle): BatteryStatus {
        val car = car(vehicle)
        val path = listOf("v3", "cars", car.vin, "battery-status")
        val json = respond("GET", hosts.bff, path, "canGen" to car.canGeneration) { car.batteryJson() }
        return NissanParsers.batteryV3(json)
    }

    override suspend fun cockpit(vehicle: Vehicle): Cockpit {
        val car = car(vehicle)
        return NissanParsers.cockpit(respond("GET", hosts.car, listOf("v2", "cars", car.vin, "cockpit")) { car.cockpitJson() })
    }

    override suspend fun location(vehicle: Vehicle): VehicleLocation {
        val car = car(vehicle)
        val json = respond("GET", hosts.car, listOf("v1", "cars", car.vin, "location")) {
            if (!car.hasCarFinder) throw refusal(403, "Unauthorized", "Access is denied for this resource")
            car.locationJson() ?: throw refusal(404, "Not Found", "There is no data for this vin")
        }
        return NissanParsers.location(json) ?: throw NoDataException("The car hasn't reported a position yet")
    }

    override suspend fun climate(vehicle: Vehicle): ClimateStatus {
        val car = car(vehicle)
        return NissanParsers.climate(respond("GET", hosts.car, listOf("v1", "cars", car.vin, "hvac-status")) { car.climateJson() })
    }

    override suspend fun charges(vehicle: Vehicle): List<ChargeSession> {
        val car = car(vehicle)
        val path = listOf("v1", "cars", car.vin, "charges")
        val json = respond("GET", hosts.bff, path, "start" to "20000101", "end" to "20401231") { car.chargesJson() }
        return NissanParsers.charges(json)
    }

    override suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit {
        val car = car(vehicle)
        val json = respond("GET", hosts.bff, listOf("v1", "cars", car.vin, "minimum-charge-limit")) {
            car.chargeLimitJson() ?: throw refusal(403, "Forbidden", "Access is denied for this resource")
        }
        return NissanParsers.chargeLimit(json)
    }

    override suspend fun send(vehicle: Vehicle, command: VehicleCommand): String? {
        val car = car(vehicle)
        val (host, action, type) = when (command) {
            VehicleCommand.RefreshBattery -> Triple(hosts.car, "refresh-battery-status", "RefreshBatteryStatus")
            VehicleCommand.RefreshLocation -> Triple(hosts.car, "refresh-location", "RefreshLocation")
            VehicleCommand.RefreshClimate -> Triple(hosts.car, "refresh-hvac-status", "RefreshHvacStatus")
            is VehicleCommand.StartClimate, VehicleCommand.StopClimate -> Triple(hosts.car, "hvac-start", "HvacStart")
            VehicleCommand.StartCharge, VehicleCommand.StopCharge -> Triple(hosts.car, "charging-start", "ChargingStart")
            is VehicleCommand.HornLights -> Triple(hosts.car, "horn-lights", "HornLights")
            is VehicleCommand.SetChargeLimit -> Triple(hosts.bff, "minimum-charge", "MinimumCharge")
        }
        @OptIn(ExperimentalUuidApi::class)
        val actionId = Uuid.random().toString()
        val json = respond("POST", host, listOf("v1", "cars", car.vin, "actions", action)) {
            val refused = (command is VehicleCommand.RefreshLocation && !car.hasCarFinder) ||
                (command is VehicleCommand.SetChargeLimit && car.chargeLimit == null)
            if (refused) throw refusal(403, "Forbidden", "Access is denied for this resource")
            buildJsonObject {
                putJsonObject("data") {
                    put("type", type)
                    put("id", actionId)
                }
            }
        }
        actions[actionId] = "PENDING"
        scope.launch {
            delay(random.nextLong(3_500, 6_500))
            val outcome = mutex.withLock { car.apply(command, clock.now()) }
            actions[actionId] = outcome
        }
        return NissanParsers.actionId(json)
    }

    override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState {
        val car = car(vehicle)
        val json = respond("GET", hosts.poll, listOf("v1", "cars", car.vin, "actions", "status"), "actionId" to actionId) {
            val status = actions[actionId] ?: throw refusal(404, "Not Found", "Unknown action")
            buildJsonObject {
                putJsonObject("data") {
                    put("type", "ActionStatus")
                    put("id", actionId)
                    putJsonObject("attributes") {
                        put("status", status)
                        if (status == DemoCar.REFUSED) put("errorCode", "CAR_NOT_PLUGGED")
                        put("timestamp", clock.now().toString())
                    }
                }
            }
        }
        return NissanParsers.actionState(json)
    }

    private fun car(vehicle: Vehicle): DemoCar =
        cars[vehicle.vin] ?: throw ApiException(ApiError("demo", 404, "There is no data for this vin"))

    private suspend fun respond(
        method: String,
        base: Url,
        segments: List<String>,
        vararg query: Pair<String, String?>,
        body: suspend () -> JsonObject,
    ): JsonElement {
        val latency = random.nextLong(300, 900)
        delay(latency)
        val url = URLBuilder(base).apply {
            segments.forEach(::addPathSegment)
            query.forEach { (name, value) -> value?.let { addQueryParameter(name, it) } }
        }.build()
        val endpoint = endpointLabel(base, segments)
        return try {
            val json = mutex.withLock { body() }
            log.record(method, url, 200, latency, json.toString(), "application/vnd.api+json")
            json
        } catch (refusal: DemoRefusal) {
            log.record(method, url, refusal.status, latency, refusal.json.toString(), "application/vnd.api+json")
            throw ApiException(ApiError(endpoint, refusal.status, refusal.detail))
        }
    }

    private fun endpointLabel(base: Url, segments: List<String>): String {
        val service = base.decodedPathSegments.firstOrNull { it.isNotEmpty() } ?: base.host.substringBefore('.')
        val path = segments.mapIndexed { index, segment ->
            when {
                segments.getOrNull(index - 1) == "cars" -> "{vin}"
                segments.getOrNull(index - 1) == "users" && segment != "current" -> "{userId}"
                else -> segment
            }
        }
        return (listOf(service) + path).joinToString("/")
    }

    private class DemoRefusal(val status: Int, val title: String, val detail: String) : Exception(detail) {
        val json: JsonObject = buildJsonObject {
            putJsonArray("errors") {
                add(
                    buildJsonObject {
                        put("status", title)
                        put("code", status.toString())
                        put("title", if (status == 403) "security.access" else "resource.notFound")
                        put("detail", detail)
                    },
                )
            }
        }
    }

    private fun refusal(status: Int, title: String, detail: String) = DemoRefusal(status, title, detail)

    private companion object {
        const val DEMO_USER_ID = "3f1c9e52-7d4b-4a8e-9b61-0c2d5e8f7a13"
    }
}

@Inject
@ContributesBinding(AppScope::class)
internal class InMemoryDemoBackendFactory(
    private val log: CallLog,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope,
) : DemoBackendFactory {
    override fun create(): DemoBackend = DemoBackend(log, clock, scope, Random.Default)
}
