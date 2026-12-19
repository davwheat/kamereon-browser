package dev.davwheat.kamereonbrowser.charge.impl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChargingPowerTest {

    @Test
    fun `estimates power from the energy left to the limit`() {
        val power = estimateChargingPowerKw(capacity = 40.0, limitPercent = 80, levelPercent = 50, remainingMinutes = 100)

        assertEquals(7.2, power!!, absoluteTolerance = 0.001)
    }

    @Test
    fun `treats a capacity above 1000 as watt hours`() {
        val power = estimateChargingPowerKw(capacity = 40_000.0, limitPercent = 80, levelPercent = 50, remainingMinutes = 100)

        assertEquals(7.2, power!!, absoluteTolerance = 0.001)
    }

    @Test
    fun `needs every input`() {
        assertNull(estimateChargingPowerKw(null, 80, 50, 100))
        assertNull(estimateChargingPowerKw(40.0, null, 50, 100))
        assertNull(estimateChargingPowerKw(40.0, 80, null, 100))
        assertNull(estimateChargingPowerKw(40.0, 80, 50, null))
    }

    @Test
    fun `needs time left and a limit above the level`() {
        assertNull(estimateChargingPowerKw(40.0, 80, 50, 0))
        assertNull(estimateChargingPowerKw(40.0, 80, 80, 100))
        assertNull(estimateChargingPowerKw(40.0, 70, 80, 100))
        assertNull(estimateChargingPowerKw(0.0, 80, 50, 100))
    }

    @Test
    fun `hides results that no charger could give`() {
        assertNull(estimateChargingPowerKw(40.0, 51, 50, 600))
        assertNull(estimateChargingPowerKw(100.0, 100, 0, 10))
    }

    @Test
    fun `keeps results at the edges of the plausible range`() {
        assertEquals(0.5, estimateChargingPowerKw(30.0, 60, 50, 360)!!, absoluteTolerance = 0.001)
        assertEquals(400.0, estimateChargingPowerKw(100.0, 100, 0, 15)!!, absoluteTolerance = 0.001)
    }
}
