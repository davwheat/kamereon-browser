package dev.davwheat.kamereonbrowser.shell

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.PinRequest
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme

@Composable
private fun PinPreview(request: PinRequest, darkTheme: Boolean) {
    KamereonTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            PinSheetContent(request, onSubmit = {}, onCancel = {}, onTryAgain = {})
        }
    }
}

@Preview(name = "PIN")
@Composable
internal fun PinSheetPreview() = PinPreview(PinRequest(Brand.HYUNDAI, attemptsLeft = null, previousAttemptWrong = false), darkTheme = false)

@Preview(name = "Wrong PIN")
@Composable
internal fun PinSheetWrongPreview() = PinPreview(PinRequest(Brand.HYUNDAI, attemptsLeft = 3, previousAttemptWrong = true), darkTheme = true)

@Preview(name = "Stopped")
@Composable
internal fun PinSheetStoppedPreview() = PinPreview(PinRequest(Brand.HYUNDAI, attemptsLeft = 1, previousAttemptWrong = true, stopped = true), darkTheme = false)
