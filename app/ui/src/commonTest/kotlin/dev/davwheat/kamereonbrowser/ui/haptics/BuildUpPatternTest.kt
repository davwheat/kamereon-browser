package dev.davwheat.kamereonbrowser.ui.haptics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuildUpPatternTest {
    @Test
    fun `the swell starts faint and only gets stronger until it ends at full strength`() {
        val levels = buildUpLevels(60, startStrength = 0.08f, curve = 2f)

        assertTrue(levels.first().strength < 0.1f)
        assertEquals(1f, levels.last().strength, absoluteTolerance = 0.001f)
        assertTrue(levels.zipWithNext().all { (earlier, later) -> later.strength > earlier.strength })
    }

    @Test
    fun `most of the rise comes in the second half of the hold`() {
        val levels = buildUpLevels(61, startStrength = 0.08f, curve = 2f)

        assertTrue(levels[30].strength < 0.35f)
    }
}
