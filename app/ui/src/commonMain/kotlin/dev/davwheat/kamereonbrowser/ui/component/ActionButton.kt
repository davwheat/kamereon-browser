package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.davwheat.kamereonbrowser.ui.theme.LabelFamily

/** Size is the main signal of priority. One [Large] at most per screen; [Medium] for a section's main action. */
enum class ActionSize { Small, Medium, Large }

enum class ActionStyle { Filled, Tonal, Outlined }

/**
 * A labelled button at one of the expressive sizes, with the matching press morph, padding, icon size, and label style.
 * While [busy], the icon becomes a loading indicator and the button ignores presses.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    size: ActionSize = ActionSize.Small,
    style: ActionStyle = ActionStyle.Filled,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val height: Dp = when (size) {
        ActionSize.Small -> ButtonDefaults.MinHeight
        ActionSize.Medium -> ButtonDefaults.MediumContainerHeight
        ActionSize.Large -> ButtonDefaults.LargeContainerHeight
    }
    val hasLeading = icon != null || busy
    val shapes = ButtonDefaults.shapesFor(height)
    val padding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = hasLeading)
    val sizedModifier = modifier.heightIn(min = height)
    val active = enabled && !busy

    val content: @Composable RowScope.() -> Unit = {
        val iconModifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
        when {
            busy -> LoadingIndicator(modifier = iconModifier, color = LocalContentColor.current)
            icon != null -> Icon(painter = icon, contentDescription = null, modifier = iconModifier)
        }
        if (hasLeading) Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(height)))
        Text(
            text = text,
            style = buttonLabelStyle(height),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    when (style) {
        ActionStyle.Filled -> Button(
            onClick = onClick,
            shapes = shapes,
            modifier = sizedModifier,
            enabled = active,
            contentPadding = padding,
            content = content,
        )
        ActionStyle.Tonal -> FilledTonalButton(
            onClick = onClick,
            shapes = shapes,
            modifier = sizedModifier,
            enabled = active,
            contentPadding = padding,
            content = content,
        )
        ActionStyle.Outlined -> OutlinedButton(
            onClick = onClick,
            shapes = shapes,
            modifier = sizedModifier,
            enabled = active,
            contentPadding = padding,
            content = content,
        )
    }
}

/**
 * The label style for a button of [height]: the size and line height of `ButtonDefaults.textStyleFor`, always in
 * the interface voice. The Material default for large buttons is a headline style, which isn't a button voice.
 */
@Composable
fun buttonLabelStyle(height: Dp): TextStyle = ButtonDefaults.textStyleFor(height).copy(
    fontFamily = LabelFamily,
    fontWeight = if (height >= ButtonDefaults.LargeContainerHeight) FontWeight.Bold else FontWeight.Medium,
)
