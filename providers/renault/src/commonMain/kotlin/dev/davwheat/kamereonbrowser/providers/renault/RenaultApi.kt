package dev.davwheat.kamereonbrowser.providers.renault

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
import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.addPathSegment
import dev.davwheat.kamereonbrowser.providers.net.addQueryParameter
import dev.davwheat.kamereonbrowser.providers.net.jsonOrThrow
import dev.davwheat.kamereonbrowser.providers.net.toApiException
import dev.davwheat.kamereonbrowser.providers.net.withPath
import io.ktor.http.URLBuilder
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** One Renault, Dacia, or Alpine account on the Renault gateway. See docs/renault.md. */
internal class RenaultApi(
    private val client: RenaultClient,
    private val hosts: RenaultHosts,
    override val brand: Brand,
    private val accountId: String,
) : VehicleBackend {
    // The gateway has no action status endpoint: a command is confirmed by reading the car's state again.
    override val hasActionStatus: Boolean = false

    override suspend fun vehicles(): List<Vehicle> =
        read(VEHICLES, hosts.myRenault.withPath("accounts", accountId, "connected-vehicles")) { RenaultParsers.vehicles(it, brand) }

    override suspend fun battery(vehicle: Vehicle): BatteryStatus =
        read(BATTERY, car(vehicle, "v2", "battery-status")) { RenaultParsers.battery(it, RenaultModel.of(vehicle.modelCode)) }

    override suspend fun cockpit(vehicle: Vehicle): Cockpit = read(COCKPIT, car(vehicle, "v1", "cockpit"), RenaultParsers::cockpit)

    override suspend fun location(vehicle: Vehicle): VehicleLocation =
        read(LOCATION, car(vehicle, "v1", "location"), RenaultParsers::location)
            ?: throw NoDataException("The car hasn't reported a position yet")

    override suspend fun climate(vehicle: Vehicle): ClimateStatus = read(CLIMATE, car(vehicle, "v1", "hvac-status"), RenaultParsers::climate)

    override suspend fun charges(vehicle: Vehicle): List<ChargeSession> {
        val url = car(vehicle, "v1", "charges").apply {
            addQueryParameter("start", "2000-01-01")
            addQueryParameter("end", "2040-12-31")
        }
        return try {
            read(CHARGES, url, RenaultParsers::charges)
        } catch (e: ApiException) {
            if (e.status == 404) emptyList() else throw e
        }
    }

    // For soc-levels, a 4xx answer other than 408 and 429, or an answer without a valid socTarget, means the car
    // doesn't report a limit. Anything else is temporary.
    override suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit {
        val result = client.getResult(CHARGE_LIMIT, module(vehicle, "ev", "soc-levels"))
        val error = result.toApiException(CHARGE_LIMIT)
        return when {
            result.isSuccessful -> parse(CHARGE_LIMIT, result.jsonOrThrow(CHARGE_LIMIT), RenaultParsers::chargeLimit)
                ?: throw FeatureUnsupportedException(ApiError(CHARGE_LIMIT, result.code, "The car doesn't report a charge limit"))
            result.code in TEMPORARY_CLIENT_ERRORS || result.code == 401 || result.code >= 500 -> throw error
            result.code in 400..499 -> throw FeatureUnsupportedException(error.error)
            else -> throw error
        }
    }

    override suspend fun send(vehicle: Vehicle, command: VehicleCommand): String? {
        val model = RenaultModel.of(vehicle.modelCode)
        return when (command) {
            is VehicleCommand.StartClimate -> action(
                HVAC, car(vehicle, "v1", "actions", "hvac-start"), "HvacStart",
                buildJsonObject {
                    put("action", "start")
                    put("targetTemperature", command.targetTemperatureC.roundToInt())
                },
            )
            VehicleCommand.StopClimate -> stopClimate(vehicle)
            VehicleCommand.StartCharge -> when (model.chargeStart) {
                ChargeStartRoute.CAR_ADAPTER -> chargingStart(vehicle, "start")
                ChargeStartRoute.CHARGE_MODULE ->
                    action(CHARGE_START, module(vehicle, "charge", "start"), "ChargingStart", buildJsonObject { put("action", "start") })
                ChargeStartRoute.PAUSE_RESUME -> pauseResume(vehicle, "resume")
                ChargeStartRoute.SETTINGS, ChargeStartRoute.NONE -> notOffered(command)
            }
            VehicleCommand.StopCharge -> when (model.chargeStop) {
                ChargeStopRoute.CAR_ADAPTER -> chargingStart(vehicle, "stop")
                ChargeStopRoute.PAUSE_RESUME -> pauseResume(vehicle, "pause")
                ChargeStopRoute.NONE -> notOffered(command)
            }
            is VehicleCommand.HornLights -> {
                val target = when (command.target) {
                    HornLightsTarget.HORN -> "horn"
                    HornLightsTarget.LIGHTS -> "lights"
                    HornLightsTarget.HORN_LIGHTS -> notOffered(command)
                }
                action(
                    HORN_LIGHTS, car(vehicle, "v1", "actions", "horn-lights"), "HornLights",
                    buildJsonObject {
                        put("action", "start")
                        put("target", target)
                    },
                )
            }
            VehicleCommand.RefreshLocation -> action(REFRESH_LOCATION, car(vehicle, "v1", "actions", "refresh-location"), "RefreshLocation", null)
            VehicleCommand.RefreshBattery, VehicleCommand.RefreshClimate, is VehicleCommand.SetChargeLimit -> notOffered(command)
        }
    }

    // Some models stop with `stop` and others with `cancel`, and the gateway accepts the wrong one and does nothing.
    // So both go, every time (docs/renault.md, "Climate").
    private suspend fun stopClimate(vehicle: Vehicle): String? {
        val url = car(vehicle, "v1", "actions", "hvac-start")
        val stopped = runCatchingApi { action(HVAC, url, "HvacStart", buildJsonObject { put("action", "stop") }) }
        val cancelled = runCatchingApi { action(HVAC, url, "HvacStart", buildJsonObject { put("action", "cancel") }) }
        return stopped.getOrNull() ?: cancelled.getOrNull() ?: throw stopped.exceptionOrNull()!!
    }

    private suspend fun chargingStart(vehicle: Vehicle, action: String): String? =
        action(CHARGING_START, car(vehicle, "v1", "actions", "charging-start"), "ChargingStart", buildJsonObject { put("action", action) })

    private suspend fun pauseResume(vehicle: Vehicle, action: String): String? =
        action(PAUSE_RESUME, module(vehicle, "charge", "pause-resume"), "ChargePauseResume", buildJsonObject { put("action", action) })

    override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState =
        throw ApiException(ApiError("actions/status", null, "The Renault gateway doesn't report a command's outcome"))

    private suspend fun action(endpoint: String, url: URLBuilder, type: String, attributes: JsonObject?): String {
        val body = buildJsonObject {
            putJsonObject("data") {
                put("type", type)
                attributes?.let { put("attributes", it) }
            }
        }
        val json = client.post(endpoint, url, body)
        return RenaultParsers.acceptedActionId(json, type)
            ?: throw ApiException(ApiError(endpoint, 200, "The gateway didn't accept the command: the answer has no $type action ID"))
    }

    private fun notOffered(command: VehicleCommand): Nothing =
        throw ApiException(ApiError(command.kind.name.lowercase(), null, "This car doesn't offer this command"))

    private fun account(): URLBuilder = hosts.gateway.withPath("commerce", "v1", "accounts", accountId, "kamereon")

    private fun car(vehicle: Vehicle, version: String, vararg endpoint: String): URLBuilder =
        account().apply { listOf("kca", "car-adapter", version, "cars", vehicle.vin, *endpoint).forEach { addPathSegment(it) } }

    private fun module(vehicle: Vehicle, vararg endpoint: String): URLBuilder =
        account().apply { listOf("kcm", "v1", "vehicles", vehicle.vin, *endpoint).forEach { addPathSegment(it) } }

    private suspend fun <T> read(endpoint: String, url: URLBuilder, parse: (JsonElement) -> T): T =
        parse(endpoint, client.get(endpoint, url), parse)

    private fun <T> parse(endpoint: String, json: JsonElement, parse: (JsonElement) -> T): T = try {
        parse(json)
    } catch (e: RuntimeException) {
        throw ApiException(ApiError(endpoint, 200, "Couldn't read the response: ${e.message ?: e::class.simpleName}"), e)
    }

    private inline fun <T> runCatchingApi(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: ApiException) {
        Result.failure(e)
    }

    internal companion object {
        const val VEHICLES = "myr/v1/accounts/{accountId}/connected-vehicles"
        const val BATTERY = "kca/v2/cars/{vin}/battery-status"
        const val COCKPIT = "kca/v1/cars/{vin}/cockpit"
        const val LOCATION = "kca/v1/cars/{vin}/location"
        const val CLIMATE = "kca/v1/cars/{vin}/hvac-status"
        const val CHARGES = "kca/v1/cars/{vin}/charges"
        const val CHARGE_LIMIT = "kcm/v1/vehicles/{vin}/ev/soc-levels"
        const val HVAC = "kca/v1/cars/{vin}/actions/hvac-start"
        const val CHARGING_START = "kca/v1/cars/{vin}/actions/charging-start"
        const val CHARGE_START = "kcm/v1/vehicles/{vin}/charge/start"
        const val PAUSE_RESUME = "kcm/v1/vehicles/{vin}/charge/pause-resume"
        const val HORN_LIGHTS = "kca/v1/cars/{vin}/actions/horn-lights"
        const val REFRESH_LOCATION = "kca/v1/cars/{vin}/actions/refresh-location"
        private val TEMPORARY_CLIENT_ERRORS = setOf(408, 429)
    }
}
