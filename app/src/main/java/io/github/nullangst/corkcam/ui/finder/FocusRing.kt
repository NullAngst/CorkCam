package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors
import kotlin.math.roundToInt

/** Closest focus the ring goes to, in diopters: 10 cm. */
const val CLOSEST_FOCUS = 10f
private val PER_DIOPTER = 90.dp

/** A lens's focusing ring along the bottom of the picture: infinity at the left end, 10 cm at the right. */
@Composable
fun FocusRing(diopters: Float, onFocus: (Float) -> Unit, modifier: Modifier = Modifier) {
    val perDiopter = with(LocalDensity.current) { PER_DIOPTER.toPx() }
    val now by rememberUpdatedState(diopters)
    val report by rememberUpdatedState(onFocus)
    val drag = rememberDraggableState { delta -> report((now - delta / perDiopter).coerceIn(0f, CLOSEST_FOCUS)) }
    val measurer = rememberTextMeasurer()
    val label = focusLabel(diopters)
    Canvas(
        modifier.background(Color.Black.copy(alpha = 0.62f)).draggable(drag, Orientation.Horizontal).semantics {
            contentDescription = "Focus distance"
            stateDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(diopters, 0f..CLOSEST_FOCUS)
            setProgress { report(it.coerceIn(0f, CLOSEST_FOCUS)); true }
        },
    ) {
        // A tick every fifth of a diopter, longer on the whole ones.
        for (i in 0..(CLOSEST_FOCUS * 5).toInt()) {
            val x = center.x + (i / 5f - diopters) * perDiopter
            if (x < 0 || x > size.width) continue
            val h = (if (i % 5 == 0) 14 else 8).dp.toPx()
            drawRect(FinderColors.Muted, Offset(x - 1.dp.toPx(), size.height - h), Size(2.dp.toPx(), h))
        }
        drawRect(FinderColors.Needle, Offset(center.x - 1.5.dp.toPx(), size.height - 20.dp.toPx()), Size(3.dp.toPx(), 20.dp.toPx()))
        val text = measurer.measure(label, FinderText.Note)
        drawText(text, Color.White, Offset(center.x - text.size.width / 2f, 3.dp.toPx()))
    }
}

/** 0 is infinity; then 5 m, 1.2 m, 45 cm. */
fun focusLabel(diopters: Float): String {
    if (diopters < 0.05f) return "∞"
    val m = 1f / diopters
    return if (m >= 1f) "${"%.1f".format(m).removeSuffix(".0")} m" else "${(m * 100).roundToInt()} cm"
}
