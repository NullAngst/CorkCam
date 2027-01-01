package io.github.nullangst.corkcam.ui.finder

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.R
import io.github.nullangst.corkcam.core.camera.FlashSetting
import io.github.nullangst.corkcam.ui.FinderColors

/** The cartridge: what's loaded, and the way to the film list. */
@Composable
fun FilmButton(film: FilmChoice?, open: Boolean, stacked: Boolean, narrow: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = film?.label
    val color = if (open) FinderColors.Glow else FinderColors.Cream
    val m = modifier.button("Film: ${label?.name ?: "none"} ${label?.box ?: ""}".trim(), open, onClick)
    val cartridge = label?.let { Color(it.color) } ?: FinderColors.Muted
    if (stacked) {
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilmCartridge(cartridge)
            TwoLines(label?.name ?: "No film", label?.box ?: "", color, Alignment.CenterHorizontally)
        }
    } else {
        Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            FilmCartridge(cartridge, if (narrow) Modifier.size(36.dp, 44.dp) else Modifier)
            TwoLines(label?.name ?: "No film", label?.box ?: "", color)
        }
    }
}

/** The lens on the camera, and the way to the lens list. */
@Composable
fun LensButton(lens: LensChoice?, open: Boolean, stacked: Boolean, narrow: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = if (open) FinderColors.Glow else FinderColors.Cream
    val m = modifier.button("Lens: ${lens?.title ?: "none"} ${lens?.detail ?: ""}".trim(), open, onClick)
    if (stacked) {
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LensGlass(lens?.glass ?: 0.5f)
            TwoLines(lens?.title ?: "", lens?.detail ?: "", color, Alignment.CenterHorizontally)
        }
    } else {
        Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            TwoLines(lens?.title ?: "", lens?.detail ?: "", color, Alignment.End)
            LensGlass(lens?.glass ?: 0.5f, modifier = if (narrow) Modifier.size(42.dp) else Modifier)
        }
    }
}

private fun Modifier.button(description: String, open: Boolean, onClick: () -> Unit) =
    clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {
        contentDescription = description
        selected = open
    }

@Composable
fun ShutterButton(ready: Boolean, shooting: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val disc = if (shooting) FinderColors.Copper else if (ready) FinderColors.Cream else FinderColors.Muted.copy(alpha = 0.5f)
    Canvas(
        modifier.clip(CircleShape).clickable(enabled = ready, role = Role.Button, onClick = onClick).semantics { contentDescription = "Shutter" },
    ) {
        val r = size.minDimension / 2
        drawCircle(FinderColors.Cream, r - 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
        drawCircle(disc, r - 7.dp.toPx())
    }
}

@Composable
fun FlashButton(flash: FlashSetting, onClick: () -> Unit) = IconButton(
    when (flash) {
        FlashSetting.OFF -> R.drawable.ic_finder_flash_off
        FlashSetting.ON -> R.drawable.ic_finder_flash_on
        FlashSetting.AUTO -> R.drawable.ic_finder_flash_auto
    },
    "Flash ${flash.label.lowercase()}", onClick,
)

@Composable
fun TimerButton(seconds: Int, onClick: () -> Unit) =
    IconButton(R.drawable.ic_finder_timer, if (seconds == 0) "Self-timer off" else "Self-timer $seconds seconds", onClick, if (seconds == 0) null else "$seconds")

@Composable
fun SettingsButton(onClick: () -> Unit) = IconButton(R.drawable.ic_finder_settings, "Settings", onClick)

@Composable
private fun IconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, badge: String? = null) {
    Box(
        // Narrower than tall, so the whole row fits on a small phone with bigger text.
        Modifier.size(44.dp, 48.dp).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        badge?.let { Text(it, style = FinderText.Button, color = FinderColors.Glow, modifier = Modifier.align(Alignment.BottomEnd)) }
    }
}

/** Two lines of text that are a button. */
@Composable
fun TextButton(state: TextButtonState, onClick: () -> Unit) {
    val color = if (state.on) FinderColors.Glow else FinderColors.Cream
    Column(
        Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {
            contentDescription = "${state.title} ${state.detail}"
            selected = state.on
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(state.title, style = FinderText.Button, color = color, maxLines = 1)
        Text(state.detail, style = FinderText.Button, color = color, maxLines = 1)
    }
}
