package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.ui.component.AnimatedNumeral
import dev.davwheat.kamereonbrowser.ui.component.ProblemNote
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.component.PointedShape
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.component.SpikyBadge
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.component.StatusChip
import dev.davwheat.kamereonbrowser.ui.component.Tone
import dev.davwheat.kamereonbrowser.ui.component.UnsupportedTile
import dev.davwheat.kamereonbrowser.ui.format.durationText
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.LowBatteryAmber
import dev.davwheat.kamereonbrowser.ui.theme.OnLowBatteryAmber
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import dev.davwheat.kamereonbrowser.ui.theme.batterySpikiness
import dev.davwheat.kamereonbrowser.ui.theme.isBatteryLow
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_loading_cars
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hero_battery
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_empty_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_failed_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_charging
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_empty_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hero_time_left
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_not_plugged_in
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_plug_error
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hero_charging
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hero_battery_unknown
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_unsupported
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_waiting_for_schedule
import dev.davwheat.kamereonbrowser.car.impl.resources.car_percent_unit
import dev.davwheat.kamereonbrowser.car.impl.resources.car_loading_battery
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_stale
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_waiting_for_power
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_charging_error
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hero_plugged_in
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_plugged_in
import dev.davwheat.kamereonbrowser.car.impl.resources.car_open_charge
import dev.davwheat.kamereonbrowser.car.impl.resources.car_hero_not_plugged_in
import dev.davwheat.kamereonbrowser.car.impl.resources.car_open_climate
import dev.davwheat.kamereonbrowser.car.impl.resources.car_try_again
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_time_left
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_flap_open
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_grid_discharging
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_grid_session
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_load_adapter
import dev.davwheat.kamereonbrowser.car.impl.resources.car_battery_failed_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_chip_charge_ended
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_bolt_fill1
import dev.davwheat.kamereonbrowser.ui.resources.sym_battery_full
import dev.davwheat.kamereonbrowser.ui.resources.sym_hourglass_empty
import dev.davwheat.kamereonbrowser.ui.resources.sym_cloud_off
import dev.davwheat.kamereonbrowser.ui.resources.sym_info
import dev.davwheat.kamereonbrowser.ui.resources.sym_electrical_services
import dev.davwheat.kamereonbrowser.ui.resources.sym_schedule
import dev.davwheat.kamereonbrowser.ui.resources.sym_swap_horiz
import dev.davwheat.kamereonbrowser.ui.resources.sym_timer
import dev.davwheat.kamereonbrowser.ui.resources.sym_power_off
import dev.davwheat.kamereonbrowser.ui.resources.sym_ev_station
import dev.davwheat.kamereonbrowser.ui.resources.sym_power
import dev.davwheat.kamereonbrowser.ui.resources.sym_check_circle
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.resources.sym_mode_fan

private const val HERO_TEXT_FRACTION = 0.6f

private val ChargingShape = PointedShape(StateShapes.Charging, points = 10)
private val PluggedInShape = PointedShape(StateShapes.PluggedIn, points = 12)
private val RestingShape = PointedShape(StateShapes.Resting, points = 10)

/** The battery hero with its status chips, or whatever replaces it while there's no reading. */
@Composable
internal fun BatteryHero(
    battery: Loadable<BatteryStatus>,
    heroSize: Dp,
    onRetry: () -> Unit,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        when (battery) {
            Loadable.Idle, Loadable.Loading -> SectionLoading(
                description = stringResource(Res.string.car_loading_battery),
                modifier = Modifier.size(heroSize),
                indicatorSize = heroSize / 3,
                contentPadding = PaddingValues(),
            )
            is Loadable.Unsupported -> UnsupportedTile(
                title = stringResource(Res.string.car_battery_unsupported),
                onCheckAgain = onCheckAgain,
            )
            is Loadable.Empty -> StateMessage(
                kind = StateKind.Empty,
                icon = painterResource(UiRes.drawable.sym_battery_full),
                title = stringResource(Res.string.car_battery_empty_title),
                body = stringResource(Res.string.car_battery_empty_body),
            )
            is Loadable.Failed if battery.stale == null -> StateMessage(
                kind = StateKind.Failed,
                icon = painterResource(UiRes.drawable.sym_cloud_off),
                title = stringResource(Res.string.car_battery_failed_title),
                body = stringResource(Res.string.car_battery_failed_body),
                technicalDetail = failureDetail(battery.error),
                actionLabel = stringResource(Res.string.car_try_again),
                onAction = onRetry,
            )
            is Loadable.Failed -> {
                val status = checkNotNull(battery.stale)
                BatteryBadge(status, heroSize)
                BatteryChips(status)
                ProblemNote(
                    label = stringResource(Res.string.car_battery_stale),
                    error = battery.error,
                    horizontalAlignment = Alignment.CenterHorizontally,
                )
            }
            is Loadable.Ready -> {
                BatteryBadge(battery.value, heroSize)
                BatteryChips(battery.value)
            }
        }
    }
}

@Composable
private fun BatteryBadge(status: BatteryStatus, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    val shape = when {
        status.isCharging -> ChargingShape
        status.isCableConnected -> PluggedInShape
        else -> RestingShape
    }
    val (color, contentColor) = when {
        isBatteryLow(status.levelPercent) -> LowBatteryAmber to OnLowBatteryAmber
        status.isCharging -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
    val description = heroDescription(status)

    SpikyBadge(
        shape = shape,
        spikiness = batterySpikiness(status.levelPercent),
        color = color,
        contentColor = contentColor,
        spinning = status.isCharging,
        modifier = Modifier
            .size(size)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        ShrinkToFit(Modifier.size(size * HERO_TEXT_FRACTION)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                AnimatedNumeral(
                    value = status.levelPercent,
                    style = KamereonTheme.type.numeralHero,
                    modifier = Modifier.alignByBaseline(),
                )
                if (status.levelPercent != null) {
                    Text(
                        text = stringResource(Res.string.car_percent_unit),
                        style = KamereonTheme.type.unitLarge,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
        }
    }
}

@Composable
private fun heroDescription(status: BatteryStatus): String {
    val level = status.levelPercent
    val parts = buildList {
        add(
            if (level != null) {
                stringResource(Res.string.car_hero_battery, level)
            } else {
                stringResource(Res.string.car_hero_battery_unknown)
            },
        )
        when {
            status.isCharging -> {
                add(stringResource(Res.string.car_hero_charging))
                status.remainingMinutes?.takeIf { it > 0 }?.let {
                    add(stringResource(Res.string.car_hero_time_left, spokenDuration(it)))
                }
            }
            status.isCableConnected -> add(stringResource(Res.string.car_hero_plugged_in))
            else -> add(stringResource(Res.string.car_hero_not_plugged_in))
        }
    }
    return parts.joinToString(", ")
}

@Composable
private fun BatteryChips(status: BatteryStatus) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        when {
            status.isCharging -> {
                StatusChip(
                    text = stringResource(Res.string.car_chip_charging),
                    icon = painterResource(UiRes.drawable.sym_bolt_fill1),
                    tone = Tone.Accent,
                )
                durationText(status.remainingMinutes?.takeIf { it > 0 })?.let {
                    StatusChip(
                        text = stringResource(Res.string.car_chip_time_left, it),
                        icon = painterResource(UiRes.drawable.sym_timer),
                    )
                }
            }
            status.plug == PlugState.ERROR -> StatusChip(
                text = stringResource(Res.string.car_chip_plug_error),
                icon = painterResource(UiRes.drawable.sym_error),
                tone = Tone.Problem,
            )
            status.isCableConnected -> StatusChip(
                text = stringResource(Res.string.car_chip_plugged_in),
                icon = painterResource(UiRes.drawable.sym_power),
                tone = Tone.Active,
            )
            else -> StatusChip(
                text = stringResource(Res.string.car_chip_not_plugged_in),
                icon = painterResource(UiRes.drawable.sym_power_off),
            )
        }
        ChargeDetailChip(status.charging)
    }
}

@Composable
private fun ChargeDetailChip(charging: ChargingState) {
    val (text, icon, tone) = when (charging) {
        ChargingState.WAITING_FOR_SCHEDULE ->
            Triple(Res.string.car_chip_waiting_for_schedule, UiRes.drawable.sym_schedule, Tone.Neutral)
        ChargingState.ENDED -> Triple(Res.string.car_chip_charge_ended, UiRes.drawable.sym_check_circle, Tone.Neutral)
        ChargingState.WAITING_FOR_CURRENT ->
            Triple(Res.string.car_chip_waiting_for_power, UiRes.drawable.sym_hourglass_empty, Tone.Neutral)
        ChargingState.FLAP_OPEN -> Triple(Res.string.car_chip_flap_open, UiRes.drawable.sym_info, Tone.Neutral)
        ChargingState.ERROR -> Triple(Res.string.car_chip_charging_error, UiRes.drawable.sym_error, Tone.Problem)
        ChargingState.GRID_WAITING, ChargingState.GRID_CHARGING ->
            Triple(Res.string.car_chip_grid_session, UiRes.drawable.sym_swap_horiz, Tone.Neutral)
        ChargingState.GRID_DISCHARGING -> Triple(Res.string.car_chip_grid_discharging, UiRes.drawable.sym_swap_horiz, Tone.Neutral)
        ChargingState.LOAD_ADAPTER_CONNECTED ->
            Triple(Res.string.car_chip_load_adapter, UiRes.drawable.sym_electrical_services, Tone.Neutral)
        ChargingState.NOT_CHARGING,
        ChargingState.CHARGING,
        ChargingState.UNAVAILABLE,
        ChargingState.UNKNOWN,
        -> return
    }
    StatusChip(text = stringResource(text), icon = painterResource(icon), tone = tone)
}

/** The two ways on from the overview: the Charge and Climate tabs. */
@Composable
internal fun OnwardActions(
    onOpenCharge: () -> Unit,
    onOpenClimate: () -> Unit,
    stacked: Boolean,
    modifier: Modifier = Modifier,
) {
    ActionGroup(
        items = listOf(
            GroupItem(stringResource(Res.string.car_open_charge), painterResource(UiRes.drawable.sym_ev_station), onOpenCharge),
            GroupItem(stringResource(Res.string.car_open_climate), painterResource(UiRes.drawable.sym_mode_fan), onOpenClimate),
        ),
        stacked = stacked,
        height = ButtonDefaults.MediumContainerHeight,
        modifier = modifier,
    )
}

@Composable
internal fun HeroLoadingPlaceholder(modifier: Modifier = Modifier) {
    SectionLoading(
        description = stringResource(Res.string.car_loading_cars),
        modifier = modifier.fillMaxSize(),
        indicatorSize = 96.dp,
    )
}
