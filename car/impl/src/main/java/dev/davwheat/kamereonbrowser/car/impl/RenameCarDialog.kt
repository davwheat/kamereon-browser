package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.ui.theme.Space

/** Asks for the owner's own name for [car]. [onRename] gets null to go back to the car's own name. */
@Composable
internal fun RenameCarDialog(car: Vehicle, onRename: (String?) -> Unit, onDismiss: () -> Unit) {
    val name = rememberTextFieldState(initialText = car.displayName.take(Vehicle.MAX_CUSTOM_NAME_LENGTH))
    val focusRequester = remember { FocusRequester() }
    val save = {
        onRename(name.text.toString())
        onDismiss()
    }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        name.edit { selectAll() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.car_rename_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(
                    text = stringResource(R.string.car_rename_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    state = name,
                    label = { Text(stringResource(R.string.car_rename_label)) },
                    supportingText = {
                        Text(
                            stringResource(
                                R.string.car_rename_length,
                                name.text.length,
                                Vehicle.MAX_CUSTOM_NAME_LENGTH,
                            ),
                        )
                    },
                    inputTransformation = InputTransformation.maxLength(Vehicle.MAX_CUSTOM_NAME_LENGTH),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { save() },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = save) { Text(stringResource(R.string.car_rename_save)) }
        },
        dismissButton = {
            if (car.customName != null) {
                TextButton(
                    onClick = {
                        onRename(null)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.car_rename_reset))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.car_rename_cancel)) }
            }
        },
    )
}
