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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.component.StatusChip
import dev.davwheat.kamereonbrowser.ui.component.Tone
import dev.davwheat.kamereonbrowser.ui.component.UnsupportedTile
import dev.davwheat.kamereonbrowser.ui.format.durationText
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import dev.davwheat.kamereonbrowser.ui.R as UiR

private const val HERO_TEXT_FRACTION = 0.6f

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
                description = stringResource(R.string.car_loading_battery),
                modifier = Modifier.size(heroSize),
                indicatorSize = heroSize / 3,
                contentPadding = PaddingValues(),
            )
            is Loadable.Unsupported -> UnsupportedTile(
                title = stringResource(R.string.car_battery_unsupported),
                onCheckAgain = onCheckAgain,
            )
            is Loadable.Empty -> StateMessage(
                kind = StateKind.Empty,
                icon = painterResource(UiR.drawable.sym_battery_full),
                title = stringResource(R.string.car_battery_empty_title),
                body = stringResource(R.string.car_battery_empty_body),
            )
            is Loadable.Failed if battery.stale == null -> StateMessage(
                kind = StateKind.Failed,
                icon = painterResource(UiR.drawable.sym_cloud_off),
                title = stringResource(R.string.car_battery_failed_title),
                body = stringResource(R.string.car_battery_failed_body),
                technicalDetail = failureDetail(battery.error),
                actionLabel = stringResource(R.string.car_try_again),
                onAction = onRetry,
            )
            is Loadable.Failed -> {
                val status = checkNotNull(battery.stale)
                BatteryBadge(status, heroSize)
                BatteryChips(status)
                ProblemNote(
                    label = stringResource(R.string.car_battery_stale),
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
    val (polygon, color) = when {
        status.isCharging -> StateShapes.Charging to scheme.tertiaryContainer
        status.isCableConnected -> StateShapes.PluggedIn to scheme.primaryContainer
        else -> StateShapes.Resting to scheme.primaryContainer
    }
    val description = heroDescription(status)

    ShapeBadge(
        polygon = polygon,
        color = color,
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
                        text = stringResource(R.string.car_percent_unit),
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
                stringResource(R.string.car_hero_battery, level)
            } else {
                stringResource(R.string.car_hero_battery_unknown)
            },
        )
        when {
            status.isCharging -> {
                add(stringResource(R.string.car_hero_charging))
                status.remainingMinutes?.takeIf { it > 0 }?.let {
                    add(stringResource(R.string.car_hero_time_left, spokenDuration(it)))
                }
            }
            status.isCableConnected -> add(stringResource(R.string.car_hero_plugged_in))
            else -> add(stringResource(R.string.car_hero_not_plugged_in))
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
                    text = stringResource(R.string.car_chip_charging),
                    icon = painterResource(UiR.drawable.sym_bolt_fill1),
                    tone = Tone.Accent,
                )
                durationText(status.remainingMinutes?.takeIf { it > 0 })?.let {
                    StatusChip(
                        text = stringResource(R.string.car_chip_time_left, it),
                        icon = painterResource(UiR.drawable.sym_timer),
                    )
                }
            }
            status.plug == PlugState.ERROR -> StatusChip(
                text = stringResource(R.string.car_chip_plug_error),
                icon = painterResource(UiR.drawable.sym_error),
                tone = Tone.Problem,
            )
            status.isCableConnected -> StatusChip(
                text = stringResource(R.string.car_chip_plugged_in),
                icon = painterResource(UiR.drawable.sym_power),
                tone = Tone.Active,
            )
            else -> StatusChip(
                text = stringResource(R.string.car_chip_not_plugged_in),
                icon = painterResource(UiR.drawable.sym_power_off),
            )
        }
        if (!status.isCharging) ChargeDetailChip(status.charging)
    }
}

@Composable
private fun ChargeDetailChip(charging: ChargingState) {
    val (text, icon, tone) = when (charging) {
        ChargingState.WAITING_FOR_SCHEDULE ->
            Triple(R.string.car_chip_waiting_for_schedule, UiR.drawable.sym_schedule, Tone.Neutral)
        ChargingState.ENDED -> Triple(R.string.car_chip_charge_ended, UiR.drawable.sym_check_circle, Tone.Neutral)
        ChargingState.WAITING_FOR_CURRENT ->
            Triple(R.string.car_chip_waiting_for_power, UiR.drawable.sym_hourglass_empty, Tone.Neutral)
        ChargingState.FLAP_OPEN -> Triple(R.string.car_chip_flap_open, UiR.drawable.sym_info, Tone.Neutral)
        ChargingState.ERROR -> Triple(R.string.car_chip_charging_error, UiR.drawable.sym_error, Tone.Problem)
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
            GroupItem(stringResource(R.string.car_open_charge), painterResource(UiR.drawable.sym_ev_station), onOpenCharge),
            GroupItem(stringResource(R.string.car_open_climate), painterResource(UiR.drawable.sym_mode_fan), onOpenClimate),
        ),
        stacked = stacked,
        height = ButtonDefaults.MediumContainerHeight,
        modifier = modifier,
    )
}

@Composable
internal fun HeroLoadingPlaceholder(modifier: Modifier = Modifier) {
    SectionLoading(
        description = stringResource(R.string.car_loading_cars),
        modifier = modifier.fillMaxSize(),
        indicatorSize = 96.dp,
    )
}
