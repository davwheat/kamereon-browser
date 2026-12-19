package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.providers.net.array
import dev.davwheat.kamereonbrowser.providers.net.attributes
import dev.davwheat.kamereonbrowser.providers.net.double
import dev.davwheat.kamereonbrowser.providers.net.instant
import dev.davwheat.kamereonbrowser.providers.net.int
import dev.davwheat.kamereonbrowser.providers.net.obj
import dev.davwheat.kamereonbrowser.providers.net.string
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal object RenaultParsers {
    /** The active account of the type that matches [brand], from `commerce/v1/persons/{personId}`. */
    fun accountId(root: JsonElement, brand: Brand): String? {
        val type = ACCOUNT_TYPES[brand] ?: return null
        return (root as? JsonObject)?.array("accounts").orEmpty()
            .filterIsInstance<JsonObject>()
            .firstOrNull { it.string("accountType") == type && it.string("accountStatus") == "ACTIVE" }
            ?.string("accountId")
    }

    fun vehicles(root: JsonElement, brand: Brand): List<Vehicle> =
        (root as? JsonObject)?.array("vehicleLinks").orEmpty()
            .filterIsInstance<JsonObject>()
            .mapNotNull { vehicle(it, brand) }

    private fun vehicle(link: JsonObject, brand: Brand): Vehicle? {
        val details = link.obj("vehicleDetails")
        val vin = link.string("vin") ?: details?.string("vin") ?: return null
        val modelCode = details?.obj("model")?.string("code")
        val energy = details?.string("engineEnergyType") ?: details?.obj("energy")?.string("code")
        val isElectric = energy?.uppercase()?.let { it in ELECTRIC_ENERGIES } ?: true
        return Vehicle(
            vin = vin,
            brand = brand,
            modelCode = modelCode,
            modelName = details?.obj("model")?.string("label"),
            nickname = null,
            modelYear = null,
            color = null,
            pictureUrl = details?.let(::pictureUrl),
            registrationNumber = details?.string("registrationNumber"),
            canGeneration = null,
            ccsGen = null,
            crossBadged = false,
            isElectric = isElectric,
            activeServiceIds = emptySet(),
            capabilities = RenaultModel.of(modelCode).capabilities(isElectric),
        )
    }

    private fun pictureUrl(details: JsonObject): String? {
        val assets = details.array("assets").orEmpty().filterIsInstance<JsonObject>()
        val pictures = assets.filter { it.string("assetType") == "PICTURE" }.ifEmpty { assets }
        val renditions = pictures.flatMap { it.array("renditions").orEmpty().filterIsInstance<JsonObject>() }
        return PICTURE_SIZES.firstNotNullOfOrNull { size -> renditions.firstOrNull { it.string("resolutionType") == size }?.string("url") }
            ?: renditions.firstNotNullOfOrNull { it.string("url") }
    }

    fun battery(root: JsonElement, model: RenaultModel): BatteryStatus {
        val a = root.attributes()
        return BatteryStatus(
            levelPercent = a.int("batteryLevel"),
            rangeKm = a.int("batteryAutonomy"),
            rangeHvacOnKm = null,
            temperatureC = a.int("batteryTemperature"),
            plug = plugState(a.double("plugStatus")),
            charging = chargingState(a.double("chargingStatus"), a.int("batteryLevel"), model),
            remainingMinutes = a.int("chargingRemainingTime"),
            chargePowerLevel = null,
            // Some cars send 0 for a capacity that they don't know.
            capacity = a.double("batteryCapacity")?.takeIf { it > 0 },
            availableEnergy = a.double("batteryAvailableEnergy"),
            barLevel = null,
            updatedAt = a.instant("timestamp") ?: a.instant("lastUpdateTime"),
            reportedPowerKw = a.double("chargingInstantaneousPower")?.let { powerKw(it, model) },
        )
    }

    // renault-api records watts for Zoé phase 1 only. A reading above any car charger's power is watts whatever the model.
    private fun powerKw(value: Double, model: RenaultModel): Double =
        if (model.reportsPowerInWatts || abs(value) > MAX_KILOWATTS) value / 1_000.0 else value

    // A first-generation Zoé sends -1.1 while it charges, so -1.1 below a full battery means charging. No other model
    // is known to do this, so the rule is kept to that model.
    private fun chargingState(value: Double?, levelPercent: Int?, model: RenaultModel): ChargingState {
        val state = chargingState(value)
        val charging = model.reportsChargingAsUnavailable && state == ChargingState.UNAVAILABLE && levelPercent != null && levelPercent < 100
        return if (charging) ChargingState.CHARGING else state
    }

    // The same Kamereon encoding as Nissan's, kept here so that the Renault module doesn't depend on Nissan's.
    fun plugState(value: Double?): PlugState = when (value?.roundToInt()) {
        null -> PlugState.UNKNOWN
        0 -> PlugState.UNPLUGGED
        1 -> PlugState.PLUGGED_IN
        -1 -> PlugState.ERROR
        else -> PlugState.UNKNOWN
    }

    fun chargingState(value: Double?): ChargingState = when (value?.let { (it * 10).roundToInt() }) {
        null -> ChargingState.UNKNOWN
        0 -> ChargingState.NOT_CHARGING
        1 -> ChargingState.WAITING_FOR_SCHEDULE
        2 -> ChargingState.ENDED
        3 -> ChargingState.WAITING_FOR_CURRENT
        4 -> ChargingState.FLAP_OPEN
        10 -> ChargingState.CHARGING
        -10 -> ChargingState.ERROR
        -11 -> ChargingState.UNAVAILABLE
        -13 -> ChargingState.GRID_WAITING
        -14 -> ChargingState.LOAD_ADAPTER_CONNECTED
        -15 -> ChargingState.GRID_DISCHARGING
        -16 -> ChargingState.GRID_CHARGING
        else -> ChargingState.UNKNOWN
    }

    fun cockpit(root: JsonElement): Cockpit {
        val a = root.attributes()
        return Cockpit(
            totalMileageKm = a.double("totalMileage"),
            fuelAutonomyKm = a.double("fuelAutonomy"),
            fuelQuantity = a.double("fuelQuantity"),
        )
    }

    fun location(root: JsonElement): VehicleLocation? {
        val a = root.attributes()
        val latitude = a.double("gpsLatitude") ?: return null
        val longitude = a.double("gpsLongitude") ?: return null
        return VehicleLocation(latitude, longitude, null, a.instant("lastUpdateTime"))
    }

    fun climate(root: JsonElement): ClimateStatus {
        val a = root.attributes()
        return ClimateStatus(
            state = when (a.string("hvacStatus")?.lowercase()) {
                "on" -> ClimateState.ON
                "off" -> ClimateState.OFF
                else -> ClimateState.UNKNOWN
            },
            internalTemperatureC = a.double("internalTemperature"),
            targetTemperatureC = null,
            externalTemperatureC = a.double("externalTemperature"),
            updatedAt = a.instant("lastUpdateTime"),
        )
    }

    fun charges(root: JsonElement): List<ChargeSession> {
        val list = root.attributes().array("charges") ?: (root as? JsonArray) ?: JsonArray(emptyList())
        return list.filterIsInstance<JsonObject>()
            .map {
                val start = it.instant("chargeStartDate")
                val end = it.instant("chargeEndDate")
                ChargeSession(
                    start = start,
                    end = end,
                    // chargeDuration is in minutes on most cars and in seconds on some, so the dates win when there are both.
                    durationMinutes = if (start != null && end != null && end >= start) {
                        (end - start).inWholeMinutes.toInt()
                    } else {
                        it.int("chargeDuration")
                    },
                    startLevelPercent = it.int("chargeStartBatteryLevel"),
                    endLevelPercent = it.int("chargeEndBatteryLevel"),
                    energyKwh = it.double("chargeEnergyRecovered"),
                )
            }
            .sortedByDescending { it.start ?: it.end }
    }

    /** The charge limit from `kcm` `soc-levels`, or null when the answer has no valid `socTarget`. */
    fun chargeLimit(root: JsonElement): ChargeLimit? {
        val a = root.attributes()
        val target = a.double("socTarget")?.takeIf { it == kotlin.math.floor(it) }?.toInt()?.takeIf { it in 1..100 } ?: return null
        return ChargeLimit(stopAtPercent = target, notifyAtPercent = null)
    }

    /** The action ID, when the gateway accepted a command of [type]: the answer has the same type and an ID. */
    fun acceptedActionId(root: JsonElement, type: String): String? {
        val data = (root as? JsonObject)?.obj("data") ?: return null
        return data.string("id")?.takeIf { data.string("type") == type }
    }

    private val ACCOUNT_TYPES = mapOf(Brand.RENAULT to "MYRENAULT", Brand.DACIA to "MYDACIA", Brand.ALPINE to "MYALPINE")
    private val ELECTRIC_ENERGIES = setOf("ELEC", "ELECX", "PHEV")
    private val PICTURE_SIZES = listOf("ONE_MYRENAULT_LARGE", "ONE_MYRENAULT_SMALL")
    private const val MAX_KILOWATTS = 1_000.0
}
