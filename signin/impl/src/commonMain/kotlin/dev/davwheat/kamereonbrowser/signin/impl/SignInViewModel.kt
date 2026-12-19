package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.davwheat.kamereonbrowser.data.model.SignInResult
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class SignInViewModel(
    private val session: SessionRepository,
) : ViewModel() {

    val email = TextFieldState()
    val password = TextFieldState()
    val code = TextFieldState()

    private val makers = session.signInBrands
    private val stage = MutableStateFlow<SignInStage>(makers.singleOrNull()?.let(SignInStage::Credentials) ?: SignInStage.ChooseMaker)
    private val activity = MutableStateFlow(SignInActivity.Idle)
    private val error = MutableStateFlow<SignInError?>(null)
    private val fieldsFilled = snapshotFlow { email.text.isNotBlank() && password.text.isNotBlank() }
    private val codeFilled = snapshotFlow { code.text.isNotBlank() }

    val state: StateFlow<SignInUiState> =
        combine(combine(fieldsFilled, codeFilled, ::Pair), stage, activity, error) { (filled, codeFilled), stage, activity, error ->
            SignInUiState(
                makers = makers,
                stage = stage,
                fieldsFilled = filled,
                codeFilled = codeFilled,
                activity = activity,
                error = error,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SignInUiState(makers = makers, stage = stage.value))

    init {
        viewModelScope.launch {
            snapshotFlow { Triple(email.text.toString(), password.text.toString(), code.text.toString()) }
                .drop(1)
                .collect { error.value = null }
        }
    }

    fun chooseMaker(brand: Brand) {
        if (activity.value != SignInActivity.Idle || brand !in makers) return
        error.value = null
        stage.value = SignInStage.Credentials(brand)
    }

    fun changeMaker() {
        if (activity.value != SignInActivity.Idle) return
        error.value = null
        stage.value = SignInStage.ChooseMaker
    }

    fun signIn() {
        val brand = (stage.value as? SignInStage.Credentials)?.brand ?: return
        val address = email.text.toString().trim()
        val secret = password.text.toString()
        if (activity.value != SignInActivity.Idle || address.isEmpty() || secret.isBlank()) return

        activity.value = SignInActivity.SigningIn
        error.value = null
        viewModelScope.launch {
            val result = attempt(demo = false) { session.signIn(brand, address, secret) } ?: return@launch
            handle(brand, result)
        }
    }

    fun submitCode() {
        val current = stage.value as? SignInStage.Code ?: return
        val typed = code.text.toString().filterNot(Char::isWhitespace)
        if (activity.value != SignInActivity.Idle || typed.isEmpty()) return

        activity.value = SignInActivity.CheckingCode
        error.value = null
        viewModelScope.launch {
            val result = attempt(demo = false) { session.submitCode(typed) } ?: return@launch
            handle(current.brand, result)
        }
    }

    fun cancelCode() {
        val current = stage.value as? SignInStage.Code ?: return
        if (activity.value == SignInActivity.CheckingCode) return
        viewModelScope.launch { session.cancelSignIn() }
        code.clearText()
        error.value = null
        activity.value = SignInActivity.Idle
        stage.value = SignInStage.Credentials(current.brand)
    }

    private fun handle(brand: Brand, result: SignInResult) {
        when (result) {
            SignInResult.Success -> expectSession(demo = false)
            is SignInResult.CodeRequired -> {
                code.clearText()
                stage.value = SignInStage.Code(brand, result.sentTo)
                activity.value = SignInActivity.Idle
            }
            SignInResult.WrongCode -> fail(SignInError.WrongCode)
            SignInResult.CodeAttemptsExceeded -> backToCredentials(brand, SignInError.CodeAttemptsExceeded)
            SignInResult.WrongCredentials -> backToCredentials(brand, SignInError.WrongCredentials)
            SignInResult.AccountLocked -> backToCredentials(brand, SignInError.AccountLocked)
            is SignInResult.NoAccountForBrand -> backToCredentials(brand, SignInError.NoAccountForBrand(result.brand))
            SignInResult.ConsentRequired -> backToCredentials(brand, SignInError.ConsentRequired)
            SignInResult.AppUpdateRequired -> backToCredentials(brand, SignInError.AppUpdateRequired)
            is SignInResult.Failed -> backToCredentials(brand, SignInError.Failed(result.error))
        }
    }

    private fun backToCredentials(brand: Brand, reason: SignInError) {
        code.clearText()
        stage.value = SignInStage.Credentials(brand)
        fail(reason)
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
