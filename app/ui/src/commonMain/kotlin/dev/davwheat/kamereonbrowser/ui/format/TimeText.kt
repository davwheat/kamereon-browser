package dev.davwheat.kamereonbrowser.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.ui.resources.Res
import dev.davwheat.kamereonbrowser.ui.resources.ui_duration_hours
import dev.davwheat.kamereonbrowser.ui.resources.ui_duration_hours_minutes
import dev.davwheat.kamereonbrowser.ui.resources.ui_duration_minutes
import dev.davwheat.kamereonbrowser.ui.resources.ui_failure_detail
import dev.davwheat.kamereonbrowser.ui.resources.ui_failure_no_status
import dev.davwheat.kamereonbrowser.ui.resources.ui_time_days_ago
import dev.davwheat.kamereonbrowser.ui.resources.ui_time_hours_ago
import dev.davwheat.kamereonbrowser.ui.resources.ui_time_just_now
import dev.davwheat.kamereonbrowser.ui.resources.ui_time_minutes_ago
import dev.davwheat.kamereonbrowser.ui.resources.ui_time_yesterday
import dev.davwheat.kamereonbrowser.ui.resources.ui_updated_ago
import dev.davwheat.kamereonbrowser.ui.resources.ui_updated_just_now
import dev.davwheat.kamereonbrowser.ui.resources.ui_updated_on
import dev.davwheat.kamereonbrowser.ui.resources.ui_updated_yesterday
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.delay

private const val NOW_TICK_MS = 30_000L

/** The current time, updated often enough for "5 min ago" to stay right while the screen is open. */
@Composable
fun rememberNow(): Instant {
    val now by produceState(Clock.System.now()) {
        while (true) {
            delay(NOW_TICK_MS)
            value = Clock.System.now()
        }
    }
    return now
}

/** "Just now", "5 min ago", "Yesterday", or a date. Starts with a capital, for use on its own. */
@Composable
fun relativeTimeText(instant: Instant, now: Instant = rememberNow()): String =
    when (val relative = relativeTimeOf(instant, now)) {
        RelativeTime.JustNow -> stringResource(Res.string.ui_time_just_now)
        RelativeTime.Yesterday -> stringResource(Res.string.ui_time_yesterday)
        is RelativeTime.OnDate -> formatDate(relative.date)
        is RelativeTime.MinutesAgo, is RelativeTime.HoursAgo, is RelativeTime.DaysAgo -> agoText(relative)
    }

/** "Updated just now", "Updated 5 min ago", "Updated yesterday", or "Updated on" a date. */
@Composable
fun updatedText(instant: Instant, now: Instant = rememberNow()): String =
    when (val relative = relativeTimeOf(instant, now)) {
        RelativeTime.JustNow -> stringResource(Res.string.ui_updated_just_now)
        RelativeTime.Yesterday -> stringResource(Res.string.ui_updated_yesterday)
        is RelativeTime.OnDate -> stringResource(Res.string.ui_updated_on, formatDate(relative.date))
        is RelativeTime.MinutesAgo, is RelativeTime.HoursAgo, is RelativeTime.DaysAgo ->
            stringResource(Res.string.ui_updated_ago, agoText(relative))
    }

@Composable
private fun agoText(relative: RelativeTime): String = when (relative) {
    is RelativeTime.MinutesAgo -> pluralStringResource(Res.plurals.ui_time_minutes_ago, relative.minutes, relative.minutes)
    is RelativeTime.HoursAgo -> pluralStringResource(Res.plurals.ui_time_hours_ago, relative.hours, relative.hours)
    is RelativeTime.DaysAgo -> pluralStringResource(Res.plurals.ui_time_days_ago, relative.days, relative.days)
    RelativeTime.JustNow, RelativeTime.Yesterday, is RelativeTime.OnDate -> error("Not an elapsed amount: $relative")
}

/** "45 min", "2 h", or "2 h 5 min". Null for a missing or negative duration. */
@Composable
fun durationText(totalMinutes: Int?): String? {
    val (hours, minutes) = splitMinutes(totalMinutes) ?: return null
    return when {
        hours == 0 -> stringResource(Res.string.ui_duration_minutes, minutes)
        minutes == 0 -> stringResource(Res.string.ui_duration_hours, hours)
        else -> stringResource(Res.string.ui_duration_hours_minutes, hours, minutes)
    }
}

/** What the server said when a call failed: the endpoint and the status, for the verbatim voice. */
@Composable
fun failureDetail(error: ApiError): String = stringResource(
    Res.string.ui_failure_detail,
    error.endpoint,
    error.status?.toString() ?: stringResource(Res.string.ui_failure_no_status),
)
