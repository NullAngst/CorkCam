package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

private val Cap = Color(0xFF5A524A)
private val Spool = Color(0xFF1A1613)
private val SpoolEdge = Color(0xFF8A7E70)
private val Leader = Color(0xFF6B3D1C)
private const val WIDTH = 46f
private const val HEIGHT = 56f

/** A 35mm cartridge with its label in [label]'s color and the film sticking out. */
@Composable
fun FilmCartridge(label: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(WIDTH.dp, HEIGHT.dp)) {
        // Drawn on a 46 by 56 grid.
        scale(size.width / WIDTH, size.height / HEIGHT, Offset.Zero) {
            box(Spool, 11f, 1f, 10f, 7f, 1.5f)
            drawRoundRect(SpoolEdge, Offset(11f, 1f), Size(10f, 7f), CornerRadius(1.5f), style = Stroke(1f))
            box(Cap, 2f, 7f, 28f, 5f, 1.5f)
            box(label, 3f, 12f, 26f, 36f)
            box(Color.Black.copy(alpha = 0.22f), 3f, 12f, 5f, 36f)
            box(Color.Black.copy(alpha = 0.5f), 3f, 34f, 26f, 6f)
            box(Cap, 2f, 48f, 28f, 5f, 1.5f)
            drawPath(
                Path().apply {
                    moveTo(29f, 13f)
                    lineTo(44f, 13f)
                    lineTo(44f, 33f)
                    cubicTo(39f, 33f, 38f, 47f, 29f, 47f)
                    close()
                },
                Leader,
            )
            for ((x, y) in listOf(31.5f to 15.5f, 37f to 15.5f, 31.5f to 41f)) box(Color.Black, x, y, 3f, 2.5f)
        }
    }
}

private fun DrawScope.box(color: Color, x: Float, y: Float, w: Float, h: Float, corner: Float = 0f) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(corner))
