package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Formats seconds the way a shutter dial does: 1/250, 1/2, 1", 2". */
fun shutterLabel(seconds: Double): String = when {
    seconds >= 1.0 -> "${if (seconds % 1.0 == 0.0) seconds.toInt().toString() else "%.1f".format(seconds)}\""
    else -> "1/${(1.0 / seconds).roundToInt()}"
}

/** Standard shutter stops for when no body is emulated. */
val PHONE_SHUTTER_STOPS: List<Double> = listOf(
    1.0 / 8000, 1.0 / 4000, 1.0 / 2000, 1.0 / 1000, 1.0 / 500, 1.0 / 250, 1.0 / 125, 1.0 / 60,
    1.0 / 30, 1.0 / 15, 1.0 / 8, 1.0 / 4, 1.0 / 2, 1.0, 2.0, 4.0, 8.0, 15.0, 30.0,
)

val ISO_STOPS = listOf(25, 50, 100, 200, 400, 800, 1600, 3200, 6400, 12800)
val APERTURE_STOPS = listOf(1.4, 1.8, 2.0, 2.8, 4.0, 5.6, 8.0, 11.0, 16.0, 22.0)

/**
 * A horizontal dial: drag sideways to step through [values], with a haptic
 * tick on each detent. Labelled for TalkBack.
 */
@Composable
fun <T> HorizontalDial(
    label: String,
    values: List<T>,
    selected: T,
    format: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val stepPx = with(LocalDensity.current) { 28.dp.toPx() }
    val acc = remember { floatArrayOf(0f) }
    val index = values.indexOf(selected).coerceAtLeast(0)
    Column(
        modifier = modifier
            .height(56.dp)
            .semantics { contentDescription = "$label ${format(selected)}" }
            .pointerInput(values, selected) {
                detectHorizontalDragGestures(onDragEnd = { acc[0] = 0f }) { _, dx ->
                    acc[0] += dx
                    val steps = (acc[0] / stepPx).toInt()
                    if (steps != 0) {
                        acc[0] -= steps * stepPx
                        val next = (values.indexOf(selected) - steps).coerceIn(0, values.lastIndex)
                        if (values[next] != selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(values[next])
                        }
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            for (offset in -2..2) {
                val i = index + offset
                val text = if (i in values.indices) format(values[i]) else ""
                Text(
                    text,
                    style = if (offset == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
                    fontWeight = if (offset == 0) FontWeight.Bold else FontWeight.Normal,
                    color = if (offset == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

/** The nearest dial value to [target] in log terms (for snapping a meter reading onto a dial). */
fun nearestStop(values: List<Double>, target: Double): Double =
    values.minByOrNull { kotlin.math.abs(kotlin.math.ln(it / target)) } ?: target

@Composable
fun DialRow(content: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) { content() }
}
