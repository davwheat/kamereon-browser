package dev.davwheat.kamereonbrowser.shell

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private const val RECEDED_SCALE = 0.94f
private const val PEEK_FRACTION = 4

/**
 * The two navigation motions. Tabs are peers, so they swap in place (fade through). A detail screen is deeper,
 * so it arrives from the side and leaves the same way; the back gesture scrubs that exit.
 */
class NavigationTransitions(private val motion: MotionScheme) {
    val betweenTabs: ContentTransform
        get() = fadeIn(motion.defaultEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = RECEDED_SCALE) togetherWith
            fadeOut(motion.fastEffectsSpec())

    val openDetail: ContentTransform
        get() = slideInHorizontally(motion.defaultSpatialSpec()) { it / PEEK_FRACTION } +
            fadeIn(motion.defaultEffectsSpec()) togetherWith
            fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = RECEDED_SCALE)

    val closeDetail: ContentTransform
        get() = fadeIn(motion.defaultEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = RECEDED_SCALE) togetherWith
            slideOutHorizontally(motion.defaultSpatialSpec()) { it / PEEK_FRACTION } +
            fadeOut(motion.defaultEffectsSpec())
}

@Composable
fun rememberNavigationTransitions(): NavigationTransitions {
    val motion = MaterialTheme.motionScheme
    return remember(motion) { NavigationTransitions(motion) }
}
