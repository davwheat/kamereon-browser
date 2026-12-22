package dev.davwheat.kamereonbrowser.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star

/**
 * The expressive shapes, by meaning. A shape says what state the car is in before the text is read,
 * so each state keeps one shape across the whole app.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object StateShapes {
    /** Like the Material cookies, but with an even number of points so that they can alternate as the battery empties. */
    val Resting: RoundedPolygon by lazy {
        RoundedPolygon.star(
            numVerticesPerRadius = 10,
            innerRadius = 0.8f,
            rounding = CornerRounding(radius = 0.5f),
        ).normalized()
    }
    val PluggedIn: RoundedPolygon get() = MaterialShapes.Cookie12Sided
    val Charging: RoundedPolygon get() = MaterialShapes.SoftBurst
    val ClimateOn: RoundedPolygon get() = MaterialShapes.Sunny
    val ClimateOff: RoundedPolygon get() = MaterialShapes.Circle
    val Located: RoundedPolygon get() = MaterialShapes.Gem
    val Empty: RoundedPolygon get() = MaterialShapes.Ghostish
    val Unsupported: RoundedPolygon get() = MaterialShapes.Slanted
    val Failed: RoundedPolygon get() = MaterialShapes.SoftBoom
    val Welcome: RoundedPolygon get() = MaterialShapes.Flower
    val Demo: RoundedPolygon get() = MaterialShapes.Clover4Leaf
    val Inspector: RoundedPolygon get() = MaterialShapes.PixelCircle
}

// A spatial spring overshoots its target. A little extrapolation makes the morph feel elastic;
// more than this folds the outline over itself.
internal const val MORPH_OVERSHOOT = 0.15f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class MorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        morph.toPath(progress = progress.coerceIn(-MORPH_OVERSHOOT, 1f + MORPH_OVERSHOOT), path = path)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}
