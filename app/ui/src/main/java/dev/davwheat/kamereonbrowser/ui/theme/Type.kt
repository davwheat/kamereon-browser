package dev.davwheat.kamereonbrowser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.davwheat.kamereonbrowser.ui.R

private const val AXIS_ROUNDNESS = "ROND"
private const val AXIS_OPTICAL_SIZE = "opsz"

private fun flex(weight: Int, width: Float, roundness: Float, opticalSize: Float? = null) = Font(
    resId = R.font.google_sans_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        *listOfNotNull(
            FontVariation.weight(weight),
            FontVariation.width(width),
            FontVariation.Setting(AXIS_ROUNDNESS, roundness),
            opticalSize?.let { FontVariation.Setting(AXIS_OPTICAL_SIZE, it) },
        ).toTypedArray(),
    ),
)

private fun code(weight: Int) = Font(
    resId = R.font.google_sans_code,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** The headline voice: car names and screen titles. Tall, narrow, and fully rounded at display optical size. */
val DisplayFamily = FontFamily(
    flex(weight = 600, width = 68f, roundness = 100f, opticalSize = 144f),
    flex(weight = 800, width = 68f, roundness = 100f, opticalSize = 144f),
)

/** The title voice: section headers and dialog titles. Narrower than the interface voice, so titles stand apart. */
val TitleFamily = FontFamily(
    flex(weight = 600, width = 85f, roundness = 100f),
    flex(weight = 800, width = 85f, roundness = 100f),
)

/** Reading text. No roundness, so that long text stays crisp. */
val TextFamily = FontFamily(
    flex(weight = 400, width = 100f, roundness = 0f),
    flex(weight = 500, width = 100f, roundness = 0f),
    flex(weight = 700, width = 100f, roundness = 0f),
)

/** Things to press and scan: labels, buttons, tile titles. Fully rounded terminals. */
val LabelFamily = FontFamily(
    flex(weight = 500, width = 100f, roundness = 100f),
    flex(weight = 700, width = 100f, roundness = 100f),
)

/** The instrument voice: readings from the car. Wide, heavy, fully rounded. */
val NumeralFamily = FontFamily(
    flex(weight = 600, width = 112f, roundness = 100f),
    flex(weight = 800, width = 112f, roundness = 100f),
)

private val NameplateFamily = FontFamily(flex(weight = 900, width = 25f, roundness = 0f))

/** What the server said, verbatim: paths, status codes, JSON, VINs. */
val CodeFamily = FontFamily(
    code(weight = 400),
    code(weight = 600),
)

private val Baseline = Typography()

private fun TextStyle.display(emphasized: Boolean = false) = copy(
    fontFamily = DisplayFamily,
    fontWeight = if (emphasized) FontWeight.ExtraBold else FontWeight.SemiBold,
)

private fun TextStyle.title(emphasized: Boolean = false) = copy(
    fontFamily = TitleFamily,
    fontWeight = if (emphasized) FontWeight.ExtraBold else FontWeight.SemiBold,
)

private fun TextStyle.label(emphasized: Boolean = false) = copy(
    fontFamily = LabelFamily,
    fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
)

private fun TextStyle.text(emphasized: Boolean = false) = copy(
    fontFamily = TextFamily,
    fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
)

internal val KamereonTypography = Typography(
    displayLarge = Baseline.displayLarge.display().copy(letterSpacing = (-1).sp),
    displayMedium = Baseline.displayMedium.display().copy(letterSpacing = (-0.5).sp),
    displaySmall = Baseline.displaySmall.display(),
    headlineLarge = Baseline.headlineLarge.display(),
    headlineMedium = Baseline.headlineMedium.display(),
    headlineSmall = Baseline.headlineSmall.display(),
    titleLarge = Baseline.titleLarge.title(),
    titleMedium = Baseline.titleMedium.label(),
    titleSmall = Baseline.titleSmall.label(),
    bodyLarge = Baseline.bodyLarge.text(),
    bodyMedium = Baseline.bodyMedium.text(),
    bodySmall = Baseline.bodySmall.text(),
    labelLarge = Baseline.labelLarge.label(),
    labelMedium = Baseline.labelMedium.label(),
    labelSmall = Baseline.labelSmall.label(),
    displayLargeEmphasized = Baseline.displayLarge.display(emphasized = true).copy(letterSpacing = (-1).sp),
    displayMediumEmphasized = Baseline.displayMedium.display(emphasized = true).copy(letterSpacing = (-0.5).sp),
    displaySmallEmphasized = Baseline.displaySmall.display(emphasized = true),
    headlineLargeEmphasized = Baseline.headlineLarge.display(emphasized = true),
    headlineMediumEmphasized = Baseline.headlineMedium.display(emphasized = true),
    headlineSmallEmphasized = Baseline.headlineSmall.display(emphasized = true),
    titleLargeEmphasized = Baseline.titleLarge.title(emphasized = true),
    titleMediumEmphasized = Baseline.titleMedium.label(emphasized = true),
    titleSmallEmphasized = Baseline.titleSmall.label(emphasized = true),
    bodyLargeEmphasized = Baseline.bodyLarge.text(emphasized = true),
    bodyMediumEmphasized = Baseline.bodyMedium.text(emphasized = true),
    bodySmallEmphasized = Baseline.bodySmall.text(emphasized = true),
    labelLargeEmphasized = Baseline.labelLarge.label(emphasized = true),
    labelMediumEmphasized = Baseline.labelMedium.label(emphasized = true),
    labelSmallEmphasized = Baseline.labelSmall.label(emphasized = true),
)

// Tabular figures keep digits the same width, so a rolling number doesn't shift its neighbours.
private const val TABULAR_FIGURES = "tnum"

private fun numeral(size: Int, lineHeight: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
    fontFamily = NumeralFamily,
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
    val numeralHero: TextStyle = numeral(size = 104, lineHeight = 104, weight = FontWeight.ExtraBold, tracking = -3f),
    val numeralLarge: TextStyle = numeral(size = 56, lineHeight = 60, weight = FontWeight.ExtraBold, tracking = -1f),
    val numeralMedium: TextStyle = numeral(size = 32, lineHeight = 36, weight = FontWeight.SemiBold),
    val numeralSmall: TextStyle = numeral(size = 22, lineHeight = 28, weight = FontWeight.SemiBold),
    /** The unit next to a numeral: %, km, °C. */
    val unit: TextStyle = TextStyle(
        fontFamily = LabelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    /** The unit next to a [numeralHero] or [numeralLarge] reading. */
    val unitLarge: TextStyle = TextStyle(
        fontFamily = LabelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
    ),
    /** The car's name on its banner. Callers stretch it vertically. One per screen. */
    val nameplate: TextStyle = TextStyle(
        fontFamily = NameplateFamily,
        fontWeight = FontWeight.Black,
        fontSize = 96.sp,
        lineHeight = 96.sp,
        letterSpacing = 0.sp,
    ),
    val code: TextStyle = TextStyle(
        fontFamily = CodeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    val codeEmphasized: TextStyle = TextStyle(
        fontFamily = CodeFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    val codeSmall: TextStyle = TextStyle(
        fontFamily = CodeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)

internal val LocalExtendedTypography = staticCompositionLocalOf { ExtendedTypography() }
