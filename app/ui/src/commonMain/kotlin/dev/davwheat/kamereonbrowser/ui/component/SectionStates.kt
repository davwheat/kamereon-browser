package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.ui.resources.Res
import dev.davwheat.kamereonbrowser.ui.resources.sym_block
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.resources.sym_refresh
import dev.davwheat.kamereonbrowser.ui.resources.ui_check_again
import dev.davwheat.kamereonbrowser.ui.resources.ui_try_again
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space

/**
 * A loading indicator where content will appear. [description] is what TalkBack reads, for example
 * "Loading the battery reading".
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionLoading(
    description: String,
    modifier: Modifier = Modifier,
    indicatorSize: Dp = Dp.Unspecified,
    contentPadding: PaddingValues = PaddingValues(Space.xl),
    alignment: Alignment = Alignment.Center,
) {
    Box(modifier = modifier.fillMaxWidth().padding(contentPadding), contentAlignment = alignment) {
        LoadingIndicator(
            modifier = Modifier
                .then(if (indicatorSize != Dp.Unspecified) Modifier.size(indicatorSize) else Modifier)
                .semantics { contentDescription = description },
        )
    }
}

/**
 * A failed refresh: a `Problem` chip with [label], an optional [message], and what the server said.
 * With [onRetry], a **Try again** button follows.
 */
@Composable
fun ProblemNote(
    label: String,
    error: ApiError,
    modifier: Modifier = Modifier,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
) {
    val textAlign = if (horizontalAlignment == Alignment.CenterHorizontally) TextAlign.Center else TextAlign.Start
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        StatusChip(text = label, icon = painterResource(Res.drawable.sym_error), tone = Tone.Problem)
        if (message != null) {
            Text(text = message, style = MaterialTheme.typography.bodyMedium, textAlign = textAlign)
        }
        Text(
            text = failureDetail(error),
            style = KamereonTheme.type.codeSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
        )
        if (onRetry != null) {
            ActionButton(
                text = stringResource(Res.string.ui_try_again),
                onClick = onRetry,
                icon = painterResource(Res.drawable.sym_refresh),
                style = ActionStyle.Tonal,
            )
        }
    }
}

/** A section that this car doesn't offer, collapsed into one quiet tile with a way to ask again. */
@Composable
fun UnsupportedTile(
    title: String,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Icon(
                painter = painterResource(Res.drawable.sym_block),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (body != null) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ActionButton(
                    text = stringResource(Res.string.ui_check_again),
                    onClick = onCheckAgain,
                    style = ActionStyle.Outlined,
                    modifier = Modifier.padding(top = Space.sm),
                )
            }
        }
    }
}
