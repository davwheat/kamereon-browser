package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.api.SessionExpiredException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.withPath
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import kotlin.concurrent.Volatile
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal class NissanApi(
    private val client: KamereonClient,
    private val hosts: NissanHosts,
    private val userId: String,
    private val tokens: KamereonTokenManager,
    private val auth: NissanAuth,
) : VehicleBackend {
    override val brand = Brand.NISSAN

    @Volatile
    private var statusRoutes: List<StatusRoute> = StatusRoute.entries

    override suspend fun vehicles(): List<Vehicle> {
        val primary = parsed(VEHICLES_V1, NissanParsers::vehicles) {
            client.get(VEHICLES_V1, hosts.bff.withPath("v1", "users", userId, "vehicle").build())
        }
        return primary.getOrElse { error ->
            if (!canFallBack(error)) throw error
            parsed(VEHICLES_V5, NissanParsers::vehicles) {
                client.get(VEHICLES_V5, hosts.bff.withPath("v5", "users", userId, "cars").build())
            }.getOrElse { throw error }
        }
    }

    override suspend fun battery(vehicle: Vehicle): BatteryStatus {
        val v3Url = hosts.bff.withPath("v3", "cars", vehicle.vin, "battery-status")
            .apply { vehicle.canGeneration?.let { addQueryParameter("canGen", it) } }
            .build()
        val v3 = parsed(BATTERY_V3, NissanParsers::batteryV3) { client.get(BATTERY_V3, v3Url) }
        return v3.getOrElse { error ->
            if (!canFallBack(error)) throw error
            parsed(BATTERY_V1, NissanParsers::batteryV1) {
                client.get(BATTERY_V1, hosts.car.withPath("v1", "cars", vehicle.vin, "battery-status").build())
            }.getOrElse { throw error }
        }
    }

    override suspend fun cockpit(vehicle: Vehicle): Cockpit =
        read(COCKPIT, hosts.car.withPath("v2", "cars", vehicle.vin, "cockpit").build(), NissanParsers::cockpit)

    override suspend fun location(vehicle: Vehicle): VehicleLocation =
        read(LOCATION, hosts.car.withPath("v1", "cars", vehicle.vin, "location").build(), NissanParsers::location)
            ?: throw NoDataException("The car hasn't reported a position yet")

    override suspend fun climate(vehicle: Vehicle): ClimateStatus =
        read(CLIMATE, hosts.car.withPath("v1", "cars", vehicle.vin, "hvac-status").build(), NissanParsers::climate)

    override suspend fun charges(vehicle: Vehicle): List<ChargeSession> {
        val url = hosts.bff.withPath("v1", "cars", vehicle.vin, "charges").apply {
            addQueryParameter("start", "20000101")
            addQueryParameter("end", "20401231")
        }.build()
        return try {
            read(CHARGES, url, NissanParsers::charges)
        } catch (e: ApiException) {
            // "No charge history" is a 404 for a car that has never charged.
            if (e.status == 404) emptyList() else throw e
        }
    }

    override suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit =
        read(CHARGE_LIMIT, hosts.bff.withPath("v1", "cars", vehicle.vin, "minimum-charge-limit").build(), NissanParsers::chargeLimit)

    override suspend fun send(vehicle: Vehicle, command: VehicleCommand): String? {
        val request = commandRequest(vehicle.vin, command)
        return read(request.endpoint, request.url.build(), NissanParsers::actionId) { url ->
            client.post(request.endpoint, url, request.body)
        }
    }

    override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState {
        var lastError: ApiException? = null
        for (route in statusRoutes) {
            val url = route.base(hosts).withPath("v1", "cars", vehicle.vin, "actions", "status")
                .apply { addQueryParameter("actionId", actionId) }
                .build()
            try {
                // The polling host may not accept third-party tokens; a 401 there mustn't trigger a token refresh.
                val json = client.get(route.endpoint, url, replayOnUnauthorized = false)
                statusRoutes = listOf(route)
                return NissanParsers.actionState(json)
            } catch (e: ApiException) {
                if (e.status == null) throw e
                lastError = e
            }
        }
        statusRoutes = emptyList()
        throw lastError ?: ApiException(ApiError(STATUS_POLL, null, "No action status endpoint answered for this account"))
    }

    override suspend fun signOut() {
        auth.revoke(tokens.tokens.refreshToken)
    }

    private fun canFallBack(error: Throwable): Boolean =
        error is ApiException && error !is SessionExpiredException && error.status != 401

    private suspend fun <T> read(
        endpoint: String,
        url: Url,
        parse: (JsonElement) -> T,
        load: suspend (Url) -> JsonElement = { client.get(endpoint, it) },
    ): T = parsed(endpoint, parse) { load(url) }.getOrThrow()

    private suspend fun <T> parsed(endpoint: String, parse: (JsonElement) -> T, load: suspend () -> JsonElement): Result<T> {
        val json = try {
            load()
        } catch (e: ApiException) {
            return Result.failure(e)
        }
        return try {
            Result.success(parse(json))
        } catch (e: RuntimeException) {
            Result.failure(ApiException(ApiError(endpoint, 200, "Couldn't read the response: ${e.message ?: e::class.simpleName}"), e))
        }
    }

    private class CommandRequest(val endpoint: String, val url: URLBuilder, val body: JsonObject)

    private fun commandRequest(vin: String, command: VehicleCommand): CommandRequest {
        fun car(action: String, type: String, attributes: JsonObject? = null) = CommandRequest(
            endpoint = "car-adapter/v1/cars/{vin}/actions/$action",
            url = hosts.car.withPath("v1", "cars", vin, "actions", action),
            body = jsonApi(type, attributes),
        )
        return when (command) {
            VehicleCommand.RefreshBattery -> car("refresh-battery-status", "RefreshBatteryStatus")
            VehicleCommand.RefreshLocation -> car("refresh-location", "RefreshLocation")
            VehicleCommand.RefreshClimate -> car("refresh-hvac-status", "RefreshHvacStatus")
            is VehicleCommand.StartClimate -> car(
                "hvac-start", "HvacStart",
                buildJsonObject {
                    put("action", "start")
                    put("targetTemperature", command.targetTemperatureC.roundToInt())
                },
            )
            VehicleCommand.StopClimate -> car("hvac-start", "HvacStart", buildJsonObject { put("action", "stop") })
            VehicleCommand.StartCharge -> car("charging-start", "ChargingStart", buildJsonObject { put("action", "start") })
            VehicleCommand.StopCharge -> car("charging-start", "ChargingStart", buildJsonObject { put("action", "stop") })
            is VehicleCommand.HornLights -> car(
                "horn-lights", "HornLights",
                buildJsonObject {
                    put("action", "start")
                    put("duration", 5)
                    put(
                        "target",
                        when (command.target) {
                            HornLightsTarget.HORN -> "horn"
                            HornLightsTarget.LIGHTS -> "lights"
                            HornLightsTarget.HORN_LIGHTS -> "horn_lights"
                        },
                    )
                },
            )
            is VehicleCommand.SetChargeLimit -> CommandRequest(
                endpoint = "bff-web/v1/cars/{vin}/actions/minimum-charge",
                url = hosts.bff.withPath("v1", "cars", vin, "actions", "minimum-charge"),
                body = jsonApi("MinimumCharge", buildJsonObject { put("target", JsonPrimitive(command.percent.toString())) }),
            )
        }
    }

    private fun jsonApi(type: String, attributes: JsonObject?): JsonObject = buildJsonObject {
        putJsonObject("data") {
            put("type", type)
            attributes?.let { put("attributes", it) }
        }
    }

    private enum class StatusRoute(val endpoint: String, val base: (NissanHosts) -> Url) {
        POLL(STATUS_POLL, { it.poll }),
        CAR(STATUS_CAR, { it.car }),
    }

    internal companion object {
        const val VEHICLES_V1 = "bff-web/v1/users/{userId}/vehicle"
        const val VEHICLES_V5 = "bff-web/v5/users/{userId}/cars"
        const val BATTERY_V3 = "bff-web/v3/cars/{vin}/battery-status"
        const val BATTERY_V1 = "car-adapter/v1/cars/{vin}/battery-status"
        const val COCKPIT = "car-adapter/v2/cars/{vin}/cockpit"
        const val LOCATION = "car-adapter/v1/cars/{vin}/location"
        const val CLIMATE = "car-adapter/v1/cars/{vin}/hvac-status"
        const val CHARGES = "bff-web/v1/cars/{vin}/charges"
        const val CHARGE_LIMIT = "bff-web/v1/cars/{vin}/minimum-charge-limit"
        const val STATUS_POLL = "polling/v1/cars/{vin}/actions/status"
        const val STATUS_CAR = "car-adapter/v1/cars/{vin}/actions/status"
    }
}
