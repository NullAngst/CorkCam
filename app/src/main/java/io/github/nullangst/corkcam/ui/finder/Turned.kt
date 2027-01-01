package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * Lays content out as if the screen were turned, and draws it turned back by
 * [screenRotation] degrees clockwise so it reads upright. Touches are turned
 * along with it.
 */
fun Modifier.turned(screenRotation: Int): Modifier =
    if (screenRotation == 0) fillMaxSize()
    else fillMaxSize().layout { measurable, c ->
        val p = measurable.measure(Constraints.fixed(c.maxHeight, c.maxWidth))
        layout(c.maxWidth, c.maxHeight) {
            // Turning happens around the middle, so the middles have to line up.
            p.placeWithLayer((c.maxWidth - p.width) / 2, (c.maxHeight - p.height) / 2) {
                rotationZ = screenRotation.toFloat()
            }
        }
    }

fun Modifier.area(a: Area): Modifier = offset(a.left.dp, a.top.dp).size(a.width.dp, a.height.dp)
