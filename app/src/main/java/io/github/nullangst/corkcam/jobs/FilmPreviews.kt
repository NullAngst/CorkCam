package io.github.nullangst.corkcam.jobs

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.camera.PreviewPicture
import io.github.nullangst.corkcam.core.camera.PreviewRenderer
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.pipeline.LutPicture
import io.github.nullangst.corkcam.core.pipeline.ViewfinderLut
import io.github.nullangst.corkcam.core.storage.Recipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The film list's pictures: one still of the viewfinder through every film's
 * color table. Working out a table takes a moment and a still doesn't, so the
 * tables are kept, and worked out one per [take] so the first films show up
 * without waiting for the last.
 */
class FilmPreviews(private val renderer: PreviewRenderer, private val app: CorkCamApp = CorkCamApp.instance) {

    /** Null for a film that can't be worked out, so it isn't tried over and over. */
    private val tables = HashMap<String, ViewfinderLut?>()

    fun isReady(styles: List<String>) = tables.keys.containsAll(styles)

    /** What's ready so far. Null when the camera isn't delivering pictures right now. */
    suspend fun take(styles: List<String>, screenRotation: Int): Map<String, ImageBitmap>? {
        styles.firstOrNull { it !in tables }?.let { style ->
            tables[style] = runCatching { DevelopRunner.viewfinderLut(Recipe(mode = EmulationMode.FILM_ONLY, filmStyle = style), app) }
                .onFailure { if (it is CancellationException) throw it else DebugLog.error("viewfinder", "no preview for $style", it) }
                .getOrNull()
        }
        val still = still(renderer) ?: return null
        return withContext(Dispatchers.Default) {
            val upright = still.upright(screenRotation)
            styles.mapNotNull { s -> tables[s]?.let { s to LutPicture.apply(it, upright).toImageBitmap() } }.toMap()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 1000L

        /** The viewfinder's next frame, or null if none comes. */
        private suspend fun still(renderer: PreviewRenderer): PreviewPicture? = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { c -> renderer.picture { if (c.isActive) c.resume(it) } }
        }
    }
}

fun PreviewPicture.toImageBitmap(): ImageBitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
