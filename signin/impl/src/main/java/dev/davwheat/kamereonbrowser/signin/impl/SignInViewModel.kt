package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val session: SessionRepository,
) : ViewModel() {

    val email = TextFieldState()
    val password = TextFieldState()

    private val activity = MutableStateFlow(SignInActivity.Idle)
    private val error = MutableStateFlow<SignInError?>(null)
    private val fieldsFilled = snapshotFlow { email.text.isNotBlank() && password.text.isNotBlank() }

    val state: StateFlow<SignInUiState> =
        combine(fieldsFilled, activity, error) { filled, activity, error ->
            SignInUiState(fieldsFilled = filled, activity = activity, error = error)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SignInUiState())

    init {
        viewModelScope.launch {
            snapshotFlow { email.text.toString() to password.text.toString() }
                .drop(1)
                .collect { error.value = null }
        }
    }

    fun signIn() {
        val address = email.text.toString().trim()
        val secret = password.text.toString()
        if (activity.value != SignInActivity.Idle || address.isEmpty() || secret.isBlank()) return

        activity.value = SignInActivity.SigningIn
        error.value = null
        viewModelScope.launch {
            val result = attempt(demo = false) { session.signInNissan(address, secret) } ?: return@launch
            when (result) {
                SignInResult.Success -> expectSession(demo = false)
                SignInResult.WrongCredentials -> fail(SignInError.WrongCredentials)
                is SignInResult.Failed -> fail(SignInError.Failed(result.error))
            }
        }
    }

    fun startDemo() {
        if (activity.value != SignInActivity.Idle) return

        activity.value = SignInActivity.StartingDemo
        error.value = null
        viewModelScope.launch {
            attempt(demo = true) { session.startDemo() } ?: return@launch
            expectSession(demo = true)
        }
    }

    private suspend fun <T : Any> attempt(demo: Boolean, call: suspend () -> T): T? = try {
        call()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        fail(SignInError.Stuck(demo = demo, detail = failure.message))
        null
    }

    // On success the activity stays busy, because the shell replaces this screen once the session changes.
    // If the session didn't change, nothing would ever clear it.
    private fun expectSession(demo: Boolean) {
        if (session.session.value !is SessionState.SignedIn) fail(SignInError.Stuck(demo = demo, detail = null))
    }

    private fun fail(reason: SignInError) {
        error.value = reason
        activity.value = SignInActivity.Idle
    }
}
