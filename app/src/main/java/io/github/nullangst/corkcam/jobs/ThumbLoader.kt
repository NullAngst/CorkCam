package io.github.nullangst.corkcam.jobs

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Decodes gallery thumbnails off the main thread and keeps recent ones in memory. */
object ThumbLoader {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun cached(file: File): ImageBitmap? = cache.get(file.path)

    suspend fun load(file: File): ImageBitmap? {
        cache.get(file.path)?.let { return it }
        return withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(file.path)?.asImageBitmap()?.also { cache.put(file.path, it) }
        }
    }
}
