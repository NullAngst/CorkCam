package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors

/**
 * The film list: what the viewfinder would look like on each film. In Grain
 * mode film doesn't change the colors, so the cartridges are shown instead.
 */
@Composable
fun FilmTray(state: FinderState, vertical: Boolean, onFilm: (String) -> Unit, onLook: () -> Unit, modifier: Modifier = Modifier) {
    TrayList(vertical, state.films.indexOfFirst { it.id == state.filmId }, state.lookName, onLook, modifier, state.films.size) { i ->
        val film = state.films[i]
        val selected = film.id == state.filmId
        val color = if (selected) FinderColors.Glow else FinderColors.Cream
        val detail = film.label.box + if (film.hasWarnings) " !" else ""
        val description = "${film.label.name} ${film.label.box}" + if (film.hasWarnings) ", some of its style was skipped" else ""
        if (vertical) {
            TrayRow(description, selected, { onFilm(film.id) }, Modifier.size(138.dp, 64.dp)) {
                Preview(state.previews[film.id], film, selected, Modifier.size(60.dp, 40.dp))
                TwoLines(film.label.name, detail, color)
            }
        } else {
            TrayColumn(description, selected, { onFilm(film.id) }, Modifier.size(70.dp, 100.dp), Alignment.Start) {
                Preview(state.previews[film.id], film, selected, Modifier.size(70.dp, 48.dp))
                TwoLines(film.label.name, detail, color)
            }
        }
    }
}

@Composable
private fun Preview(picture: ImageBitmap?, film: FilmChoice, selected: Boolean, modifier: Modifier) {
    Box(
        modifier.background(FinderColors.Strip).then(if (selected) Modifier.border(3.dp, FinderColors.Needle) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (picture != null) {
            Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (selected) Box(Modifier.fillMaxSize().border(3.dp, FinderColors.Needle))
        } else {
            FilmCartridge(Color(film.label.color), Modifier.size(28.dp, 34.dp))
        }
    }
}
