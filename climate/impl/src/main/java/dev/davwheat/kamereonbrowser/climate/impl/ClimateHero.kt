package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.ui.component.AnimatedNumeral
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.component.StatusChip
import dev.davwheat.kamereonbrowser.ui.component.Tone
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import kotlin.math.roundToInt
import dev.davwheat.kamereonbrowser.ui.R as UiR

// Text must stay inside the middle 60% of a state shape, because the outline cuts into the corners.
private const val SAFE_AREA = 0.6f
private const val ICON_FRACTION = 0.3f

@Composable
internal fun ClimateHero(status: ClimateStatus, size: Dp, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val on = status.state == ClimateState.ON
    val cabin = status.internalTemperatureC?.roundToInt()
    val stateText = stringResource(
        when (status.state) {
            ClimateState.ON -> R.string.climate_hero_on
            ClimateState.OFF -> R.string.climate_hero_off
            ClimateState.UNKNOWN -> R.string.climate_hero_unknown
        },
    )
    val description = cabin?.let { stringResource(R.string.climate_hero_cabin, stateText, it) } ?: stateText

    ShapeBadge(
        polygon = if (on) StateShapes.ClimateOn else StateShapes.ClimateOff,
        color = if (on) scheme.tertiaryContainer else scheme.primaryContainer,
        contentColor = if (on) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
        spinning = on,
        modifier = modifier
            .size(size)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Box(Modifier.fillMaxSize(SAFE_AREA), contentAlignment = Alignment.Center) {
            ShrinkToFit {
                if (cabin != null) CabinReading(cabin) else FanReading(status.state, iconSize = size * ICON_FRACTION)
            }
        }
    }
}

@Composable
private fun CabinReading(celsius: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = stringResource(R.string.climate_cabin), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            AnimatedNumeral(
                value = celsius,
                style = KamereonTheme.type.numeralHero,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = stringResource(R.string.climate_unit_celsius),
                style = KamereonTheme.type.unitLarge,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

@Composable
private fun FanReading(state: ClimateState, iconSize: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            painter = painterResource(
                if (state == ClimateState.ON) UiR.drawable.sym_mode_fan_fill1 else UiR.drawable.sym_mode_fan,
            ),
            contentDescription = null,
            modifier = Modifier.size(iconSize),
        )
        Text(
            text = stringResource(stateWord(state)),
            style = MaterialTheme.typography.displayMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
internal fun HeroLoading(size: Dp, modifier: Modifier = Modifier) {
    SectionLoading(
        description = stringResource(R.string.climate_loading),
        modifier = modifier.size(size),
        indicatorSize = size * SAFE_AREA,
        contentPadding = PaddingValues(),
    )
}

@Composable
internal fun ClimateChips(climate: Loadable<ClimateStatus>, status: ClimateStatus, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            StatusChip(
                text = stringResource(stateWord(status.state)),
                icon = painterResource(
                    when (status.state) {
                        ClimateState.ON -> UiR.drawable.sym_mode_fan_fill1
                        ClimateState.OFF -> UiR.drawable.sym_mode_fan
                        ClimateState.UNKNOWN -> UiR.drawable.sym_help
                    },
                ),
                tone = if (status.state == ClimateState.ON) Tone.Accent else Tone.Neutral,
            )
            status.externalTemperatureC?.roundToInt()?.let {
                StatusChip(
                    text = stringResource(R.string.climate_chip_outside, it),
                    icon = painterResource(UiR.drawable.sym_device_thermostat),
                )
            }
            status.targetTemperatureC?.roundToInt()?.let {
                StatusChip(
                    text = stringResource(R.string.climate_chip_target, it),
                    icon = painterResource(UiR.drawable.sym_thermostat),
                )
            }
            if (climate is Loadable.Failed) {
                StatusChip(
                    text = stringResource(R.string.climate_chip_problem),
                    icon = painterResource(UiR.drawable.sym_error),
                    tone = Tone.Problem,
                )
            }
        }
        if (climate is Loadable.Failed) {
            Text(
                text = failureDetail(climate.error),
                style = KamereonTheme.type.codeSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun stateWord(state: ClimateState): Int = when (state) {
    ClimateState.ON -> R.string.climate_on
    ClimateState.OFF -> R.string.climate_off
    ClimateState.UNKNOWN -> R.string.climate_unknown
}
