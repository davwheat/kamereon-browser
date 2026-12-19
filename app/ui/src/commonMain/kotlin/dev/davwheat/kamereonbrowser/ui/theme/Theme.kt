package dev.davwheat.kamereonbrowser.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import dev.davwheat.kamereonbrowser.ui.haptics.rememberAppHaptics

/** The system's dynamic palette, or null where the platform has none: before Android 12, and on iOS. */
@Composable
internal expect fun dynamicColorScheme(darkTheme: Boolean): ColorScheme?

@Composable
fun KamereonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = (if (dynamicColor) dynamicColorScheme(darkTheme) else null)
        ?: if (darkTheme) FallbackDarkColorScheme else FallbackLightColorScheme
    val reducedMotion = rememberSystemReducedMotion()
    val fonts = rememberKamereonFontFamilies()
    val typography = remember(fonts) { kamereonTypography(fonts) }
    val extendedTypography = remember(fonts) { extendedTypography(fonts) }

    CompositionLocalProvider(
        LocalKamereonFontFamilies provides fonts,
        LocalExtendedTypography provides extendedTypography,
        LocalReducedMotion provides reducedMotion,
        LocalAppHaptics provides rememberAppHaptics(),
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive(),
            shapes = Shapes(),
            typography = typography,
            content = content,
        )
    }
}

object KamereonTheme {
    val type: ExtendedTypography
        @Composable @ReadOnlyComposable get() = LocalExtendedTypography.current

    /** True when the system asks for less motion. Ambient, non-essential motion must not run. */
    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReducedMotion.current
}
