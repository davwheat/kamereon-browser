package dev.davwheat.kamereonbrowser.signin.impl

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.Brand

enum class SignInActivity { Idle, SigningIn, CheckingCode, StartingDemo }

sealed interface SignInError {
    data object WrongCredentials : SignInError

    data object AccountLocked : SignInError

    data class NoAccountForBrand(val brand: Brand) : SignInError

    data object WrongCode : SignInError

    data object CodeAttemptsExceeded : SignInError

    /** The account has terms to accept in the maker's own app before it can sign in here. */
    data object ConsentRequired : SignInError

    /** The maker changed its sign-in, and only an app update can fix it. */
    data object AppUpdateRequired : SignInError

    data class Failed(val error: ApiError) : SignInError

    /** The call threw, or it returned without starting a session. [detail] is the exception's message, if any. */
    data class Stuck(val demo: Boolean, val detail: String?) : SignInError
}

/** Where the owner is in sign-in: choosing a maker, typing their email and password, or typing an emailed code. */
sealed interface SignInStage {
    data object ChooseMaker : SignInStage

    data class Credentials(val brand: Brand) : SignInStage

    /** [sentTo] is the masked address that the maker sent the code to, when it says. */
    data class Code(val brand: Brand, val sentTo: String?) : SignInStage
}

/** [Welcome] is the first sign-in, with the demo. [AddAccount] signs in to one more maker from inside the app. */
enum class SignInMode { Welcome, AddAccount }

data class SignInUiState(
    val makers: List<Brand> = emptyList(),
    /** The makers that already have an account signed in. Choosing one again replaces its account. */
    val signedIn: List<Brand> = emptyList(),
    /** The sign-in succeeded and the new account is in the session. */
    val finished: Boolean = false,
    val stage: SignInStage = SignInStage.ChooseMaker,
    val fieldsFilled: Boolean = false,
    val codeFilled: Boolean = false,
    val activity: SignInActivity = SignInActivity.Idle,
    val error: SignInError? = null,
) {
    val busy: Boolean get() = activity != SignInActivity.Idle
}
