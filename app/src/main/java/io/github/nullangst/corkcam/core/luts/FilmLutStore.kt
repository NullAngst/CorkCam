package io.github.nullangst.corkcam.core.luts

import android.content.res.AssetManager
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.storage.FolderFile

/**
 * Finds the film simulation table a film profile names: in the LUT folder
 * first, so a better bake can replace a bundled one, then in the app. Keeps
 * the last few, since reading a 33-point `.cube` takes a moment.
 */
class FilmLutStore(private val assets: AssetManager, private val folder: LutCache, private val capacity: Int = 3) {

    /** A table and a key that changes when its file does. */
    class Entry(val lut: FilmLut, val key: String)

    private val cache = object : LinkedHashMap<String, Entry>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > capacity
    }

    /** Null when there is no such file. Throws when there is one that can't be used. */
    @Synchronized
    fun load(name: String, lutFolder: List<FolderFile>): Entry? {
        val file = lutFolder.firstOrNull { it.relativePath == name }
        val key = if (file != null) "${file.uri}@${file.lastModified}" else "asset:$name"
        cache[key]?.let { return it }
        val lut = when {
            file != null -> folder.load(file.uri, file.name, file.lastModified)
            assets.list(Constants.ASSET_FILM_LUTS_DIR)?.contains(name) == true ->
                assets.open("${Constants.ASSET_FILM_LUTS_DIR}/$name").use { CubeParser.parse(it) }
            else -> return null
        }
        return Entry(FilmLut(lut), key).also { cache[key] = it }
    }
}
