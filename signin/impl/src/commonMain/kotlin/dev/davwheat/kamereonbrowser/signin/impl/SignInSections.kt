package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.signin.impl.resources.Res
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_account_locked
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_checking_code
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_code_attempts_exceeded
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_consent_required
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_update_required
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_no_account
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_wrong_code
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_demo_action
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_demo_failed
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_demo_intro
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_email
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_failed
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_hide_password
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_opening_demo
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_password
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_reassurance
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_show_password
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_signing_in
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_stuck
import dev.davwheat.kamereonbrowser.signin.impl.resources.signin_wrong_credentials
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_electric_car
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.resources.sym_key
import dev.davwheat.kamereonbrowser.ui.resources.sym_lock
import dev.davwheat.kamereonbrowser.ui.resources.sym_mail
import dev.davwheat.kamereonbrowser.ui.resources.sym_science
import dev.davwheat.kamereonbrowser.ui.resources.sym_visibility
import dev.davwheat.kamereonbrowser.ui.resources.sym_visibility_off
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val HeroSize = 180.dp
private val HeroIconSize = 88.dp
private val NoteIconSize = 20.dp
private val CaptionIconSize = 16.dp

@Composable
internal fun SignInHero(
    activity: SignInActivity,
    failed: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val polygon = when {
        failed -> StateShapes.Failed
        activity == SignInActivity.StartingDemo -> StateShapes.Demo
        else -> StateShapes.Welcome
    }
    val color = when {
        failed -> colors.errorContainer
        activity != SignInActivity.Idle -> colors.tertiaryContainer
        else -> colors.primaryContainer
    }
    val busyDescription = when (activity) {
        SignInActivity.Idle -> null
        SignInActivity.SigningIn -> stringResource(Res.string.signin_signing_in)
        SignInActivity.CheckingCode -> stringResource(Res.string.signin_checking_code)
        SignInActivity.StartingDemo -> stringResource(Res.string.signin_opening_demo)
    }
    val entrance = rememberEntranceScale()

    ShapeBadge(
        polygon = polygon,
        color = color,
        spinning = activity != SignInActivity.Idle,
        modifier = modifier
            .size(HeroSize)
            .graphicsLayer {
                scaleX = entrance.value
                scaleY = entrance.value
            }
            .clearAndSetSemantics {
                if (busyDescription != null) {
                    contentDescription = busyDescription
                    liveRegion = LiveRegionMode.Polite
                }
            },
    ) {
        Icon(
            painter = painterResource(UiRes.drawable.sym_electric_car),
            contentDescription = null,
            modifier = Modifier.size(HeroIconSize),
        )
    }
}

@Composable
private fun rememberEntranceScale(): Animatable<Float, *> {
    val skip = KamereonTheme.reducedMotion || LocalInspectionMode.current
    var entered by rememberSaveable { mutableStateOf(false) }
    val scale = remember { Animatable(if (entered || skip) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        entered = true
        scale.animateTo(1f, spec)
    }
    return scale
}

@Composable
internal fun SignInForm(
    email: TextFieldState,
    password: TextFieldState,
    enabled: Boolean,
    wrongCredentials: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            OutlinedTextField(
                state = email,
                enabled = enabled,
                isError = wrongCredentials,
                label = { Text(stringResource(Res.string.signin_email)) },
                leadingIcon = { Icon(painterResource(UiRes.drawable.sym_mail), contentDescription = null) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                    platformImeOptions = UsernameImeOptions,
                ),
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.Username + ContentType.EmailAddress },
            )
            OutlinedSecureTextField(
                state = password,
                enabled = enabled,
                isError = wrongCredentials,
                label = { Text(stringResource(Res.string.signin_password)) },
                leadingIcon = { Icon(painterResource(UiRes.drawable.sym_key), contentDescription = null) },
                trailingIcon = {
                    PasswordVisibilityToggle(
                        visible = passwordVisible,
                        onToggle = { passwordVisible = !passwordVisible },
                    )
                },
                textObfuscationMode = if (passwordVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    platformImeOptions = PasswordImeOptions,
                ),
                onKeyboardAction = { hideKeyboard ->
                    hideKeyboard()
                    onSubmit()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.Password },
            )
        }
    }
}

@Composable
private fun PasswordVisibilityToggle(visible: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, shapes = IconButtonDefaults.shapes()) {
        Icon(
            painter = painterResource(
                if (visible) UiRes.drawable.sym_visibility_off else UiRes.drawable.sym_visibility,
            ),
            contentDescription = stringResource(
                if (visible) Res.string.signin_hide_password else Res.string.signin_show_password,
            ),
        )
    }
}

@Composable
internal fun CodeField(
    code: TextFieldState,
    enabled: Boolean,
    wrongCode: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        state = code,
        enabled = enabled,
        isError = wrongCode,
        label = { Text(stringResource(Res.string.signin_code)) },
        leadingIcon = { Icon(painterResource(UiRes.drawable.sym_mail), contentDescription = null) },
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
        ),
        onKeyboardAction = { hideKeyboard ->
            hideKeyboard()
            onSubmit()
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = KamereonTheme.type.numeralSmall,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentType = ContentType.SmsOtpCode },
    )
}

@Composable
internal fun SignInErrorNote(error: SignInError?, brand: Brand?, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(error) }
    if (error != null) shown = error
    val motion = MaterialTheme.motionScheme

    Box(modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        AnimatedVisibility(
            visible = error != null,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.defaultEffectsSpec()),
        ) {
            shown?.let { ErrorNote(it, brand) }
        }
    }
}

@Composable
private fun ErrorNote(error: SignInError, brand: Brand?) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier.padding(Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Icon(
                painter = painterResource(UiRes.drawable.sym_error),
                contentDescription = null,
                modifier = Modifier.size(NoteIconSize),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                when (error) {
                    SignInError.WrongCredentials -> Text(
                        text = stringResource(Res.string.signin_wrong_credentials, brand?.account.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SignInError.AccountLocked -> Text(
                        text = stringResource(Res.string.signin_account_locked),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is SignInError.NoAccountForBrand -> Text(
                        text = stringResource(Res.string.signin_no_account, error.brand.account ?: error.brand.maker),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SignInError.WrongCode -> Text(
                        text = stringResource(Res.string.signin_wrong_code),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SignInError.CodeAttemptsExceeded -> Text(
                        text = stringResource(Res.string.signin_code_attempts_exceeded),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SignInError.ConsentRequired -> Text(
                        text = stringResource(Res.string.signin_consent_required, brand?.account ?: brand?.maker.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SignInError.AppUpdateRequired -> Text(
                        text = stringResource(Res.string.signin_update_required, brand?.maker.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is SignInError.Failed -> {
                        Text(
                            text = stringResource(Res.string.signin_failed),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(text = failureDetail(error.error), style = KamereonTheme.type.codeSmall)
                        Text(
                            text = error.error.message,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    is SignInError.Stuck -> {
                        Text(
                            text = stringResource(if (error.demo) Res.string.signin_demo_failed else Res.string.signin_stuck),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        error.detail?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Reassurance(operator: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(
            painter = painterResource(UiRes.drawable.sym_lock),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = Space.hairline)
                .size(CaptionIconSize),
        )
        Text(
            text = stringResource(Res.string.signin_reassurance, operator),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun DemoSection(
    busy: Boolean,
    enabled: Boolean,
    onStartDemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(
            text = stringResource(Res.string.signin_demo_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ActionButton(
            text = stringResource(Res.string.signin_demo_action),
            onClick = onStartDemo,
            icon = painterResource(UiRes.drawable.sym_science),
            style = ActionStyle.Tonal,
            enabled = enabled,
            busy = busy,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}
