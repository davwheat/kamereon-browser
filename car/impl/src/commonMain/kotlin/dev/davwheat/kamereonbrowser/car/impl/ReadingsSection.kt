package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.component.StatTile
import dev.davwheat.kamereonbrowser.ui.component.StatValue
import dev.davwheat.kamereonbrowser.ui.format.distance
import dev.davwheat.kamereonbrowser.ui.format.distanceDescription
import dev.davwheat.kamereonbrowser.ui.format.distanceText
import dev.davwheat.kamereonbrowser.ui.format.distanceUnitLabel
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.format.formatWholeNumber
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_reading_empty
import dev.davwheat.kamereonbrowser.car.impl.resources.car_reading_unsupported
import dev.davwheat.kamereonbrowser.car.impl.resources.car_loading_reading
import dev.davwheat.kamereonbrowser.car.impl.resources.car_reading_failed
import dev.davwheat.kamereonbrowser.car.impl.resources.car_range
import dev.davwheat.kamereonbrowser.car.impl.resources.car_range_with_climate
import dev.davwheat.kamereonbrowser.car.impl.resources.car_cabin
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_temperature
import dev.davwheat.kamereonbrowser.car.impl.resources.car_odometer
import dev.davwheat.kamereonbrowser.car.impl.resources.car_unit_celsius
import dev.davwheat.kamereonbrowser.car.impl.resources.car_cabin_climate_on
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_route
import dev.davwheat.kamereonbrowser.ui.resources.sym_thermostat
import dev.davwheat.kamereonbrowser.ui.resources.sym_speed
import dev.davwheat.kamereonbrowser.ui.resources.sym_device_thermostat
import dev.davwheat.kamereonbrowser.ui.resources.sym_error

private data class Reading(
    val value: String?,
    val unit: String,
    val caption: String? = null,
    val description: String? = null,
)

private class TileSpec(
    val label: String,
    val icon: Painter,
    val onClick: (() -> Unit)?,
    val body: @Composable () -> Unit,
)

@Composable
internal fun ReadingsSection(
    snapshot: VehicleSnapshot,
    distanceUnit: DistanceUnit,
    columns: Int,
    onOpenClimate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distanceLabel = distanceUnitLabel(distanceUnit)
    val celsius = stringResource(Res.string.car_unit_celsius)
    val climateOn = stringResource(Res.string.car_cabin_climate_on)

    val tiles = listOf(
        TileSpec(stringResource(Res.string.car_range), painterResource(UiRes.drawable.sym_route), null) {
            ReadingBody(snapshot.battery) { battery: BatteryStatus ->
                val range = distance(battery.rangeKm, distanceUnit)
                val withClimate = battery.rangeHvacOnKm
                    ?.takeIf { battery.rangeKm != null && it != battery.rangeKm }
                    ?.let { distanceText(it.toDouble(), distanceUnit) }
                    ?.let { stringResource(Res.string.car_range_with_climate, it) }
                Reading(
                    value = range?.let { formatWholeNumber(it.toDouble()) },
                    unit = distanceLabel,
                    caption = withClimate,
                    description = range?.let { distanceDescription(it, distanceUnit) },
                )
            }
        },
        TileSpec(stringResource(Res.string.car_odometer), painterResource(UiRes.drawable.sym_speed), null) {
            ReadingBody(snapshot.cockpit) { cockpit: Cockpit ->
                val odometer = distance(cockpit.totalMileageKm, distanceUnit)
                Reading(
                    value = odometer?.let { formatWholeNumber(it.toDouble()) },
                    unit = distanceLabel,
                    description = odometer?.let { distanceDescription(it, distanceUnit) },
                )
            }
        },
        TileSpec(stringResource(Res.string.car_cabin), painterResource(UiRes.drawable.sym_thermostat), onOpenClimate) {
            ReadingBody(snapshot.climate) { climate: ClimateStatus ->
                Reading(
                    value = formatWholeNumber(climate.internalTemperatureC),
                    unit = celsius,
                    caption = climateOn.takeIf { climate.state == ClimateState.ON },
                )
            }
        },
        TileSpec(
            stringResource(Res.string.car_battery_temperature),
            painterResource(UiRes.drawable.sym_device_thermostat),
            null,
        ) {
            ReadingBody(snapshot.battery) { battery: BatteryStatus -> Reading(battery.temperatureC?.toString(), celsius) }
        },
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        tiles.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                row.forEach { tile ->
                    StatTile(
                        label = tile.label,
                        icon = tile.icon,
                        onClick = tile.onClick,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        content = tile.body,
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun <T> ReadingBody(loadable: Loadable<T>, read: @Composable (T) -> Reading) {
    when (loadable) {
        Loadable.Idle, Loadable.Loading -> SectionLoading(
            description = stringResource(Res.string.car_loading_reading),
            indicatorSize = 40.dp,
            contentPadding = PaddingValues(),
            alignment = Alignment.CenterStart,
        )
        is Loadable.Ready -> ReadingContent(read(loadable.value), failure = null)
        is Loadable.Failed -> {
            val reading = loadable.stale?.let { read(it) } ?: Reading(null, "")
            ReadingContent(reading.copy(caption = null), failure = loadable.error)
        }
        is Loadable.Empty -> ReadingContent(Reading(null, "", stringResource(Res.string.car_reading_empty)), null)
        is Loadable.Unsupported ->
            ReadingContent(Reading(null, "", stringResource(Res.string.car_reading_unsupported)), null)
    }
}

@Composable
private fun ReadingContent(reading: Reading, failure: ApiError?) {
    val unsupportedCaption = stringResource(Res.string.car_reading_unsupported)
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        ShrinkToFit {
            StatValue(value = reading.value, unit = reading.unit, contentDescription = reading.description)
        }
        val caption = reading.caption ?: unsupportedCaption.takeIf { reading.value == null && failure == null }
        if (caption != null) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (failure != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(UiRes.drawable.sym_error),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.size(Space.xs))
                Text(
                    text = stringResource(Res.string.car_reading_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = failureDetail(failure),
                style = KamereonTheme.type.codeSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
