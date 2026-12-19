package dev.davwheat.kamereonbrowser.ui.format

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** How long ago something happened, in the steps that the app shows. */
sealed interface RelativeTime {
    data object JustNow : RelativeTime

    data class MinutesAgo(val minutes: Int) : RelativeTime

    data class HoursAgo(val hours: Int) : RelativeTime

    data object Yesterday : RelativeTime

    data class DaysAgo(val days: Int) : RelativeTime

    data class OnDate(val date: LocalDate) : RelativeTime
}

fun relativeTimeOf(instant: Instant, now: Instant, zone: ZoneId = ZoneId.systemDefault()): RelativeTime {
    val elapsed = Duration.between(instant, now)
    return when {
        elapsed.toMinutes() < 1 -> RelativeTime.JustNow
        elapsed.toMinutes() < 60 -> RelativeTime.MinutesAgo(elapsed.toMinutes().toInt())
        elapsed.toHours() < 24 -> RelativeTime.HoursAgo(elapsed.toHours().toInt())
        elapsed.toDays() < 2 -> RelativeTime.Yesterday
        elapsed.toDays() < 7 -> RelativeTime.DaysAgo(elapsed.toDays().toInt())
        else -> RelativeTime.OnDate(instant.atZone(zone).toLocalDate())
    }
}

data class HoursAndMinutes(val hours: Int, val minutes: Int)

/** Null for a missing or negative duration. */
fun splitMinutes(totalMinutes: Int?): HoursAndMinutes? {
    if (totalMinutes == null || totalMinutes < 0) return null
    return HoursAndMinutes(hours = totalMinutes / 60, minutes = totalMinutes % 60)
}

fun formatDate(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

fun formatDateTime(instant: Instant?, zone: ZoneId = ZoneId.systemDefault()): String? =
    instant?.let { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(it.atZone(zone)) }

fun formatDecimal(value: Double?, decimals: Int = 1): String? =
    value?.let { String.format(Locale.getDefault(), "%.${decimals}f", it) }

fun formatWholeNumber(value: Double?): String? =
    value?.let { String.format(Locale.getDefault(), "%,d", Math.round(it)) }
