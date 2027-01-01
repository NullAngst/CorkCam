package io.github.nullangst.corkcam.ui.finder

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.ui.FinderColors

private const val DEVELOP_MS = 900

/** Turns a picture into its color negative: inverted, flat, and through the orange of the film's base. */
private val NegativeFilter: ColorFilter = run {
    val contrast = 0.75f
    val base = FinderColors.Negative
    fun row(channel: Int, orange: Float): FloatArray {
        val gain = orange * 0.95f
        return FloatArray(5).also {
            it[channel] = -contrast * gain
            it[4] = 255f * gain * (0.5f + 0.5f * contrast)
        }
    }
    ColorFilter.colorMatrix(ColorMatrix(row(0, base.red) + row(1, base.green) + row(2, base.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

private data class Shown(val picture: ImageBitmap?, val negative: Boolean)

/**
 * The gallery button: your last frame on a piece of film. While a shot
 * develops it's a negative, and then it turns into the picture.
 */
@Composable
fun FilmFrame(last: ImageBitmap?, negative: ImageBitmap?, waiting: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = if (waiting > 0) "Gallery, $waiting processing" else "Gallery"
    Box(
        modifier.background(FinderColors.FilmBase).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // The edge of a strip of film.
            val pitch = size.width / 7f
            val hole = Size(pitch * 0.44f, 5.dp.toPx())
            for (i in 0 until 7) {
                val x = pitch * i + (pitch - hole.width) / 2
                drawRect(FinderColors.Copper, Offset(x, 4.dp.toPx()), hole)
                drawRect(FinderColors.Copper, Offset(x, size.height - 4.dp.toPx() - hole.height), hole)
            }
        }
        Crossfade(
            targetState = if (negative != null) Shown(negative, true) else Shown(last, false),
            animationSpec = tween(DEVELOP_MS),
            modifier = Modifier.align(Alignment.Center).size(60.dp, 36.dp).background(FinderColors.Strip),
            label = "frame",
        ) { s ->
            if (s.picture != null) {
                Image(s.picture, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = if (s.negative) NegativeFilter else null, modifier = Modifier.fillMaxSize())
            }
        }
        if (waiting > 1) {
            Text(
                "$waiting",
                style = FinderText.Button,
                color = FinderColors.Ink,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp)
                    .background(FinderColors.Copper, CircleShape).padding(horizontal = 7.dp),
            )
        }
    }
}
