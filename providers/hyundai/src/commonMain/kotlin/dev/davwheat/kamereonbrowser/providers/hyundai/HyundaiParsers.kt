package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeLimitOptions
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.providers.net.array
import dev.davwheat.kamereonbrowser.providers.net.boolean
import dev.davwheat.kamereonbrowser.providers.net.double
import dev.davwheat.kamereonbrowser.providers.net.int
import dev.davwheat.kamereonbrowser.providers.net.obj
import dev.davwheat.kamereonbrowser.providers.net.primitive
import dev.davwheat.kamereonbrowser.providers.net.string
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull

/** One car in the account, with the IDs that the vehicle API wants in place of the VIN. */
internal data class HyundaiCar(
    val vehicle: Vehicle,
    val vehicleId: String,
    /** The `ccuCCS2ProtocolSupport` flag: 0 for the older protocol, anything else for CCS2. */
    val ccs2Support: Int,
) {
    val isCcs2: Boolean
        get() = ccs2Support != 0
}

/** Every reading that one status answer holds. */
internal data class HyundaiStatus(
    val battery: BatteryStatus?,
    val cockpit: Cockpit,
    val climate: ClimateStatus,
    val location: VehicleLocation?,
    val chargeLimit: ChargeLimit?,
    /** Whether the car reports distances in miles, which marks a right-hand-drive market. */
    val reportsMiles: Boolean = false,
)

internal object HyundaiParsers {
    /** HKC KiaUvoApiEU.py temperature_range: 14 to 31.5 °C in half degrees, which the hex temperature codes index. */
    val CLIMATE_TEMPERATURES = ClimateTemperatures(14.0, 31.5, 0.5)

    /** bluelinky constants.ts POSSIBLE_CHARGE_LIMIT_VALUES. */
    val CHARGE_LIMITS = ChargeLimitOptions(percents = listOf(50, 60, 70, 80, 90, 100), separateFastLimit = true)

    // The cars' local times are on the region's clock (HKC KiaUvoApiEU.py data_timezone).
    val REGION_ZONE: TimeZone = TimeZoneContext.System.get("Europe/Berlin")

    private val ELECTRIFIED_TYPES = setOf("EV", "PHEV", "PE")

    private val ELECTRIFIED_COMMANDS = setOf(
        CommandKind.CLIMATE_START,
        CommandKind.CLIMATE_STOP,
        CommandKind.CHARGE_START,
        CommandKind.CHARGE_STOP,
        CommandKind.SET_CHARGE_LIMIT,
        CommandKind.REFRESH_BATTERY,
        CommandKind.REFRESH_LOCATION,
    )

    private const val KM_PER_MILE = 1.609344

    fun vehicles(envelope: JsonObject): List<HyundaiCar> =
        envelope.obj("resMsg")?.array("vehicles").orEmpty().mapNotNull { element ->
            val car = element as? JsonObject ?: return@mapNotNull null
            val vin = car.string("vin") ?: return@mapNotNull null
            val vehicleId = car.string("vehicleId") ?: return@mapNotNull null
            val detail = car.obj("detailInfo")
            val electrified = car.string("type")?.uppercase() in ELECTRIFIED_TYPES
            HyundaiCar(
                vehicle = Vehicle(
                    vin = vin,
                    brand = Brand.HYUNDAI,
                    modelCode = null,
                    modelName = detail?.string("saleCarmdlEnNm") ?: car.string("vehicleName"),
                    nickname = car.string("nickname"),
                    modelYear = car.string("year"),
                    color = detail?.string("outColor"),
                    pictureUrl = null,
                    registrationNumber = null,
                    canGeneration = null,
                    ccsGen = null,
                    crossBadged = false,
                    isElectric = electrified,
                    activeServiceIds = emptySet(),
                    capabilities = VehicleCapabilities(
                        commands = if (electrified) ELECTRIFIED_COMMANDS else emptySet(),
                        hornLightsTargets = emptySet(),
                        climateTemperatures = CLIMATE_TEMPERATURES,
                        chargeLimits = CHARGE_LIMITS,
                    ),
                ),
                vehicleId = vehicleId,
                ccs2Support = car.int("ccuCCS2ProtocolSupport") ?: 0,
            )
        }

    /** The `resMsg.state.Vehicle` of a CCS2 status answer. */
    fun ccs2Status(envelope: JsonObject, electrified: Boolean): HyundaiStatus? {
        val state = envelope.obj("resMsg")?.obj("state")?.obj("Vehicle") ?: return null
        val updatedAt = state.string("Date")?.let { compactTime(it, TimeZone.UTC) }
        val dte = state.path("Drivetrain", "FuelSystem", "DTE")
        val dteUnit = dte?.int("Unit")
        val total = dte?.double("Total")?.takeIf(::isValidDte)?.let { toKm(it, dteUnit) }
        val ev = dte?.double("EV")?.takeIf { isValidDte(it) && it != 1023.0 }?.let { toKm(it, dteUnit) }
        val ice = dte?.double("ICE")?.takeIf(::isValidDte)?.let { toKm(it, dteUnit) }
        val isHybrid = ev != null || ice != null

        val charging = state.path("Green", "ChargingInformation")
        val chargingState = charging?.path("Charging")?.int("State")
        val fastening = charging?.path("ConnectorFastening")?.int("State")
        val lockState = state.path("Green", "ChargingConnector")?.int("LockState")
        val plug = when {
            fastening == 1 -> PlugState.PLUGGED_IN
            fastening == 0 && lockState == 0 -> PlugState.UNPLUGGED
            // HKC: Hyundai's older CCS2 cars leave out the connector lock, and there 0 means unplugged.
            fastening == 0 && lockState == null && (chargingState == null || chargingState == 0) -> PlugState.UNPLUGGED
            else -> PlugState.UNKNOWN
        }
        val remaining = charging?.path("Charging")?.int("RemainTime")
        val isCharging = when {
            chargingState == 0 || fastening == 0 -> false
            remaining != null -> remaining > 0
            else -> null
        }
        val management = state.path("Green", "BatteryManagement")
        val batteryStatus = if (!electrified) {
            null
        } else {
            BatteryStatus(
                levelPercent = management?.path("BatteryRemain")?.double("Ratio")?.roundToInt(),
                rangeKm = (if (isHybrid) ev else total)?.roundToInt(),
                rangeHvacOnKm = null,
                temperatureC = null,
                plug = plug,
                charging = when (isCharging) {
                    true -> ChargingState.CHARGING
                    false -> ChargingState.NOT_CHARGING
                    null -> ChargingState.UNKNOWN
                },
                remainingMinutes = remaining?.takeIf { isCharging == true },
                chargePowerLevel = null,
                // The car reports both in kJ.
                capacity = management?.path("BatteryCapacity")?.double("Value")?.let { it / 3600 },
                availableEnergy = management?.path("BatteryRemain")?.double("Value")?.let { it / 3600 },
                barLevel = null,
                updatedAt = updatedAt,
                reportedPowerKw = state.path("Green", "Electric", "SmartGrid")?.double("RealTimePower")?.takeIf { isCharging == true },
            )
        }

        val hvac = state.path("Cabin", "HVAC")
        val driver = hvac?.path("Row1", "Driver")
        val target = driver?.path("Temperature")?.let { temperature(it.primitive("Value")?.contentOrNull, it.int("Unit")) }
        val blower = driver?.path("Blower")?.int("SpeedLevel")
        val outside = hvac?.path("OutsideTemperature")?.let { temperature(it.primitive("Value")?.contentOrNull, it.int("Unit")) }

        val targetSoc = charging?.path("TargetSoC")
        return HyundaiStatus(
            battery = batteryStatus,
            cockpit = Cockpit(
                totalMileageKm = state.path("Drivetrain")?.double("Odometer"),
                fuelAutonomyKm = if (electrified) ice else total,
                fuelQuantity = null,
            ),
            climate = ClimateStatus(
                state = when {
                    blower == null -> ClimateState.UNKNOWN
                    blower > 0 -> ClimateState.ON
                    else -> ClimateState.OFF
                },
                internalTemperatureC = null,
                targetTemperatureC = target,
                externalTemperatureC = outside,
                updatedAt = updatedAt,
            ),
            location = ccs2Location(state),
            chargeLimit = targetSoc?.let {
                val standard = it.int("Standard")
                val quick = it.int("Quick")
                if (standard == null && quick == null) null else ChargeLimit(standard, notifyAtPercent = null, fastStopAtPercent = quick)
            },
            reportsMiles = dteUnit in MILE_UNITS,
        )
    }

    private fun ccs2Location(state: JsonObject): VehicleLocation? {
        val location = state.obj("Location") ?: return null
        val coordinates = location.obj("GeoCoord") ?: return null
        val latitude = coordinates.double("Latitude") ?: return null
        val longitude = coordinates.double("Longitude") ?: return null
        if (latitude == 0.0 && longitude == 0.0) return null
        val stamp = location.obj("TimeStamp")
        val updatedAt = location.string("Date")?.let { compactTime(it, TimeZone.UTC) }
            ?: stamp?.let(::timeStampObject)
            ?: location.string("TimeStamp")?.let { compactTime(it, TimeZone.UTC) }
        return VehicleLocation(latitude, longitude, location.double("Heading"), updatedAt)
    }

    private fun timeStampObject(stamp: JsonObject): Instant? {
        val year = stamp.int("Year") ?: return null
        return try {
            LocalDateTime(year, stamp.int("Mon") ?: return null, stamp.int("Day") ?: return null, stamp.int("Hour") ?: 0, stamp.int("Min") ?: 0, stamp.int("Sec") ?: 0)
                .toInstant(REGION_ZONE, TransitionHandler.USE_OFFSET_BEFORE)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** The `resMsg.vehicleStatusInfo` of an older car's status answer. */
    fun legacyStatus(envelope: JsonObject, electrified: Boolean): HyundaiStatus? {
        val info = envelope.obj("resMsg")?.obj("vehicleStatusInfo") ?: return null
        val status = info.obj("vehicleStatus") ?: return null
        val updatedAt = status.string("time")?.let { compactTime(it, REGION_ZONE) }
        val ev = status.obj("evStatus")
        val ranges = (ev?.array("drvDistance")?.firstOrNull() as? JsonObject)?.obj("rangeByFuel")
        val evRange = ranges?.obj("evModeRange")?.distanceKm()
        val totalRange = ranges?.obj("totalAvailableRange")?.distanceKm()
        val plugged = ev?.int("batteryPlugin")
        val charging = ev?.boolean("batteryCharge")
        val remaining = ev?.obj("remainTime2")?.obj("atc")?.int("value")
        val battery = if (!electrified || ev == null) {
            null
        } else {
            BatteryStatus(
                levelPercent = ev.double("batteryStatus")?.roundToInt(),
                rangeKm = (evRange ?: totalRange)?.roundToInt(),
                rangeHvacOnKm = null,
                temperatureC = null,
                plug = when {
                    plugged == null -> PlugState.UNKNOWN
                    plugged > 0 -> PlugState.PLUGGED_IN
                    else -> PlugState.UNPLUGGED
                },
                charging = when (charging) {
                    true -> ChargingState.CHARGING
                    false -> ChargingState.NOT_CHARGING
                    null -> ChargingState.UNKNOWN
                },
                remainingMinutes = remaining?.takeIf { charging == true },
                chargePowerLevel = null,
                capacity = null,
                availableEnergy = null,
                barLevel = null,
                updatedAt = updatedAt,
                reportedPowerKw = ev.obj("batteryPower")?.double("batteryStndChrgPower")?.takeIf { charging == true && it > 0 },
            )
        }
        val limits = ev?.obj("reservChargeInfos")?.array("targetSOClist").orEmpty().filterIsInstance<JsonObject>()
        fun limitFor(plugType: Int) = limits.lastOrNull { it.int("plugType") == plugType }?.int("targetSOClevel")
        val airTemperature = status.obj("airTemp")
        val coordinates = info.obj("vehicleLocation")
        return HyundaiStatus(
            battery = battery,
            cockpit = Cockpit(
                totalMileageKm = info.obj("odometer")?.distanceKm(),
                fuelAutonomyKm = if (electrified) null else totalRange,
                fuelQuantity = null,
            ),
            climate = ClimateStatus(
                state = when (status.boolean("airCtrlOn")) {
                    true -> ClimateState.ON
                    false -> ClimateState.OFF
                    null -> ClimateState.UNKNOWN
                },
                internalTemperatureC = null,
                targetTemperatureC = airTemperature?.let { legacyTemperature(it.string("value"), it.int("unit")) },
                externalTemperatureC = null,
                updatedAt = updatedAt,
            ),
            location = coordinates?.let { legacyLocation(it, REGION_ZONE) },
            chargeLimit = if (limits.isEmpty()) null else ChargeLimit(limitFor(AC_PLUG), notifyAtPercent = null, fastStopAtPercent = limitFor(DC_PLUG)),
            reportsMiles = info.obj("odometer")?.int("unit") in MILE_UNITS,
        )
    }

    /**
     * A `gpsDetail` or flat location from `/location/park` or `/location`. HKC: the parked location is on the
     * region's clock, the forced one in UTC.
     */
    fun location(envelope: JsonObject, zone: TimeZone): VehicleLocation? {
        val message = envelope.obj("resMsg") ?: return null
        return legacyLocation(message.obj("gpsDetail") ?: message, zone)
    }

    private fun legacyLocation(location: JsonObject, zone: TimeZone): VehicleLocation? {
        val coordinates = location.obj("coord") ?: return null
        val latitude = coordinates.double("lat") ?: return null
        val longitude = coordinates.double("lon") ?: return null
        if (latitude == 0.0 && longitude == 0.0) return null
        return VehicleLocation(latitude, longitude, location.double("head"), location.string("time")?.let { compactTime(it, zone) })
    }

    // bluelinky EVChargeModeTypes: 0 is fast (DC), 1 is slow (AC).
    const val DC_PLUG = 0
    const val AC_PLUG = 1

    /** The temperature code that older cars want: the index into [CLIMATE_TEMPERATURES], in hex, then `H`. */
    fun temperatureCode(celsius: Double): String {
        val index = ((CLIMATE_TEMPERATURES.nearest(celsius) - CLIMATE_TEMPERATURES.minC) / CLIMATE_TEMPERATURES.stepC).roundToInt()
        return index.toString(16).uppercase().padStart(2, '0') + "H"
    }

    private fun legacyTemperature(code: String?, unit: Int?): Double? {
        if (unit != null && unit != 0) return null
        val index = code?.removeSuffix("H")?.toIntOrNull(16) ?: return null
        return (CLIMATE_TEMPERATURES.minC + index * CLIMATE_TEMPERATURES.stepC).takeIf { it <= CLIMATE_TEMPERATURES.maxC }
    }

    private fun temperature(value: String?, unit: Int?): Double? {
        val number = value?.toDoubleOrNull() ?: return null
        return when (unit) {
            null, 0 -> number
            1 -> (number - 32) * 5 / 9
            else -> null
        }
    }

    private fun JsonObject.distanceKm(): Double? = double("value")?.let { toKm(it, int("unit")) }

    private val MILE_UNITS = setOf(2, 3)

    // HKC const.py DISTANCE_UNITS: 1 is kilometres, 2 and 3 are miles, 0 is unspecified and read as kilometres.
    private fun toKm(value: Double, unit: Int?): Double? = when (unit) {
        null, 0, 1 -> value
        2, 3 -> value * KM_PER_MILE
        else -> null
    }

    // HKC utils.py refine_dte_distance: 4095 is the car's "no reading", and the field holds at most 4094.
    private fun isValidDte(value: Double): Boolean = value in 0.0..4094.0

    /** A compact `yyyyMMddHHmmss`, with an optional fraction after a dot, on [zone]'s clock. */
    fun compactTime(raw: String, zone: TimeZone): Instant? {
        val digits = raw.substringBefore('.')
        if (digits.length != 14 || !digits.all(Char::isDigit)) return null
        return try {
            LocalDateTime(
                digits.substring(0, 4).toInt(),
                digits.substring(4, 6).toInt(),
                digits.substring(6, 8).toInt(),
                digits.substring(8, 10).toInt(),
                digits.substring(10, 12).toInt(),
                digits.substring(12, 14).toInt(),
            ).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun JsonObject.path(vararg keys: String): JsonObject? =
        keys.fold(this as JsonObject?) { node, key -> node?.obj(key) }
}
