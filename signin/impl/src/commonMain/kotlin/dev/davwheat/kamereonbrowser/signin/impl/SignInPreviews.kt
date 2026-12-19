package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme

internal data class SignInPreviewCase(
    val name: String,
    val state: SignInUiState,
    val email: String = "",
    val password: String = "",
    val mode: SignInMode = SignInMode.Welcome,
)

private const val PREVIEW_EMAIL = "owner@example.com"
private const val PREVIEW_PASSWORD = "correct horse"
private val PreviewMakers = listOf(Brand.NISSAN, Brand.RENAULT, Brand.DACIA, Brand.ALPINE, Brand.HYUNDAI)
private val Renault = SignInStage.Credentials(Brand.RENAULT)

private fun previewState(
    stage: SignInStage = Renault,
    fieldsFilled: Boolean = true,
    activity: SignInActivity = SignInActivity.Idle,
    error: SignInError? = null,
) = SignInUiState(makers = PreviewMakers, stage = stage, fieldsFilled = fieldsFilled, activity = activity, error = error)

internal class SignInPreviewCases : PreviewParameterProvider<SignInPreviewCase> {
    override val values = sequenceOf(
        SignInPreviewCase("Choose maker", previewState(stage = SignInStage.ChooseMaker, fieldsFilled = false)),
        SignInPreviewCase("Idle", previewState(fieldsFilled = false)),
        SignInPreviewCase(
            name = "Filled",
            state = previewState(),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Signing in",
            state = previewState(activity = SignInActivity.SigningIn),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Wrong credentials",
            state = previewState(error = SignInError.WrongCredentials),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Failed",
            state = previewState(
                error = SignInError.Failed(
                    ApiError(endpoint = "POST /oauth2/token", status = 500, message = "Internal server error"),
                ),
            ),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Hyundai terms to accept",
            state = previewState(stage = SignInStage.Credentials(Brand.HYUNDAI), error = SignInError.ConsentRequired),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Hyundai app update needed",
            state = previewState(stage = SignInStage.Credentials(Brand.HYUNDAI), error = SignInError.AppUpdateRequired),
            email = PREVIEW_EMAIL,
            password = PREVIEW_PASSWORD,
        ),
        SignInPreviewCase(
            name = "Code",
            state = previewState(stage = SignInStage.Code(Brand.RENAULT, "o****@e******.com")),
        ),
        SignInPreviewCase(
            name = "Add another maker",
            state = previewState(stage = SignInStage.ChooseMaker, fieldsFilled = false).copy(signedIn = listOf(Brand.NISSAN, Brand.HYUNDAI)),
            mode = SignInMode.AddAccount,
        ),
        SignInPreviewCase(
            name = "Add a maker that's signed in",
            state = previewState(stage = SignInStage.Credentials(Brand.NISSAN), fieldsFilled = false).copy(signedIn = listOf(Brand.NISSAN)),
            mode = SignInMode.AddAccount,
        ),
        SignInPreviewCase(
            name = "Wrong code",
            state = previewState(stage = SignInStage.Code(Brand.RENAULT, null), error = SignInError.WrongCode).copy(codeFilled = true),
        ),
    )

    override fun getDisplayName(index: Int): String = values.elementAt(index).name
}

@Composable
private fun SignInPreview(case: SignInPreviewCase, darkTheme: Boolean) {
    val email = remember { TextFieldState(case.email) }
    val password = remember { TextFieldState(case.password) }
    KamereonTheme(darkTheme = darkTheme) {
        SignInScreen(
            state = case.state,
            email = email,
            password = password,
            code = remember { TextFieldState() },
            actions = SignInActions(),
            mode = case.mode,
        )
    }
}

@Preview(name = "Light", heightDp = 1000)
@Composable
private fun SignInLightPreview(@PreviewParameter(SignInPreviewCases::class) case: SignInPreviewCase) {
    SignInPreview(case, darkTheme = false)
}

@Preview(name = "Dark", heightDp = 1000)
@Composable
private fun SignInDarkPreview(@PreviewParameter(SignInPreviewCases::class) case: SignInPreviewCase) {
    SignInPreview(case, darkTheme = true)
}
