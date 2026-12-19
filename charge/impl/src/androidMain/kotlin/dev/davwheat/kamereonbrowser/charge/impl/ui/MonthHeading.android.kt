package dev.davwheat.kamereonbrowser.charge.impl.ui

import java.time.format.DateTimeFormatter
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number

private val MonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL yyyy")

internal actual fun formatMonthHeading(month: YearMonth): String =
    java.time.YearMonth.of(month.year, month.month.number).format(MonthFormatter)
