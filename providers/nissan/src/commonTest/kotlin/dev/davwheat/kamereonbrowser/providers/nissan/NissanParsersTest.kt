package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.net.parseIsoInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.serialization.json.Json

internal class NissanParsersTest {
    private fun battery(attributes: String) =
        NissanParsers.batteryV3(Json.parseToJsonElement("""{"data":{"type":"BatteryStatus","id":"VIN","attributes":$attributes}}"""))

    @Test
    fun `Micra unplugged omits plugStatus and remaining time`() {
        val status = battery(
            """{"lastUpdateTime":"2026-12-18T23:59:12.345Z","batteryLevel":81,"batteryAutonomy":312,"batteryTemperature":9,"chargingStatus":0}""",
        )

        assertEquals(81, status.levelPercent)
        assertEquals(312, status.rangeKm)
        assertEquals(PlugState.UNKNOWN, status.plug)
        assertEquals(ChargingState.NOT_CHARGING, status.charging)
        assertNull(status.remainingMinutes)
        assertFalse(status.isCableConnected)
        assertFalse(status.isCharging)
        assertEquals(Instant.parse("2026-12-18T23:59:12.345Z"), status.updatedAt)
    }

    @Test
    fun `Micra plugged in waiting for current reads chargingStatus 0_3`() {
        val status = battery(
            """{"lastUpdateTime":"2026-12-18T21:12:36Z","batteryLevel":62.0,"batteryAutonomy":248,"batteryTemperature":17,
               |"plugStatus":1,"chargingStatus":0.3,"chargingRemainingTime":95}""".trimMargin(),
        )

        assertEquals(62, status.levelPercent)
        assertEquals(PlugState.PLUGGED_IN, status.plug)
        assertEquals(ChargingState.WAITING_FOR_CURRENT, status.charging)
        assertEquals(95, status.remainingMinutes)
        assertTrue(status.isCableConnected)
        assertFalse(status.isCharging)
    }

    @Test
    fun `a positive chargingStatus without plugStatus means a cable is connected`() {
        val status = battery("""{"batteryLevel":50,"chargingStatus":1.0}""")

        assertTrue(status.isCableConnected)
        assertTrue(status.isCharging)
    }

    @Test
    fun `Leaf ZE1 takes the range from rangeHvacOff when batteryAutonomy is 0`() {
        val status = battery(
            """{"lastUpdateTime":"2026-12-19T07:30:00Z","batteryLevel":78,"batteryAutonomy":0,"rangeHvacOff":179,"rangeHvacOn":161,
               |"batteryTemperature":12,"plugStatus":0,"chargingStatus":0,"chargingRemainingTime":0,"chargePower":1,
               |"batteryCapacity":40,"batteryBarLevel":9}""".trimMargin(),
        )

        assertEquals(179, status.rangeKm)
        assertEquals(161, status.rangeHvacOnKm)
        assertEquals(PlugState.UNPLUGGED, status.plug)
        assertEquals(1, status.chargePowerLevel)
        assertEquals(40.0, status.capacity!!, 0.0)
        assertEquals(9, status.barLevel)
    }

    @Test
    fun `range falls back to rangeHvacOn last`() {
        assertEquals(150, battery("""{"batteryAutonomy":0,"rangeHvacOn":150}""").rangeKm)
    }

    @Test
    fun `Leaf ZE2 reads capacity and available energy`() {
        val status = battery(
            """{"lastUpdateTime":"2026-12-19T08:25:00Z","batteryLevel":54,"batteryAutonomy":281,"batteryTemperature":14,
               |"plugStatus":1,"chargingStatus":0.1,"chargingRemainingTime":210,"batteryCapacity":75,"batteryAvailableEnergy":40.5}""".trimMargin(),
        )

        assertEquals(281, status.rangeKm)
        assertEquals(ChargingState.WAITING_FOR_SCHEDULE, status.charging)
        assertEquals(40.5, status.availableEnergy!!, 0.0)
    }

    @Test
    fun `the older v1 battery response uses chargeStatus and timeRequiredToFull`() {
        val status = NissanParsers.batteryV1(
            Json.parseToJsonElement(
                """{"data":{"attributes":{"batteryLevel":40,"rangeHvacOff":90,"rangeHvacOn":80,"plugStatus":1,"chargeStatus":1,
                   |"chargePower":2,"timeRequiredToFullSlow":600,"timeRequiredToFullNormal":300,"timeRequiredToFullFast":45}}}""".trimMargin(),
            ),
        )

        assertEquals(90, status.rangeKm)
        assertEquals(ChargingState.CHARGING, status.charging)
        assertEquals(300, status.remainingMinutes)
    }

    @Test
    fun `charging states map from the documented values`() {
        val expected = mapOf(
            0.0 to ChargingState.NOT_CHARGING,
            0.1 to ChargingState.WAITING_FOR_SCHEDULE,
            0.2 to ChargingState.ENDED,
            0.3 to ChargingState.WAITING_FOR_CURRENT,
            0.4 to ChargingState.FLAP_OPEN,
            1.0 to ChargingState.CHARGING,
            -1.0 to ChargingState.ERROR,
            -1.1 to ChargingState.UNAVAILABLE,
            0.7 to ChargingState.UNKNOWN,
        )
        expected.forEach { (value, state) -> assertEquals(state, NissanParsers.chargingState(value), "$value") }
        assertEquals(PlugState.ERROR, NissanParsers.plugState(-1.0))
    }

    @Test
    fun `dates parse with milliseconds or seconds or minutes only`() {
        assertEquals(Instant.parse("2026-12-18T23:59:12.345Z"), parseIsoInstant("2026-12-18T23:59:12.345Z"))
        assertEquals(Instant.parse("2026-12-18T21:12:36Z"), parseIsoInstant("2026-12-18T21:12:36Z"))
        assertEquals(Instant.parse("2026-12-18T21:12:00Z"), parseIsoInstant("2026-12-18T21:12Z"))
        assertEquals(Instant.parse("2026-12-18T20:12:00Z"), parseIsoInstant("2026-12-18T21:12+01:00"))
        assertEquals(Instant.parse("2026-12-18T21:12:36Z"), parseIsoInstant("2026-12-18 21:12:36"))
        assertNull(parseIsoInstant("yesterday"))
    }

    @Test
    fun `a date alone is the start of its UTC day`() {
        assertEquals(Instant.parse("2026-12-18T00:00:00Z"), parseIsoInstant("2026-12-18"))
        assertEquals(Instant.parse("2026-12-18T21:12:00Z"), parseIsoInstant(" 2026-12-18 21:12 "))
    }

    @Test
    fun `vehicles accept activationState or state and string or boolean flags`() {
        val vehicles = NissanParsers.vehicles(
            Json.parseToJsonElement(
                """{"data":[{"vin":"VNVHTBEV3S0410271","modelCode":"HTB","modelName":"MICRA","canGeneration":"C1A_HS EVO",
                   |"iceEvFlag":"EV","ccsGen":1,"crossBadged":"true","pictureURL":"https://example.invalid/car.png",
                   |"services":[{"id":319,"activationState":"ACTIVATED"},{"id":"366","state":"activated"},{"id":303,"activationState":"DEACTIVATED"}]}],
                   |"driverSeatPosition":0}""".trimMargin(),
            ),
        )

        val micra = vehicles.single()
        assertEquals(setOf(319, 366), micra.activeServiceIds)
        assertEquals("1", micra.ccsGen)
        assertTrue(micra.crossBadged)
        assertTrue(micra.isElectric)
        assertEquals("Micra", micra.displayName)
        assertEquals("https://example.invalid/car.png", micra.pictureUrl)
    }

    @Test
    fun `action states compare without regard to case`() {
        fun state(attributes: String) = NissanParsers.actionState(Json.parseToJsonElement("""{"data":{"attributes":$attributes}}"""))

        assertEquals(ActionState.Succeeded, state("""{"status":"completed"}"""))
        assertEquals(ActionState.Succeeded, state("""{"status":"SYNCHRONIZED"}"""))
        assertEquals(ActionState.InProgress, state("""{"status":"Pending"}"""))
        assertTrue(state("""{"status":"cancelled"}""") is ActionState.Failed)
        assertTrue(state("""{"status":"PENDING","errorCode":"E42"}""") is ActionState.Failed)
    }
}
