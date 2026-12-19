package dev.davwheat.kamereonbrowser.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.then
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.model.PinRequest
import dev.davwheat.kamereonbrowser.shared.resources.Res
import dev.davwheat.kamereonbrowser.shared.resources.pin_attempts_left
import dev.davwheat.kamereonbrowser.shared.resources.pin_cancel
import dev.davwheat.kamereonbrowser.shared.resources.pin_close
import dev.davwheat.kamereonbrowser.shared.resources.pin_explanation
import dev.davwheat.kamereonbrowser.shared.resources.pin_label
import dev.davwheat.kamereonbrowser.shared.resources.pin_send
import dev.davwheat.kamereonbrowser.shared.resources.pin_stopped_body
import dev.davwheat.kamereonbrowser.shared.resources.pin_stopped_title
import dev.davwheat.kamereonbrowser.shared.resources.pin_stopped_warning
import dev.davwheat.kamereonbrowser.shared.resources.pin_try_again
import dev.davwheat.kamereonbrowser.shared.resources.pin_title
import dev.davwheat.kamereonbrowser.shared.resources.pin_wrong
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.resources.sym_key
import dev.davwheat.kamereonbrowser.ui.resources.sym_lock
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class PinViewModel(private val vehicles: VehicleRepository) : ViewModel() {
    val request: StateFlow<PinRequest?> = vehicles.pinRequest

    fun submit(pin: String) = vehicles.submitPin(pin)

    fun cancel() = vehicles.cancelPin()

    fun tryAgain() = vehicles.tryPinAgain()
}

/** Asks for the car's PIN whenever a command waits for it, on whichever screen sent the command. */
@Composable
internal fun PinPromptHost(viewModel: PinViewModel = metroViewModel()) {
    val request by viewModel.request.collectAsStateWithLifecycle()
    request?.let { PinSheet(it, onSubmit = viewModel::submit, onCancel = viewModel::cancel, onTryAgain = viewModel::tryAgain) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PinSheet(request: PinRequest, onSubmit: (String) -> Unit, onCancel: () -> Unit, onTryAgain: () -> Unit) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = sheetState) {
        PinSheetContent(request, onSubmit, onCancel, onTryAgain)
    }
}

@Composable
internal fun PinSheetContent(
    request: PinRequest,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    onTryAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A new request, after a wrong PIN, starts with an empty field.
    val pin = remember(request) { TextFieldState() }
    val focus = remember { FocusRequester() }
    val complete = pin.text.length == request.length && pin.text.all(Char::isDigit)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.screenEdge)
            .padding(bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        if (request.stopped) {
            Text(text = stringResource(Res.string.pin_stopped_title, request.brand.maker), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(Res.string.pin_stopped_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.pin_stopped_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                ActionButton(
                    text = stringResource(Res.string.pin_try_again),
                    onClick = onTryAgain,
                    style = ActionStyle.Outlined,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(text = stringResource(Res.string.pin_close), onClick = onCancel, modifier = Modifier.weight(1f))
            }
            return@Column
        }

        Text(text = stringResource(Res.string.pin_title, request.brand.maker), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Icon(
                painter = painterResource(UiRes.drawable.sym_lock),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.pin_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (request.previousAttemptWrong) WrongPinNote(request.attemptsLeft)
        OutlinedSecureTextField(
            state = pin,
            label = { Text(stringResource(Res.string.pin_label)) },
            leadingIcon = { Icon(painterResource(UiRes.drawable.sym_key), contentDescription = null) },
            isError = request.previousAttemptWrong,
            inputTransformation = InputTransformation.maxLength(request.length).then {
                if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
            },
            textObfuscationMode = TextObfuscationMode.RevealLastTyped,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Send),
            onKeyboardAction = { if (complete) onSubmit(pin.text.toString()) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            ActionButton(
                text = stringResource(Res.string.pin_cancel),
                onClick = onCancel,
                style = ActionStyle.Outlined,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = stringResource(Res.string.pin_send),
                onClick = { onSubmit(pin.text.toString()) },
                enabled = complete,
                modifier = Modifier.weight(1f),
            )
        }
    }
    LaunchedEffect(request) {
        if (!request.stopped) focus.requestFocus()
    }
}

@Composable
private fun WrongPinNote(attemptsLeft: Int?) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(modifier = Modifier.padding(Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Icon(painter = painterResource(UiRes.drawable.sym_error), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = if (attemptsLeft == null) {
                    stringResource(Res.string.pin_wrong)
                } else {
                    pluralStringResource(Res.plurals.pin_attempts_left, attemptsLeft, attemptsLeft)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
