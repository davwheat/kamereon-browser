package dev.davwheat.kamereonbrowser.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import dev.davwheat.kamereonbrowser.ui.haptics.rememberAppHaptics
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

@Composable
fun KamereonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColorScheme
        else -> FallbackLightColorScheme
    }
    val reducedMotion = rememberSystemReducedMotion()

    CompositionLocalProvider(
        LocalExtendedTypography provides ExtendedTypography(),
        LocalReducedMotion provides reducedMotion,
        LocalAppHaptics provides rememberAppHaptics(),
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive(),
            shapes = Shapes(),
            typography = KamereonTypography,
            content = content,
        )
    }
}

object KamereonTheme {
    val type: ExtendedTypography
        @Composable @ReadOnlyComposable get() = LocalExtendedTypography.current

    /** True when the system animator scale is zero. Ambient, non-essential motion must not run. */
    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReducedMotion.current
}
