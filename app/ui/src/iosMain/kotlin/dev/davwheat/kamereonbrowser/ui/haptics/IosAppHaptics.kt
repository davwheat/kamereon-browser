package dev.davwheat.kamereonbrowser.ui.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UISelectionFeedbackGenerator

// iOS has no continuous vibration with a varying strength for apps outside Core Haptics, so the swell is a run of
// impacts that get stronger. Spaced this closely, they read as one rising buzz rather than separate taps.
private const val BUILD_UP_STEP_MILLIS = 50L

// Impacts below about this intensity can't be felt, so the swell starts here rather than at Android's 0.08.
private const val BUILD_UP_START_STRENGTH = 0.15f
private const val BUILD_UP_CURVE = 2f

// The same beat of silence and spacing as the Android release, so that the two hits read as a separate event.
private const val RELEASE_GAP_MILLIS = 60L
private const val RELEASE_BEAT_MILLIS = 80L

/**
 * The haptic vocabulary on iOS. The system's "System Haptics" setting silences every feedback generator, so there's
 * no setting to check here.
 */
internal class IosAppHaptics(private val scope: CoroutineScope) : AppHaptics {
    private val selection = UISelectionFeedbackGenerator()
    private val notification = UINotificationFeedbackGenerator()
    private val light = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    private val heavy = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy)
    private val rigid = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleRigid)
    private var buildUp: Job? = null

    override fun tick() {
        selection.selectionChanged()
    }

    override fun confirm() {
        notification.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }

    // The warning pattern is a double pulse, like Android's REJECT. The error pattern would overstate a tap on a
    // hold-to-confirm button, which is a refusal and not a failure.
    override fun reject() {
        notification.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeWarning)
    }

    override fun thresholdReached() {
        light.impactOccurred()
    }

    override fun startBuildUp(durationMillis: Long) {
        buildUp?.cancel()
        heavy.prepare()
        val steps = (durationMillis / BUILD_UP_STEP_MILLIS).toInt().coerceAtLeast(2)
        val levels = buildUpLevels(steps, BUILD_UP_START_STRENGTH, BUILD_UP_CURVE)
        buildUp = scope.launch {
            for (level in levels) {
                heavy.impactOccurredWithIntensity(level.strength.toDouble())
                delay(BUILD_UP_STEP_MILLIS)
            }
        }
    }

    override fun cancelBuildUp() {
        buildUp?.cancel()
        buildUp = null
    }

    override fun buildUpComplete() {
        cancelBuildUp()
        rigid.prepare()
        scope.launch {
            delay(RELEASE_GAP_MILLIS)
            heavy.impactOccurredWithIntensity(1.0)
            delay(RELEASE_BEAT_MILLIS)
            rigid.impactOccurredWithIntensity(1.0)
        }
    }
}

@Composable
actual fun rememberAppHaptics(): AppHaptics {
    val inspection = LocalInspectionMode.current
    val scope = rememberCoroutineScope()
    return remember(inspection, scope) { if (inspection) NoHaptics else IosAppHaptics(scope) }
}
