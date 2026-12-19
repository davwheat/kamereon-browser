package dev.davwheat.kamereonbrowser.charge.impl.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.davwheat.kamereonbrowser.charge.impl.ChargeUiState
import dev.davwheat.kamereonbrowser.charge.impl.R
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionSize
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.R as UiR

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
            status.isCharging -> {
                ActionButton(
                    text = stringResource(R.string.charge_stop),
                    onClick = onStop,
                    icon = painterResource(UiR.drawable.sym_stop),
                    size = ActionSize.Medium,
                    style = ActionStyle.Tonal,
                    busy = busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Caption(stringResource(R.string.charge_stop_caption))
            }
            status.isCableConnected -> ActionButton(
                text = stringResource(R.string.charge_start),
                onClick = onStart,
                icon = painterResource(UiR.drawable.sym_bolt),
                size = ActionSize.Medium,
                busy = busy,
                modifier = Modifier.fillMaxWidth(),
            )
            else -> Caption(stringResource(R.string.charge_plug_in_hint))
        }
        CommandStatus(progress = state.progressOf(progressKind), onDismiss = { onDismissCommand(progressKind) })
    }
}

@Composable
private fun Caption(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
