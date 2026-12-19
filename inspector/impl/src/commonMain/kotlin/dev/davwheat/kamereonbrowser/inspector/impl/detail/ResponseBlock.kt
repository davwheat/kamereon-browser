package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_no_body
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private const val MAX_CONTENT_PX = 250_000

@Composable
internal fun rememberResponseLines(body: String?): List<AnnotatedString> {
    val scheme = MaterialTheme.colorScheme
    val palette = remember(scheme) {
        JsonPalette(
            key = scheme.onSurfaceVariant,
            string = scheme.tertiary,
            literal = scheme.primary,
            punctuation = scheme.outline,
        )
    }
    val rawLines = remember(body) { body?.lines().orEmpty() }
    val plain = remember(rawLines) { rawLines.map(::AnnotatedString) }
    val tinted by produceState(initialValue = plain, body, palette) {
        value = if (body != null && looksLikeJson(body)) {
            withContext(Dispatchers.Default) { rawLines.map { highlightJsonLine(it, palette) } }
        } else {
            plain
        }
    }
    return tinted
}

@Composable
internal fun rememberLineWidth(lines: List<AnnotatedString>): Dp {
    val measurer = rememberTextMeasurer()
    val style = KamereonTheme.type.code
    val density = LocalDensity.current
    val glyphWidthPx = remember(style) { measurer.measure("0", style).size.width }
    val longest = remember(lines) { lines.maxOfOrNull { it.length } ?: 0 }
    val contentPx = (glyphWidthPx * longest).coerceAtMost(MAX_CONTENT_PX)
    return with(density) { contentPx.toDp() }
}

/**
 * The response as one continuous block, one lazy item per line. The list that holds it must not space its items,
 * or the block splits into stripes. Every line shares [scrollState], so the block scrolls sideways as a whole.
 */
internal fun LazyListScope.responseBlock(
    lines: List<AnnotatedString>,
    lineWidth: Dp,
    scrollState: ScrollState,
) {
    items(count = lines.size, key = { it }) { index ->
        val large = MaterialTheme.shapes.large
        val square = CornerSize(0.dp)
        val first = index == 0
        val last = index == lines.lastIndex
        val shape = large.copy(
            topStart = if (first) large.topStart else square,
            topEnd = if (first) large.topEnd else square,
            bottomStart = if (last) large.bottomStart else square,
            bottomEnd = if (last) large.bottomEnd else square,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
                .padding(top = if (first) Space.lg else 0.dp, bottom = if (last) Space.lg else 0.dp)
                // Each line would otherwise stretch on its own at the end of the scroll, apart from its neighbours.
                .horizontalScroll(scrollState, overscrollEffect = null),
        ) {
            Text(
                text = lines[index],
                style = KamereonTheme.type.code,
                color = MaterialTheme.colorScheme.onSurface,
                softWrap = false,
                modifier = Modifier.width(lineWidth + Space.lg * 2).padding(horizontal = Space.lg),
            )
        }
    }
}

internal fun LazyListScope.emptyResponse() {
    item(key = "no-body") {
        Text(
            text = stringResource(Res.string.inspector_no_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
                .padding(Space.lg),
        )
    }
}
