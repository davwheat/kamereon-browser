package dev.davwheat.kamereonbrowser.charge.impl.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.davwheat.kamereonbrowser.charge.impl.resources.Res
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_level_unit
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_ac
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_assumed_explanation
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_dc
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_fast_slider_description
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_set_both
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_failed
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_loading
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_not_set
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_saved
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_set
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_set_in_car
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_slider_description
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_title
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_update_failed
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeLimitOptions
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.component.ProblemNote
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_check
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val LIMIT_MAX = 100
private val ASSUMED_LIMITS = ChargeLimitOptions().percents
private const val FALLBACK_REPORTED_LIMIT = 80

@Composable
internal fun ChargeLimitGroup(
    limit: Loadable<ChargeLimit>,
    assumedLimit: Int?,
    canSetLimit: Boolean,
    options: ChargeLimitOptions,
    progress: CommandProgress?,
    busy: Boolean,
    onSetLimit: (percent: Int, fastPercent: Int?) -> Unit,
    onAssumedLimitChange: (Int) -> Unit,
    onRetry: () -> Unit,
    onDismissCommand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(text = stringResource(Res.string.charge_limit_title), style = MaterialTheme.typography.titleLarge)
            when (limit) {
                Loadable.Idle, Loadable.Loading -> SectionLoading(stringResource(Res.string.charge_limit_loading))
                is Loadable.Ready -> ReportedLimit(limit.value, canSetLimit, options, progress, busy, onSetLimit, onDismissCommand)
                is Loadable.Failed -> {
                    limit.stale?.let { ReportedLimit(it, canSetLimit, options, progress, busy, onSetLimit, onDismissCommand) }
                    ProblemNote(
                        label = stringResource(Res.string.charge_update_failed),
                        message = stringResource(Res.string.charge_limit_failed),
                        error = limit.error,
                        onRetry = onRetry,
                    )
                }
                is Loadable.Unsupported, is Loadable.Empty -> AssumedLimit(assumedLimit, onAssumedLimitChange)
            }
        }
    }
}

@Composable
private fun ReportedLimit(
    limit: ChargeLimit,
    canSetLimit: Boolean,
    options: ChargeLimitOptions,
    progress: CommandProgress?,
    busy: Boolean,
    onSetLimit: (percent: Int, fastPercent: Int?) -> Unit,
    onDismissCommand: () -> Unit,
) {
    val reported = limit.stopAtPercent
    val reportedFast = limit.fastStopAtPercent.takeIf { options.separateFastLimit }
    if (!canSetLimit) {
        if (options.separateFastLimit && limit.fastStopAtPercent != null) {
            LimitLabel(stringResource(Res.string.charge_limit_ac))
            LimitReading(percent = reported, hint = null)
            LimitLabel(stringResource(Res.string.charge_limit_dc))
            LimitReading(percent = limit.fastStopAtPercent, hint = stringResource(Res.string.charge_limit_set_in_car))
        } else {
            LimitReading(
                percent = reported,
                hint = stringResource(if (reported == null) Res.string.charge_limit_not_set else Res.string.charge_limit_set_in_car),
            )
        }
        return
    }
    val slider = rememberLimitSliderState(reported ?: FALLBACK_REPORTED_LIMIT, options.percents)
    val selected = slider.percentIn(options.percents)

    if (options.separateFastLimit) {
        val fastSlider = rememberLimitSliderState(reportedFast ?: reported ?: FALLBACK_REPORTED_LIMIT, options.percents)
        val selectedFast = fastSlider.percentIn(options.percents)
        LimitLabel(stringResource(Res.string.charge_limit_ac))
        LimitReading(percent = selected, hint = if (reported == null) stringResource(Res.string.charge_limit_not_set) else null)
        LimitSlider(slider, options.percents, Res.string.charge_limit_slider_description, enabled = !busy)
        LimitLabel(stringResource(Res.string.charge_limit_dc))
        LimitReading(percent = selectedFast, hint = if (reportedFast == null) stringResource(Res.string.charge_limit_not_set) else null)
        LimitSlider(fastSlider, options.percents, Res.string.charge_limit_fast_slider_description, enabled = !busy)
        ActionButton(
            text = stringResource(Res.string.charge_limit_set_both),
            onClick = { onSetLimit(selected, selectedFast) },
            icon = painterResource(UiRes.drawable.sym_check),
            style = ActionStyle.Tonal,
            enabled = selected != reported || selectedFast != reportedFast,
            busy = busy,
        )
    } else {
        LimitReading(percent = selected, hint = if (reported == null) stringResource(Res.string.charge_limit_not_set) else null)
        LimitSlider(slider, options.percents, Res.string.charge_limit_slider_description, enabled = !busy)
        ActionButton(
            text = stringResource(Res.string.charge_limit_set),
            onClick = { onSetLimit(selected, null) },
            icon = painterResource(UiRes.drawable.sym_check),
            style = ActionStyle.Tonal,
            enabled = selected != reported,
            busy = busy,
        )
    }
    CommandStatus(progress = progress, onDismiss = onDismissCommand)
}

@Composable
private fun LimitLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AssumedLimit(assumedLimit: Int?, onAssumedLimitChange: (Int) -> Unit) {
    val slider = rememberLimitSliderState(assumedLimit ?: LIMIT_MAX, ASSUMED_LIMITS)

    Text(
        text = stringResource(Res.string.charge_limit_assumed_explanation),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LimitReading(
        percent = slider.percentIn(ASSUMED_LIMITS),
        hint = stringResource(if (assumedLimit == null) Res.string.charge_limit_not_set else Res.string.charge_limit_saved),
    )
    LimitSlider(slider, ASSUMED_LIMITS, Res.string.charge_limit_slider_description, onSettled = onAssumedLimitChange)
}

// The slider's steps are evenly spaced, so the limits that a car accepts have to be too.
@Composable
private fun rememberLimitSliderState(initial: Int, percents: List<Int>): SliderState = remember(initial, percents) {
    SliderState(
        value = initial.coerceIn(percents.first(), percents.last()).toFloat(),
        steps = (percents.size - 2).coerceAtLeast(0),
        trackRange = percents.first().toFloat()..percents.last().toFloat(),
    )
}

private fun SliderState.percentIn(percents: List<Int>): Int = percents.minBy { abs(it - value) }

@Composable
private fun LimitReading(percent: Int?, hint: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(
                text = percent?.toString() ?: "–",
                style = KamereonTheme.type.numeralMedium,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = stringResource(Res.string.charge_level_unit),
                style = KamereonTheme.type.unit,
                modifier = Modifier.alignByBaseline(),
            )
        }
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LimitSlider(
    state: SliderState,
    percents: List<Int>,
    description: StringResource,
    enabled: Boolean = true,
    onSettled: ((Int) -> Unit)? = null,
) {
    val label = stringResource(description, state.percentIn(percents))
    val haptics = LocalAppHaptics.current
    LaunchedEffect(state, haptics) {
        snapshotFlow { state.percentIn(percents) }.drop(1).collect { haptics.tick() }
    }
    Slider(
        state = state,
        onValueChange = { state.value = it },
        onValueChangeFinished = onSettled?.let { settle -> { settle(state.percentIn(percents)) } },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
    )
}
