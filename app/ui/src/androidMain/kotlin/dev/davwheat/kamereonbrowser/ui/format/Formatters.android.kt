package dev.davwheat.kamereonbrowser.ui.format

import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaZoneId

internal actual fun formatMediumDate(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date.toJavaLocalDate())

internal actual fun formatMediumDateShortTime(instant: Instant, zone: TimeZone): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(instant.toJavaInstant().atZone(zone.toJavaZoneId()))

internal actual fun formatFixedDecimals(value: Double, decimals: Int): String =
    String.format(Locale.getDefault(), "%.${decimals}f", value)

internal actual fun formatGroupedWholeNumber(value: Long): String = String.format(Locale.getDefault(), "%,d", value)
