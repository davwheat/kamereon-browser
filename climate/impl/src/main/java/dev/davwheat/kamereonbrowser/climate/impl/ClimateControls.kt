package dev.davwheat.kamereonbrowser.climate.impl

import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionSize
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.AnimatedNumeral
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.R as UiR

@Composable
internal fun TemperaturePicker(
    celsius: Int,
    climateOn: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text(text = stringResource(R.string.climate_set_to), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(
                    icon = UiR.drawable.sym_remove,
                    description = stringResource(R.string.climate_lower),
                    enabled = celsius > TargetTemperature.MIN,
                    onClick = { onChange(celsius - 1) },
                )
                val targetDescription = stringResource(R.string.climate_target_description, celsius)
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
                                value = celsius,
                                style = KamereonTheme.type.numeralLarge,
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
                StepButton(
                    icon = UiR.drawable.sym_add,
                    description = stringResource(R.string.climate_raise),
                    enabled = celsius < TargetTemperature.MAX,
                    onClick = { onChange(celsius + 1) },
                )
            }
            Text(
                text = stringResource(R.string.climate_range_hint, TargetTemperature.MIN, TargetTemperature.MAX),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (climateOn) {
                Text(
                    text = stringResource(R.string.climate_target_next_start),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StepButton(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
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
                    painter = painterResource(UiR.drawable.sym_warning),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.climate_low_battery, percent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val busy = command?.inFlight == true
        if (state.showsStop) {
            ActionButton(
                text = stringResource(R.string.climate_stop),
                onClick = onStop,
                icon = painterResource(UiR.drawable.sym_stop),
                size = ActionSize.Large,
                style = ActionStyle.Tonal,
                enabled = enabled,
                busy = busy,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            ActionButton(
                text = stringResource(R.string.climate_start),
                onClick = onStart,
                icon = painterResource(UiR.drawable.sym_mode_fan),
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
            Text(text = stringResource(R.string.climate_out_of_date), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.climate_out_of_date_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.climate_wake_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionButton(
                text = stringResource(R.string.climate_ask_car),
                onClick = onAskCar,
                icon = painterResource(UiR.drawable.sym_sync),
                style = ActionStyle.Outlined,
                busy = command?.inFlight == true,
                modifier = Modifier.padding(top = Space.xs),
            )
            CommandStatus(progress = command?.progress, onDismiss = { onDismissCommand(CommandKind.REFRESH_CLIMATE) })
        }
    }
}
