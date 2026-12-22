package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.graphics.shapes.RoundedPolygon
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.MORPH_OVERSHOOT
import dev.davwheat.kamereonbrowser.ui.theme.RadialShape
import dev.davwheat.kamereonbrowser.ui.theme.radialProfile
import dev.davwheat.kamereonbrowser.ui.theme.spikedProfile

private const val SWING_MS = 2_000
private const val EVEN_SWING = 0.5f

// Below this the spikes are too shallow for the motion to show, so it isn't worth redrawing every frame.
private const val MIN_SWINGING_SPIKINESS = 0.1f

/** One of the expressive shapes, with the number of [points] around its edge. Use an even number so that spikes can alternate. */
data class PointedShape(val polygon: RoundedPolygon, val points: Int)

/**
 * A [ShapeBadge] that grows spikes as [spikiness] goes from 0 to 1. Neighbouring spikes take turns being the long one,
 * and the movement gets bigger as the spikes do.
 */
@Composable
fun SpikyBadge(
    shape: PointedShape,
    spikiness: Float,
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    spinning: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val animatedSpikiness by animateFloatAsState(spikiness, spatialSpec, label = "badgeSpikiness")
    val swing = spikeSwing(running = spikiness >= MIN_SWINGING_SPIKINESS && !KamereonTheme.reducedMotion)

    var from by remember { mutableStateOf(shape) }
    var to by remember { mutableStateOf(shape) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(shape) {
        if (shape != to) {
            from = to
            to = shape
            progress.snapTo(0f)
            progress.animateTo(1f, spatialSpec)
        }
    }

    ShapeBadge(
        shape = RadialShape(
            from = rememberSpikedProfile(from, animatedSpikiness, swing),
            to = rememberSpikedProfile(to, animatedSpikiness, swing),
            progress = progress.value.coerceIn(-MORPH_OVERSHOOT, 1f + MORPH_OVERSHOOT),
        ),
        color = color,
        modifier = modifier,
        contentColor = contentColor,
        spinning = spinning,
        content = content,
    )
}

@Composable
private fun rememberSpikedProfile(shape: PointedShape, spikiness: Float, swing: Float): FloatArray {
    val base = remember(shape) { radialProfile(shape.polygon) }
    return remember(base, spikiness, swing) {
        spikedProfile(base, shape.points, spikiness.coerceIn(0f, 1f), swing)
    }
}

@Composable
private fun spikeSwing(running: Boolean): Float {
    if (!running) return EVEN_SWING
    val swing by rememberInfiniteTransition(label = "spikeSwing").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SWING_MS, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "spikeSwingFraction",
    )
    return swing
}
