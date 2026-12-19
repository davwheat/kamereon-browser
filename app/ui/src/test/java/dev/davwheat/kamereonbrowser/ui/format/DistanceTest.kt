package dev.davwheat.kamereonbrowser.ui.format

import dev.davwheat.kamereonbrowser.data.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DistanceTest {
    @Test
    fun `kilometres stay as reported`() {
        assertEquals(248, distance(248, DistanceUnit.KILOMETRES))
        assertEquals(12_480, distance(12_480.0, DistanceUnit.KILOMETRES))
    }

    @Test
    fun `kilometres round to a whole number`() {
        assertEquals(12_481, distance(12_480.5, DistanceUnit.KILOMETRES))
        assertEquals(12_480, distance(12_480.49, DistanceUnit.KILOMETRES))
    }

    @Test
    fun `converts to miles`() {
        assertEquals(1, distance(KILOMETRES_PER_MILE, DistanceUnit.MILES))
        assertEquals(100, distance(160.9344, DistanceUnit.MILES))
        assertEquals(154, distance(248, DistanceUnit.MILES))
    }

    @Test
    fun `miles round half up`() {
        assertEquals(2, distance(KILOMETRES_PER_MILE * 1.5, DistanceUnit.MILES))
        assertEquals(1, distance(KILOMETRES_PER_MILE * 1.49, DistanceUnit.MILES))
    }

    @Test
    fun `zero stays zero`() {
        assertEquals(0, distance(0, DistanceUnit.MILES))
    }

    @Test
    fun `no reading stays no reading`() {
        assertNull(distance(null as Int?, DistanceUnit.MILES))
        assertNull(distance(null as Double?, DistanceUnit.KILOMETRES))
    }
}
