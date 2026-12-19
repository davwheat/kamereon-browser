package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

@Composable
internal fun spokenDuration(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val hoursText = pluralStringResource(R.plurals.car_hours, hours, hours)
    val minutesText = pluralStringResource(R.plurals.car_minutes, minutes, minutes)
    return when {
        hours == 0 -> minutesText
        minutes == 0 -> hoursText
        else -> stringResource(R.string.car_hours_minutes, hoursText, minutesText)
    }
}
