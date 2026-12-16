package io.github.nullangst.corkcam.jobs

import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.pipeline.DevelopOptions
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.RecipeSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A frame developed at screen size for the viewer, with the recipe it was developed from. */
class ViewerImage(val bitmap: ImageBitmap, val recipe: Recipe)

/**
 * Develops frames at screen size for the full-screen viewer, sharper than the
 * gallery thumbnails so pinch-zoom has detail to show. Keeps the last few,
 * keyed by recipe, so swiping back and forth doesn't re-develop.
 */
object ViewerImages {

    /** Long edge of a viewer develop: enough for a phone screen at about 2x zoom. */
    private const val LONG_EDGE = 2400
    private val cache = LruCache<String, ViewerImage>(4)

    suspend fun load(frame: FrameFile, app: CorkCamApp = CorkCamApp.instance): ViewerImage {
        val folder = DevelopQueue.storage(app) ?: error("storage folder unavailable")
        val recipe = withContext(Dispatchers.IO) { folder.readRecipe(frame) } ?: Recipe()
        val key = frame.name + "_" + RecipeSchema.toJson(recipe).hashCode()
        cache.get(key)?.let { return it }
        val bmp = DevelopRunner.bitmap(frame.dng, recipe, DevelopOptions(longEdge = LONG_EDGE))
        return ViewerImage(bmp.asImageBitmap(), recipe).also { cache.put(key, it) }
    }

    fun clear() = cache.evictAll()
}
