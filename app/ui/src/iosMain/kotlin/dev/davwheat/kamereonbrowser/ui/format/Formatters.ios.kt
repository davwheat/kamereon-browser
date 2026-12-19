package dev.davwheat.kamereonbrowser.ui.format

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toNSDate
import kotlinx.datetime.toNSTimeZone
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterRoundHalfUp
import platform.Foundation.currentLocale

// A LocalDate has no time zone, so it's placed at midnight UTC and formatted in UTC, which can't shift its day.
internal actual fun formatMediumDate(date: LocalDate): String = NSDateFormatter().run {
    locale = NSLocale.currentLocale
    dateStyle = NSDateFormatterMediumStyle
    timeStyle = NSDateFormatterNoStyle
    timeZone = TimeZone.UTC.toNSTimeZone()
    stringFromDate(date.atStartOfDayIn(TimeZone.UTC).toNSDate())
}

internal actual fun formatMediumDateShortTime(instant: Instant, zone: TimeZone): String = NSDateFormatter().run {
    locale = NSLocale.currentLocale
    dateStyle = NSDateFormatterMediumStyle
    timeStyle = NSDateFormatterShortStyle
    timeZone = zone.toNSTimeZone()
    stringFromDate(instant.toNSDate())
}

// Java's %.Nf rounds half up and doesn't group, so the iOS formatter is set to do the same.
internal actual fun formatFixedDecimals(value: Double, decimals: Int): String = NSNumberFormatter().run {
    locale = NSLocale.currentLocale
    numberStyle = NSNumberFormatterDecimalStyle
    usesGroupingSeparator = false
    minimumFractionDigits = decimals.toULong()
    maximumFractionDigits = decimals.toULong()
    roundingMode = NSNumberFormatterRoundHalfUp
    stringFromNumber(NSNumber(double = value)) ?: value.toString()
}

internal actual fun formatGroupedWholeNumber(value: Long): String = NSNumberFormatter().run {
    locale = NSLocale.currentLocale
    numberStyle = NSNumberFormatterDecimalStyle
    usesGroupingSeparator = true
    maximumFractionDigits = 0u
    stringFromNumber(NSNumber(longLong = value)) ?: value.toString()
}
