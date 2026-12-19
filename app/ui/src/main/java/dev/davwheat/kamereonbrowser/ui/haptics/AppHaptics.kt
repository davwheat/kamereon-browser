package dev.davwheat.kamereonbrowser.ui.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/**
 * The app's haptic vocabulary. Each call has one meaning, and each always has a visual twin: a haptic is never the
 * only signal.
 */
interface AppHaptics {
    /** A value moved by one step. */
    fun tick()

    /** Something the owner asked for happened. */
    fun confirm()

    /** The app refused: a limit was reached, or a tap wasn't enough. */
    fun reject()

    /** A gesture passed the point where releasing it acts. */
    fun thresholdReached()

    /** Power building while a hold-to-confirm button is held for [durationMillis]. */
    fun startBuildUp(durationMillis: Long)

    fun cancelBuildUp()

    /** The release at the end of a completed build-up. Stronger than [confirm], which is lost after a full-strength swell. */
    fun buildUpComplete()
}

object NoHaptics : AppHaptics {
    override fun tick() = Unit
    override fun confirm() = Unit
    override fun reject() = Unit
    override fun thresholdReached() = Unit
    override fun startBuildUp(durationMillis: Long) = Unit
    override fun cancelBuildUp() = Unit
    override fun buildUpComplete() = Unit
}

val LocalAppHaptics = staticCompositionLocalOf<AppHaptics> { NoHaptics }

@Composable
fun rememberAppHaptics(): AppHaptics {
    val view = LocalView.current
    return remember(view) { if (view.isInEditMode) NoHaptics else AndroidAppHaptics(view) }
}
