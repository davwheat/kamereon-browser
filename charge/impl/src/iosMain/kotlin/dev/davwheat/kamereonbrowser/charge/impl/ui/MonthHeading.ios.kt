package dev.davwheat.kamereonbrowser.charge.impl.ui

import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toNSDate
import kotlinx.datetime.toNSTimeZone
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale

internal actual fun formatMonthHeading(month: YearMonth): String = formatMonthHeading(month, NSLocale.currentLocale)

// A YearMonth has no time zone, so its first day is placed at midnight UTC and formatted in UTC, which can't shift
// the month. The history is grouped by Gregorian month, so the heading must be Gregorian too, whatever calendar the
// locale prefers: with the Japanese calendar, "yyyy" would otherwise be the era year, such as "0008".
internal fun formatMonthHeading(month: YearMonth, locale: NSLocale): String = NSDateFormatter().run {
    this.locale = locale
    calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    dateFormat = "LLLL yyyy"
    timeZone = TimeZone.UTC.toNSTimeZone()
    stringFromDate(month.firstDay.atStartOfDayIn(TimeZone.UTC).toNSDate())
}
