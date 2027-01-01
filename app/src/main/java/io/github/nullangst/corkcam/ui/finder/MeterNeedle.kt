package io.github.nullangst.corkcam.ui.finder

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.core.emulation.MeterScale
import io.github.nullangst.corkcam.ui.FinderColors
import kotlin.math.abs

/** Room at both ends of the scale for the red. */
private val END = 46.dp
private val RED = 22.dp
/** How far the needle reaches into the picture. */
private val REACH = 28.dp

/**
 * The f-stop scale with its needle, along the bottom of the frame or up its
 * right side with the widest stop at the bottom. In the red, the lens can't
 * open or close far enough. When the camera has aperture priority, tapping a
 * stop holds the needle there.
 */
@Composable
fun MeterNeedle(reading: MeterReading, vertical: Boolean, onHold: (Double) -> Unit, modifier: Modifier = Modifier) {
    val scale = reading.scale
    val at by animateFloatAsState(
        reading.scale.position(reading.fStop).toFloat(),
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "needle",
    )
    val measurer = rememberTextMeasurer()
    val marks = scale.stops.map { it to MeterScale.mark(it) }
    val near = if (reading.outside == 0) scale.nearest(reading.fStop) else null
    val hold by rememberUpdatedState(onHold)
    val description = buildString {
        append("The meter reads f/").append(MeterScale.mark(reading.fStop))
        if (reading.outside < 0) append(", too dark for this lens")
        if (reading.outside > 0) append(", too bright for this lens")
        if (reading.held) append(", held")
    }
    Canvas(
        modifier.semantics { contentDescription = description }.pointerInput(scale, vertical, reading.canHold) {
            if (!reading.canHold) return@pointerInput
            detectTapGestures { p ->
                val t = along(if (vertical) p.y else p.x, if (vertical) size.height.toFloat() else size.width.toFloat(), vertical)
                hold(scale.stops.minBy { abs(scale.position(it) - t) })
            }
        },
    ) {
        val length = if (vertical) size.height else size.width
        val red = RED.toPx()
        val thick = 6.dp.toPx()
        val tick = 2.dp.toPx()
        if (vertical) {
            drawRect(FinderColors.Red, Offset.Zero, Size(thick, red))
            drawRect(FinderColors.Red, Offset(0f, length - red), Size(thick, red))
        } else {
            drawRect(FinderColors.Red, Offset.Zero, Size(red, thick))
            drawRect(FinderColors.Red, Offset(length - red, 0f), Size(red, thick))
        }
        for ((stop, mark) in marks) {
            val p = place(scale.position(stop).toFloat(), length, vertical)
            val text = measurer.measure(mark, FinderText.Scale)
            val color = if (stop == near) FinderColors.Glow else FinderColors.Cream
            if (vertical) {
                drawRect(FinderColors.Cream, Offset(0f, p - tick / 2), Size(thick, tick))
                drawText(text, color, Offset(thick + 8.dp.toPx(), p - text.size.height / 2f))
            } else {
                drawRect(FinderColors.Cream, Offset(p - tick / 2, 0f), Size(tick, thick))
                drawText(text, color, Offset(p - text.size.width / 2f, thick + 4.dp.toPx()))
            }
        }
        val n = when {
            reading.outside < 0 -> if (vertical) length - red / 2 else red / 2
            reading.outside > 0 -> if (vertical) red / 2 else length - red / 2
            else -> place(at, length, vertical).coerceIn(red / 2, length - red / 2)
        }
        val w = 3.dp.toPx()
        val reach = REACH.toPx()
        if (vertical) drawRect(FinderColors.Needle, Offset(-reach, n - w / 2), Size(reach + thick, w))
        else drawRect(FinderColors.Needle, Offset(n - w / 2, -reach), Size(w, reach + thick))
    }
}

/** Pixels along the scale for a [position] of 0 (widest) to 1 (narrowest). */
private fun Density.place(position: Float, length: Float, vertical: Boolean): Float {
    val end = END.toPx()
    val t = end + position * (length - 2 * end)
    return if (vertical) length - t else t
}

/** The other way round: what position a tap is at. */
private fun Density.along(pixels: Float, length: Float, vertical: Boolean): Double {
    val end = END.toPx()
    return (((if (vertical) length - pixels else pixels) - end) / (length - 2 * end)).toDouble()
}
