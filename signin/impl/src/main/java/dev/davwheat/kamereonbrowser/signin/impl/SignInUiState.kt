package dev.davwheat.kamereonbrowser.signin.impl

import dev.davwheat.kamereonbrowser.data.model.ApiError

enum class SignInActivity { Idle, SigningIn, StartingDemo }

sealed interface SignInError {
    data object WrongCredentials : SignInError

    data class Failed(val error: ApiError) : SignInError

    /** The call threw, or it returned without starting a session. [detail] is the exception's message, if any. */
    data class Stuck(val demo: Boolean, val detail: String?) : SignInError
}

data class SignInUiState(
    val fieldsFilled: Boolean = false,
    val activity: SignInActivity = SignInActivity.Idle,
    val error: SignInError? = null,
) {
    val busy: Boolean get() = activity != SignInActivity.Idle
}
