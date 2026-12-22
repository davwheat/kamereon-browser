package dev.davwheat.kamereonbrowser.ui.theme

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpikesTest {
    private val points = 10
    private val stepsPerSpike = RADIAL_STEPS / points
    private val base = radialProfile(StateShapes.Resting)

    @Test
    fun spikinessRisesAllTheWayToEmpty() {
        assertEquals(0f, batterySpikiness(100))
        assertEquals(1f, batterySpikiness(0))
        val byFallingLevel = (100 downTo 0).map(::batterySpikiness)
        assertTrue(byFallingLevel.zipWithNext().all { (higher, lower) -> lower > higher })
    }

    @Test
    fun spikinessIgnoresMissingAndOutOfRangeLevels() {
        assertEquals(0f, batterySpikiness(null))
        assertEquals(0f, batterySpikiness(130))
        assertEquals(1f, batterySpikiness(-5))
    }

    @Test
    fun batteryIsLowOnlyBelowTenPercent() {
        assertTrue(isBatteryLow(0))
        assertTrue(isBatteryLow(9))
        assertFalse(isBatteryLow(10))
        assertFalse(isBatteryLow(null))
    }

    @Test
    fun profileFollowsThePolygonAndFitsItsBox() {
        assertEquals(RADIAL_STEPS, base.size)
        assertTrue(base.all { it in 0.3f..0.52f }, "range ${base.min()}..${base.max()}")
        assertTrue(base.max() - base.min() > 0.01f)
    }

    @Test
    fun aFullBatteryKeepsTheStateShape() {
        assertContentEquals(base, spikedProfile(base, points, spikiness = 0f, swing = 0.7f))
    }

    @Test
    fun neighbouringSpikesTradeLengths() {
        val peak = base.indices.maxBy { base[it] }
        val neighbour = (peak + stepsPerSpike) % RADIAL_STEPS
        val start = spikedProfile(base, points, spikiness = 1f, swing = 0f)
        val end = spikedProfile(base, points, spikiness = 1f, swing = 1f)

        assertTrue(start[peak] > start[neighbour])
        assertTrue(end[peak] < end[neighbour])
        assertEquals(start[peak], end[neighbour], 0.0001f)
    }

    @Test
    fun spikesStayInsideTheBadge() {
        for (swing in listOf(0f, 0.5f, 1f)) {
            assertTrue(spikedProfile(base, points, spikiness = 1f, swing = swing).all { it in 0.3f..0.5f })
        }
    }
}
