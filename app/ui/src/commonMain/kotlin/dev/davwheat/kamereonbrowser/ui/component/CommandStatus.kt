package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.ui.resources.Res
import dev.davwheat.kamereonbrowser.ui.resources.sym_close
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.resources.sym_info
import dev.davwheat.kamereonbrowser.ui.resources.ui_command_failed
import dev.davwheat.kamereonbrowser.ui.resources.ui_command_unconfirmed
import dev.davwheat.kamereonbrowser.ui.resources.ui_command_waiting
import dev.davwheat.kamereonbrowser.ui.resources.ui_dismiss
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space

/**
 * The inline part of a command's progress, under the button that sent it: the wait line while the car answers,
 * or a note when the car didn't confirm or the call failed. [CommandProgress.Sending] shows nothing, because the
 * button is busy, and [CommandProgress.Confirmed] belongs in a snackbar. With [onDismiss], a note has a close button.
 */
@Composable
fun CommandStatus(
    progress: CommandProgress?,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    FailureHaptic(progress)
    AnimatedContent(
        targetState = progress?.takeUnless { it is CommandProgress.Sending || it is CommandProgress.Confirmed },
        contentKey = { it?.let { shown -> shown::class } },
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        label = "commandStatus",
    ) { shown ->
        when (shown) {
            is CommandProgress.WaitingForCar -> WaitingForCar()
            CommandProgress.Unconfirmed -> CommandNote(
                icon = painterResource(Res.drawable.sym_info),
                text = stringResource(Res.string.ui_command_unconfirmed),
                problem = false,
                detail = null,
                onDismiss = onDismiss,
            )
            is CommandProgress.Failed -> CommandNote(
                icon = painterResource(Res.drawable.sym_error),
                text = stringResource(Res.string.ui_command_failed),
                problem = true,
                detail = failureDetail(shown.error),
                onDismiss = onDismiss,
            )
            CommandProgress.Sending, CommandProgress.Confirmed, null -> Unit
        }
    }
}

@Composable
private fun WaitingForCar() {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = stringResource(Res.string.ui_command_waiting),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearWavyProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.tertiary,
            amplitude = if (KamereonTheme.reducedMotion) 0f else 1f,
        )
    }
}

@Composable
private fun CommandNote(
    icon: Painter,
    text: String,
    problem: Boolean,
    detail: String?,
    onDismiss: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (problem) scheme.errorContainer else scheme.surfaceContainerHighest,
        contentColor = if (problem) scheme.onErrorContainer else scheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(
                start = Space.lg,
                end = if (onDismiss == null) Space.lg else Space.xs,
                top = Space.xs,
                bottom = Space.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Column(
                modifier = Modifier.weight(1f).padding(vertical = Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Text(text = text, style = MaterialTheme.typography.bodyMedium)
                if (detail != null) Text(text = detail, style = KamereonTheme.type.codeSmall)
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                    Icon(
                        painter = painterResource(Res.drawable.sym_close),
                        contentDescription = stringResource(Res.string.ui_dismiss),
                    )
                }
            }
        }
    }
}

/** Marks the moment a command fails. A failure that was already showing when the screen opened stays silent. */
@Composable
private fun FailureHaptic(progress: CommandProgress?) {
    val haptics = LocalAppHaptics.current
    var wasInFlight by remember { mutableStateOf(false) }
    LaunchedEffect(progress) {
        if (progress is CommandProgress.Failed && wasInFlight) haptics.reject()
        wasInFlight = progress is CommandProgress.Sending || progress is CommandProgress.WaitingForCar
    }
}
