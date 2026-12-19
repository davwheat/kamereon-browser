package dev.davwheat.kamereonbrowser.ui.format

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.ui.resources.Res
import dev.davwheat.kamereonbrowser.ui.resources.ui_distance
import dev.davwheat.kamereonbrowser.ui.resources.ui_distance_km_description
import dev.davwheat.kamereonbrowser.ui.resources.ui_distance_mi_description
import dev.davwheat.kamereonbrowser.ui.resources.ui_unit_km
import dev.davwheat.kamereonbrowser.ui.resources.ui_unit_mi
import kotlin.math.roundToInt

const val KILOMETRES_PER_MILE = 1.609344

/** A distance that the car reported in kilometres, in the owner's [unit], rounded to a whole number. */
fun distance(km: Double?, unit: DistanceUnit): Int? = km?.let {
    when (unit) {
        DistanceUnit.KILOMETRES -> it
        DistanceUnit.MILES -> it / KILOMETRES_PER_MILE
    }.roundToInt()
}

fun distance(km: Int?, unit: DistanceUnit): Int? = distance(km?.toDouble(), unit)

/** The short unit label beside a numeral: "km" or "mi". */
@Composable
fun distanceUnitLabel(unit: DistanceUnit): String = stringResource(
    when (unit) {
        DistanceUnit.KILOMETRES -> Res.string.ui_unit_km
        DistanceUnit.MILES -> Res.string.ui_unit_mi
    },
)

/** A converted distance in a sentence: "161 mi". */
@Composable
fun distanceText(km: Double?, unit: DistanceUnit): String? {
    val value = distance(km, unit) ?: return null
    return stringResource(Res.string.ui_distance, formatWholeNumber(value.toDouble()).orEmpty(), distanceUnitLabel(unit))
}

/** What TalkBack reads for a converted distance: "248 miles". */
@Composable
fun distanceDescription(value: Int, unit: DistanceUnit): String = pluralStringResource(
    when (unit) {
        DistanceUnit.KILOMETRES -> Res.plurals.ui_distance_km_description
        DistanceUnit.MILES -> Res.plurals.ui_distance_mi_description
    },
    value,
    formatWholeNumber(value.toDouble()).orEmpty(),
)
