package dev.davwheat.kamereonbrowser.ui.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class FormattersTest {
    private val now = Instant.parse("2026-12-19T12:00:00Z")

    private fun ago(duration: Duration) = relativeTimeOf(now - duration, now, TimeZone.UTC)

    @Test
    fun `under a minute is just now`() {
        assertEquals(RelativeTime.JustNow, ago(59.seconds))
    }

    @Test
    fun `a reading from the future is just now`() {
        assertEquals(RelativeTime.JustNow, relativeTimeOf(now + 5.minutes, now, TimeZone.UTC))
    }

    @Test
    fun `minutes up to the hour`() {
        assertEquals(RelativeTime.MinutesAgo(1), ago(1.minutes))
        assertEquals(RelativeTime.MinutesAgo(59), ago(59.minutes))
    }

    @Test
    fun `hours up to a day`() {
        assertEquals(RelativeTime.HoursAgo(1), ago(60.minutes))
        assertEquals(RelativeTime.HoursAgo(23), ago(23.hours + 59.minutes))
    }

    @Test
    fun `the day before is yesterday`() {
        assertEquals(RelativeTime.Yesterday, ago(24.hours))
        assertEquals(RelativeTime.Yesterday, ago(47.hours))
    }

    @Test
    fun `days up to a week`() {
        assertEquals(RelativeTime.DaysAgo(2), ago(2.days))
        assertEquals(RelativeTime.DaysAgo(6), ago(6.days))
    }

    @Test
    fun `a week or more is a date`() {
        assertEquals(RelativeTime.OnDate(LocalDate(2026, 12, 12)), ago(7.days))
    }

    @Test
    fun `splits minutes into hours and minutes`() {
        assertEquals(HoursAndMinutes(0, 45), splitMinutes(45))
        assertEquals(HoursAndMinutes(2, 0), splitMinutes(120))
        assertEquals(HoursAndMinutes(2, 5), splitMinutes(125))
        assertEquals(HoursAndMinutes(0, 0), splitMinutes(0))
    }

    @Test
    fun `no duration for a missing or negative value`() {
        assertNull(splitMinutes(null))
        assertNull(splitMinutes(-1))
    }
}
