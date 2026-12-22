package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.MorphShape

private const val SPIN_PERIOD_MS = 24_000

/** A [Shape] that morphs to [target] with the theme's slow spatial spring whenever [target] changes. */
@Composable
fun rememberMorphingShape(target: RoundedPolygon): Shape {
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        if (target !== to) {
            from = to
            to = target
            progress.snapTo(0f)
            progress.animateTo(1f, spec)
        }
    }

    val morph = remember(from, to) { Morph(from, to) }
    return MorphShape(morph, progress.value)
}

/**
 * A container in one of the expressive shapes. The shape morphs when [polygon] changes and the colour cross-fades.
 * Give it a square size. Use one per screen region at most: it's the hero, not decoration.
 *
 * With [spinning], the shape turns slowly behind its content to show that something is in progress.
 */
@Composable
fun ShapeBadge(
    polygon: RoundedPolygon,
    color: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = contentColorFor(color),
    spinning: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    ShapeBadge(
        shape = rememberMorphingShape(polygon),
        color = color,
        modifier = modifier,
        contentColor = contentColor,
        spinning = spinning,
        content = content,
    )
}

@Composable
internal fun ShapeBadge(
    shape: Shape,
    color: Color,
    modifier: Modifier,
    contentColor: Color,
    spinning: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "badgeColor",
    )
    val rotation = if (spinning && !KamereonTheme.reducedMotion) {
        val transition = rememberInfiniteTransition(label = "badgeSpin")
        val degrees by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(SPIN_PERIOD_MS, easing = LinearEasing)),
            label = "badgeSpinDegrees",
        )
        degrees
    } else {
        0f
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = rotation }
                .background(animatedColor, shape),
        )
        CompositionLocalProvider(LocalContentColor provides contentColor, content = { content() })
    }
}
