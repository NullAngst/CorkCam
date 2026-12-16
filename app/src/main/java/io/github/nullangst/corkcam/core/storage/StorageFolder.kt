package io.github.nullangst.corkcam.core.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.github.nullangst.corkcam.core.Constants

/** One frame on disk: its DNG and recipe in the RAW folder. */
class FrameFile(val name: String, val dng: Uri, val recipe: Uri?, val lastModified: Long)

/**
 * The storage folder the user picked in Pictures, with the RAW, PNG-Export and
 * JPG-Export subfolders the app creates or reuses inside it.
 */
class StorageFolder(private val context: Context, treeUri: Uri) {

    private val root = DocumentFile.fromTreeUri(context, treeUri)
        ?: throw IllegalStateException("storage folder is not available")
    private val resolver = context.contentResolver

    private fun sub(name: String): DocumentFile =
        root.findFile(name)?.takeIf { it.isDirectory }
            ?: root.createDirectory(name)
            ?: throw IllegalStateException("could not create $name in the storage folder")

    val raw: DocumentFile by lazy { sub(Constants.SUBFOLDER_RAW) }
    val png: DocumentFile by lazy { sub(Constants.SUBFOLDER_PNG) }
    val jpg: DocumentFile by lazy { sub(Constants.SUBFOLDER_JPG) }

    /** Creates the three subfolders now, so problems show at setup rather than at the first shot. */
    fun ensureLayout() {
        raw; png; jpg
    }

    /**
     * Frames in RAW, newest first. A DNG without a recipe develops with
     * defaults. Empty DNGs (a write that failed) are left out, and deleted
     * once they're a minute old, so one that's still being written is spared.
     */
    fun frames(): List<FrameFile> {
        val files = raw.listFiles()
        val recipes = files.filter { it.name?.endsWith(Constants.RECIPE_EXTENSION) == true }.associateBy { it.name!!.substringBeforeLast('.') }
        val dngs = files.filter { it.name?.lowercase()?.endsWith(".dng") == true }
        val now = System.currentTimeMillis()
        dngs.filter { it.length() == 0L && now - it.lastModified() > 60_000 }.forEach { f ->
            if (f.delete()) {
                val base = f.name?.substringBeforeLast('.')
                recipes[base]?.delete()
                io.github.nullangst.corkcam.core.debug.DebugLog.log("storage", "deleted empty ${f.name}")
            }
        }
        return dngs.filter { it.length() > 0L }
            .map { f ->
                val base = f.name!!.substringBeforeLast('.')
                FrameFile(base, f.uri, recipes[base]?.uri, f.lastModified())
            }
            .sortedByDescending { it.lastModified }
    }

    fun createDng(baseName: String): Uri =
        raw.createFile("image/x-adobe-dng", "$baseName.dng")?.uri
            ?: throw IllegalStateException("could not create $baseName.dng")

    fun readRecipe(frame: FrameFile): Recipe? = frame.recipe?.let { uri ->
        runCatching {
            resolver.openInputStream(uri)!!.use { RecipeSchema.fromJson(it.reader().readText()) }
        }.getOrNull()
    }

    /** Writes the recipe next to the DNG and returns where it is. */
    fun writeRecipe(baseName: String, recipe: Recipe): Uri {
        val name = baseName + Constants.RECIPE_EXTENSION
        val file = raw.findFile(name) ?: raw.createFile("application/json", name)
            ?: throw IllegalStateException("could not create $name")
        resolver.openOutputStream(file.uri, "wt")!!.use { it.write(RecipeSchema.toJson(recipe).toByteArray()) }
        return file.uri
    }

    fun delete(frame: FrameFile) {
        DocumentFile.fromSingleUri(context, frame.dng)?.delete()
        frame.recipe?.let { DocumentFile.fromSingleUri(context, it)?.delete() }
    }

    /**
     * Deletes the PNG and JPG exports with these base names. Lists each export
     * folder once rather than searching it per name. Returns how many files went.
     */
    fun deleteExports(bases: Collection<String>): Int {
        if (bases.isEmpty()) return 0
        val names = bases.flatMap { listOf("$it.png", "$it.jpg") }.toSet()
        var n = 0
        for (dir in listOf(png, jpg)) {
            dir.listFiles().filter { it.name in names }.forEach { if (it.delete()) n++ }
        }
        return n
    }

    /** Existing exports with these base names, JPG first since it's the one to share. */
    fun findExports(bases: Collection<String>): List<DocumentFile> {
        val names = bases.toSet()
        fun matches(f: DocumentFile, ext: String) = f.name?.let { it.endsWith(ext) && it.removeSuffix(ext) in names } == true
        return jpg.listFiles().filter { matches(it, ".jpg") } + png.listFiles().filter { matches(it, ".png") }
    }

    fun createExport(folder: DocumentFile, name: String, mime: String): Uri {
        folder.findFile(name)?.delete()
        return folder.createFile(mime, name)?.uri ?: throw IllegalStateException("could not create $name")
    }
}
