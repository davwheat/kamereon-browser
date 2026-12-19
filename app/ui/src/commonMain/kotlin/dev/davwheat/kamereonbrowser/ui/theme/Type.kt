package dev.davwheat.kamereonbrowser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.davwheat.kamereonbrowser.ui.resources.Res
import dev.davwheat.kamereonbrowser.ui.resources.google_sans_code
import dev.davwheat.kamereonbrowser.ui.resources.google_sans_flex
import org.jetbrains.compose.resources.Font as ResourceFont

private const val AXIS_ROUNDNESS = "ROND"
private const val AXIS_OPTICAL_SIZE = "opsz"

@Composable
private fun flex(weight: Int, width: Float, roundness: Float, opticalSize: Float? = null): Font = ResourceFont(
    resource = Res.font.google_sans_flex,
    weight = FontWeight(weight),
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(
        *listOfNotNull(
            FontVariation.weight(weight),
            FontVariation.width(width),
            FontVariation.Setting(AXIS_ROUNDNESS, roundness),
            opticalSize?.let { FontVariation.Setting(AXIS_OPTICAL_SIZE, it) },
        ).toTypedArray(),
    ),
)

@Composable
private fun code(weight: Int): Font = ResourceFont(
    resource = Res.font.google_sans_code,
    weight = FontWeight(weight),
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** The app's font families. [KamereonTheme] loads them once and provides them to everything below it. */
@Immutable
internal class KamereonFontFamilies(
    val display: FontFamily,
    val title: FontFamily,
    val text: FontFamily,
    val label: FontFamily,
    val numeral: FontFamily,
    val nameplate: FontFamily,
    val code: FontFamily,
) {
    companion object {
        // Outside a KamereonTheme, such as in a bare preview, there are no loaded fonts to read.
        val SystemFallback = KamereonFontFamilies(
            display = FontFamily.SansSerif,
            title = FontFamily.SansSerif,
            text = FontFamily.SansSerif,
            label = FontFamily.SansSerif,
            numeral = FontFamily.SansSerif,
            nameplate = FontFamily.SansSerif,
            code = FontFamily.Monospace,
        )
    }
}

// Resource fonts load through composition, and on iOS they load asynchronously: each Font starts as a placeholder
// and changes once its file is read, so the families are rebuilt whenever any of them changes.
@Composable
internal fun rememberKamereonFontFamilies(): KamereonFontFamilies {
    val display = listOf(
        flex(weight = 600, width = 68f, roundness = 100f, opticalSize = 144f),
        flex(weight = 800, width = 68f, roundness = 100f, opticalSize = 144f),
    )
    val title = listOf(
        flex(weight = 600, width = 85f, roundness = 100f),
        flex(weight = 800, width = 85f, roundness = 100f),
    )
    val text = listOf(
        flex(weight = 400, width = 100f, roundness = 0f),
        flex(weight = 500, width = 100f, roundness = 0f),
        flex(weight = 700, width = 100f, roundness = 0f),
    )
    val label = listOf(
        flex(weight = 500, width = 100f, roundness = 100f),
        flex(weight = 700, width = 100f, roundness = 100f),
    )
    val numeral = listOf(
        flex(weight = 600, width = 112f, roundness = 100f),
        flex(weight = 800, width = 112f, roundness = 100f),
    )
    val nameplate = listOf(flex(weight = 900, width = 25f, roundness = 0f))
    val code = listOf(code(weight = 400), code(weight = 600))

    return remember(display, title, text, label, numeral, nameplate, code) {
        KamereonFontFamilies(
            display = FontFamily(display),
            title = FontFamily(title),
            text = FontFamily(text),
            label = FontFamily(label),
            numeral = FontFamily(numeral),
            nameplate = FontFamily(nameplate),
            code = FontFamily(code),
        )
    }
}

internal val LocalKamereonFontFamilies = staticCompositionLocalOf { KamereonFontFamilies.SystemFallback }

/** The headline voice: car names and screen titles. Tall, narrow, and fully rounded at display optical size. */
val DisplayFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalKamereonFontFamilies.current.display

/** The title voice: section headers and dialog titles. Narrower than the interface voice, so titles stand apart. */
val TitleFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalKamereonFontFamilies.current.title

/** Reading text. No roundness, so that long text stays crisp. */
val TextFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalKamereonFontFamilies.current.text

/** Things to press and scan: labels, buttons, tile titles. Fully rounded terminals. */
val LabelFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalKamereonFontFamilies.current.label

/** The instrument voice: readings from the car. Wide, heavy, fully rounded. */
val NumeralFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalKamereonFontFamilies.current.numeral

/** What the server said, verbatim: paths, status codes, JSON, VINs. */
val CodeFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalKamereonFontFamilies.current.code

private val Baseline = Typography()

private fun TextStyle.display(fonts: KamereonFontFamilies, emphasized: Boolean = false) = copy(
    fontFamily = fonts.display,
    fontWeight = if (emphasized) FontWeight.ExtraBold else FontWeight.SemiBold,
)

private fun TextStyle.title(fonts: KamereonFontFamilies, emphasized: Boolean = false) = copy(
    fontFamily = fonts.title,
    fontWeight = if (emphasized) FontWeight.ExtraBold else FontWeight.SemiBold,
)

private fun TextStyle.label(fonts: KamereonFontFamilies, emphasized: Boolean = false) = copy(
    fontFamily = fonts.label,
    fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
)

private fun TextStyle.text(fonts: KamereonFontFamilies, emphasized: Boolean = false) = copy(
    fontFamily = fonts.text,
    fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
)

internal fun kamereonTypography(fonts: KamereonFontFamilies) = Typography(
    displayLarge = Baseline.displayLarge.display(fonts).copy(letterSpacing = (-1).sp),
    displayMedium = Baseline.displayMedium.display(fonts).copy(letterSpacing = (-0.5).sp),
    displaySmall = Baseline.displaySmall.display(fonts),
    headlineLarge = Baseline.headlineLarge.display(fonts),
    headlineMedium = Baseline.headlineMedium.display(fonts),
    headlineSmall = Baseline.headlineSmall.display(fonts),
    titleLarge = Baseline.titleLarge.title(fonts),
    titleMedium = Baseline.titleMedium.label(fonts),
    titleSmall = Baseline.titleSmall.label(fonts),
    bodyLarge = Baseline.bodyLarge.text(fonts),
    bodyMedium = Baseline.bodyMedium.text(fonts),
    bodySmall = Baseline.bodySmall.text(fonts),
    labelLarge = Baseline.labelLarge.label(fonts),
    labelMedium = Baseline.labelMedium.label(fonts),
    labelSmall = Baseline.labelSmall.label(fonts),
    displayLargeEmphasized = Baseline.displayLarge.display(fonts, emphasized = true).copy(letterSpacing = (-1).sp),
    displayMediumEmphasized = Baseline.displayMedium.display(fonts, emphasized = true).copy(letterSpacing = (-0.5).sp),
    displaySmallEmphasized = Baseline.displaySmall.display(fonts, emphasized = true),
    headlineLargeEmphasized = Baseline.headlineLarge.display(fonts, emphasized = true),
    headlineMediumEmphasized = Baseline.headlineMedium.display(fonts, emphasized = true),
    headlineSmallEmphasized = Baseline.headlineSmall.display(fonts, emphasized = true),
    titleLargeEmphasized = Baseline.titleLarge.title(fonts, emphasized = true),
    titleMediumEmphasized = Baseline.titleMedium.label(fonts, emphasized = true),
    titleSmallEmphasized = Baseline.titleSmall.label(fonts, emphasized = true),
    bodyLargeEmphasized = Baseline.bodyLarge.text(fonts, emphasized = true),
    bodyMediumEmphasized = Baseline.bodyMedium.text(fonts, emphasized = true),
    bodySmallEmphasized = Baseline.bodySmall.text(fonts, emphasized = true),
    labelLargeEmphasized = Baseline.labelLarge.label(fonts, emphasized = true),
    labelMediumEmphasized = Baseline.labelMedium.label(fonts, emphasized = true),
    labelSmallEmphasized = Baseline.labelSmall.label(fonts, emphasized = true),
)

// Tabular figures keep digits the same width, so a rolling number doesn't shift its neighbours.
private const val TABULAR_FIGURES = "tnum"

private fun numeral(family: FontFamily, size: Int, lineHeight: Int, weight: FontWeight, tracking: Float = 0f) =
    TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.sp,
        fontFeatureSettings = TABULAR_FIGURES,
    )

/** Styles outside the Material type scale. Read them from [KamereonTheme.type]. */
@Immutable
data class ExtendedTypography(
    /** One per screen: the reading the screen exists to show. */
    val numeralHero: TextStyle,
    val numeralLarge: TextStyle,
    val numeralMedium: TextStyle,
    val numeralSmall: TextStyle,
    /** The unit next to a numeral: %, km, °C. */
    val unit: TextStyle,
    /** The unit next to a [numeralHero] or [numeralLarge] reading. */
    val unitLarge: TextStyle,
    /** The car's name on its banner. Callers stretch it vertically. One per screen. */
    val nameplate: TextStyle,
    val code: TextStyle,
    val codeEmphasized: TextStyle,
    val codeSmall: TextStyle,
)

internal fun extendedTypography(fonts: KamereonFontFamilies) = ExtendedTypography(
    numeralHero = numeral(fonts.numeral, size = 104, lineHeight = 104, weight = FontWeight.ExtraBold, tracking = -3f),
    numeralLarge = numeral(fonts.numeral, size = 56, lineHeight = 60, weight = FontWeight.ExtraBold, tracking = -1f),
    numeralMedium = numeral(fonts.numeral, size = 32, lineHeight = 36, weight = FontWeight.SemiBold),
    numeralSmall = numeral(fonts.numeral, size = 22, lineHeight = 28, weight = FontWeight.SemiBold),
    unit = TextStyle(
        fontFamily = fonts.label,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    unitLarge = TextStyle(
        fontFamily = fonts.label,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
    ),
    nameplate = TextStyle(
        fontFamily = fonts.nameplate,
        fontWeight = FontWeight.Black,
        fontSize = 96.sp,
        lineHeight = 96.sp,
        letterSpacing = 0.sp,
    ),
    code = TextStyle(
        fontFamily = fonts.code,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    codeEmphasized = TextStyle(
        fontFamily = fonts.code,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    codeSmall = TextStyle(
        fontFamily = fonts.code,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)

internal val LocalExtendedTypography = staticCompositionLocalOf {
    extendedTypography(KamereonFontFamilies.SystemFallback)
}
