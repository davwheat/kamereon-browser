package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.net.array
import dev.davwheat.kamereonbrowser.providers.net.attributes
import dev.davwheat.kamereonbrowser.providers.net.boolean
import dev.davwheat.kamereonbrowser.providers.net.double
import dev.davwheat.kamereonbrowser.providers.net.instant
import dev.davwheat.kamereonbrowser.providers.net.int
import dev.davwheat.kamereonbrowser.providers.net.obj
import dev.davwheat.kamereonbrowser.providers.net.resourceId
import dev.davwheat.kamereonbrowser.providers.net.string
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// Public for the demo, which answers in Nissan's wire format and reads its answers back with these parsers.
public object NissanParsers {
    internal fun userId(root: JsonElement): String? =
        (root as? JsonObject)?.string("userId") ?: root.attributes().string("userId")

    public fun vehicles(root: JsonElement): List<Vehicle> {
        val items = when (root) {
            is JsonArray -> root
            is JsonObject -> root.array("data") ?: root.attributes().array("vehicles") ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return items.filterIsInstance<JsonObject>().mapNotNull(::vehicle)
    }

    private fun vehicle(item: JsonObject): Vehicle? {
        val fields = item.obj("attributes") ?: item
        val vin = fields.string("vin") ?: item.string("id") ?: return null
        return Vehicle(
            vin = vin,
            brand = Brand.NISSAN,
            modelCode = fields.string("modelCode"),
            modelName = fields.string("modelName") ?: fields.string("displayedModelName"),
            nickname = fields.string("nickname") ?: fields.string("vehicleNickName"),
            modelYear = fields.string("modelYear"),
            color = fields.string("color"),
            pictureUrl = fields.string("pictureURL") ?: fields.string("pictureUrl"),
            registrationNumber = fields.string("registrationNumber"),
            canGeneration = fields.string("canGeneration"),
            ccsGen = fields.string("ccsGen"),
            crossBadged = fields.boolean("crossBadged") ?: false,
            isElectric = fields.string("iceEvFlag")?.equals("EV", ignoreCase = true) ?: true,
            activeServiceIds = fields.array("services").orEmpty()
                .filterIsInstance<JsonObject>()
                .filter { (it.string("activationState") ?: it.string("state")).equals("ACTIVATED", ignoreCase = true) }
                .mapNotNull { it.int("id") }
                .toSet(),
            capabilities = CAPABILITIES,
        )
    }

    // Every command, with the target temperatures that the Nissan app allows (docs/nissan-endpoints.md, "Commands").
    private val CAPABILITIES = VehicleCapabilities(climateTemperatures = ClimateTemperatures(16.0, 30.0))

    public fun batteryV3(root: JsonElement): BatteryStatus {
        val a = root.attributes()
        return BatteryStatus(
            levelPercent = a.int("batteryLevel"),
            rangeKm = displayRange(a),
            rangeHvacOnKm = a.int("rangeHvacOn"),
            temperatureC = a.int("batteryTemperature"),
            plug = plugState(a.double("plugStatus")),
            charging = chargingState(a.double("chargingStatus")),
            remainingMinutes = a.int("chargingRemainingTime"),
            chargePowerLevel = a.int("chargePower"),
            capacity = a.double("batteryCapacity"),
            availableEnergy = a.double("batteryAvailableEnergy"),
            barLevel = a.int("batteryBarLevel"),
            updatedAt = a.instant("lastUpdateTime"),
        )
    }

    internal fun batteryV1(root: JsonElement): BatteryStatus {
        val a = root.attributes()
        val chargePower = a.int("chargePower")
        val timesToFull = listOf("timeRequiredToFullSlow", "timeRequiredToFullNormal", "timeRequiredToFullFast")
        val remaining = chargePower?.let { timesToFull.getOrNull(it - 1) }?.let(a::int)
            ?: a.int("chargingRemainingTime")
            ?: timesToFull.firstNotNullOfOrNull(a::int)
        return BatteryStatus(
            levelPercent = a.int("batteryLevel"),
            rangeKm = displayRange(a),
            rangeHvacOnKm = a.int("rangeHvacOn"),
            temperatureC = a.int("batteryTemperature"),
            plug = plugState(a.double("plugStatus")),
            charging = chargingState(a.double("chargeStatus") ?: a.double("chargingStatus")),
            remainingMinutes = remaining,
            chargePowerLevel = chargePower,
            capacity = a.double("batteryCapacity"),
            availableEnergy = a.double("batteryAvailableEnergy"),
            barLevel = a.int("batteryBarLevel"),
            updatedAt = a.instant("lastUpdateTime"),
        )
    }

    private fun displayRange(a: JsonObject): Int? =
        a.int("batteryAutonomy")?.takeIf { it > 0 }
            ?: a.int("rangeHvacOff")?.takeIf { it > 0 }
            ?: a.int("rangeHvacOn")

    internal fun plugState(value: Double?): PlugState = when (value?.roundToInt()) {
        null -> PlugState.UNKNOWN
        0 -> PlugState.UNPLUGGED
        1 -> PlugState.PLUGGED_IN
        -1 -> PlugState.ERROR
        else -> PlugState.UNKNOWN
    }

    internal fun chargingState(value: Double?): ChargingState = when (value?.let { (it * 10).roundToInt() }) {
        null -> ChargingState.UNKNOWN
        0 -> ChargingState.NOT_CHARGING
        1 -> ChargingState.WAITING_FOR_SCHEDULE
        2 -> ChargingState.ENDED
        3 -> ChargingState.WAITING_FOR_CURRENT
        4 -> ChargingState.FLAP_OPEN
        10 -> ChargingState.CHARGING
        -10 -> ChargingState.ERROR
        -11 -> ChargingState.UNAVAILABLE
        else -> ChargingState.UNKNOWN
    }

    public fun cockpit(root: JsonElement): Cockpit {
        val a = root.attributes()
        return Cockpit(
            totalMileageKm = a.double("totalMileage") ?: a.double("mileage"),
            fuelAutonomyKm = a.double("fuelAutonomy"),
            fuelQuantity = a.double("fuelQuantity"),
        )
    }

    public fun location(root: JsonElement): VehicleLocation? {
        val a = root.attributes()
        val latitude = a.double("gpsLatitude") ?: return null
        val longitude = a.double("gpsLongitude") ?: return null
        return VehicleLocation(latitude, longitude, a.double("gpsDirection"), a.instant("lastUpdateTime"))
    }

    public fun climate(root: JsonElement): ClimateStatus {
        val a = root.attributes()
        return ClimateStatus(
            state = when (a.string("hvacStatus")?.lowercase()) {
                "on" -> ClimateState.ON
                "off" -> ClimateState.OFF
                else -> ClimateState.UNKNOWN
            },
            internalTemperatureC = a.double("internalTemperature"),
            targetTemperatureC = a.double("targetTemperature"),
            externalTemperatureC = a.double("externalTemperature"),
            updatedAt = a.instant("lastUpdateTime"),
        )
    }

    public fun charges(root: JsonElement): List<ChargeSession> {
        val list = (root as? JsonObject)?.array("charges") ?: root.attributes().array("charges") ?: JsonArray(emptyList())
        return list.filterIsInstance<JsonObject>()
            .map {
                ChargeSession(
                    start = it.instant("chargeStartDate"),
                    end = it.instant("chargeEndDate"),
                    durationMinutes = it.int("chargeDuration"),
                    startLevelPercent = it.int("chargeStartBatteryLevel"),
                    endLevelPercent = it.int("chargeEndBatteryLevel"),
                    energyKwh = it.double("chargeEnergyRecovered"),
                )
            }
            .sortedByDescending { it.start ?: it.end }
    }

    public fun chargeLimit(root: JsonElement): ChargeLimit {
        val a = root.attributes()
        return ChargeLimit(stopAtPercent = a.int("stopChargingTarget"), notifyAtPercent = a.int("notificationTarget"))
    }

    public fun actionId(root: JsonElement): String? = root.resourceId() ?: root.attributes().string("actionId")

    public fun actionState(root: JsonElement): ActionState {
        val a = root.attributes()
        val status = (a.string("status") ?: a.string("actionStatus"))?.uppercase()
        val errorCode = a.string("errorCode")?.takeUnless { it == "0" || it.equals("null", ignoreCase = true) }
        val detail = listOfNotNull(status, errorCode?.let { "error code $it" }, a.string("error")).joinToString(", ")
        return when {
            status in FAILED_STATUSES || errorCode != null -> ActionState.Failed(detail.ifEmpty { "The car refused the command" })
            status in SUCCEEDED_STATUSES -> ActionState.Succeeded
            else -> ActionState.InProgress
        }
    }

    private val SUCCEEDED_STATUSES = setOf("COMPLETED", "SYNCHRONIZED")
    private val FAILED_STATUSES = setOf("CANCELLED", "CANCELED", "TIMEOUT", "FAILED", "ERROR", "REJECTED")
}
