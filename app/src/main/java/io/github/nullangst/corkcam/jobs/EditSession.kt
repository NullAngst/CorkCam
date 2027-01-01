package io.github.nullangst.corkcam.jobs

import android.graphics.Bitmap
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.pipeline.ColorScience
import io.github.nullangst.corkcam.core.pipeline.DevelopOptions
import io.github.nullangst.corkcam.core.storage.CropRect
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.DtstyleWriter
import io.github.nullangst.corkcam.core.styles.ModuleStack
import io.github.nullangst.corkcam.core.storage.FolderGrants
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Edit mode for one frame: the working recipe with undo and redo, a preview
 * that re-develops shortly after each change, the 1:1 view, and saving.
 */
class EditSession(val frame: FrameFile, private val app: CorkCamApp = CorkCamApp.instance) {

    private val _recipe = MutableStateFlow(Recipe())
    val recipe: StateFlow<Recipe> = _recipe
    private val _preview = MutableStateFlow<Bitmap?>(null)
    val preview: StateFlow<Bitmap?> = _preview
    private val _original = MutableStateFlow<Bitmap?>(null)
    val original: StateFlow<Bitmap?> = _original
    private val _detail = MutableStateFlow<Bitmap?>(null)
    val detail: StateFlow<Bitmap?> = _detail
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private var shotRecipe = Recipe()
    /** What the recipe file holds, so leaving without changes doesn't re-develop the thumbnail. */
    private var savedRecipe: Recipe? = null
    private val undo = ArrayDeque<Recipe>()
    private val redo = ArrayDeque<Recipe>()
    private var developJob: Job? = null

    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()

    suspend fun load() {
        val folder = DevelopQueue.storage(app) ?: run { _error.value = "Storage folder is not available"; return }
        val r = withContext(Dispatchers.IO) { folder.readRecipe(frame) } ?: Recipe()
        shotRecipe = r
        if (frame.recipe != null) savedRecipe = r
        _recipe.value = r
        develop(immediate = true)
    }

    /** As-shot temperature and tint, to start the sliders from. */
    suspend fun asShotTempTint(): Pair<Float, Float> {
        val dng = DevelopRunner.loadDng(frame.dng, app)
        val tt = ColorScience.xyToTempTint(ColorScience.asShotXy(dng))
        return tt[0].toFloat() to tt[1].toFloat()
    }

    fun change(update: (Recipe) -> Recipe) {
        val next = update(_recipe.value)
        if (next == _recipe.value) return
        undo.addLast(_recipe.value)
        if (undo.size > 200) undo.removeFirst()
        redo.clear()
        _recipe.value = next
        develop()
    }

    fun undo() {
        val prev = undo.removeLastOrNull() ?: return
        redo.addLast(_recipe.value)
        _recipe.value = prev
        develop()
    }

    fun redo() {
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(_recipe.value)
        _recipe.value = next
        develop()
    }

    fun resetToShot() = change { shotRecipe }

    private fun develop(immediate: Boolean = false) {
        developJob?.cancel()
        developJob = app.scope.launch {
            if (!immediate) delay(120)
            runCatching {
                DevelopRunner.bitmap(frame.dng, _recipe.value, DevelopOptions(longEdge = Constants.PREVIEW_LONG_EDGE))
            }.onSuccess { _preview.value = it; _error.value = null }
                .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) { _error.value = e.message; DebugLog.error("edit", "develop failed", e) } }
        }
    }

    /** The neutral develop (no emulation) for before and after. */
    suspend fun loadOriginal() {
        if (_original.value != null) return
        val neutral = _recipe.value.copy(mode = io.github.nullangst.corkcam.core.emulation.EmulationMode.FILM_ONLY, filmStyle = "", lutPath = "", grainAmount = 0f, overrides = emptyMap())
        runCatching { DevelopRunner.bitmap(frame.dng, neutral, DevelopOptions(longEdge = Constants.PREVIEW_LONG_EDGE)) }
            .onSuccess { _original.value = it }
    }

    /** Renders [region] of the frame at full resolution for the 1:1 grain view. */
    suspend fun loadDetail(region: CropRect) {
        runCatching { DevelopRunner.bitmap(frame.dng, _recipe.value, DevelopOptions(region = region)) }
            .onSuccess { _detail.value = it }
            .onFailure { DebugLog.error("edit", "1:1 develop failed", it) }
    }

    fun clearDetail() { _detail.value = null }

    /** Writes the recipe and re-queues the thumbnail, when anything changed. */
    suspend fun save() {
        if (_recipe.value == savedRecipe) return
        val folder = DevelopQueue.storage(app) ?: return
        withContext(Dispatchers.IO) { folder.writeRecipe(frame.name, _recipe.value, frame.recipe) }
        DevelopQueue.enqueueThumb(frame)
        savedRecipe = _recipe.value
        shotRecipe = _recipe.value
    }

    /** Saves the current look as a .dtstyle in the profile folder. Returns the file name. */
    suspend fun saveAsStyle(name: String, description: String): String = withContext(Dispatchers.IO) {
        val uri = app.settings.current.profileUri
        require(FolderGrants.isGranted(app.contentResolver, uri, write = true)) { "Pick a profile folder in Settings first" }
        val look = ModuleStack.build(_recipe.value, app.styles.value)
        val xml = DtstyleWriter.write(name, description, ModuleStack.toStyleEntries(look), listOfNotNull(look.simulation))
        val base = name.substringAfterLast('|').replace(Regex("[^A-Za-z0-9 _.-]"), "").trim().replace(' ', '_')
        val tree = DocumentFile.fromTreeUri(app, Uri.parse(uri)) ?: error("profile folder unavailable")
        fun save(fileName: String, type: String, text: String) {
            tree.findFile(fileName)?.delete()
            val f = tree.createFile(type, fileName) ?: error("could not create $fileName")
            app.contentResolver.openOutputStream(f.uri)!!.use { it.write(text.toByteArray()) }
        }
        save("$base.dtstyle", Constants.STYLE_FILE_TYPE, xml)
        // What a Darktable style has no place for: the film's speed, its glow and its film LUT.
        val film = app.styles.value.filmFor(_recipe.value.filmStyle)
            .copy(style = name, halationStrength = look.halationStrength, halationRadius = look.halationRadius, filmLut = look.filmLut)
        save("$base.film.json", "application/json", film.toJson())
        "$base.dtstyle"
    }

    fun release() {
        developJob?.cancel()
        app.scope.launch { DevelopRunner.clearCache() }
    }
}
