package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme

/** Width divided by height of [CarIllustration]. */
const val CarIllustrationAspectRatio = 2.1f

private const val DESIGN_WIDTH = 210f
private const val DESIGN_HEIGHT = DESIGN_WIDTH / CarIllustrationAspectRatio

private const val GROUND_Y = 97f
private const val WHEEL_RADIUS = 24f
private const val WHEEL_CENTER_Y = GROUND_Y - WHEEL_RADIUS
private const val REAR_WHEEL_X = 46f
private const val FRONT_WHEEL_X = 160f
private const val ARCH_GAP = 3.5f
private const val HUB_RADIUS = 14f
private const val HUB_CAP_RADIUS = 3.6f
private const val HUB_SPOKES = 5
private const val SKIRT_TOP_Y = 79f

private const val SHADOW_ALPHA = 0.14f
private const val DETAIL_ALPHA = 0.32f
private const val DETAIL_STROKE_WIDTH = 1.4f

@Immutable
data class CarIllustrationColors(
    val body: Color,
    val skirt: Color,
    val glass: Color,
    val tyre: Color,
    val hub: Color,
    val headlight: Color,
    val tailLight: Color,
    val detail: Color,
    val shadow: Color,
)

object CarIllustrationDefaults {
    @Composable
    fun colors(): CarIllustrationColors {
        val scheme = MaterialTheme.colorScheme
        return CarIllustrationColors(
            body = scheme.primary,
            skirt = scheme.onPrimaryFixedVariant,
            glass = scheme.surfaceContainerHighest,
            tyre = scheme.onSecondaryFixedVariant,
            hub = scheme.secondaryFixedDim,
            headlight = scheme.tertiary,
            tailLight = scheme.error,
            detail = scheme.onPrimary.copy(alpha = DETAIL_ALPHA),
            shadow = scheme.onSurface.copy(alpha = SHADOW_ALPHA),
        )
    }
}

/**
 * A friendly side view of a small electric hatchback, facing the end edge. It stands in for a photo of the car.
 *
 * It keeps an aspect ratio of [CarIllustrationAspectRatio], so give it a width. It's decorative: describe it from the
 * caller if it carries meaning.
 *
 * @param wheelRotation the turn of both wheels in degrees, so the car can roll in.
 */
@Composable
fun CarIllustration(
    modifier: Modifier = Modifier,
    wheelRotation: Float = 0f,
    colors: CarIllustrationColors = CarIllustrationDefaults.colors(),
) {
    val rotation by rememberUpdatedState(wheelRotation)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Spacer(
            Modifier
                .aspectRatio(CarIllustrationAspectRatio)
                .drawWithCache {
                    val scale = size.width / DESIGN_WIDTH
                    val parts = CarParts.build()
                    val mirrored = layoutDirection == LayoutDirection.Rtl
                    onDrawBehind {
                        scale(
                            scaleX = if (mirrored) -scale else scale,
                            scaleY = scale,
                            pivot = Offset.Zero,
                        ) {
                            translate(left = if (mirrored) -DESIGN_WIDTH else 0f) {
                                drawCar(parts, colors, rotation)
                            }
                        }
                    }
                },
        )
    }
}

private class CarParts(
    val body: Path,
    val glass: Path,
    val pillar: Path,
    val headlight: Path,
    val tailLight: Path,
    val handle: Path,
    val chargePort: Path,
    val doorLine: Path,
    val hub: Path,
) {
    companion object {
        fun build() = CarParts(
            body = bodyPath(),
            glass = glassPath(),
            pillar = roundedPolygonPath(floatArrayOf(90f, 42f, 98f, 42f, 98f, 10f, 90f, 10f), radius = 1.5f),
            headlight = roundedPolygonPath(
                floatArrayOf(188f, 50f, 206f, 52f, 206f, 60f, 193f, 59f),
                radius = 4f,
            ),
            tailLight = roundedPolygonPath(floatArrayOf(4f, 42f, 15f, 42f, 15f, 58f, 4f, 58f), radius = 4f),
            handle = roundedPolygonPath(floatArrayOf(104f, 49f, 116f, 49f, 116f, 52.5f, 104f, 52.5f), radius = 1.75f),
            chargePort = roundedPolygonPath(floatArrayOf(24f, 45f, 33f, 45f, 33f, 53f, 24f, 53f), radius = 2.5f),
            doorLine = doorLinePath(),
            hub = hubPath(),
        )
    }
}

private fun bodyPath(): Path {
    val silhouette = Path().apply {
        moveTo(20f, 88f)
        lineTo(190f, 88f)
        cubicTo(198f, 88f, 203f, 83f, 203f, 75f)
        lineTo(203f, 64f)
        cubicTo(203f, 54f, 200f, 49f, 190f, 47f)
        cubicTo(180f, 45f, 168f, 43.5f, 156f, 42.5f)
        cubicTo(146f, 30f, 136f, 12f, 118f, 7f)
        cubicTo(100f, 1.5f, 62f, 1.5f, 44f, 5.5f)
        cubicTo(26f, 7.5f, 14f, 16f, 12f, 34f)
        lineTo(9f, 68f)
        cubicTo(8f, 82f, 11f, 88f, 20f, 88f)
        close()
    }
    return Path.combine(PathOperation.Difference, silhouette, archCutouts())
}

private fun archCutouts() = Path().apply {
    val archRadius = WHEEL_RADIUS + ARCH_GAP
    for (x in listOf(REAR_WHEEL_X, FRONT_WHEEL_X)) {
        addOval(Rect(center = Offset(x, WHEEL_CENTER_Y), radius = archRadius))
    }
}

private fun glassPath(): Path {
    val gentle = CornerRounding(radius = 6f, smoothing = 0.6f)
    val followsHatch = CornerRounding(radius = 22f, smoothing = 0.8f)
    return RoundedPolygon(
        vertices = floatArrayOf(23f, 41f, 146f, 41f, 122f, 12.5f, 26f, 10.5f),
        rounding = gentle,
        perVertexRounding = listOf(gentle, gentle, gentle, followsHatch),
    ).toComposePath()
}

private fun doorLinePath() = Path().apply {
    moveTo(94f, 42f)
    cubicTo(94f, 60f, 95f, 70f, 97f, 78f)
}

private fun hubPath(): Path = RoundedPolygon.star(
    numVerticesPerRadius = HUB_SPOKES,
    radius = HUB_RADIUS,
    innerRadius = HUB_RADIUS * 0.62f,
    rounding = CornerRounding(radius = HUB_RADIUS * 0.3f),
    innerRounding = CornerRounding(radius = HUB_RADIUS * 0.2f),
).toComposePath()

private fun roundedPolygonPath(vertices: FloatArray, radius: Float): Path =
    RoundedPolygon(vertices = vertices, rounding = CornerRounding(radius = radius, smoothing = 0.6f))
        .toComposePath()

// The graphics-shapes conversion to a path builds an android.graphics.Path, so this draws the same outline in common
// code: one cubic after another from the first anchor, then closed.
private fun RoundedPolygon.toComposePath(): Path = Path().apply {
    cubics.forEachIndexed { index, cubic ->
        if (index == 0) moveTo(cubic.anchor0X, cubic.anchor0Y)
        cubicTo(cubic.control0X, cubic.control0Y, cubic.control1X, cubic.control1Y, cubic.anchor1X, cubic.anchor1Y)
    }
    close()
}

private fun DrawScope.drawCar(parts: CarParts, colors: CarIllustrationColors, wheelRotation: Float) {
    drawOval(
        color = colors.shadow,
        topLeft = Offset(8f, GROUND_Y - 4f),
        size = Size(194f, 8f),
    )
    for (x in listOf(REAR_WHEEL_X, FRONT_WHEEL_X)) {
        drawWheel(Offset(x, WHEEL_CENTER_Y), parts.hub, colors, wheelRotation)
    }
    drawPath(parts.body, colors.body)
    clipPath(parts.body) {
        drawRect(colors.skirt, topLeft = Offset(0f, SKIRT_TOP_Y), size = Size(DESIGN_WIDTH, DESIGN_HEIGHT))
        drawPath(parts.headlight, colors.headlight)
        drawPath(parts.tailLight, colors.tailLight)
    }
    drawPath(parts.glass, colors.glass)
    drawPath(parts.pillar, colors.body)
    drawPath(parts.handle, colors.detail)
    drawPath(parts.chargePort, colors.detail)
    drawPath(
        parts.doorLine,
        colors.detail,
        style = Stroke(width = DETAIL_STROKE_WIDTH, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawWheel(center: Offset, hub: Path, colors: CarIllustrationColors, rotation: Float) {
    drawCircle(colors.tyre, radius = WHEEL_RADIUS, center = center)
    rotate(rotation, pivot = center) {
        translate(center.x, center.y) {
            drawPath(hub, colors.hub)
        }
    }
    drawCircle(colors.tyre, radius = HUB_CAP_RADIUS, center = center)
}

@Composable
private fun CarIllustrationPreviewFrame(darkTheme: Boolean, content: @Composable () -> Unit) {
    KamereonTheme(darkTheme = darkTheme, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.width(320.dp).padding(16.dp)) { content() }
        }
    }
}

@Preview(name = "Light", widthDp = 320)
@Composable
private fun CarIllustrationLightPreview() {
    CarIllustrationPreviewFrame(darkTheme = false) { CarIllustration(Modifier.fillMaxWidth()) }
}

@Preview(name = "Dark", widthDp = 320)
@Composable
private fun CarIllustrationDarkPreview() {
    CarIllustrationPreviewFrame(darkTheme = true) { CarIllustration(Modifier.fillMaxWidth()) }
}

@Preview(name = "Wheels turned", widthDp = 320)
@Composable
private fun CarIllustrationWheelsTurnedPreview() {
    CarIllustrationPreviewFrame(darkTheme = false) {
        CarIllustration(Modifier.fillMaxWidth(), wheelRotation = 45f)
    }
}

@Preview(name = "Behind the name", widthDp = 320)
@Composable
private fun CarIllustrationOverNamePreview() {
    CarIllustrationPreviewFrame(darkTheme = true) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Text(
                text = "MICRA",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer(scaleY = 1.8f, transformOrigin = TransformOrigin(0.5f, 0f)),
                fontFamily = FontFamily.SansSerif,
                fontSize = 84.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.secondaryContainer,
            )
            CarIllustration(Modifier.fillMaxWidth().padding(top = 96.dp))
        }
    }
}
