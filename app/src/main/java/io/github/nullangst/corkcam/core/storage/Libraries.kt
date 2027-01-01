package io.github.nullangst.corkcam.core.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.BodyProfile
import io.github.nullangst.corkcam.core.emulation.CameraProfileReader
import io.github.nullangst.corkcam.core.emulation.FilmProfile
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.styles.DtStyle
import io.github.nullangst.corkcam.core.styles.DtstyleReader
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import io.github.nullangst.corkcam.core.styles.StyleSource
import java.io.InputStream

/** A file that failed to load, shown in settings with its error. */
class LoadError(val name: String, val message: String)

/** Bodies and lenses. An id that isn't there any more gets the default body or lens, never just the first in the list. */
class CameraProfiles(val bodies: List<BodyProfile>, val lenses: List<LensProfile>, val errors: List<LoadError>) {
    fun body(id: String) = bodies.firstOrNull { it.id == id } ?: bodies.firstOrNull { it.id == Constants.BUNDLED_BODY_ID } ?: bodies.first()
    fun lens(id: String) = lenses.firstOrNull { it.id == id } ?: lenses.firstOrNull { it.id == Constants.BUNDLED_LENS_ID } ?: lenses.first()
}

/** Loads styles, film profiles and camera profiles: bundled assets first, then the user's folders, which win. */
object Libraries {

    private const val STYLE_SUFFIX = ".dtstyle"
    private const val FILM_SUFFIX = ".film.json"

    fun loadStyles(context: Context, profileUri: String): Pair<StyleLibrary, List<LoadError>> {
        val styles = mutableListOf<DtStyle>()
        val films = mutableListOf<FilmProfile>()
        val errors = mutableListOf<LoadError>()
        fun take(name: String, source: StyleSource, open: () -> InputStream) {
            runCatching {
                when {
                    name.endsWith(STYLE_SUFFIX, ignoreCase = true) -> open().use { styles += DtstyleReader.read(it, source, name) }
                    name.endsWith(FILM_SUFFIX, ignoreCase = true) -> open().use { films += FilmProfile.parse(it.reader().readText()) }
                }
            }.onFailure { errors += LoadError(name, it.message ?: "unreadable") }
        }
        val assets = context.assets
        assets.list(Constants.ASSET_STYLES_DIR)?.sorted()?.forEach { name ->
            take(name, StyleSource.BUNDLED) { assets.open("${Constants.ASSET_STYLES_DIR}/$name") }
        }
        if (FolderGrants.isGranted(context.contentResolver, profileUri, write = false)) {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(profileUri))
            for (f in FolderGrants.scan(tree, setOf(STYLE_SUFFIX.drop(1), FILM_SUFFIX.drop(1)))) {
                take(f.relativePath, StyleSource.FOLDER) { context.contentResolver.openInputStream(f.uri)!! }
            }
        }
        return StyleLibrary(styles, films) to errors
    }

    fun loadCameraProfiles(context: Context, folderUri: String): CameraProfiles {
        val bodies = LinkedHashMap<String, BodyProfile>()
        val lenses = LinkedHashMap<String, LensProfile>()
        val errors = mutableListOf<LoadError>()
        fun take(name: String, text: String) {
            runCatching {
                when {
                    name.endsWith(".body.json") -> CameraProfileReader.parseBody(text).let { bodies[it.id] = it }
                    name.endsWith(".lens.json") -> CameraProfileReader.parseLens(text).let { lenses[it.id] = it }
                }
            }.onFailure { errors += LoadError(name, it.message ?: "unreadable") }
        }
        val assets = context.assets
        assets.list(Constants.ASSET_PROFILES_DIR)?.forEach { name ->
            take(name, assets.open("${Constants.ASSET_PROFILES_DIR}/$name").use { it.reader().readText() })
        }
        if (FolderGrants.isGranted(context.contentResolver, folderUri, write = false)) {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
            for (f in FolderGrants.scan(tree, setOf("json"))) {
                val text = runCatching { context.contentResolver.openInputStream(f.uri)!!.use { it.reader().readText() } }.getOrNull()
                if (text != null) take(f.relativePath, text) else errors += LoadError(f.relativePath, "unreadable")
            }
        }
        return CameraProfiles(
            bodies.values.sortedBy { it.name },
            lenses.values.sortedWith(compareBy({ it.focalMm }, { -it.apertureMax })),
            errors,
        )
    }

    /** Copies the bundled styles and film profiles into the profile folder, so Darktable can open them. */
    fun copyBundledStyles(context: Context, profileUri: String): Int {
        val tree = DocumentFile.fromTreeUri(context, Uri.parse(profileUri)) ?: return 0
        val there = DocumentListing.children(context.contentResolver, tree).map { it.name }.toSet()
        var n = 0
        context.assets.list(Constants.ASSET_STYLES_DIR)?.filter { it !in there }?.forEach { name ->
            val type = if (name.endsWith(FILM_SUFFIX)) "application/json" else Constants.STYLE_FILE_TYPE
            val f = tree.createFile(type, name) ?: return@forEach
            context.contentResolver.openOutputStream(f.uri)!!.use { out ->
                context.assets.open("${Constants.ASSET_STYLES_DIR}/$name").use { it.copyTo(out) }
            }
            n++
        }
        return n
    }
}
