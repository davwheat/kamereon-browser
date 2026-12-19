package dev.davwheat.kamereonbrowser.charge.impl

import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth

private val SUMMARY_WINDOW: Duration = 30.days

data class ChargeHistory(
    val summary: ChargeHistorySummary,
    val months: List<ChargeMonth>,
) {
    val isEmpty: Boolean get() = months.isEmpty()
}

data class ChargeHistorySummary(
    val chargesLast30Days: Int,
    val energyLast30DaysKwh: Double?,
    val typicalDurationMinutes: Int?,
)

data class ChargeMonth(
    val month: YearMonth?,
    val sessions: List<ChargeSession>,
)

internal val ChargeSession.startedAt: Instant? get() = start ?: end

internal fun buildChargeHistory(
    sessions: List<ChargeSession>,
    now: Instant,
    zone: TimeZone,
): ChargeHistory = ChargeHistory(
    summary = summarizeCharges(sessions, now),
    months = groupByMonth(sessions, zone),
)

internal fun summarizeCharges(sessions: List<ChargeSession>, now: Instant): ChargeHistorySummary {
    val windowStart = now - SUMMARY_WINDOW
    val recent = sessions.filter { session -> session.startedAt?.let { it >= windowStart && it <= now } == true }
    val recentEnergies = recent.mapNotNull { it.energyKwh }
    return ChargeHistorySummary(
        chargesLast30Days = recent.size,
        energyLast30DaysKwh = recentEnergies.takeIf { it.isNotEmpty() }?.sum(),
        typicalDurationMinutes = median(sessions.mapNotNull { it.durationMinutes }.filter { it > 0 }),
    )
}

internal fun groupByMonth(sessions: List<ChargeSession>, zone: TimeZone): List<ChargeMonth> =
    sessions
        .sortedWith(compareByDescending<ChargeSession, Instant?>(nullsFirst()) { it.startedAt })
        .groupBy { session -> session.startedAt?.let { it.toLocalDateTime(zone).date.yearMonth } }
        .map { (month, monthSessions) -> ChargeMonth(month, monthSessions) }

private fun median(values: List<Int>): Int? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
}
