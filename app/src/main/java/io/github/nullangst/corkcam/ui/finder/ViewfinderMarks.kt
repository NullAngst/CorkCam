package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors
import kotlin.math.abs

/** Everything drawn over the picture: focusing circles, grid, level, lens lines, histogram and messages. */
@Composable
fun ViewfinderMarks(state: FinderState, onFocus: (Float) -> Unit, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val lines = if (state.tray == Tray.LENS) lensLines(state) else emptyList()
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            if (state.grid) grid()
            if (state.splitImage) splitImage()
            state.lean?.let { level(it) }
            lines.forEach { lensLine(it, measurer) }
        }
        state.histogram?.let { Histogram(it, Modifier.align(Alignment.TopStart).padding(8.dp)) }
        state.debug?.let { Text(it, style = FinderText.Button, color = Color(0xFFFF8A75), modifier = Modifier.align(Alignment.TopEnd).chip().padding(horizontal = 8.dp)) }
        if (state.countdown > 0) Text("${state.countdown}", style = FinderText.Countdown, color = Color.White, modifier = Modifier.align(Alignment.Center))

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            state.messages.forEach {
                Text(it, style = FinderText.Button, color = Color(0xFFFFD0A0), modifier = Modifier.fillMaxWidth().chip().padding(horizontal = 12.dp, vertical = 5.dp))
            }
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.notes.forEach { Text(it, style = FinderText.Note, color = Color.White, modifier = Modifier.chip().padding(horizontal = 9.dp, vertical = 2.dp)) }
                Box(Modifier.weight(1f))
                val outside = state.reading?.outside ?: 0
                if (outside != 0) {
                    Text(
                        if (outside < 0) "Too dark" else "Too bright",
                        style = FinderText.Note,
                        color = Color.White,
                        modifier = Modifier.background(FinderColors.Warning).padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            state.focus?.let { FocusRing(it, onFocus, Modifier.fillMaxWidth().height(48.dp)) }
        }
    }
}

private fun Modifier.chip() = background(Color.Black.copy(alpha = 0.62f))

private fun DrawScope.grid() {
    val line = Color.White.copy(alpha = 0.35f)
    for (i in 1..2) {
        drawLine(line, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.dp.toPx())
        drawLine(line, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.dp.toPx())
    }
}

/** The split image and the microprism collar of an SLR's focusing screen. */
private fun DrawScope.splitImage() {
    val r = 25.dp.toPx()
    val thin = Stroke(1.dp.toPx())
    drawCircle(Color.White.copy(alpha = 0.75f), r, style = thin)
    drawCircle(Color.White.copy(alpha = 0.4f), 42.dp.toPx(), style = thin)
    drawLine(Color.White.copy(alpha = 0.75f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1.dp.toPx())
}

/** A horizon line, turned by [lean] degrees to stay level while the phone leans. It turns copper within a degree. */
private fun DrawScope.level(lean: Float) {
    val half = minOf(size.width, size.height) * 0.3f
    rotate(lean, center) {
        drawLine(
            if (abs(lean) < 1f) FinderColors.Needle else Color.White.copy(alpha = 0.7f),
            Offset(center.x - half, center.y), Offset(center.x + half, center.y), 2.dp.toPx(),
        )
    }
}

private fun DrawScope.lensLine(line: LensLine, measurer: TextMeasurer) {
    val box = Size(size.width * line.share, size.height * line.share)
    val corner = Offset(center.x - box.width / 2, center.y - box.height / 2)
    drawRect(Color.White, corner, box, style = Stroke(2.5.dp.toPx()))
    val text = measurer.measure(line.label, FinderText.Note)
    val pad = 8.dp.toPx()
    val label = Offset(corner.x - 1.dp.toPx(), corner.y + box.height + 4.dp.toPx())
    drawRect(FinderColors.Cream, label, Size(text.size.width + 2 * pad, text.size.height + 4.dp.toPx()))
    drawText(text, FinderColors.Ink, Offset(label.x + pad, label.y + 2.dp.toPx()))
}

/** A small brightness histogram, 64 bins. */
@Composable
private fun Histogram(bins: IntArray, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 104.dp, height = 40.dp)) {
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
