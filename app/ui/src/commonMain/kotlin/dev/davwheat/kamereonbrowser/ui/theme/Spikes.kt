package dev.davwheat.kamereonbrowser.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Cubic
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

// Divisible by twice the point count of every battery shape (10 and 12), so each spike tip and valley lands on a step.
internal const val RADIAL_STEPS = 720

private const val LOW_BATTERY_BELOW_PERCENT = 10
private const val SAMPLES_PER_CUBIC = 32
private const val FULL_TURN = 2 * PI

private const val VALLEY_RADIUS = 0.38f
private const val SHORT_SPIKE_RADIUS = 0.455f
private const val LONG_SPIKE_RADIUS = 0.5f

// From just above 0, a smooth wave, to 1, a triangle with sharp corners.
private const val TIP_SHARPNESS = 0.92f

// Above 1, the sides of a spike curve inwards, which keeps its tip slim.
private const val SIDE_CURVE = 1.3f

/** Whether the battery is close enough to empty to show in amber. */
fun isBatteryLow(levelPercent: Int?): Boolean = levelPercent != null && levelPercent < LOW_BATTERY_BELOW_PERCENT

/** How spiky the battery shape is at [levelPercent], from 0 to 1. It rises gently at first, then faster towards empty. */
fun batterySpikiness(levelPercent: Int?): Float {
    if (levelPercent == null) return 0f
    val used = 1f - levelPercent.coerceIn(0, 100) / 100f
    return used * used
}

/** The distance from the centre of a normalised [polygon] to its outline, at [RADIAL_STEPS] equal angles. */
internal fun radialProfile(polygon: RoundedPolygon): FloatArray {
    val samples = polygon.cubics
        .flatMap { cubic -> List(SAMPLES_PER_CUBIC) { cubic.polarAt(it / SAMPLES_PER_CUBIC.toFloat(), polygon) } }
        .sortedBy { it.angle }
    val wrapped = listOf(samples.last().turnedBy(-FULL_TURN)) + samples + samples.first().turnedBy(FULL_TURN)

    var next = 1
    return FloatArray(RADIAL_STEPS) { step ->
        val angle = step * FULL_TURN / RADIAL_STEPS
        while (next < wrapped.lastIndex && wrapped[next].angle < angle) next++
        val before = wrapped[next - 1]
        val after = wrapped[next]
        val span = after.angle - before.angle
        val fraction = if (span > 0) ((angle - before.angle) / span).toFloat() else 0f
        lerp(before.radius, after.radius, fraction)
    }
}

private class Polar(val angle: Double, val radius: Float) {
    fun turnedBy(radians: Double) = Polar(angle + radians, radius)
}

private fun Cubic.polarAt(t: Float, polygon: RoundedPolygon): Polar {
    val u = 1 - t
    val x = u * u * u * anchor0X + 3 * u * u * t * control0X + 3 * u * t * t * control1X + t * t * t * anchor1X
    val y = u * u * u * anchor0Y + 3 * u * u * t * control0Y + 3 * u * t * t * control1Y + t * t * t * anchor1Y
    val dx = x - polygon.centerX
    val dy = y - polygon.centerY
    val angle = atan2(dy.toDouble(), dx.toDouble())
    return Polar(angle = if (angle < 0) angle + FULL_TURN else angle, radius = hypot(dx, dy))
}

/**
 * Pulls [base] towards a burst by sharpening each of its [points] into a spike.
 * As [swing] goes from 0 to 1, the long and short spikes trade places. At 0.5, they're all the same length.
 */
internal fun spikedProfile(base: FloatArray, points: Int, spikiness: Float, swing: Float): FloatArray {
    val stepsPerSpike = RADIAL_STEPS / points
    val firstTip = base.indices.maxBy { base[it] }
    val evenRadius = lerp(LONG_SPIKE_RADIUS, SHORT_SPIKE_RADIUS, swing)
    val oddRadius = lerp(SHORT_SPIKE_RADIUS, LONG_SPIKE_RADIUS, swing)

    return FloatArray(RADIAL_STEPS) { step ->
        val fromFirstValley = (step - firstTip + stepsPerSpike / 2).mod(RADIAL_STEPS)
        val spike = fromFirstValley / stepsPerSpike
        val offsetFromTip = abs(fromFirstValley % stepsPerSpike - stepsPerSpike / 2)
        val height = spikeHeight(offsetFromTip / (stepsPerSpike / 2f))
        val tipRadius = if (spike % 2 == 0) evenRadius else oddRadius
        lerp(base[step], lerp(VALLEY_RADIUS, tipRadius, height), spikiness)
    }
}

private fun spikeHeight(distanceFromTip: Float): Float {
    val wave = asin(TIP_SHARPNESS * cos(PI.toFloat() * distanceFromTip)) / asin(TIP_SHARPNESS)
    return ((1f + wave) / 2f).coerceIn(0f, 1f).pow(SIDE_CURVE)
}

/** A closed outline that's [from] at a [progress] of 0 and [to] at 1. The radii are fractions of the badge's size. */
internal class RadialShape(
    private val from: FloatArray,
    private val to: FloatArray,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        for (step in 0 until RADIAL_STEPS) {
            val radius = lerp(from[step], to[step], progress)
            val x = size.width * (0.5f + radius * StepCosines[step])
            val y = size.height * (0.5f + radius * StepSines[step])
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

private val StepCosines = FloatArray(RADIAL_STEPS) { cos(it * FULL_TURN / RADIAL_STEPS).toFloat() }
private val StepSines = FloatArray(RADIAL_STEPS) { sin(it * FULL_TURN / RADIAL_STEPS).toFloat() }
