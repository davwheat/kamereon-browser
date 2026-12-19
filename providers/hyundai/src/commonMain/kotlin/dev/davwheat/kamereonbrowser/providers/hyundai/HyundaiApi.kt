package dev.davwheat.kamereonbrowser.providers.hyundai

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
import dev.davwheat.kamereonbrowser.providers.api.FeatureUnsupportedException
import dev.davwheat.kamereonbrowser.providers.api.NoDataException
import dev.davwheat.kamereonbrowser.providers.api.VehicleBackend
import dev.davwheat.kamereonbrowser.providers.net.array
import dev.davwheat.kamereonbrowser.providers.net.string
import io.ktor.http.HttpMethod
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * One Hyundai Bluelink Europe account. Reads come from the servers' cache of the car's state and don't wake the car.
 * See docs/hyundai.md.
 */
internal class HyundaiApi(
    private val client: HyundaiClient,
    private val control: HyundaiControl,
    private val clock: Clock,
) : VehicleBackend {
    override val brand: Brand = Brand.HYUNDAI

    private val carsMutex = Mutex()
    private var cars: Map<String, HyundaiCar> = emptyMap()

    // The battery, cockpit, climate, and charge limit sections all come from one status answer. Hyundai allows about
    // 200 calls a day, so sections that load together share one call.
    private val statusMutex = Mutex()
    private val milesCars = mutableMapOf<String, Boolean>()
    private val statuses = mutableMapOf<String, Pair<Instant, HyundaiStatus>>()

    override suspend fun vehicles(): List<Vehicle> {
        val envelope = client.call(VEHICLES, HttpMethod.Get, listOf("api", "v1", "spa", "vehicles"), ccs2Support = 0)
        val list = HyundaiParsers.vehicles(envelope)
        carsMutex.withLock { cars = list.associateBy { it.vehicle.vin } }
        return list.map { it.vehicle }
    }

    override suspend fun battery(vehicle: Vehicle): BatteryStatus {
        requireElectrified(vehicle, BATTERY)
        return status(vehicle).battery ?: throw NoDataException("The status has no battery reading")
    }

    override suspend fun cockpit(vehicle: Vehicle): Cockpit = status(vehicle).cockpit

    override suspend fun climate(vehicle: Vehicle): ClimateStatus = status(vehicle).climate

    override suspend fun chargeLimit(vehicle: Vehicle): ChargeLimit {
        requireElectrified(vehicle, CHARGE_LIMIT)
        return status(vehicle).chargeLimit ?: throw NoDataException("The status has no charge limits")
    }

    override suspend fun location(vehicle: Vehicle): VehicleLocation {
        val car = car(vehicle)
        val parked = try {
            HyundaiParsers.location(
                client.call(LOCATION_PARK, HttpMethod.Get, carPath(car, "location", "park"), car.ccs2Support),
                HyundaiParsers.REGION_ZONE,
            )
        } catch (_: NoDataException) {
            null
        }
        return parked ?: status(vehicle).location ?: throw NoDataException("The car hasn't sent its location")
    }

    override suspend fun charges(vehicle: Vehicle): List<ChargeSession> =
        throw FeatureUnsupportedException(ApiError(CHARGES, null, "This app doesn't read Hyundai's charge history"))

    override suspend fun send(vehicle: Vehicle, command: VehicleCommand): String? {
        val car = car(vehicle)
        val (reported, reportsMiles) = statusMutex.withLock { statuses.remove(car.vehicleId)?.second to milesCars[car.vehicleId] }
        return when (command) {
            VehicleCommand.RefreshBattery, VehicleCommand.RefreshClimate -> forceRefresh(car, location = false)
            VehicleCommand.RefreshLocation -> forceRefresh(car, location = true)
            is VehicleCommand.StartClimate -> if (car.isCcs2) {
                controlled(CLIMATE_CCS2, car, carPathV2(car, "ccs2", "control", "temperature"), ccs2StartClimate(command.targetTemperatureC, reportsMiles == true))
            } else {
                messageId(client.call(CLIMATE, HttpMethod.Post, carPath(car, "control", "temperature"), car.ccs2Support, legacyStartClimate(command.targetTemperatureC)))
            }
            VehicleCommand.StopClimate -> if (car.isCcs2) {
                controlled(CLIMATE_CCS2, car, carPathV2(car, "ccs2", "control", "temperature"), buildJsonObject { put("command", "stop") })
            } else {
                messageId(client.call(CLIMATE, HttpMethod.Post, carPath(car, "control", "temperature"), car.ccs2Support, LEGACY_STOP_CLIMATE))
            }
            VehicleCommand.StartCharge -> charge(car, "start")
            VehicleCommand.StopCharge -> charge(car, "stop")
            is VehicleCommand.SetChargeLimit -> {
                val fast = command.fastPercent ?: reported?.chargeLimit?.fastStopAtPercent ?: command.percent
                messageId(client.call(CHARGE_TARGET, HttpMethod.Post, carPath(car, "charge", "target"), car.ccs2Support, chargeLimits(command.percent, fast)))
            }
            is VehicleCommand.HornLights -> throw FeatureUnsupportedException(ApiError(command.kind.name.lowercase(), null, "Not offered for Hyundai cars"))
        }
    }

    override suspend fun actionStatus(vehicle: Vehicle, actionId: String): ActionState {
        val car = car(vehicle)
        val envelope = client.call(RECORDS, HttpMethod.Get, listOf("api", "v1", "spa", "notifications", car.vehicleId, "records"), car.ccs2Support)
        return actionState(envelope, actionId)
    }

    private suspend fun forceRefresh(car: HyundaiCar, location: Boolean): String? {
        if (car.isCcs2) {
            client.call(FORCE_CCS2, HttpMethod.Get, carPath(car, "ccs2", "carstatus"), car.ccs2Support)
        } else if (location) {
            client.call(FORCE_LOCATION, HttpMethod.Get, carPath(car, "location"), car.ccs2Support)
        } else {
            client.call(FORCE_STATUS, HttpMethod.Get, carPath(car, "status"), car.ccs2Support)
        }
        // Hyundai doesn't report a refresh in the notification records, so only re-reading the state confirms it.
        return null
    }

    private suspend fun charge(car: HyundaiCar, action: String): String? = if (car.isCcs2) {
        controlled(CHARGE_CCS2, car, carPathV2(car, "ccs2", "control", "charge"), buildJsonObject { put("command", action) })
    } else {
        messageId(
            client.call(
                CHARGE,
                HttpMethod.Post,
                carPath(car, "control", "charge"),
                car.ccs2Support,
                buildJsonObject {
                    put("action", action)
                    put("deviceId", client.deviceId)
                },
            ),
        )
    }

    // HKC sends a CCS2 car's commands with the control token, which needs the PIN; older cars take the CCS token.
    private suspend fun controlled(endpoint: String, car: HyundaiCar, path: List<String>, body: JsonObject): String? {
        val token = control.token()
        val envelope = try {
            client.call(endpoint, HttpMethod.Post, path, car.ccs2Support, body, controlToken = token)
        } catch (e: HyundaiApiException) {
            if (e.resCode != HyundaiErrors.CONTROL_TOKEN_INVALID) throw e
            control.invalidate(token)
            client.call(endpoint, HttpMethod.Post, path, car.ccs2Support, body, controlToken = control.token())
        }
        return messageId(envelope)
    }

    private suspend fun status(vehicle: Vehicle): HyundaiStatus {
        val car = car(vehicle)
        return statusMutex.withLock {
            statuses[car.vehicleId]?.takeIf { clock.now() - it.first < STATUS_REUSE }?.second
                ?: readStatus(car, vehicle.isElectric).also {
                    statuses[car.vehicleId] = clock.now() to it
                    milesCars[car.vehicleId] = it.reportsMiles
                }
        }
    }

    // HKC reads every car's status from the CCS2 endpoint (its issue #1546). evcc and bluelinky read an older car's
    // from status/latest, so that's the fallback when the CCS2 endpoint has nothing for it.
    private suspend fun readStatus(car: HyundaiCar, electrified: Boolean): HyundaiStatus {
        val ccs2 = try {
            HyundaiParsers.ccs2Status(client.call(STATUS_CCS2, HttpMethod.Get, carPath(car, "ccs2", "carstatus", "latest"), car.ccs2Support), electrified)
        } catch (e: HyundaiApiException) {
            if (car.isCcs2 || e.resCode != HyundaiErrors.TEMPORARILY_UNAVAILABLE) throw e
            null
        } catch (e: NoDataException) {
            if (car.isCcs2) throw e
            null
        }
        if (ccs2 != null || car.isCcs2) return ccs2 ?: throw NoDataException("The status has no vehicle state")
        return HyundaiParsers.legacyStatus(client.call(STATUS_LEGACY, HttpMethod.Get, carPathV2(car, "status", "latest"), car.ccs2Support), electrified)
            ?: throw NoDataException("The status has no vehicle state")
    }

    private suspend fun car(vehicle: Vehicle): HyundaiCar {
        carsMutex.withLock { cars[vehicle.vin] }?.let { return it }
        vehicles()
        return carsMutex.withLock { cars[vehicle.vin] }
            ?: throw ApiException(ApiError(VEHICLES, null, "This car isn't in the Bluelink account"))
    }

    private fun requireElectrified(vehicle: Vehicle, endpoint: String) {
        if (!vehicle.isElectric) throw FeatureUnsupportedException(ApiError(endpoint, null, "This app reads only Hyundai's electric and plug-in hybrid cars"))
    }

    private fun carPath(car: HyundaiCar, vararg rest: String) = listOf("api", "v1", "spa", "vehicles", car.vehicleId) + rest

    private fun carPathV2(car: HyundaiCar, vararg rest: String) = listOf("api", "v2", "spa", "vehicles", car.vehicleId) + rest

    private fun messageId(envelope: JsonObject): String? = envelope.string("msgId")

    internal companion object {
        const val VEHICLES = "ccapi/spa/vehicles"
        const val STATUS_CCS2 = "ccapi/spa/vehicles/{id}/ccs2/carstatus/latest"
        const val STATUS_LEGACY = "ccapi/v2/spa/vehicles/{id}/status/latest"
        const val FORCE_CCS2 = "ccapi/spa/vehicles/{id}/ccs2/carstatus"
        const val FORCE_STATUS = "ccapi/spa/vehicles/{id}/status"
        const val FORCE_LOCATION = "ccapi/spa/vehicles/{id}/location"
        const val LOCATION_PARK = "ccapi/spa/vehicles/{id}/location/park"
        const val CLIMATE = "ccapi/spa/vehicles/{id}/control/temperature"
        const val CLIMATE_CCS2 = "ccapi/v2/spa/vehicles/{id}/ccs2/control/temperature"
        const val CHARGE = "ccapi/spa/vehicles/{id}/control/charge"
        const val CHARGE_CCS2 = "ccapi/v2/spa/vehicles/{id}/ccs2/control/charge"
        const val CHARGE_TARGET = "ccapi/spa/vehicles/{id}/charge/target"
        const val RECORDS = "ccapi/spa/notifications/{id}/records"
        const val BATTERY = "battery"
        const val CHARGE_LIMIT = "charge limit"
        const val CHARGES = "charges"

        private val STATUS_REUSE = 5.seconds

        // HKC ApiImplType1.py stop_climate, for older cars.
        private val LEGACY_STOP_CLIMATE = buildJsonObject {
            put("action", "stop")
            put("hvacType", 0)
            putJsonObject("options") {
                put("defrost", true)
                put("heating1", 1)
            }
            put("tempCode", "10H")
            put("unit", "C")
        }

        // HKC ApiImplType1.py start_climate, for older cars, with HKC's defaults: no defrost or heating, 5 minutes.
        fun legacyStartClimate(celsius: Double) = buildJsonObject {
            put("action", "start")
            put("hvacType", 0)
            putJsonObject("options") {
                put("defrost", false)
                put("heating1", 0)
                put("igniOnDuration", 5)
            }
            put("tempCode", HyundaiParsers.temperatureCode(celsius))
            put("unit", "C")
        }

        // HKC ApiImplType1.py start_climate, for CCS2 cars, with HKC's defaults. HKC ApiImpl.py _get_drv_seat_loc
        // takes a car that reports miles to be right-hand drive, and any other car, or one not read yet, to be
        // left-hand drive.
        fun ccs2StartClimate(celsius: Double, rightHandDrive: Boolean) = buildJsonObject {
            put("command", "start")
            put("ignitionDuration", 5)
            put("strgWhlHeating", JsonNull)
            put("hvacTempType", 1)
            put("hvacTemp", HyundaiParsers.CLIMATE_TEMPERATURES.nearest(celsius))
            put("sideRearMirrorHeating", 0)
            put("drvSeatLoc", if (rightHandDrive) "R" else "L")
            putJsonObject("seatClimateInfo") {
                put("drvSeatClimateState", JsonNull)
                put("psgSeatClimateState", JsonNull)
                put("rrSeatClimateState", JsonNull)
                put("rlSeatClimateState", JsonNull)
            }
            put("tempUnit", "C")
            put("windshieldFrontDefogState", false)
        }

        // HKC ApiImplType1.py set_charge_limits: both plug types in one call.
        fun chargeLimits(ac: Int, dc: Int) = buildJsonObject {
            putJsonArray("targetSOClist") {
                addJsonObject {
                    put("plugType", HyundaiParsers.DC_PLUG)
                    put("targetSOClevel", dc)
                }
                addJsonObject {
                    put("plugType", HyundaiParsers.AC_PLUG)
                    put("targetSOClevel", ac)
                }
            }
        }

        /** HKC ApiImplType1.py check_action_status: the record whose `recordId` is the command's `msgId`. */
        fun actionState(envelope: JsonObject, actionId: String): ActionState {
            val record = envelope.array("resMsg").orEmpty().filterIsInstance<JsonObject>().firstOrNull { it.string("recordId") == actionId }
                ?: return ActionState.InProgress
            return when (record.string("result")) {
                "success" -> ActionState.Succeeded
                "fail" -> ActionState.Failed("Hyundai reports that the command failed")
                "non-response" -> ActionState.Failed("The car didn't respond")
                else -> ActionState.InProgress
            }
        }
    }
}
