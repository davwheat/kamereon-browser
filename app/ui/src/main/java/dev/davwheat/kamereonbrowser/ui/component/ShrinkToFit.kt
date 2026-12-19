package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * Scales its single child down, never up, so that it fits the incoming constraints without clipping.
 * For hero numerals at large font sizes and in narrow windows.
 */
@Composable
fun ShrinkToFit(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier, measurePolicy = ShrinkToFitPolicy)
}

private object ShrinkToFitPolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val placeable = measurables.single().measure(Constraints())
        val widthScale = if (constraints.hasBoundedWidth && placeable.width > 0) {
            constraints.maxWidth / placeable.width.toFloat()
        } else {
            1f
        }
        val heightScale = if (constraints.hasBoundedHeight && placeable.height > 0) {
            constraints.maxHeight / placeable.height.toFloat()
        } else {
            1f
        }
        val scale = minOf(1f, widthScale, heightScale)
        val width = (placeable.width * scale).roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (placeable.height * scale).roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width, height) {
            placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
                scaleX = scale
                scaleY = scale
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        measurables.single().maxIntrinsicWidth(Constraints.Infinity)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        scaledHeight(measurables.single(), width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        scaledHeight(measurables.single(), width)

    private fun scaledHeight(child: IntrinsicMeasurable, width: Int): Int {
        val naturalWidth = child.maxIntrinsicWidth(Constraints.Infinity)
        val naturalHeight = child.maxIntrinsicHeight(Constraints.Infinity)
        val scale = if (width == Constraints.Infinity || naturalWidth <= width) 1f else width / naturalWidth.toFloat()
        return (naturalHeight * scale).roundToInt()
    }
}
