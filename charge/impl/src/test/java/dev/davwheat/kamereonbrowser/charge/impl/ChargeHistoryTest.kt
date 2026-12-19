package dev.davwheat.kamereonbrowser.charge.impl

import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChargeHistoryTest {

    private val now = Instant.parse("2026-12-19T12:00:00Z")

    private fun session(
        daysAgo: Long?,
        minutes: Int? = 60,
        energy: Double? = 10.0,
    ) = ChargeSession(
        start = daysAgo?.let { now - Duration.ofDays(it) },
        end = null,
        durationMinutes = minutes,
        startLevelPercent = 30,
        endLevelPercent = 80,
        energyKwh = energy,
    )

    @Test
    fun `counts charges and energy in the last 30 days`() {
        val summary = summarizeCharges(
            listOf(session(1, energy = 12.5), session(29, energy = null), session(31, energy = 40.0)),
            now,
        )

        assertEquals(2, summary.chargesLast30Days)
        assertEquals(12.5, summary.energyLast30DaysKwh!!, 0.001)
    }

    @Test
    fun `reports no energy when no recent charge has a reading`() {
        val summary = summarizeCharges(listOf(session(2, energy = null)), now)

        assertNull(summary.energyLast30DaysKwh)
    }

    @Test
    fun `uses the median duration as the typical charge`() {
        val summary = summarizeCharges(
            listOf(session(1, minutes = 30), session(2, minutes = 600), session(3, minutes = 90), session(4, minutes = null)),
            now,
        )

        assertEquals(90, summary.typicalDurationMinutes)
    }

    @Test
    fun `summarises an empty list`() {
        val summary = summarizeCharges(emptyList(), now)

        assertEquals(0, summary.chargesLast30Days)
        assertNull(summary.energyLast30DaysKwh)
        assertNull(summary.typicalDurationMinutes)
    }

    @Test
    fun `groups by month newest first with undated sessions last`() {
        val undated = session(null)
        val months = groupByMonth(listOf(session(40), undated, session(1), session(10)), ZoneOffset.UTC)

        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), null), months.map { it.month })
        assertEquals(2, months[0].sessions.size)
        assertEquals(now - Duration.ofDays(1), months[0].sessions[0].start)
        assertEquals(listOf(undated), months[2].sessions)
    }
}
