package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.ui.component.CarIllustration
import dev.davwheat.kamereonbrowser.ui.component.CarIllustrationAspectRatio
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import java.util.Locale
import kotlin.math.roundToInt

private const val BANNER_ASPECT_RATIO = 1.85f
private const val NAMEPLATE_HEIGHT_FRACTION = 0.7f
private const val CAR_WIDTH_FRACTION = 0.8f

// A short name stays taller than it is wide, so that it still reads as stretched.
private const val MAX_WIDTH_TO_HEIGHT_STRETCH = 0.85f

private val BarNameplateCapHeight = 22.dp
private const val BAR_NAMEPLATE_WIDTH_TO_HEIGHT_STRETCH = 1.5f

// The share of the banner's height that the owner scrolls before the name has settled in the app bar.
private const val NAMEPLATE_TRAVEL_SCROLL = 0.85f

private const val DRIVE_IN_START = -1.2f

// The wheels are about a quarter of the car's length across, so one turn carries the car this share of its length.
private const val ROLL_PER_WHEEL_TURN = 0.785f

/** Holds the banner's place in the scrolling content. [CarBannerArtwork] draws the banner over the screen. */
@Composable
internal fun CarBannerSlot(
    description: String,
    onPlaced: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier
            .fillMaxWidth()
            .aspectRatio(BANNER_ASPECT_RATIO)
            .onGloballyPositioned(onPlaced)
            .clearAndSetSemantics {
                contentDescription = description
                heading()
            },
    )
}

/**
 * The car's picture in front of its model name. The name is stretched to the banner at rest and travels into the
 * app bar as the content scrolls, which is why this is drawn over the app bar and not in the scrolling content.
 *
 * @param restBounds where [CarBannerSlot] sits when the content isn't scrolled, in this composable's coordinates.
 * @param barBounds the app bar's title row, in this composable's coordinates.
 */
@Composable
internal fun CarBannerArtwork(
    vehicle: Vehicle,
    restBounds: Rect,
    barBounds: Rect,
    scrollOffset: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        Nameplate(
            text = vehicle.nameplateText,
            restBounds = restBounds,
            barBounds = barBounds,
            scrollOffset = scrollOffset,
            restColor = MaterialTheme.colorScheme.primaryContainer,
            barColor = MaterialTheme.colorScheme.onSurface,
        )
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent { clipRect(top = barBounds.bottom) { this@drawWithContent.drawContent() } },
        ) {
            DrivingCar(vehicle.vin, vehicle.pictureUrl, restBounds, scrollOffset)
        }
    }
}

private val Vehicle.nameplateText: String
    get() = (modelName?.takeIf { it.isNotBlank() } ?: displayName).uppercase(Locale.ROOT)

@Composable
private fun Nameplate(
    text: String,
    restBounds: Rect,
    barBounds: Rect,
    scrollOffset: () -> Float,
    restColor: Color,
    barColor: Color,
) {
    val measurer = rememberTextMeasurer()
    val style: TextStyle = KamereonTheme.type.nameplate
    val density = LocalDensity.current
    val layout = remember(text, style, density) {
        measurer.measure(text = text, style = style, softWrap = false, maxLines = 1, density = density)
    }
    val ink = remember(layout) { layout.inkBounds(density) }
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val capHeight = ink.height
            val capTop = ink.top

            val restStretchY = restBounds.height * NAMEPLATE_HEIGHT_FRACTION / capHeight
            val restStretchX = (restBounds.width / ink.width)
                .coerceAtMost(restStretchY * MAX_WIDTH_TO_HEIGHT_STRETCH)
            val restLeft = restBounds.left + (restBounds.width - ink.width * restStretchX) / 2f

            val barCapHeight = BarNameplateCapHeight.toPx()
            val barStretchY = barCapHeight / capHeight
            val barStretchX = barStretchY * BAR_NAMEPLATE_WIDTH_TO_HEIGHT_STRETCH
            val barLeft = barBounds.left + Space.screenEdge.toPx()
            val barTop = barBounds.top + (barBounds.height - barCapHeight) / 2f

            val travelScroll = restBounds.height * NAMEPLATE_TRAVEL_SCROLL

            onDrawBehind {
                val progress = (scrollOffset() / travelScroll).coerceIn(0f, 1f)
                withTransform({
                    translate(left = lerp(restLeft, barLeft, progress), top = lerp(restBounds.top, barTop, progress))
                    scale(
                        scaleX = lerp(restStretchX, barStretchX, progress),
                        scaleY = lerp(restStretchY, barStretchY, progress),
                        pivot = Offset.Zero,
                    )
                    translate(left = -ink.left, top = -capTop)
                }) {
                    drawText(layout, color = lerp(restColor, barColor, progress))
                }
            }
        },
    )
}

/**
 * The box that the drawn letters fill. A text layout only reports its line box, which is taller than the
 * letters, and the nameplate has to fit the letters themselves to the banner and to the app bar.
 */
private fun TextLayoutResult.inkBounds(density: Density): Rect {
    val width = size.width.coerceAtLeast(1)
    val height = size.height.coerceAtLeast(1)
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        drawText(this@inkBounds, color = Color.Black)
    }
    val pixels = IntArray(width * height)
    bitmap.readPixels(pixels)

    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        for (x in 0 until width) {
            if (pixels[y * width + x] ushr 24 != 0) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }
    return if (right < left) {
        Rect(0f, 0f, width.toFloat(), height.toFloat())
    } else {
        Rect(left.toFloat(), top.toFloat(), right + 1f, bottom + 1f)
    }
}

@Composable
private fun DrivingCar(key: String, pictureUrl: String?, restBounds: Rect, scrollOffset: () -> Float) {
    val reducedMotion = KamereonTheme.reducedMotion
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val driveIn = remember(key) { Animatable(if (reducedMotion) 0f else DRIVE_IN_START) }
    LaunchedEffect(key) { driveIn.animateTo(0f, spec) }

    val carWidthPx = restBounds.width * CAR_WIDTH_FRACTION
    val carHeightPx = carWidthPx / CarIllustrationAspectRatio
    val travelPx = driveIn.value * carWidthPx
    val density = LocalDensity.current
    val carWidth: Dp = with(density) { carWidthPx.toDp() }
    val carHeight: Dp = with(density) { carHeightPx.toDp() }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (restBounds.left + (restBounds.width - carWidthPx) / 2f).roundToInt(),
                    y = (restBounds.bottom - carHeightPx - scrollOffset()).roundToInt(),
                )
            }
            .size(carWidth, carHeight)
            .graphicsLayer { translationX = travelPx },
        contentAlignment = Alignment.BottomCenter,
    ) {
        CarPicture(pictureUrl, wheelRotation = travelPx / (carWidthPx * ROLL_PER_WHEEL_TURN) * 360f)
    }
}

@Composable
private fun CarPicture(pictureUrl: String?, wheelRotation: Float) {
    val painter = rememberAsyncImagePainter(model = pictureUrl)
    val state by painter.state.collectAsState()
    if (pictureUrl.isNullOrBlank() || state is AsyncImagePainter.State.Error) {
        CarIllustration(modifier = Modifier.fillMaxWidth(), wheelRotation = wheelRotation)
    } else {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
