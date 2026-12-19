package dev.davwheat.kamereonbrowser.charge.impl.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.YearMonth
import platform.Foundation.NSLocale

class MonthHeadingTest {
    @Test
    fun `the heading names the Gregorian month and year`() {
        assertEquals("December 2026", formatMonthHeading(YearMonth(2026, 12), NSLocale("en_GB")))
    }

    @Test
    fun `a locale with another calendar still gets the Gregorian month and year`() {
        assertEquals("12月 2026", formatMonthHeading(YearMonth(2026, 12), NSLocale("ja_JP@calendar=japanese")))
        assertEquals("ธันวาคม 2026", formatMonthHeading(YearMonth(2026, 12), NSLocale("th_TH@calendar=buddhist")))
        assertEquals("December 2026", formatMonthHeading(YearMonth(2026, 12), NSLocale("en_GB@calendar=islamic")))
    }
}
