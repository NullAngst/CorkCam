package io.github.nullangst.corkcam.core.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.BodyProfile
import io.github.nullangst.corkcam.core.emulation.CameraProfileReader
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.styles.DtStyle
import io.github.nullangst.corkcam.core.styles.DtstyleReader
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import io.github.nullangst.corkcam.core.styles.StyleSource

/** A file that failed to load, shown in settings with its error. */
class LoadError(val name: String, val message: String)

class CameraProfiles(val bodies: List<BodyProfile>, val lenses: List<LensProfile>, val errors: List<LoadError>) {
    fun body(id: String) = bodies.firstOrNull { it.id == id } ?: bodies.first()
    fun lens(id: String) = lenses.firstOrNull { it.id == id } ?: lenses.first()
}

/** Loads styles and camera profiles: bundled assets first, then the user's folders, which win. */
object Libraries {

    fun loadStyles(context: Context, profileUri: String): Pair<StyleLibrary, List<LoadError>> {
        val styles = mutableListOf<DtStyle>()
        val errors = mutableListOf<LoadError>()
        val assets = context.assets
        assets.list(Constants.ASSET_STYLES_DIR)?.sorted()?.forEach { name ->
            runCatching {
                assets.open("${Constants.ASSET_STYLES_DIR}/$name").use { DtstyleReader.read(it, StyleSource.BUNDLED, name) }
            }.onSuccess { styles += it }.onFailure { errors += LoadError(name, it.message ?: "unreadable") }
        }
        if (FolderGrants.isGranted(context.contentResolver, profileUri, write = false)) {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(profileUri))
            for (f in FolderGrants.scan(tree, setOf("dtstyle"))) {
                runCatching {
                    context.contentResolver.openInputStream(f.uri)!!.use { DtstyleReader.read(it, StyleSource.FOLDER, f.relativePath) }
                }.onSuccess { styles += it }.onFailure { errors += LoadError(f.relativePath, it.message ?: "unreadable") }
            }
        }
        return StyleLibrary(styles) to errors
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
        return CameraProfiles(bodies.values.toList(), lenses.values.toList(), errors)
    }

    /** Copies the bundled styles into the profile folder, so Darktable can open them. */
    fun copyBundledStyles(context: Context, profileUri: String): Int {
        val tree = DocumentFile.fromTreeUri(context, Uri.parse(profileUri)) ?: return 0
        var n = 0
        context.assets.list(Constants.ASSET_STYLES_DIR)?.forEach { name ->
            if (tree.findFile(name) == null) {
                val f = tree.createFile("application/xml", name) ?: return@forEach
                context.contentResolver.openOutputStream(f.uri)!!.use { out ->
                    context.assets.open("${Constants.ASSET_STYLES_DIR}/$name").use { it.copyTo(out) }
                }
                n++
            }
        }
        return n
    }
}
