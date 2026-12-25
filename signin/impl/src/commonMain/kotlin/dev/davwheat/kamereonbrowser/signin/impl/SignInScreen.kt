package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.IconButton
import androidx.compose.runtime.rememberUpdatedState
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_add_title
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_back
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_maker_signed_in
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_maker_signed_in_description
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_replaces
import dev.davwheat.kamereonbrowser.ui.resources.sym_arrow_back
import dev.davwheat.kamereonbrowser.ui.resources.sym_check_circle_fill1
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.signin.impl.resources.Res
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_action
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_change_maker
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_choose_maker
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code_action
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code_cancel
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code_sent
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code_sent_to
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code_title
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_intro
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_maker_description
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionSize
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.ShrinkToFit
import dev.davwheat.kamereonbrowser.ui.resources.sym_chevron_right
import dev.davwheat.kamereonbrowser.ui.resources.sym_swap_horiz
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val MaxContentWidth = 480.dp
private val MakerTileHeight = 120.dp

/** What the sign-in screen can do, grouped so that previews and the route pass one value. */
internal data class SignInActions(
    val onChooseMaker: (Brand) -> Unit = {},
    val onChangeMaker: () -> Unit = {},
    val onSignIn: () -> Unit = {},
    val onSubmitCode: () -> Unit = {},
    val onCancelCode: () -> Unit = {},
    val onStartDemo: () -> Unit = {},
    val onBack: () -> Unit = {},
)

@Composable
internal fun SignInRoute(viewModel: SignInViewModel = metroViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SignInScreen(
        state = state,
        email = viewModel.email,
        password = viewModel.password,
        code = viewModel.code,
        actions = SignInActions(
            onChooseMaker = viewModel::chooseMaker,
            onChangeMaker = viewModel::changeMaker,
            onSignIn = viewModel::signIn,
            onSubmitCode = viewModel::submitCode,
            onCancelCode = viewModel::cancelCode,
            onStartDemo = viewModel::startDemo,
        ),
    )
}

@Composable
internal fun AddAccountRoute(
    brand: Brand?,
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    viewModel: SignInViewModel = metroViewModel(),
) {
    LaunchedEffect(viewModel) { viewModel.preselect(brand) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signedIn by rememberUpdatedState(onSignedIn)
    LaunchedEffect(state.finished) { if (state.finished) signedIn() }
    SignInScreen(
        state = state,
        email = viewModel.email,
        password = viewModel.password,
        code = viewModel.code,
        mode = SignInMode.AddAccount,
        actions = SignInActions(
            onChooseMaker = viewModel::chooseMaker,
            onChangeMaker = viewModel::changeMaker,
            onSignIn = viewModel::signIn,
            onSubmitCode = viewModel::submitCode,
            onCancelCode = viewModel::cancelCode,
            onBack = onBack,
        ),
    )
}

@Composable
internal fun SignInScreen(
    state: SignInUiState,
    email: TextFieldState,
    password: TextFieldState,
    code: TextFieldState,
    actions: SignInActions,
    modifier: Modifier = Modifier,
    mode: SignInMode = SignInMode.Welcome,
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
                if (mode == SignInMode.AddAccount) {
                    IconButton(onClick = actions.onBack, modifier = Modifier.offset(x = -Space.md)) {
                        Icon(
                            painter = painterResource(UiRes.drawable.sym_arrow_back),
                            contentDescription = stringResource(Res.string.signin_back),
                        )
                    }
                }
                SignInHero(
                    activity = state.activity,
                    failed = state.error != null,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = state.stage,
                    contentKey = { it::class },
                    transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                    label = "signInStage",
                ) { stage ->
                    Column {
                        when (stage) {
                            SignInStage.ChooseMaker -> MakerPicker(
                                makers = state.makers,
                                signedIn = state.signedIn,
                                enabled = !state.busy,
                                onChoose = actions.onChooseMaker,
                                modifier = Modifier.padding(top = Space.xl),
                            )
                            is SignInStage.Credentials -> CredentialsStage(
                                brand = stage.brand,
                                canChangeMaker = state.makers.size > 1,
                                replaces = stage.brand in state.signedIn,
                                state = state,
                                email = email,
                                password = password,
                                actions = actions,
                            )
                            is SignInStage.Code -> CodeStage(stage, state, code, actions)
                        }
                    }
                }
                if (mode == SignInMode.Welcome && state.stage !is SignInStage.Code) {
                    DemoSection(
                        busy = state.activity == SignInActivity.StartingDemo,
                        enabled = !state.busy || state.activity == SignInActivity.StartingDemo,
                        onStartDemo = actions.onStartDemo,
                        modifier = Modifier.padding(top = Space.xxxl),
                    )
                }
            }
        }
    }
}

@Composable
private fun MakerPicker(
    makers: List<Brand>,
    signedIn: List<Brand>,
    enabled: Boolean,
    onChoose: (Brand) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = stringResource(if (signedIn.isEmpty()) Res.string.signin_choose_maker else Res.string.signin_add_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Column(
            modifier = Modifier.padding(top = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            // With an odd number of makers, the last tile takes the whole row instead of leaving a gap beside it.
            makers.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    row.forEach { brand ->
                        MakerTile(
                            brand = brand,
                            signedIn = brand in signedIn,
                            enabled = enabled,
                            onClick = { onChoose(brand) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MakerTile(brand: Brand, signedIn: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = if (signedIn) {
        stringResource(Res.string.signin_maker_signed_in_description, brand.maker)
    } else {
        stringResource(Res.string.signin_maker_description, brand.maker, brand.account.orEmpty())
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .heightIn(min = MakerTileHeight)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(Space.lg),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ShrinkToFit {
                Text(
                    text = brand.maker,
                    style = MaterialTheme.typography.displaySmall,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Space.md),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (signedIn) stringResource(Res.string.signin_maker_signed_in) else brand.account.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(if (signedIn) UiRes.drawable.sym_check_circle_fill1 else UiRes.drawable.sym_chevron_right),
                    contentDescription = null,
                    tint = if (signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CredentialsStage(
    brand: Brand,
    canChangeMaker: Boolean,
    replaces: Boolean,
    state: SignInUiState,
    email: TextFieldState,
    password: TextFieldState,
    actions: SignInActions,
) {
    Column(modifier = Modifier.padding(top = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = brand.maker,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        brand.account?.let { account ->
            Text(
                text = stringResource(Res.string.signin_intro, account),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (replaces) {
            Text(
                text = stringResource(Res.string.signin_replaces),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (canChangeMaker) {
            TextButton(
                onClick = actions.onChangeMaker,
                enabled = !state.busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    painter = painterResource(UiRes.drawable.sym_swap_horiz),
                    contentDescription = null,
                    modifier = Modifier.padding(end = Space.sm),
                )
                Text(stringResource(Res.string.signin_change_maker))
            }
        }
    }
    KeyboardAwareArea(modifier = Modifier.padding(top = Space.lg)) {
        SignInForm(
            email = email,
            password = password,
            enabled = !state.busy,
            wrongCredentials = state.error == SignInError.WrongCredentials,
            onSubmit = { if (state.fieldsFilled) actions.onSignIn() },
        )
        SignInErrorNote(error = state.error, brand = brand)
        ActionButton(
            text = stringResource(Res.string.signin_action),
            onClick = actions.onSignIn,
            size = ActionSize.Medium,
            enabled = state.fieldsFilled && state.activity != SignInActivity.StartingDemo,
            busy = state.activity == SignInActivity.SigningIn,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    brand.signInOperator?.let { Reassurance(operator = it, modifier = Modifier.padding(top = Space.lg)) }
}

@Composable
private fun CodeStage(
    stage: SignInStage.Code,
    state: SignInUiState,
    code: TextFieldState,
    actions: SignInActions,
) {
    val sender = stage.brand.signInOperator ?: stage.brand.maker
    Column(modifier = Modifier.padding(top = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = stringResource(Res.string.signin_code_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stage.sentTo?.let { stringResource(Res.string.signin_code_sent_to, sender, it) }
                ?: stringResource(Res.string.signin_code_sent, sender),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    KeyboardAwareArea(modifier = Modifier.padding(top = Space.groupGap)) {
        CodeField(
            code = code,
            enabled = !state.busy,
            wrongCode = state.error == SignInError.WrongCode,
            onSubmit = { if (state.codeFilled) actions.onSubmitCode() },
        )
        SignInErrorNote(error = state.error, brand = stage.brand)
        ActionButton(
            text = stringResource(Res.string.signin_code_action),
            onClick = actions.onSubmitCode,
            size = ActionSize.Medium,
            enabled = state.codeFilled,
            busy = state.activity == SignInActivity.CheckingCode,
            modifier = Modifier.fillMaxWidth(),
        )
        ActionButton(
            text = stringResource(Res.string.signin_code_cancel),
            onClick = actions.onCancelCode,
            size = ActionSize.Medium,
            style = ActionStyle.Outlined,
            enabled = state.activity != SignInActivity.CheckingCode,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Keeps the fields, the error, and the main button together, so that the keyboard never hides the button. */
@Composable
private fun KeyboardAwareArea(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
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
        content()
    }
}
