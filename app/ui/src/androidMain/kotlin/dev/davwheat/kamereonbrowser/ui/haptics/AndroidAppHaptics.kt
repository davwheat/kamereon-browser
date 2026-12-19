package dev.davwheat.kamereonbrowser.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import kotlin.math.roundToInt

private const val MAX_AMPLITUDE = 255

// Short enough that the steps in strength blur into one swell.
private const val RAMP_STEP_MILLIS = 20L

private const val RAMP_START_STRENGTH = 0.08f
private const val RAMP_CURVE = 2f

// An envelope's intensity is already in perceived strength, so a nearly straight rise is what feels like a steady
// swell. Low sharpness is weak on a phone's motor, so the pitch starts part of the way up.
// A beat of silence after the swell, so that the two hits of the release read as a separate event.
private const val SUCCESS_GAP_MILLIS = 60
private const val SUCCESS_BEAT_MILLIS = 80

private const val ENVELOPE_POINTS = 8
private const val ENVELOPE_START_STRENGTH = 0.2f
private const val ENVELOPE_CURVE = 1.3f
private const val ENVELOPE_START_SHARPNESS = 0.4f
private const val ENVELOPE_RELEASE_MILLIS = 30L

internal class AndroidAppHaptics(private val view: View) : AppHaptics {
    private val vibrator: Vibrator? = view.context.vibrator()?.takeIf { it.hasVibrator() }

    override fun tick() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        },
    )

    override fun confirm() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        },
    )

    override fun reject() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        },
    )

    // Older versions have no light equivalent, and a heavier substitute would overstate the moment.
    override fun thresholdReached() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            perform(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
        }
    }

    override fun startBuildUp(durationMillis: Long) {
        val vibrator = vibrator ?: return
        if (!touchFeedbackEnabled()) return
        val effect = envelopeBuildUp(vibrator, durationMillis) ?: rampBuildUp(vibrator, durationMillis) ?: return
        play(vibrator, effect)
    }

    override fun cancelBuildUp() {
        vibrator?.cancel()
    }

    override fun buildUpComplete() {
        val vibrator = vibrator
        val effect = vibrator?.takeIf { touchFeedbackEnabled() }?.let(::successEffect)
        if (vibrator == null || effect == null) {
            confirm()
            return
        }
        play(vibrator, effect)
    }

    private fun successEffect(vibrator: Vibrator): VibrationEffect? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val thud = VibrationEffect.Composition.PRIMITIVE_THUD
            val click = VibrationEffect.Composition.PRIMITIVE_CLICK
            if (vibrator.areAllPrimitivesSupported(thud, click)) {
                return VibrationEffect.startComposition()
                    .addPrimitive(thud, 1f, SUCCESS_GAP_MILLIS)
                    .addPrimitive(click, 1f, SUCCESS_BEAT_MILLIS)
                    .compose()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
        return null
    }

    private fun play(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            vibrator.vibrate(effect)
        }
    }

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }

    private fun envelopeBuildUp(vibrator: Vibrator, durationMillis: Long): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA || !vibrator.areEnvelopeEffectsSupported()) return null
        val limits = vibrator.envelopeEffectInfo
        val points = ENVELOPE_POINTS.coerceAtMost(limits.maxSize - 1)
        val rise = durationMillis.coerceAtMost(limits.maxDurationMillis - ENVELOPE_RELEASE_MILLIS)
        val step = rise / points
        if (points < 2 || step < limits.minControlPointDurationMillis || step > limits.maxControlPointDurationMillis) {
            return null
        }
        val envelope = VibrationEffect.BasicEnvelopeBuilder().setInitialSharpness(ENVELOPE_START_SHARPNESS)
        buildUpLevels(points + 1, ENVELOPE_START_STRENGTH, ENVELOPE_CURVE).drop(1).forEach { level ->
            val sharpness = ENVELOPE_START_SHARPNESS + (1f - ENVELOPE_START_SHARPNESS) * level.at
            envelope.addControlPoint(level.strength, sharpness, step)
        }
        return envelope.addControlPoint(0f, 1f, ENVELOPE_RELEASE_MILLIS).build()
    }

    private fun rampBuildUp(vibrator: Vibrator, durationMillis: Long): VibrationEffect? {
        if (!vibrator.hasAmplitudeControl()) return null
        val steps = (durationMillis / RAMP_STEP_MILLIS).toInt().coerceAtLeast(2)
        val levels = buildUpLevels(steps, RAMP_START_STRENGTH, RAMP_CURVE)
        val timings = LongArray(steps) { RAMP_STEP_MILLIS }
        val amplitudes = IntArray(steps) { (levels[it].strength * MAX_AMPLITUDE).roundToInt().coerceIn(1, MAX_AMPLITUDE) }
        return VibrationEffect.createWaveform(timings, amplitudes, -1)
    }

    // From Android 13, the touch usage makes the system apply the owner's setting. Earlier versions leave it to the app.
    private fun touchFeedbackEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return true
        @Suppress("DEPRECATION")
        val setting = Settings.System.HAPTIC_FEEDBACK_ENABLED
        return Settings.System.getInt(view.context.contentResolver, setting, 1) != 0
    }
}

private fun Context.vibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        getSystemService(Vibrator::class.java)
    }
