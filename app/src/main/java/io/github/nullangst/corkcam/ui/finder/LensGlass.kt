package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors
import kotlin.math.pow

private val Barrel = Color(0xFF0A0908)
private val Rim = Color(0xFF4A4239)
private val FilterRing = Color(0xFF2B2520)

/** The front of a lens, with the coating's reflections on its glass. [glass] is the glass's share of the diameter. */
@Composable
fun LensGlass(glass: Float, selected: Boolean = false, modifier: Modifier = Modifier) {
    Canvas(modifier.size(52.dp)) {
        val r = size.minDimension / 2
        drawCircle(Barrel, r)
        drawCircle(FilterRing, r - 3.dp.toPx(), style = Stroke(4.dp.toPx()))
        drawCircle(Rim, r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        val g = r * glass
        val corner = Offset(center.x - g, center.y - g)
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFE7B98A), 0.08f to Color(0xFFE7B98A), 0.26f to Color(0xFF7C4A5E), 0.58f to Color(0xFF2A2038), 1f to Color(0xFF0B0A10),
                center = Offset(corner.x + 0.34f * 2 * g, corner.y + 0.30f * 2 * g),
                radius = 0.96f * 2 * g,
            ),
            g,
        )
        if (selected) drawCircle(FinderColors.Needle, r + 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
    }
}

/** How big to draw the glass: a longer or faster lens needs a wider front. */
fun glassShare(focalMm: Double, widestStop: Double): Float =
    (0.22 + 0.42 * ((focalMm / widestStop) / 50.0).pow(0.6)).coerceIn(0.28, 0.66).toFloat()
