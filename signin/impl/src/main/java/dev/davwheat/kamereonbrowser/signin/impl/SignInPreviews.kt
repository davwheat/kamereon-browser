package dev.davwheat.kamereonbrowser.signin.impl

import android.content.res.Configuration
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme

internal data class SignInPreviewCase(
    val name: String,
    val state: SignInUiState,
    val email: String = "",
    val password: String = "",
)

private const val PREVIEW_EMAIL = "owner@example.com"
private const val PREVIEW_PASSWORD = "correct horse"

internal class SignInPreviewCases : PreviewParameterProvider<SignInPreviewCase> {
    override val values = sequenceOf(
        SignInPreviewCase("Idle", SignInUiState()),
        SignInPreviewCase(
            name = "Filled",
            state = SignInUiState(fieldsFilled = true),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Signing in",
            state = SignInUiState(fieldsFilled = true, activity = SignInActivity.SigningIn),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Wrong credentials",
            state = SignInUiState(fieldsFilled = true, error = SignInError.WrongCredentials),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Failed",
            state = SignInUiState(
                fieldsFilled = true,
                error = SignInError.Failed(
                    ApiError(endpoint = "POST /oauth2/token", status = 500, message = "Internal server error"),
                ),
            ),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
    )

    override fun getDisplayName(index: Int): String = values.elementAt(index).name
}

@Composable
private fun SignInPreview(case: SignInPreviewCase) {
    val email = remember { TextFieldState(case.email) }
    val password = remember { TextFieldState(case.password) }
    KamereonTheme {
        SignInScreen(
            state = case.state,
            email = email,
            password = password,
            onSignIn = {},
            onStartDemo = {},
        )
    }
}

@Preview(name = "Light", heightDp = 1000)
@Composable
private fun SignInLightPreview(@PreviewParameter(SignInPreviewCases::class) case: SignInPreviewCase) {
    SignInPreview(case)
}

@Preview(name = "Dark", heightDp = 1000, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SignInDarkPreview(@PreviewParameter(SignInPreviewCases::class) case: SignInPreviewCase) {
    SignInPreview(case)
}
