package dev.davwheat.kamereonbrowser.ui.format

import kotlin.math.roundToLong
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime

/** How long ago something happened, in the steps that the app shows. */
sealed interface RelativeTime {
    data object JustNow : RelativeTime

    data class MinutesAgo(val minutes: Int) : RelativeTime

    data class HoursAgo(val hours: Int) : RelativeTime

    data object Yesterday : RelativeTime

    data class DaysAgo(val days: Int) : RelativeTime

    data class OnDate(val date: LocalDate) : RelativeTime
}

fun relativeTimeOf(
    instant: Instant,
    now: Instant,
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): RelativeTime {
    val elapsed = now - instant
    return when {
        elapsed.inWholeMinutes < 1 -> RelativeTime.JustNow
        elapsed.inWholeMinutes < 60 -> RelativeTime.MinutesAgo(elapsed.inWholeMinutes.toInt())
        elapsed.inWholeHours < 24 -> RelativeTime.HoursAgo(elapsed.inWholeHours.toInt())
        elapsed.inWholeDays < 2 -> RelativeTime.Yesterday
        elapsed.inWholeDays < 7 -> RelativeTime.DaysAgo(elapsed.inWholeDays.toInt())
        else -> RelativeTime.OnDate(instant.toLocalDateTime(zone).date)
    }
}

data class HoursAndMinutes(val hours: Int, val minutes: Int)

/** Null for a missing or negative duration. */
fun splitMinutes(totalMinutes: Int?): HoursAndMinutes? {
    if (totalMinutes == null || totalMinutes < 0) return null
    return HoursAndMinutes(hours = totalMinutes / 60, minutes = totalMinutes % 60)
}

/** The date in the owner's locale, at medium length: "19 Dec 2026". */
fun formatDate(date: LocalDate): String = formatMediumDate(date)

/** The date at medium length and the time at short length, in the owner's locale: "19 Dec 2026, 12:00". */
fun formatDateTime(instant: Instant?, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): String? =
    instant?.let { formatMediumDateShortTime(it, zone) }

/** [value] with exactly [decimals] decimal places, rounded half up, without grouping: "12.5". */
fun formatDecimal(value: Double?, decimals: Int = 1): String? = value?.let { formatFixedDecimals(it, decimals) }

/** [value] rounded half up to a whole number, with the locale's grouping: "12,480". */
fun formatWholeNumber(value: Double?): String? = value?.let { formatGroupedWholeNumber(it.roundHalfUpToLong()) }

// Matches Java's Math.round, which the formatter used before it was multiplatform: NaN becomes zero instead of
// throwing, as roundToLong does.
private fun Double.roundHalfUpToLong(): Long = if (isNaN()) 0L else roundToLong()

internal expect fun formatMediumDate(date: LocalDate): String

internal expect fun formatMediumDateShortTime(instant: Instant, zone: TimeZone): String

internal expect fun formatFixedDecimals(value: Double, decimals: Int): String

internal expect fun formatGroupedWholeNumber(value: Long): String
