package dev.davwheat.kamereonbrowser.data.impl.preferences

import dev.davwheat.kamereonbrowser.data.DistanceUnit
import kotlin.test.Test
import kotlin.test.assertEquals

internal class DefaultDistanceUnitTest {
    @Test
    fun `countries that sign roads in miles default to miles`() {
        assertEquals(DistanceUnit.MILES, defaultDistanceUnit("GB"))
        assertEquals(DistanceUnit.MILES, defaultDistanceUnit("US"))
    }

    @Test
    fun `other countries and unknown regions default to kilometres`() {
        assertEquals(DistanceUnit.KILOMETRES, defaultDistanceUnit("FR"))
        assertEquals(DistanceUnit.KILOMETRES, defaultDistanceUnit(""))
    }
}
