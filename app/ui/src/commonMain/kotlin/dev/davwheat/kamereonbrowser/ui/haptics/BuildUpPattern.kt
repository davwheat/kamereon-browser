package dev.davwheat.kamereonbrowser.ui.haptics

import kotlin.math.pow

/** A moment in the build-up: when it is, as a share of the hold from 0 to 1, and how strong the vibration is then. */
internal data class BuildUpLevel(val at: Float, val strength: Float)

/**
 * One continuous vibration that swells to full strength, sampled at [count] evenly spaced moments.
 *
 * @param curve above 1, the swell holds back at first and rushes at the end, which makes it feel like power building.
 */
internal fun buildUpLevels(count: Int, startStrength: Float, curve: Float): List<BuildUpLevel> {
    require(count >= 2)
    return List(count) { index ->
        val at = index / (count - 1f)
        BuildUpLevel(at = at, strength = startStrength + (1f - startStrength) * at.pow(curve))
    }
}
