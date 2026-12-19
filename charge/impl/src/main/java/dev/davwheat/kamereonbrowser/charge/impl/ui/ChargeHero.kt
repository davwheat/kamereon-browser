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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import dev.davwheat.kamereonbrowser.charge.impl.EffectiveLimit
import dev.davwheat.kamereonbrowser.charge.impl.R
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.ui.component.AnimatedNumeral
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.format.durationText
import dev.davwheat.kamereonbrowser.ui.format.formatDecimal
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import dev.davwheat.kamereonbrowser.ui.R as UiR

private val BadgeSize = 64.dp
private val TrackThickness = 8.dp
private val TrackHeight = 20.dp

internal enum class ChargePhase { Charging, PluggedIn, WaitingForSchedule, WaitingForPower, Ended, FlapOpen, Problem, Unplugged }

internal val BatteryStatus.phase: ChargePhase
    get() = when {
        isCharging -> ChargePhase.Charging
        plug == PlugState.ERROR || charging == ChargingState.ERROR -> ChargePhase.Problem
        !isCableConnected -> ChargePhase.Unplugged
        charging == ChargingState.WAITING_FOR_SCHEDULE -> ChargePhase.WaitingForSchedule
        charging == ChargingState.WAITING_FOR_CURRENT -> ChargePhase.WaitingForPower
        charging == ChargingState.ENDED -> ChargePhase.Ended
        charging == ChargingState.FLAP_OPEN -> ChargePhase.FlapOpen
        else -> ChargePhase.PluggedIn
    }

@Composable
private fun ChargePhase.headline(): String = stringResource(
    when (this) {
        ChargePhase.Charging -> R.string.charge_state_charging
        ChargePhase.PluggedIn -> R.string.charge_state_plugged_in
        ChargePhase.WaitingForSchedule -> R.string.charge_state_waiting_schedule
        ChargePhase.WaitingForPower -> R.string.charge_state_waiting_power
        ChargePhase.Ended -> R.string.charge_state_ended
        ChargePhase.FlapOpen -> R.string.charge_state_flap_open
        ChargePhase.Problem -> R.string.charge_state_error
        ChargePhase.Unplugged -> R.string.charge_state_unplugged
    },
)

@Composable
internal fun HeroPanel(
    charging: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val container by animateColorAsState(
        targetValue = if (charging) scheme.tertiaryContainer else scheme.primaryContainer,
        animationSpec = spec,
        label = "heroContainer",
    )
    val onContainer by animateColorAsState(
        targetValue = if (charging) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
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
    estimatedPowerKw: Double?,
    modifier: Modifier = Modifier,
) {
    val phase = status.phase
    val charging = phase == ChargePhase.Charging
    val headline = phase.headline()
    val level = status.levelPercent?.coerceIn(0, 100)
    val description = if (level != null) {
        stringResource(R.string.charge_hero_description, level.toString(), headline)
    } else {
        stringResource(R.string.charge_hero_description_unknown, headline)
    }

    HeroPanel(charging = charging, modifier = modifier) {
        Row(
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                LevelNumeral(level)
                Text(text = headline, style = MaterialTheme.typography.headlineSmall)
            }
            PhaseBadge(phase)
        }
        LevelTrack(level = level, charging = charging)
        if (limit != null) {
            Text(
                text = stringResource(
                    if (limit.assumed) R.string.charge_stops_at_assumed else R.string.charge_stops_at,
                    limit.percent,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (charging) ChargingFacts(remainingMinutes = status.remainingMinutes, estimatedPowerKw = estimatedPowerKw)
    }
}

@Composable
private fun LevelNumeral(level: Int?) {
    ShrinkToFit {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            AnimatedNumeral(value = level, style = KamereonTheme.type.numeralHero, modifier = Modifier.alignByBaseline())
            Text(
                text = stringResource(R.string.charge_level_unit),
                style = KamereonTheme.type.unitLarge,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

@Composable
private fun PhaseBadge(phase: ChargePhase) {
    val scheme = MaterialTheme.colorScheme
    val (polygon: RoundedPolygon, color: Color, icon: Int) = when (phase) {
        ChargePhase.Charging -> Triple(StateShapes.Charging, scheme.tertiary, UiR.drawable.sym_bolt_fill1)
        ChargePhase.Unplugged -> Triple(StateShapes.Resting, scheme.primary, UiR.drawable.sym_battery_full)
        ChargePhase.Problem -> Triple(StateShapes.Failed, scheme.error, UiR.drawable.sym_error)
        else -> Triple(StateShapes.PluggedIn, scheme.primary, UiR.drawable.sym_electrical_services)
    }
    ShapeBadge(
        polygon = polygon,
        color = color,
        spinning = phase == ChargePhase.Charging,
        modifier = Modifier.size(BadgeSize),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun LevelTrack(level: Int?, charging: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val waving = charging && !KamereonTheme.reducedMotion
    val strokeWidth = with(LocalDensity.current) { TrackThickness.toPx() }
    val stroke = remember(strokeWidth) { Stroke(width = strokeWidth, cap = StrokeCap.Round) }
    val fraction = (level ?: 0) / 100f

    LinearWavyProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(TrackHeight),
        color = if (charging) scheme.tertiary else scheme.primary,
        trackColor = if (charging) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
        stroke = stroke,
        trackStroke = stroke,
        amplitude = { if (waving) 1f else 0f },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargingFacts(remainingMinutes: Int?, estimatedPowerKw: Double?) {
    val timeLeft = durationText(remainingMinutes?.takeIf { it > 0 })
    val power = estimatedPowerKw?.let { formatDecimal(it) }
    if (timeLeft == null && power == null) return

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (timeLeft != null) {
            Fact(label = stringResource(R.string.charge_time_left), value = timeLeft, unit = null)
        }
        if (power != null) {
            val description = stringResource(R.string.charge_power_description, power)
            Fact(
                label = stringResource(R.string.charge_power_estimate),
                value = stringResource(R.string.charge_power_approx, power),
                unit = stringResource(R.string.charge_power_unit),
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
