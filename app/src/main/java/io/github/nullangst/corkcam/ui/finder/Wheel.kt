package io.github.nullangst.corkcam.ui.finder

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors
import kotlin.math.roundToInt

private val STEP_ACROSS = 64.dp
private val STEP_DOWN = 44.dp

/**
 * The thumb wheel. Drag it or tap a number; the one on copper is set. It clicks
 * at every step. Past A there's the speed Auto picked, and past that the M that
 * switches Manual on.
 */
@Composable
fun Wheel(model: WheelModel, vertical: Boolean, onPick: (Int) -> Unit, onManual: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val step = with(LocalDensity.current) { (if (vertical) STEP_DOWN else STEP_ACROSS).toPx() }
    val now by rememberUpdatedState(model)
    val pick by rememberUpdatedState(onPick)
    /** Where the wheel stands, in steps, while a finger is on it. */
    var held by remember(model.kind) { mutableStateOf<Float?>(null) }
    val resting = remember(model.kind) { Animatable(model.selected.toFloat()) }
    LaunchedEffect(model.selected, held == null, resting) { if (held == null) resting.animateTo(model.selected.toFloat()) }

    val drag = rememberDraggableState { delta ->
        val to = ((held ?: now.selected.toFloat()) - delta / step).coerceIn(0f, now.items.lastIndex.toFloat())
        held = to
        val i = to.roundToInt()
        if (i != now.selected) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pick(i)
        }
    }
    val place = Modifier.offset {
        val along = -((held ?: resting.value) * step).roundToInt()
        if (vertical) IntOffset(0, along) else IntOffset(along, 0)
    }

    Box(
        modifier.clipToBounds().background(FinderColors.Strip).draggable(
            drag,
            if (vertical) Orientation.Vertical else Orientation.Horizontal,
            onDragStopped = {
                resting.snapTo(held ?: now.selected.toFloat())
                held = null
            },
        ),
    ) {
        Box(Modifier.align(Alignment.Center).step(vertical).background(FinderColors.Copper))
        Box(place.align(Alignment.Center)) {
            model.picked?.let { Cell(-1, vertical, it, "Auto picked $it", FinderColors.Glow, FinderText.Picked) }
            model.manual?.let { on ->
                Cell(-2, vertical, "M", if (on) "Manual is on" else "Switch to Manual", if (on) FinderColors.Glow else FinderColors.Muted, FinderText.Dial, selected = on, onClick = onManual)
            }
            model.items.forEachIndexed { i, item ->
                key(i) {
                    val set = i == model.selected
                    Cell(i, vertical, item.label, item.description, if (set) FinderColors.Ink else FinderColors.Muted, FinderText.Dial, selected = set) { onPick(i) }
                }
            }
        }
    }
}

private fun Modifier.step(vertical: Boolean) =
    if (vertical) fillMaxWidth().height(STEP_DOWN) else width(STEP_ACROSS).fillMaxHeight()

/** One step of the wheel, [at] steps from the first. */
@Composable
private fun BoxScope.Cell(
    at: Int,
    vertical: Boolean,
    label: String,
    description: String,
    color: Color,
    style: TextStyle,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Box(
        Modifier.align(Alignment.Center)
            .offset(x = if (vertical) 0.dp else STEP_ACROSS * at, y = if (vertical) STEP_DOWN * at else 0.dp)
            .step(vertical)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = style, color = color, maxLines = 1, softWrap = false)
    }
}
