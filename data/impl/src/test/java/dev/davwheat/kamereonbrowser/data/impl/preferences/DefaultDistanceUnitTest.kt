package dev.davwheat.kamereonbrowser.data.impl.preferences

import dev.davwheat.kamereonbrowser.data.DistanceUnit
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultDistanceUnitTest {
    @Test
    fun `countries that sign roads in miles default to miles`() {
        assertEquals(DistanceUnit.MILES, defaultDistanceUnit(Locale.UK))
        assertEquals(DistanceUnit.MILES, defaultDistanceUnit(Locale.US))
    }

    @Test
    fun `other countries and unknown regions default to kilometres`() {
        assertEquals(DistanceUnit.KILOMETRES, defaultDistanceUnit(Locale.FRANCE))
        assertEquals(DistanceUnit.KILOMETRES, defaultDistanceUnit(Locale.ENGLISH))
    }
}
