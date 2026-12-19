package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hours
import dev.davwheat.kamereonbrowser.car.impl.resources.car_minutes
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hours_minutes

@Composable
internal fun spokenDuration(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val hoursText = pluralStringResource(Res.plurals.car_hours, hours, hours)
    val minutesText = pluralStringResource(Res.plurals.car_minutes, minutes, minutes)
    return when {
        hours == 0 -> minutesText
        minutes == 0 -> hoursText
        else -> stringResource(Res.string.car_hours_minutes, hoursText, minutesText)
    }
}
