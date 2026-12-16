package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Darkens the viewfinder outside the frame (3:2 for a 35mm body) and draws
 * the frame lines, optional thirds grid and the focus-screen circle.
 */
@Composable
fun FrameOverlay(frameAspect: Float?, grid: Boolean, focusScreen: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        var w = size.width
        var h = size.height
        if (frameAspect != null) {
            // Portrait viewfinder: the frame is taller than wide.
            val target = 1f / frameAspect
            if (w / h > target) w = h * target else h = w / target
        }
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        val shade = Color.Black.copy(alpha = 0.55f)
        if (frameAspect != null) {
            drawRect(shade, Offset.Zero, Size(size.width, top))
            drawRect(shade, Offset(0f, top + h), Size(size.width, size.height - top - h))
            drawRect(shade, Offset(0f, top), Size(left, h))
            drawRect(shade, Offset(left + w, top), Size(size.width - left - w, h))
            drawRect(Color.White.copy(alpha = 0.7f), Offset(left, top), Size(w, h), style = Stroke(1.dp.toPx()))
        }
        if (grid) {
            val line = Color.White.copy(alpha = 0.35f)
            for (i in 1..2) {
                drawLine(line, Offset(left + w * i / 3, top), Offset(left + w * i / 3, top + h), 1.dp.toPx())
                drawLine(line, Offset(left, top + h * i / 3), Offset(left + w, top + h * i / 3), 1.dp.toPx())
            }
        }
        if (focusScreen) {
            val c = Offset(left + w / 2, top + h / 2)
            val r = minOf(w, h) * 0.09f
            drawCircle(Color.White.copy(alpha = 0.6f), r, c, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.35f), r * 1.6f, c, style = Stroke(1.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.dp.toPx())
        }
    }
}

/** A small luminance histogram, 64 bins. */
@Composable
fun Histogram(bins: IntArray, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 120.dp, height = 48.dp)) {
        drawRect(Color.Black.copy(alpha = 0.35f))
        val max = (bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
        val bw = size.width / bins.size
        val path = Path().apply {
            moveTo(0f, size.height)
            bins.forEachIndexed { i, v -> lineTo(i * bw, size.height - size.height * (v / max)) }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, Color.White.copy(alpha = 0.75f))
    }
}

/** A horizon line that turns copper when level within a degree. */
@Composable
fun LevelIndicator(rollDegrees: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val level = abs(rollDegrees) < 1f
        val color = if (level) Color(0xFFC8733A) else Color.White.copy(alpha = 0.7f)
        val c = Offset(size.width / 2, size.height / 2)
        val len = size.width * 0.18f
        rotate(-rollDegrees, c) {
            drawLine(color, Offset(c.x - len, c.y), Offset(c.x + len, c.y), 2.dp.toPx())
        }
    }
}
