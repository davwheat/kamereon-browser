package dev.davwheat.kamereonbrowser.charge.impl.ui

import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.davwheat.kamereonbrowser.charge.impl.R
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.component.ProblemNote
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlin.math.roundToInt
import dev.davwheat.kamereonbrowser.ui.R as UiR

private const val LIMIT_MIN = 40
private const val LIMIT_MAX = 100
private const val LIMIT_STEP = 5
private const val LIMIT_STEPS = (LIMIT_MAX - LIMIT_MIN) / LIMIT_STEP - 1
private const val FALLBACK_REPORTED_LIMIT = 80

@Composable
internal fun ChargeLimitGroup(
    limit: Loadable<ChargeLimit>,
    assumedLimit: Int?,
    progress: CommandProgress?,
    busy: Boolean,
    onSetLimit: (Int) -> Unit,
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
            Text(text = stringResource(R.string.charge_limit_title), style = MaterialTheme.typography.titleLarge)
            when (limit) {
                Loadable.Idle, Loadable.Loading -> SectionLoading(stringResource(R.string.charge_limit_loading))
                is Loadable.Ready -> ReportedLimit(limit.value, progress, busy, onSetLimit, onDismissCommand)
                is Loadable.Failed -> {
                    limit.stale?.let { ReportedLimit(it, progress, busy, onSetLimit, onDismissCommand) }
                    ProblemNote(
                        label = stringResource(R.string.charge_update_failed),
                        message = stringResource(R.string.charge_limit_failed),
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
    progress: CommandProgress?,
    busy: Boolean,
    onSetLimit: (Int) -> Unit,
    onDismissCommand: () -> Unit,
) {
    val reported = limit.stopAtPercent
    val slider = rememberLimitSliderState(reported ?: FALLBACK_REPORTED_LIMIT)
    val selected = slider.percent

    LimitReading(percent = selected, hint = if (reported == null) stringResource(R.string.charge_limit_not_set) else null)
    LimitSlider(slider, enabled = !busy)
    ActionButton(
        text = stringResource(R.string.charge_limit_set),
        onClick = { onSetLimit(selected) },
        icon = painterResource(UiR.drawable.sym_check),
        style = ActionStyle.Tonal,
        enabled = selected != reported,
        busy = busy,
    )
    CommandStatus(progress = progress, onDismiss = onDismissCommand)
}

@Composable
private fun AssumedLimit(assumedLimit: Int?, onAssumedLimitChange: (Int) -> Unit) {
    val slider = rememberLimitSliderState(assumedLimit ?: LIMIT_MAX)

    Text(
        text = stringResource(R.string.charge_limit_assumed_explanation),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LimitReading(
        percent = slider.percent,
        hint = stringResource(if (assumedLimit == null) R.string.charge_limit_not_set else R.string.charge_limit_saved),
    )
    LimitSlider(slider, onSettled = onAssumedLimitChange)
}

@Composable
private fun rememberLimitSliderState(initial: Int): SliderState = remember(initial) {
    SliderState(
        value = initial.coerceIn(LIMIT_MIN, LIMIT_MAX).toFloat(),
        steps = LIMIT_STEPS,
        trackRange = LIMIT_MIN.toFloat()..LIMIT_MAX.toFloat(),
    )
}

private val SliderState.percent: Int get() = value.roundToInt()

@Composable
private fun LimitReading(percent: Int, hint: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(
                text = percent.toString(),
                style = KamereonTheme.type.numeralMedium,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = stringResource(R.string.charge_level_unit),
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
private fun LimitSlider(state: SliderState, enabled: Boolean = true, onSettled: ((Int) -> Unit)? = null) {
    val description = stringResource(R.string.charge_limit_slider_description, state.percent)
    val haptics = LocalAppHaptics.current
    LaunchedEffect(state, haptics) {
        snapshotFlow { state.percent }.drop(1).collect { haptics.tick() }
    }
    Slider(
        state = state,
        onValueChange = { state.value = it },
        onValueChangeFinished = onSettled?.let { settle -> { settle(state.percent) } },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
    )
}
