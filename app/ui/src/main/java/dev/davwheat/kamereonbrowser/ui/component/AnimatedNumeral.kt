package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset

const val NO_READING = "–"

/**
 * A number whose digits roll to their new value: up when the value rises, down when it falls.
 * Shows [NO_READING] when [value] is null.
 */
@Composable
fun AnimatedNumeral(
    value: Int?,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    AnimatedNumeral(text = value?.toString() ?: NO_READING, style = style, modifier = modifier, color = color)
}

/** A formatted reading, such as "12,480", whose characters roll to their new value. */
@Composable
fun AnimatedNumeral(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    Layout(
        modifier = modifier.clearAndSetSemantics { contentDescription = text },
        content = {
            // A rolling digit moves its own baseline. This still copy keeps the numeral's size and baseline
            // fixed, so a unit that sits on the same baseline doesn't jump while digits roll.
            Text(text = text, style = style, softWrap = false, modifier = Modifier.alpha(0f))
            Row {
                text.forEachIndexed { index, char ->
                    // Keyed from the right, so the units digit stays the units digit when the number gains a digit.
                    key(text.length - index) {
                        AnimatedContent(
                            targetState = char,
                            modifier = Modifier.clipToBounds(),
                            transitionSpec = {
                                val rising = targetState > initialState
                                val enter = slideInVertically(slide) { if (rising) it else -it } + fadeIn(fade)
                                val exit = slideOutVertically(slide) { if (rising) -it else it } + fadeOut(fade)
                                enter togetherWith exit using SizeTransform(clip = false)
                            },
                            label = "digit",
                        ) { digit ->
                            Text(text = digit.toString(), style = style, color = color, softWrap = false)
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val still = measurables[0].measure(constraints)
        val rolling = measurables[1].measure(constraints)
        layout(
            width = still.width,
            height = still.height,
            alignmentLines = mapOf(
                FirstBaseline to still[FirstBaseline],
                LastBaseline to still[LastBaseline],
            ),
        ) {
            rolling.place(0, 0)
        }
    }
}
