package dev.davwheat.kamereonbrowser.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

internal val LocalReducedMotion = staticCompositionLocalOf { false }

/** True when the system asks for less motion: the animator scale is off on Android, or Reduce Motion is on on iOS. */
@Composable
internal expect fun rememberSystemReducedMotion(): Boolean

private const val PRESSED_SCALE = 0.96f

/** Squeezes a container while it's pressed. For tappable tiles and cards, which have no shape morph of their own. */
fun Modifier.pressSqueeze(interactionSource: InteractionSource): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "pressSqueeze",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
