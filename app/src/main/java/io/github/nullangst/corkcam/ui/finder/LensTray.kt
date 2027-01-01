package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors

/** The lens list. While it's open the viewfinder shows how much each longer lens would take in. */
@Composable
fun LensTray(state: FinderState, vertical: Boolean, onLens: (String) -> Unit, onLook: () -> Unit, modifier: Modifier = Modifier) {
    TrayList(vertical, state.lenses.indexOfFirst { it.id == state.lensId }, state.lookName, onLook, modifier, state.lenses.size) { i ->
        val lens = state.lenses[i]
        val selected = lens.id == state.lensId
        val color = if (selected) FinderColors.Glow else FinderColors.Cream
        val description = "${lens.title} ${lens.detail}"
        if (vertical) {
            TrayRow(description, selected, { onLens(lens.id) }, Modifier.size(138.dp, 70.dp)) {
                LensGlass(lens.glass, selected)
                TwoLines(lens.title, lens.detail, color)
            }
        } else {
            TrayColumn(description, selected, { onLens(lens.id) }, Modifier.size(72.dp, 100.dp), Alignment.CenterHorizontally) {
                LensGlass(lens.glass, selected, Modifier.size(48.dp))
                TwoLines(lens.title, lens.detail, color, Alignment.CenterHorizontally)
            }
        }
    }
}

/** A longer lens's view inside the picture, as shares of its width and height. */
data class LensLine(val label: String, val share: Float)

/** The frame lines for every lens in the list that's longer than the one on the camera. */
fun lensLines(state: FinderState): List<LensLine> {
    val current = state.lens ?: return emptyList()
    return state.lenses.filter { it.focalMm > current.focalMm * 1.05 }
        .distinctBy { it.title }
        .sortedBy { it.focalMm }
        .map { LensLine(it.title, (current.focalMm / it.focalMm).toFloat()) }
}
