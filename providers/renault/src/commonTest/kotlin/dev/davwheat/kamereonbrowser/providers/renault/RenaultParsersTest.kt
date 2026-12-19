package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.PlugState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.serialization.json.Json

internal class RenaultParsersTest {
    private fun parse(body: String) = Json.parseToJsonElement(body)

    @Test
    fun `picks the active account of the chosen brand`() {
        val person = parse(RenaultFixtures.person.body)
        assertEquals(RenaultFixtures.ACCOUNT_ID, RenaultParsers.accountId(person, Brand.RENAULT))
        assertEquals(RenaultFixtures.DACIA_ACCOUNT_ID, RenaultParsers.accountId(person, Brand.DACIA))
        assertNull(RenaultParsers.accountId(person, Brand.ALPINE))
        assertNull(RenaultParsers.accountId(parse("""{"accounts":[]}"""), Brand.RENAULT))
    }

    @Test
    fun `reads the vehicle list with its picture and registration and per-model capabilities`() {
        val vehicles = RenaultParsers.vehicles(parse(RenaultFixtures.vehicles.body), Brand.RENAULT)

        assertEquals(3, vehicles.size, "the link without a VIN is skipped")
        val zoe = vehicles[0]
        assertEquals(RenaultFixtures.VIN, zoe.vin)
        assertEquals(Brand.RENAULT, zoe.brand)
        assertEquals("X101VE", zoe.modelCode)
        assertEquals("ZOE", zoe.modelName)
        assertEquals("AB-123-CD", zoe.registrationNumber)
        assertEquals("https://example.invalid/large.png", zoe.pictureUrl)
        assertTrue(zoe.isElectric)
        assertTrue(zoe.capabilities.supports(CommandKind.CHARGE_START))
        assertFalse(zoe.capabilities.supports(CommandKind.REFRESH_BATTERY))
        assertFalse(zoe.capabilities.supports(CommandKind.REFRESH_CLIMATE))
        assertFalse(zoe.capabilities.supports(CommandKind.SET_CHARGE_LIMIT))
        assertEquals(ClimateTemperatures(17.0, 27.0), zoe.capabilities.climateTemperatures)

        val spring = vehicles[1]
        assertTrue(spring.capabilities.supports(CommandKind.CHARGE_START))
        assertTrue(spring.capabilities.supports(CommandKind.CHARGE_STOP))
        assertFalse(spring.capabilities.supports(CommandKind.HORN_LIGHTS))

        val captur = vehicles[2]
        assertFalse(captur.isElectric)
        assertFalse(captur.capabilities.supports(CommandKind.CHARGE_START))
        assertFalse(captur.capabilities.supports(CommandKind.CHARGE_STOP))
        assertEquals(emptySet(), captur.capabilities.availableHornLightsTargets)
    }

    @Test
    fun `an unknown model gets the default commands and a known one without a charge stop loses only that`() {
        val unknown = RenaultModel.of("ZZZ9ZZ").capabilities(isElectric = true)
        assertTrue(unknown.supports(CommandKind.CHARGE_START))
        assertTrue(unknown.supports(CommandKind.CHARGE_STOP))
        assertEquals(setOf(HornLightsTarget.HORN, HornLightsTarget.LIGHTS), unknown.availableHornLightsTargets)

        val twingo = RenaultModel.of("TWE1VE").capabilities(isElectric = true)
        assertTrue(twingo.supports(CommandKind.CHARGE_START))
        assertFalse(twingo.supports(CommandKind.CHARGE_STOP))

        val megane = RenaultModel.of("XCB1SE").capabilities(isElectric = true)
        assertFalse(megane.supports(CommandKind.CHARGE_START), "charge-start through settings would wipe the owner's programs")
    }

    @Test
    fun `reads the battery with the reported power in kilowatts`() {
        val battery = RenaultParsers.battery(parse(RenaultFixtures.battery(power = 7.4).body), RenaultModel.of("XBG1VE"))

        assertEquals(64, battery.levelPercent)
        assertEquals(180, battery.rangeKm)
        assertEquals(PlugState.PLUGGED_IN, battery.plug)
        assertEquals(ChargingState.CHARGING, battery.charging)
        assertEquals(95, battery.remainingMinutes)
        assertNull(battery.capacity, "0 means unknown")
        assertEquals(31.0, battery.availableEnergy)
        assertEquals(7.4, battery.reportedPowerKw)
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"), battery.updatedAt)
    }

    @Test
    fun `a Zoe phase 1 below a full battery that reports -1_1 is charging and other models stay unavailable`() {
        fun battery(model: String, level: Int) = RenaultParsers.battery(
            parse(RenaultFixtures.battery(status = -1.1).body.replace(""""batteryLevel":64""", """"batteryLevel":$level""")),
            RenaultModel.of(model),
        ).charging

        assertEquals(ChargingState.CHARGING, battery("X101VE", 64))
        assertEquals(ChargingState.UNAVAILABLE, battery("X101VE", 100))
        assertEquals(ChargingState.UNAVAILABLE, battery("X102VE", 64))
    }

    @Test
    fun `converts watts to kilowatts for the Zoe phase 1 and for any reading too large to be kilowatts`() {
        val zoe = RenaultParsers.battery(parse(RenaultFixtures.battery(power = 22.0).body), RenaultModel.of("X101VE"))
        assertEquals(0.022, zoe.reportedPowerKw)

        val large = RenaultParsers.battery(parse(RenaultFixtures.battery(power = 7400.0).body), RenaultModel.of("XBG1VE"))
        assertEquals(7.4, large.reportedPowerKw)

        assertNull(RenaultParsers.battery(parse(RenaultFixtures.battery(power = null).body), RenaultModel.of("XBG1VE")).reportedPowerKw)
    }

    @Test
    fun `maps every charging status including vehicle-to-grid and vehicle-to-load`() {
        val expected = mapOf(
            0.0 to ChargingState.NOT_CHARGING,
            0.1 to ChargingState.WAITING_FOR_SCHEDULE,
            0.2 to ChargingState.ENDED,
            0.3 to ChargingState.WAITING_FOR_CURRENT,
            0.4 to ChargingState.FLAP_OPEN,
            1.0 to ChargingState.CHARGING,
            -1.0 to ChargingState.ERROR,
            -1.1 to ChargingState.UNAVAILABLE,
            -1.3 to ChargingState.GRID_WAITING,
            -1.4 to ChargingState.LOAD_ADAPTER_CONNECTED,
            -1.5 to ChargingState.GRID_DISCHARGING,
            -1.6 to ChargingState.GRID_CHARGING,
            7.0 to ChargingState.UNKNOWN,
        )
        expected.forEach { (value, state) -> assertEquals(state, RenaultParsers.chargingState(value), "$value") }
        assertEquals(ChargingState.UNKNOWN, RenaultParsers.chargingState(null))

        val discharging = RenaultParsers.battery(parse(RenaultFixtures.battery(power = -3.2, status = -1.5).body), RenaultModel.of("R5E1VE"))
        assertTrue(discharging.isDischarging)
        assertFalse(discharging.isCharging)
        assertTrue(discharging.isCableConnected)
        assertEquals(-3.2, discharging.reportedPowerKw)
    }

    @Test
    fun `reads the cockpit and the location and the climate`() {
        val cockpit = RenaultParsers.cockpit(parse("""{"data":{"attributes":{"totalMileage":12345.6,"fuelQuantity":0}}}"""))
        assertEquals(12345.6, cockpit.totalMileageKm)

        val location = RenaultParsers.location(
            parse("""{"data":{"attributes":{"gpsLatitude":48.85,"gpsLongitude":2.35,"lastUpdateTime":"2026-12-19T08:00:00Z"}}}"""),
        )!!
        assertEquals(48.85, location.latitude)
        assertNull(RenaultParsers.location(parse("""{"data":{"attributes":{}}}""")))

        val climate = RenaultParsers.climate(
            parse("""{"data":{"attributes":{"hvacStatus":"on","internalTemperature":19.5,"externalTemperature":4.0}}}"""),
        )
        assertEquals(ClimateState.ON, climate.state)
        assertEquals(19.5, climate.internalTemperatureC)
        assertEquals(ClimateState.OFF, RenaultParsers.climate(parse("""{"data":{"attributes":{"hvacStatus":"off"}}}""")).state)
    }

    @Test
    fun `reads charges newest first and takes the duration from the dates when there are both`() {
        val charges = RenaultParsers.charges(
            parse(
                """{"data":{"attributes":{"charges":[
                |{"chargeStartDate":"2026-12-17T20:00:00Z","chargeEndDate":"2026-12-17T22:30:00Z","chargeDuration":9000,
                |"chargeStartBatteryLevel":20,"chargeEndBatteryLevel":80,"chargeEnergyRecovered":30.5},
                |{"chargeStartDate":"2026-12-18T20:00:00Z","chargeDuration":45}]}}}""".trimMargin(),
            ),
        )

        assertEquals(2, charges.size)
        assertEquals(45, charges[0].durationMinutes)
        assertEquals(150, charges[1].durationMinutes)
        assertEquals(30.5, charges[1].energyKwh)
    }

    @Test
    fun `reads a valid charge limit and rejects one that isn't`() {
        assertEquals(80, RenaultParsers.chargeLimit(parse("""{"data":{"attributes":{"socTarget":80,"socMin":20}}}"""))?.stopAtPercent)
        assertNull(RenaultParsers.chargeLimit(parse("""{"data":{"attributes":{"socTarget":0}}}""")))
        assertNull(RenaultParsers.chargeLimit(parse("""{"data":{"attributes":{"socTarget":80.5}}}""")))
        assertNull(RenaultParsers.chargeLimit(parse("""{"data":{"attributes":{}}}""")))
    }
}
