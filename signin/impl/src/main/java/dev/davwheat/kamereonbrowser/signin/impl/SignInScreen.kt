package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionSize
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlinx.coroutines.flow.collectLatest

private val MaxContentWidth = 480.dp

@Composable
internal fun SignInRoute(viewModel: SignInViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SignInScreen(
        state = state,
        email = viewModel.email,
        password = viewModel.password,
        onSignIn = viewModel::signIn,
        onStartDemo = viewModel::startDemo,
    )
}

@Composable
internal fun SignInScreen(
    state: SignInUiState,
    email: TextFieldState,
    password: TextFieldState,
    onSignIn: () -> Unit,
    onStartDemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screenEdge, vertical = Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth(),
            ) {
                SignInHero(
                    activity = state.activity,
                    failed = state.error != null,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Welcome(modifier = Modifier.padding(top = Space.xl))
                SignInActionArea(
                    state = state,
                    email = email,
                    password = password,
                    onSignIn = onSignIn,
                    modifier = Modifier.padding(top = Space.groupGap),
                )
                Reassurance(modifier = Modifier.padding(top = Space.lg))
                DemoSection(
                    busy = state.activity == SignInActivity.StartingDemo,
                    enabled = state.activity != SignInActivity.SigningIn,
                    onStartDemo = onStartDemo,
                    modifier = Modifier.padding(top = Space.xxxl),
                )
            }
        }
    }
}

@Composable
private fun Welcome(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = stringResource(R.string.signin_welcome),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.signin_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The form, its error, and the Sign in button, kept together so that the keyboard never hides the button
 * while the owner types.
 */
@Composable
private fun SignInActionArea(
    state: SignInUiState,
    email: TextFieldState,
    password: TextFieldState,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current

    LaunchedEffect(focused) {
        if (focused) {
            snapshotFlow { ime.getBottom(density) }.collectLatest { requester.bringIntoView() }
        }
    }

    Column(
        modifier = modifier
            .bringIntoViewRequester(requester)
            .onFocusChanged { focused = it.hasFocus },
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        SignInForm(
            email = email,
            password = password,
            enabled = !state.busy,
            wrongCredentials = state.error == SignInError.WrongCredentials,
            onSubmit = { if (state.fieldsFilled) onSignIn() },
        )
        SignInErrorNote(error = state.error)
        ActionButton(
            text = stringResource(R.string.signin_action),
            onClick = onSignIn,
            size = ActionSize.Medium,
            enabled = state.fieldsFilled && state.activity != SignInActivity.StartingDemo,
            busy = state.activity == SignInActivity.SigningIn,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
