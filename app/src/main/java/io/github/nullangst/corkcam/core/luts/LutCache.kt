package io.github.nullangst.corkcam.core.luts

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri

/**
 * Loads LUT files from the LUT folder and keeps the last few parsed ones,
 * keyed by file and modification time so an edited file is re-read.
 */
class LutCache(private val resolver: ContentResolver, private val capacity: Int = 4) {

    private val cache = object : LinkedHashMap<String, Lut3d>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lut3d>?) = size > capacity
    }

    @Synchronized
    fun load(uri: Uri, name: String, lastModified: Long): Lut3d {
        val key = "$uri@$lastModified"
        cache[key]?.let { return it }
        val lut = when (name.substringAfterLast('.').lowercase()) {
            "cube" -> resolver.openInputStream(uri)!!.use { CubeParser.parse(it) }
            "3dl" -> resolver.openInputStream(uri)!!.use { ThreeDlParser.parse(it) }
            "png" -> {
                val bmp = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                    ?: throw IllegalArgumentException("could not decode $name")
                val px = IntArray(bmp.width * bmp.height)
                bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                HaldClutParser.parse(px, bmp.width, bmp.height).also { bmp.recycle() }
            }
            else -> throw IllegalArgumentException("$name is not a .cube, .3dl or HaldCLUT .png")
        }
        cache[key] = lut
        return lut
    }

    companion object {
        val EXTENSIONS = setOf("cube", "3dl", "png")
    }
}
