package dev.davwheat.kamereonbrowser.providers.demo

import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal enum class TimePrecision { MILLIS, SECONDS, MINUTES }

internal data class DemoCharge(
    val start: Instant,
    val minutes: Int,
    val startLevel: Int,
    val endLevel: Int,
    val energyKwh: Double,
)

internal class DemoCar(
    val vin: String,
    private val modelCode: String,
    private val modelName: String,
    private val nickname: String?,
    private val modelYear: String,
    private val color: String,
    private val registrationNumber: String,
    val canGeneration: String,
    private val ccsGen: String,
    private val crossBadged: Boolean,
    private val services: List<Int>,
    private val capacityKwh: Double,
    private val kmPerPercent: Double,
    private val reportsCapacity: Boolean,
    private val reportsRangeByClimate: Boolean,
    private val omitsPlugWhenUnplugged: Boolean,
    private val timePrecision: TimePrecision,
    val hasCarFinder: Boolean,
    var chargeLimit: Int?,
    private val chargerKw: Double,
    private var level: Double,
    private var plugged: Boolean,
    private var chargingStatus: Double,
    private var batteryTemperature: Int,
    private var batteryUpdatedAt: Instant,
    private var climateOn: Boolean,
    private val internalTemperature: Double?,
    private var targetTemperature: Double?,
    private var climateUpdatedAt: Instant,
    private val mileageKm: Double,
    private val cockpitExtras: Boolean,
    private var position: Pair<Double, Double>?,
    private val heading: Double?,
    private var locationUpdatedAt: Instant,
    private val charges: List<DemoCharge>,
) {
    private val stopAt: Int
        get() = chargeLimit ?: 100

    private val isCharging: Boolean
        get() = plugged && chargingStatus == 1.0

    private val remainingMinutes: Int?
        get() {
            if (!plugged) return null
            val toCharge = (stopAt - level).coerceAtLeast(0.0)
            return ceil(capacityKwh * toCharge / 100 / chargerKw * 60).roundToInt()
        }

    /** Applies a command as the car would, and returns the action status the server then reports. */
    fun apply(command: VehicleCommand, now: Instant): String {
        when (command) {
            VehicleCommand.RefreshBattery -> catchUp(now)
            VehicleCommand.RefreshLocation -> locationUpdatedAt = now
            VehicleCommand.RefreshClimate -> climateUpdatedAt = now
            is VehicleCommand.StartClimate -> {
                climateOn = true
                targetTemperature = command.targetTemperatureC
                climateUpdatedAt = now
            }
            VehicleCommand.StopClimate -> {
                climateOn = false
                climateUpdatedAt = now
            }
            VehicleCommand.StartCharge -> {
                catchUp(now)
                if (!plugged) return REFUSED
                chargingStatus = if (level < stopAt) 1.0 else 0.2
            }
            VehicleCommand.StopCharge -> {
                catchUp(now)
                if (plugged) chargingStatus = 0.0
            }
            is VehicleCommand.SetChargeLimit -> chargeLimit = command.percent
            is VehicleCommand.HornLights -> Unit
        }
        return COMPLETED
    }

    // Cached readings only change when the car reports, so charging progress is applied on a battery refresh.
    private fun catchUp(now: Instant) {
        if (isCharging) {
            val hours = (now - batteryUpdatedAt).inWholeMilliseconds / 3_600_000.0
            level = (level + chargerKw * hours / capacityKwh * 100).coerceAtMost(stopAt.toDouble())
            if (level >= stopAt) chargingStatus = 0.2
        }
        batteryUpdatedAt = now
    }

    fun vehicleJson(): JsonObject = buildJsonObject {
        put("vin", vin)
        put("modelCode", modelCode)
        put("modelName", modelName)
        nickname?.let { put("nickname", it) }
        put("modelYear", modelYear)
        put("color", color)
        put("registrationNumber", registrationNumber)
        put("brand", "NISSAN")
        put("energy", "ELEC")
        put("iceEvFlag", "EV")
        put("canGeneration", canGeneration)
        put("ccsGen", ccsGen)
        put("crossBadged", crossBadged)
        put("role", "OWNER")
        putJsonArray("services") {
            services.forEach { id ->
                add(
                    buildJsonObject {
                        put("id", id)
                        put("activationState", "ACTIVATED")
                    },
                )
            }
        }
    }

    fun batteryJson(): JsonObject = dataAttributes("BatteryStatus") {
        put("lastUpdateTime", format(batteryUpdatedAt))
        put("batteryLevel", level.roundToInt())
        if (reportsRangeByClimate) {
            put("batteryAutonomy", 0)
            put("rangeHvacOff", (level * kmPerPercent).roundToInt())
            put("rangeHvacOn", (level * kmPerPercent * 0.9).roundToInt())
            put("chargePower", if (isCharging) 2 else 1)
            put("batteryBarLevel", (level / 100 * 12).roundToInt())
        } else {
            put("batteryAutonomy", (level * kmPerPercent).roundToInt())
        }
        put("batteryTemperature", batteryTemperature)
        if (plugged || !omitsPlugWhenUnplugged) put("plugStatus", if (plugged) 1 else 0)
        put("chargingStatus", chargingStatus)
        remainingMinutes?.let { put("chargingRemainingTime", it) }
        if (reportsCapacity) put("batteryCapacity", capacityKwh)
        if (reportsCapacity && !reportsRangeByClimate) put("batteryAvailableEnergy", (capacityKwh * level / 100 * 10).roundToInt() / 10.0)
    }

    fun cockpitJson(): JsonObject = dataAttributes("Cockpit") {
        put("totalMileage", mileageKm)
        if (cockpitExtras) {
            put("fuelAutonomy", 0)
            put("fuelQuantity", 0)
            put("dueMileage", 30000 - mileageKm.roundToInt() % 30000)
            put("engineOilDrainingRange", 0)
            put("oilLevel", 0)
        } else if (!reportsRangeByClimate) {
            put("fuelQuantity", 0)
        }
    }

    fun locationJson(): JsonObject? {
        val (latitude, longitude) = position ?: return null
        return dataAttributes("Location") {
            put("gpsLatitude", latitude)
            put("gpsLongitude", longitude)
            heading?.let { put("gpsDirection", it) }
            put("lastUpdateTime", format(locationUpdatedAt))
        }
    }

    fun climateJson(): JsonObject = dataAttributes("HvacStatus") {
        put("hvacStatus", if (climateOn) "on" else "off")
        internalTemperature?.let { put("internalTemperature", if (climateOn) targetTemperature ?: it else it) }
        if (cockpitExtras) {
            targetTemperature?.let { put("targetTemperature", it) }
            put("hvacDisplayClimateMode", 0)
            put("frontDefrostMode", 0)
            put("rearDefrostMode", 0)
            put("steeringHeaterControl", 0)
            put("frontLeftSeatControl", 0)
            put("frontRightSeatControl", 0)
        }
        put("lastUpdateTime", format(climateUpdatedAt))
    }

    fun chargesJson(): JsonObject = buildJsonObject {
        putJsonArray("charges") {
            charges.forEach { charge ->
                add(
                    buildJsonObject {
                        put("chargeStartDate", format(charge.start))
                        put("chargeEndDate", format(charge.start + charge.minutes.minutes))
                        put("chargeDuration", charge.minutes)
                        put("chargeStartBatteryLevel", charge.startLevel)
                        put("chargeEndBatteryLevel", charge.endLevel)
                        put("chargeEnergyRecovered", charge.energyKwh)
                    },
                )
            }
        }
    }

    fun chargeLimitJson(): JsonObject? {
        val limit = chargeLimit ?: return null
        return dataAttributes("MinimumChargeLimit") {
            put("stopChargingTarget", limit)
            put("notificationTarget", 20)
        }
    }

    private fun dataAttributes(type: String, attributes: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
        putJsonObject("data") {
            put("type", type)
            put("id", vin)
            putJsonObject("attributes", attributes)
        }
    }

    // Instant.toString drops a zero fraction, but cars with model code HTB always send milliseconds.
    private fun format(instant: Instant): String = when (timePrecision) {
        TimePrecision.MILLIS -> instant.truncatedTo(1).let { if (it.nanosecondsOfSecond == 0) it + 1.milliseconds else it }.toString()
        TimePrecision.SECONDS -> instant.truncatedTo(1_000).toString()
        TimePrecision.MINUTES -> instant.truncatedTo(60_000).toString()
    }

    companion object {
        const val COMPLETED = "COMPLETED"
        const val REFUSED = "CANCELLED"
    }
}

internal object DemoFleet {
    fun create(now: Instant): List<DemoCar> = listOf(micra(now), leafZe1(now), leafZe2(now))

    private fun micra(now: Instant) = DemoCar(
        vin = "VNVHTBEV3S0410271",
        modelCode = "HTB",
        modelName = "MICRA",
        nickname = null,
        modelYear = "2025",
        color = "Fresh Blue",
        registrationNumber = "EV25 MCR",
        canGeneration = "C1A_HS EVO",
        ccsGen = "1",
        crossBadged = true,
        services = listOf(12, 97, 107, 202, 299, 308, 317, 319, 344, 366),
        capacityKwh = 52.0,
        kmPerPercent = 4.0,
        reportsCapacity = false,
        reportsRangeByClimate = false,
        omitsPlugWhenUnplugged = true,
        timePrecision = TimePrecision.MILLIS,
        hasCarFinder = true,
        chargeLimit = null,
        chargerKw = 7.4,
        level = 62.0,
        plugged = true,
        chargingStatus = 1.0,
        batteryTemperature = 17,
        batteryUpdatedAt = now - 12.minutes,
        climateOn = false,
        internalTemperature = 9.5,
        targetTemperature = null,
        climateUpdatedAt = now - 48.minutes,
        mileageKm = 3412.0,
        cockpitExtras = false,
        position = 52.0406 to -0.7594,
        heading = null,
        locationUpdatedAt = now - 19.hours,
        charges = sessions(Random(11), now, count = 6, days = 40, capacityKwh = 52.0, homeKw = 7.4, limit = 100),
    )

    private fun leafZe1(now: Instant) = DemoCar(
        vin = "SJNFAAZE1U6058213",
        modelCode = "ZE1-P",
        modelName = "Leaf",
        nickname = "Old faithful",
        modelYear = "2019",
        color = "Pearl White",
        registrationNumber = "LF19 ZEP",
        canGeneration = "GEN3",
        ccsGen = "0",
        crossBadged = false,
        services = listOf(15, 18, 29, 34, 74, 80, 107, 202, 208, 213, 232, 233, 235, 249, 262, 299, 312, 317, 319, 320, 322, 340, 341, 342, 344, 345, 347, 358, 359, 360, 2121, 2122),
        capacityKwh = 40.0,
        kmPerPercent = 2.3,
        reportsCapacity = true,
        reportsRangeByClimate = true,
        omitsPlugWhenUnplugged = false,
        timePrecision = TimePrecision.SECONDS,
        hasCarFinder = false,
        chargeLimit = null,
        chargerKw = 6.6,
        level = 78.0,
        plugged = false,
        chargingStatus = 0.0,
        batteryTemperature = 12,
        batteryUpdatedAt = now - 3.hours,
        climateOn = false,
        internalTemperature = null,
        targetTemperature = null,
        climateUpdatedAt = now - 3.hours,
        mileageKm = 48903.0,
        cockpitExtras = false,
        position = null,
        heading = null,
        locationUpdatedAt = now,
        charges = emptyList(),
    )

    private fun leafZe2(now: Instant) = DemoCar(
        vin = "SJNFAAZE2U7124590",
        modelCode = "ZE2-1",
        modelName = "Leaf",
        nickname = "Family Leaf",
        modelYear = "2026",
        color = "Ceramic Grey",
        registrationNumber = "LF26 NEW",
        canGeneration = "C1A_HS EVO",
        ccsGen = "1",
        crossBadged = false,
        services = listOf(1, 420, 730, 740, 810, 827, 835, 836, 851, 860, 861, 863, 864, 866, 874, 875, 876, 877, 878, 879, 880, 883, 884, 885, 886, 888, 889, 891, 893, 894, 895, 896, 897, 898, 899, 901, 903, 904, 905, 906, 907, 909, 913, 915, 916, 919, 5001, 5125),
        capacityKwh = 75.0,
        kmPerPercent = 5.2,
        reportsCapacity = true,
        reportsRangeByClimate = false,
        omitsPlugWhenUnplugged = false,
        timePrecision = TimePrecision.SECONDS,
        hasCarFinder = true,
        chargeLimit = 80,
        chargerKw = 7.4,
        level = 54.0,
        plugged = true,
        chargingStatus = 0.1,
        batteryTemperature = 14,
        batteryUpdatedAt = now - 35.minutes,
        climateOn = false,
        internalTemperature = 11.5,
        targetTemperature = 21.0,
        climateUpdatedAt = now - 35.minutes,
        mileageKm = 12675.0,
        cockpitExtras = true,
        position = 53.4808 to -2.2426,
        heading = 270.0,
        locationUpdatedAt = now - 35.minutes,
        charges = sessions(Random(42), now, count = 40, days = 182, capacityKwh = 75.0, homeKw = 7.4, limit = 80),
    )

    private fun sessions(
        random: Random,
        now: Instant,
        count: Int,
        days: Int,
        capacityKwh: Double,
        homeKw: Double,
        limit: Int,
    ): List<DemoCharge> = (0 until count).map { index ->
        val daysAgo = days.toDouble() * (index + random.nextDouble(0.1, 0.9)) / count
        val rapid = random.nextInt(8) == 0
        val startLevel = random.nextInt(12, 55)
        val endLevel = if (rapid) random.nextInt(75, 81) else limit - random.nextInt(0, 3) * 5
        val energy = capacityKwh * (endLevel - startLevel) / 100 * random.nextDouble(1.04, 1.1)
        val powerKw = if (rapid) random.nextDouble(38.0, 46.0) else homeKw * random.nextDouble(0.88, 0.97)
        val startHour = if (rapid) random.nextInt(9, 18) else random.nextInt(18, 23)
        val start = (now - (daysAgo * 24 * 60).roundToInt().minutes).truncatedTo(MILLIS_PER_DAY) +
            startHour.hours +
            random.nextLong(0, 60).minutes +
            random.nextLong(0, 60).seconds
        DemoCharge(
            start = start,
            minutes = (energy / powerKw * 60).roundToInt(),
            startLevel = startLevel,
            endLevel = endLevel,
            energyKwh = (energy * 100).roundToInt() / 100.0,
        )
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** Rounds down to a whole number of [unitMillis] since the epoch, as `java.time.Instant.truncatedTo` did. */
private fun Instant.truncatedTo(unitMillis: Long): Instant {
    val millis = toEpochMilliseconds()
    return Instant.fromEpochMilliseconds(millis - millis.mod(unitMillis))
}
