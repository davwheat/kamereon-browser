package dev.davwheat.kamereonbrowser.charge.impl.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.davwheat.kamereonbrowser.charge.impl.ChargeUiState
import dev.davwheat.kamereonbrowser.charge.impl.resources.Res
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_plug_in_hint
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_start
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_start_unavailable
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_stop
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_stop_unavailable
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_stop_caption
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionSize
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_bolt
import dev.davwheat.kamereonbrowser.ui.resources.sym_stop
import dev.davwheat.kamereonbrowser.ui.theme.Space
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChargeAction(
    status: BatteryStatus,
    state: ChargeUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onDismissCommand: (CommandKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = state.isBusy(CommandKind.CHARGE_START) || state.isBusy(CommandKind.CHARGE_STOP)
    val progressKind = CommandKind.CHARGE_STOP.takeIf { state.progressOf(it) != null } ?: CommandKind.CHARGE_START

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        when {
            status.isCharging && !state.canStop -> Caption(stringResource(Res.string.charge_stop_unavailable))
            status.isCharging -> {
                ActionButton(
                    text = stringResource(Res.string.charge_stop),
                    onClick = onStop,
                    icon = painterResource(UiRes.drawable.sym_stop),
                    size = ActionSize.Medium,
                    style = ActionStyle.Tonal,
                    busy = busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Caption(stringResource(Res.string.charge_stop_caption))
            }
            status.isCableConnected && !state.canStart -> Caption(stringResource(Res.string.charge_start_unavailable))
            status.isCableConnected -> ActionButton(
                text = stringResource(Res.string.charge_start),
                onClick = onStart,
                icon = painterResource(UiRes.drawable.sym_bolt),
                size = ActionSize.Medium,
                busy = busy,
                modifier = Modifier.fillMaxWidth(),
            )
            state.canStart -> Caption(stringResource(Res.string.charge_plug_in_hint))
        }
        CommandStatus(progress = state.progressOf(progressKind), onDismiss = { onDismissCommand(progressKind) })
    }
}

@Composable
private fun Caption(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
