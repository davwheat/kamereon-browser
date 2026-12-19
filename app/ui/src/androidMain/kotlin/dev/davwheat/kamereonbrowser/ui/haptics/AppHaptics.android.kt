package dev.davwheat.kamereonbrowser.ui.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

@Composable
actual fun rememberAppHaptics(): AppHaptics {
    val view = LocalView.current
    return remember(view) { if (view.isInEditMode) NoHaptics else AndroidAppHaptics(view) }
}
