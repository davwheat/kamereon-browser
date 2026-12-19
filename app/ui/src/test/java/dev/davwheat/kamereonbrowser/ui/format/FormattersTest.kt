package dev.davwheat.kamereonbrowser.ui.format

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattersTest {
    private val now = Instant.parse("2026-12-19T12:00:00Z")

    private fun ago(duration: Duration) = relativeTimeOf(now - duration, now, ZoneOffset.UTC)

    @Test
    fun `under a minute is just now`() {
        assertEquals(RelativeTime.JustNow, ago(Duration.ofSeconds(59)))
    }

    @Test
    fun `a reading from the future is just now`() {
        assertEquals(RelativeTime.JustNow, relativeTimeOf(now + Duration.ofMinutes(5), now, ZoneOffset.UTC))
    }

    @Test
    fun `minutes up to the hour`() {
        assertEquals(RelativeTime.MinutesAgo(1), ago(Duration.ofMinutes(1)))
        assertEquals(RelativeTime.MinutesAgo(59), ago(Duration.ofMinutes(59)))
    }

    @Test
    fun `hours up to a day`() {
        assertEquals(RelativeTime.HoursAgo(1), ago(Duration.ofMinutes(60)))
        assertEquals(RelativeTime.HoursAgo(23), ago(Duration.ofHours(23).plusMinutes(59)))
    }

    @Test
    fun `the day before is yesterday`() {
        assertEquals(RelativeTime.Yesterday, ago(Duration.ofHours(24)))
        assertEquals(RelativeTime.Yesterday, ago(Duration.ofHours(47)))
    }

    @Test
    fun `days up to a week`() {
        assertEquals(RelativeTime.DaysAgo(2), ago(Duration.ofDays(2)))
        assertEquals(RelativeTime.DaysAgo(6), ago(Duration.ofDays(6)))
    }

    @Test
    fun `a week or more is a date`() {
        assertEquals(RelativeTime.OnDate(LocalDate.of(2026, 12, 12)), ago(Duration.ofDays(7)))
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
