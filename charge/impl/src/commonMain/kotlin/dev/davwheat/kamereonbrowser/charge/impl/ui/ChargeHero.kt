package dev.davwheat.kamereonbrowser.charge.impl.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import dev.davwheat.kamereonbrowser.charge.impl.EffectiveLimit
import dev.davwheat.kamereonbrowser.charge.impl.resources.Res
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_hero_description
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_hero_description_unknown
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_level_unit
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_power_approx
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_power_description
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_power_reported
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_power_reported_description
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_grid_discharging
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_grid_waiting
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_load_adapter
import dev.davwheat.kamereonbrowser.charge.impl.ChargingPower
import dev.davwheat.kamereonbrowser.ui.resources.sym_swap_horiz
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_power_estimate
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_power_unit
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_charging
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_ended
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_error
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_flap_open
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_plugged_in
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_unplugged
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_waiting_power
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_state_waiting_schedule
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_stops_at
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_stops_at_assumed
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_time_left
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.ui.component.AnimatedNumeral
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.format.durationText
import dev.davwheat.kamereonbrowser.ui.format.formatDecimal
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_battery_full
import dev.davwheat.kamereonbrowser.ui.resources.sym_bolt_fill1
import dev.davwheat.kamereonbrowser.ui.resources.sym_electrical_services
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.LowBatteryAmber
import dev.davwheat.kamereonbrowser.ui.theme.OnLowBatteryAmber
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import dev.davwheat.kamereonbrowser.ui.theme.isBatteryLow
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val BadgeSize = 64.dp
private val TrackThickness = 8.dp
private val TrackHeight = 20.dp
private const val TRACK_ALPHA = 0.22f

internal enum class ChargePhase {
    Charging,
    Discharging,
    PluggedIn,
    WaitingForSchedule,
    WaitingForPower,
    GridWaiting,
    LoadAdapter,
    Ended,
    FlapOpen,
    Problem,
    Unplugged,
}

internal val BatteryStatus.phase: ChargePhase
    get() = when {
        isCharging -> ChargePhase.Charging
        isDischarging -> ChargePhase.Discharging
        charging == ChargingState.LOAD_ADAPTER_CONNECTED -> ChargePhase.LoadAdapter
        plug == PlugState.ERROR || charging == ChargingState.ERROR -> ChargePhase.Problem
        !isCableConnected -> ChargePhase.Unplugged
        charging == ChargingState.WAITING_FOR_SCHEDULE -> ChargePhase.WaitingForSchedule
        charging == ChargingState.WAITING_FOR_CURRENT -> ChargePhase.WaitingForPower
        charging == ChargingState.GRID_WAITING -> ChargePhase.GridWaiting
        charging == ChargingState.ENDED -> ChargePhase.Ended
        charging == ChargingState.FLAP_OPEN -> ChargePhase.FlapOpen
        else -> ChargePhase.PluggedIn
    }

@Composable
private fun ChargePhase.headline(): String = stringResource(
    when (this) {
        ChargePhase.Charging -> Res.string.charge_state_charging
        ChargePhase.Discharging -> Res.string.charge_state_grid_discharging
        ChargePhase.GridWaiting -> Res.string.charge_state_grid_waiting
        ChargePhase.LoadAdapter -> Res.string.charge_state_load_adapter
        ChargePhase.PluggedIn -> Res.string.charge_state_plugged_in
        ChargePhase.WaitingForSchedule -> Res.string.charge_state_waiting_schedule
        ChargePhase.WaitingForPower -> Res.string.charge_state_waiting_power
        ChargePhase.Ended -> Res.string.charge_state_ended
        ChargePhase.FlapOpen -> Res.string.charge_state_flap_open
        ChargePhase.Problem -> Res.string.charge_state_error
        ChargePhase.Unplugged -> Res.string.charge_state_unplugged
    },
)

@Composable
internal fun HeroPanel(
    charging: Boolean,
    modifier: Modifier = Modifier,
    low: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val container by animateColorAsState(
        targetValue = when {
            low -> LowBatteryAmber
            charging -> scheme.tertiaryContainer
            else -> scheme.primaryContainer
        },
        animationSpec = spec,
        label = "heroContainer",
    )
    val onContainer by animateColorAsState(
        targetValue = when {
            low -> OnLowBatteryAmber
            charging -> scheme.onTertiaryContainer
            else -> scheme.onPrimaryContainer
        },
        animationSpec = spec,
        label = "heroContent",
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraExtraLarge,
        color = container,
        contentColor = onContainer,
    ) {
        Column(
            modifier = Modifier.padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md),
            content = content,
        )
    }
}

@Composable
internal fun ChargeHero(
    status: BatteryStatus,
    limit: EffectiveLimit?,
    power: ChargingPower?,
    modifier: Modifier = Modifier,
) {
    val phase = status.phase
    val charging = phase == ChargePhase.Charging
    val headline = phase.headline()
    val level = status.levelPercent?.coerceIn(0, 100)
    val low = isBatteryLow(level)
    val description = if (level != null) {
        stringResource(Res.string.charge_hero_description, level.toString(), headline)
    } else {
        stringResource(Res.string.charge_hero_description_unknown, headline)
    }

    HeroPanel(charging = charging, modifier = modifier, low = low) {
        Row(
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                LevelNumeral(level)
                Text(text = headline, style = MaterialTheme.typography.headlineSmall)
            }
            PhaseBadge(phase, low)
        }
        LevelTrack(level = level, charging = charging, low = low)
        if (limit != null) {
            Text(
                text = stringResource(
                    if (limit.assumed) Res.string.charge_stops_at_assumed else Res.string.charge_stops_at,
                    limit.percent,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (charging || phase == ChargePhase.Discharging) {
            ChargingFacts(remainingMinutes = status.remainingMinutes.takeIf { charging }, power = power)
        }
    }
}

@Composable
private fun LevelNumeral(level: Int?) {
    ShrinkToFit {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            AnimatedNumeral(value = level, style = KamereonTheme.type.numeralHero, modifier = Modifier.alignByBaseline())
            Text(
                text = stringResource(Res.string.charge_level_unit),
                style = KamereonTheme.type.unitLarge,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

@Composable
private fun PhaseBadge(phase: ChargePhase, low: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val (polygon: RoundedPolygon, color: Color, contentColor: Color, icon: DrawableResource) = when (phase) {
        ChargePhase.Charging ->
            BadgeStyle(StateShapes.Charging, scheme.onTertiaryContainer, scheme.tertiaryContainer, UiRes.drawable.sym_bolt_fill1)
        ChargePhase.Unplugged ->
            BadgeStyle(StateShapes.Resting, scheme.onPrimaryContainer, scheme.primaryContainer, UiRes.drawable.sym_battery_full)
        ChargePhase.Problem ->
            BadgeStyle(StateShapes.Failed, scheme.error, scheme.onError, UiRes.drawable.sym_error)
        ChargePhase.Discharging, ChargePhase.GridWaiting ->
            BadgeStyle(StateShapes.PluggedIn, scheme.onPrimaryContainer, scheme.primaryContainer, UiRes.drawable.sym_swap_horiz)
        else ->
            BadgeStyle(StateShapes.PluggedIn, scheme.onPrimaryContainer, scheme.primaryContainer, UiRes.drawable.sym_electrical_services)
    }
    val amber = low && phase != ChargePhase.Problem
    ShapeBadge(
        polygon = polygon,
        color = if (amber) OnLowBatteryAmber else color,
        contentColor = if (amber) LowBatteryAmber else contentColor,
        spinning = phase == ChargePhase.Charging,
        modifier = Modifier.size(BadgeSize),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(28.dp))
    }
}

private data class BadgeStyle(
    val polygon: RoundedPolygon,
    val color: Color,
    val contentColor: Color,
    val icon: DrawableResource,
)

@Composable
private fun LevelTrack(level: Int?, charging: Boolean, low: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val waving = charging && !KamereonTheme.reducedMotion
    val strokeWidth = with(LocalDensity.current) { TrackThickness.toPx() }
    val stroke = remember(strokeWidth) { Stroke(width = strokeWidth, cap = StrokeCap.Round) }
    val fraction = (level ?: 0) / 100f
    val activeColor = when {
        low -> OnLowBatteryAmber
        charging -> scheme.onTertiaryContainer
        else -> scheme.onPrimaryContainer
    }

    LinearWavyProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(TrackHeight),
        color = activeColor,
        trackColor = activeColor.copy(alpha = TRACK_ALPHA),
        stroke = stroke,
        trackStroke = stroke,
        amplitude = { if (waving) 1f else 0f },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargingFacts(remainingMinutes: Int?, power: ChargingPower?) {
    val timeLeft = durationText(remainingMinutes?.takeIf { it > 0 })
    val kilowatts = power?.let { formatDecimal(it.kilowatts) }
    if (timeLeft == null && kilowatts == null) return

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (timeLeft != null) {
            Fact(label = stringResource(Res.string.charge_time_left), value = timeLeft, unit = null)
        }
        if (power != null && kilowatts != null) {
            val description = stringResource(
                if (power.estimated) Res.string.charge_power_description else Res.string.charge_power_reported_description,
                kilowatts,
            )
            Fact(
                label = stringResource(if (power.estimated) Res.string.charge_power_estimate else Res.string.charge_power_reported),
                value = if (power.estimated) stringResource(Res.string.charge_power_approx, kilowatts) else kilowatts,
                unit = stringResource(Res.string.charge_power_unit),
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String, unit: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(text = value, style = KamereonTheme.type.numeralMedium, modifier = Modifier.alignByBaseline())
            if (unit != null) {
                Text(text = unit, style = KamereonTheme.type.unit, modifier = Modifier.alignByBaseline())
            }
        }
    }
}
