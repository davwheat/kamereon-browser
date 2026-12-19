package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.CCS2_ID
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.CCS2_VIN
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.LEGACY_VIN
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiFixtures.PETROL_VIN
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal class HyundaiParsersTest {
    private fun parse(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    @Test
    fun `the vehicle list keeps each car's ID and protocol and offers commands only to electric cars`() {
        val cars = HyundaiParsers.vehicles(parse(HyundaiFixtures.vehicles.body))

        assertEquals(listOf(CCS2_VIN, LEGACY_VIN, PETROL_VIN), cars.map { it.vehicle.vin })
        val ioniq = cars[0]
        assertEquals(CCS2_ID, ioniq.vehicleId)
        assertTrue(ioniq.isCcs2)
        assertEquals("Ioniq", ioniq.vehicle.displayName)
        assertEquals("IONIQ 5", ioniq.vehicle.modelName)
        assertTrue(ioniq.vehicle.isElectric)
        assertFalse(cars[1].isCcs2)
        val petrol = cars[2].vehicle
        assertFalse(petrol.isElectric)
        assertTrue(petrol.capabilities.commands.isEmpty())
        assertFalse(cars[1].vehicle.capabilities.supports(CommandKind.HORN_LIGHTS))
    }

    @Test
    fun `capabilities accept half degrees from 14 to 31_5 and the six charge limits`() {
        val capabilities = HyundaiParsers.vehicles(parse(HyundaiFixtures.vehicles.body))[0].vehicle.capabilities
        assertTrue(capabilities.supports(VehicleCommand.StartClimate(21.5)))
        assertTrue(capabilities.supports(VehicleCommand.StartClimate(14.0)))
        assertTrue(capabilities.supports(VehicleCommand.StartClimate(31.5)))
        assertFalse(capabilities.supports(VehicleCommand.StartClimate(21.25)))
        assertFalse(capabilities.supports(VehicleCommand.StartClimate(32.0)))
        assertTrue(capabilities.supports(VehicleCommand.SetChargeLimit(80, fastPercent = 90)))
        assertFalse(capabilities.supports(VehicleCommand.SetChargeLimit(85)))
        assertFalse(capabilities.supports(VehicleCommand.SetChargeLimit(80, fastPercent = 40)))
    }

    @Test
    fun `a CCS2 status gives the battery the AC and DC limits the climate and the location in UTC`() {
        val status = HyundaiParsers.ccs2Status(parse(HyundaiFixtures.ccs2Status.body), electrified = true)!!

        val battery = status.battery!!
        assertEquals(73, battery.levelPercent)
        assertEquals(350, battery.rangeKm)
        assertEquals(PlugState.PLUGGED_IN, battery.plug)
        assertEquals(ChargingState.CHARGING, battery.charging)
        assertEquals(95, battery.remainingMinutes)
        assertEquals(10.5, battery.reportedPowerKw)
        assertEquals(78.0, battery.capacity)
        assertEquals(52.0, battery.availableEnergy)
        assertEquals(Instant.parse("2026-12-19T08:55:00Z"), battery.updatedAt)
        assertEquals(ChargeLimit(stopAtPercent = 80, notifyAtPercent = null, fastStopAtPercent = 90), status.chargeLimit)
        assertEquals(12345.6, status.cockpit.totalMileageKm)
        assertEquals(ClimateState.ON, status.climate.state)
        assertEquals(21.5, status.climate.targetTemperatureC)
        assertEquals(4.0, status.climate.externalTemperatureC)
        val location = status.location!!
        assertEquals(52.52, location.latitude)
        assertEquals(90.0, location.directionDegrees)
        // HKC: the TimeStamp object is on Europe/Berlin's clock, an hour ahead of UTC in December.
        assertEquals(Instant.parse("2026-12-19T08:50:00Z"), location.updatedAt)
    }

    @Test
    fun `a CCS2 status reads miles sentinels and an unplugged Hyundai without a connector lock`() {
        val body = """{"resMsg":{"state":{"Vehicle":{"Drivetrain":{"FuelSystem":{"DTE":{"Total":4095,"EV":100,"ICE":200,"Unit":2}}},
            "Green":{"ChargingInformation":{"ConnectorFastening":{"State":0},"Charging":{"RemainTime":40}}},
            "Cabin":{"HVAC":{"Row1":{"Driver":{"Temperature":{"Value":"OFF","Unit":0},"Blower":{"SpeedLevel":0}}}}}}}}}"""
        val status = HyundaiParsers.ccs2Status(parse(body), electrified = true)!!

        val battery = status.battery!!
        assertEquals(161, battery.rangeKm)
        assertEquals(PlugState.UNPLUGGED, battery.plug)
        assertEquals(ChargingState.NOT_CHARGING, battery.charging)
        assertNull(battery.remainingMinutes)
        assertEquals(321.8688, status.cockpit.fuelAutonomyKm!!, 0.0001)
        assertEquals(ClimateState.OFF, status.climate.state)
        assertNull(status.climate.targetTemperatureC)
        assertNull(status.location)
    }

    @Test
    fun `an older car's status converts miles and reads its local times and hex temperature`() {
        val status = HyundaiParsers.legacyStatus(parse(HyundaiFixtures.legacyStatus.body), electrified = true)!!

        val battery = status.battery!!
        assertEquals(64, battery.levelPercent)
        assertEquals(241, battery.rangeKm)
        assertEquals(PlugState.UNPLUGGED, battery.plug)
        assertEquals(ChargingState.NOT_CHARGING, battery.charging)
        assertNull(battery.remainingMinutes)
        assertEquals(Instant.parse("2026-12-19T08:55:00Z"), battery.updatedAt)
        assertEquals(ChargeLimit(stopAtPercent = 90, notifyAtPercent = null, fastStopAtPercent = 80), status.chargeLimit)
        assertEquals(1609.344, status.cockpit.totalMileageKm!!, 0.0001)
        assertEquals(ClimateState.OFF, status.climate.state)
        assertEquals(21.0, status.climate.targetTemperatureC)
        assertEquals(Instant.parse("2026-12-19T08:40:00Z"), status.location!!.updatedAt)
    }

    @Test
    fun `parked locations are on the region's clock and forced ones in UTC`() {
        val envelope = parse(HyundaiFixtures.parkedLocation.body)
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"), HyundaiParsers.location(envelope, HyundaiParsers.REGION_ZONE)!!.updatedAt)
        assertEquals(Instant.parse("2026-12-19T09:30:00Z"), HyundaiParsers.location(envelope, TimeZone.UTC)!!.updatedAt)
        assertEquals(Instant.parse("2026-07-01T10:00:00Z"), HyundaiParsers.compactTime("20260701120000", HyundaiParsers.REGION_ZONE))
        assertNull(HyundaiParsers.compactTime("2026-07-01", TimeZone.UTC))
    }

    @Test
    fun `temperature codes index HKC's half-degree range in hex`() {
        assertEquals("00H", HyundaiParsers.temperatureCode(14.0))
        assertEquals("0EH", HyundaiParsers.temperatureCode(21.0))
        assertEquals("0FH", HyundaiParsers.temperatureCode(21.5))
        assertEquals("23H", HyundaiParsers.temperatureCode(31.5))
    }
}
