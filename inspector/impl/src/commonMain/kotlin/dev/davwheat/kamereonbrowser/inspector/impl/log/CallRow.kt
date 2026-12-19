package dev.davwheat.kamereonbrowser.inspector.impl.log

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.endpointHint
import dev.davwheat.kamereonbrowser.inspector.impl.path
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_duration_ms
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_row_supporting
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_row_supporting_hint
import dev.davwheat.kamereonbrowser.ui.component.groupedListItemColors
import dev.davwheat.kamereonbrowser.ui.format.relativeTimeText
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_chevron_right
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import kotlin.time.Instant
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CallRow(
    call: ApiCall,
    shapes: ListItemShapes,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hint = call.endpointHint()?.let { stringResource(it) }
    val relative = relativeTimeText(call.at, now)
    val duration = stringResource(Res.string.inspector_duration_ms, call.durationMs.toString())
    val supporting = if (hint != null) {
        stringResource(Res.string.inspector_row_supporting_hint, hint, relative, duration)
    } else {
        stringResource(Res.string.inspector_row_supporting, relative, duration)
    }

    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = groupedListItemColors(),
        modifier = modifier,
        leadingContent = { StatusPill(call) },
        supportingContent = { Text(text = supporting, style = MaterialTheme.typography.bodySmall, maxLines = 2) },
        trailingContent = {
            Icon(
                painter = painterResource(UiRes.drawable.sym_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
    ) {
        Text(
            text = "${call.method} ${call.path}",
            style = KamereonTheme.type.code,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}
