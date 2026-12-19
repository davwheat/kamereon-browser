package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.climate.impl.resources.Res
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_ask_car
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_low_battery
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_lower
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_out_of_date
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_out_of_date_body
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_raise
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_range_hint
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_range_hint_steps
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_set_to
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_start
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_start_unavailable
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_stop_in_car
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_stop
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_target_description
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_target_next_start
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_unit_celsius
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_wake_warning
import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.ui.format.formatDecimal
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionSize
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.AnimatedNumeral
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_add
import dev.davwheat.kamereonbrowser.ui.resources.sym_mode_fan
import dev.davwheat.kamereonbrowser.ui.resources.sym_remove
import dev.davwheat.kamereonbrowser.ui.resources.sym_stop
import dev.davwheat.kamereonbrowser.ui.resources.sym_sync
import dev.davwheat.kamereonbrowser.ui.resources.sym_warning
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TemperaturePicker(
    celsius: Double,
    range: ClimateTemperatures,
    climateOn: Boolean,
    onChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val decimals = if (range.hasFractionalSteps) 1 else 0
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(text = stringResource(Res.string.climate_set_to), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(
                    icon = UiRes.drawable.sym_remove,
                    description = stringResource(Res.string.climate_lower),
                    enabled = celsius > range.minC,
                    onClick = { onChange(celsius - range.stepC) },
                )
                val reading = formatDecimal(celsius, decimals).orEmpty()
                val targetDescription = stringResource(Res.string.climate_target_description, reading)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Space.sm)
                        .clearAndSetSemantics {
                            contentDescription = targetDescription
                            liveRegion = LiveRegionMode.Polite
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ShrinkToFit {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            AnimatedNumeral(
                                text = reading,
                                style = KamereonTheme.type.numeralLarge,
                                modifier = Modifier.alignByBaseline(),
                            )
                            Text(
                                text = stringResource(Res.string.climate_unit_celsius),
                                style = KamereonTheme.type.unitLarge,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }
                }
                StepButton(
                    icon = UiRes.drawable.sym_add,
                    description = stringResource(Res.string.climate_raise),
                    enabled = celsius < range.maxC,
                    onClick = { onChange(celsius + range.stepC) },
                )
            }
            Text(
                text = stringResource(
                    if (range.hasFractionalSteps) Res.string.climate_range_hint_steps else Res.string.climate_range_hint,
                    formatDecimal(range.minC, decimals).orEmpty(),
                    formatDecimal(range.maxC, decimals).orEmpty(),
                    formatDecimal(range.stepC, decimals).orEmpty(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (climateOn) {
                Text(
                    text = stringResource(Res.string.climate_target_next_start),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StepButton(icon: DrawableResource, description: String, enabled: Boolean, onClick: () -> Unit) {
    val haptics = LocalAppHaptics.current
    FilledTonalIconButton(
        onClick = {
            haptics.tick()
            onClick()
        },
        shapes = IconButtonDefaults.shapes(
            shape = IconButtonDefaults.mediumRoundShape,
            pressedShape = IconButtonDefaults.mediumPressedShape,
        ),
        enabled = enabled,
        modifier = Modifier.size(IconButtonDefaults.mediumContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
        )
    }
}

@Composable
internal fun ClimateMainAction(
    state: ClimateUiState,
    enabled: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onDismissCommand: (CommandKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val command = state.climateCommand
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        state.lowBatteryPercent?.let { percent ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(UiRes.drawable.sym_warning),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(Res.string.climate_low_battery, percent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val busy = command?.inFlight == true
        if (state.showsStop && !state.canStop) {
            Caption(stringResource(Res.string.climate_stop_in_car))
        } else if (!state.showsStop && !state.canStart) {
            Caption(stringResource(Res.string.climate_start_unavailable))
        } else if (state.showsStop) {
            ActionButton(
                text = stringResource(Res.string.climate_stop),
                onClick = onStop,
                icon = painterResource(UiRes.drawable.sym_stop),
                size = ActionSize.Large,
                style = ActionStyle.Tonal,
                enabled = enabled,
                busy = busy,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            ActionButton(
                text = stringResource(Res.string.climate_start),
                onClick = onStart,
                icon = painterResource(UiRes.drawable.sym_mode_fan),
                size = ActionSize.Large,
                enabled = enabled,
                busy = busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        CommandStatus(progress = command?.progress, onDismiss = command?.let { { onDismissCommand(it.kind) } })
    }
}

@Composable
private fun Caption(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun OutOfDateGroup(
    state: ClimateUiState,
    onAskCar: () -> Unit,
    onDismissCommand: (CommandKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val command = state.refreshCommand
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(text = stringResource(Res.string.climate_out_of_date), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(Res.string.climate_out_of_date_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.climate_wake_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionButton(
                text = stringResource(Res.string.climate_ask_car),
                onClick = onAskCar,
                icon = painterResource(UiRes.drawable.sym_sync),
                style = ActionStyle.Outlined,
                busy = command?.inFlight == true,
                modifier = Modifier.padding(top = Space.xs),
            )
            CommandStatus(progress = command?.progress, onDismiss = { onDismissCommand(CommandKind.REFRESH_CLIMATE) })
        }
    }
}
