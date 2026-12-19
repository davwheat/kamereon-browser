package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes

enum class StateKind { Empty, Unsupported, Failed }

/**
 * What to show in place of content that isn't there: nothing yet, not on this car, or a failed call.
 * [title] says what happened; [body] says what the owner can do. For [StateKind.Failed], pass the endpoint and
 * status as [technicalDetail]: on these APIs, that's the main diagnostic.
 */
@Composable
fun StateMessage(
    kind: StateKind,
    icon: Painter,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    technicalDetail: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val polygon: RoundedPolygon
    val container = when (kind) {
        StateKind.Empty -> {
            polygon = StateShapes.Empty
            scheme.secondaryContainer
        }
        StateKind.Unsupported -> {
            polygon = StateShapes.Unsupported
            scheme.surfaceContainerHighest
        }
        StateKind.Failed -> {
            polygon = StateShapes.Failed
            scheme.errorContainer
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        ShapeBadge(polygon = polygon, color = container, modifier = Modifier.size(88.dp)) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(Space.sm))
        Text(text = title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (technicalDetail != null) {
            Text(
                text = technicalDetail,
                style = KamereonTheme.type.codeSmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Space.sm))
            ActionButton(text = actionLabel, onClick = onAction, style = ActionStyle.Tonal)
        }
    }
}
