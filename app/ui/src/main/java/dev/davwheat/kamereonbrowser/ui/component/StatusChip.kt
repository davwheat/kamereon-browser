package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.ui.theme.Space

/** How loudly a status speaks. One [Active] or [Accent] per group; the rest stay [Neutral]. */
enum class Tone { Neutral, Active, Accent, Problem }

/** A short, non-interactive statement about state: "Plugged in", "Charging", "No signal". Always has text. */
@Composable
fun StatusChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    tone: Tone = Tone.Neutral,
) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        Tone.Neutral -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        Tone.Active -> scheme.primary to scheme.onPrimary
        Tone.Accent -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        Tone.Problem -> scheme.errorContainer to scheme.onErrorContainer
    }
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val containerColor by animateColorAsState(container, effects, label = "chipContainer")
    val contentColor by animateColorAsState(content, effects, label = "chipContent")

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.full,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Space.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(painter = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
