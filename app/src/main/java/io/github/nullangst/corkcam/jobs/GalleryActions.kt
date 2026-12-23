package io.github.nullangst.corkcam.jobs

import android.net.Uri
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.pipeline.DevelopOptions
import io.github.nullangst.corkcam.core.storage.ExportNames
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.Recipe
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The copied recipe, for pasting onto other frames. */
object RecipeClipboard {
    var recipe: Recipe? = null
}

/** Gallery actions: import, delete, paste a recipe, export, and the neutral comparison. */
object GalleryActions {

    /**
     * Copies picked DNGs into RAW. Imported DNGs start with the camera body and
     * lens layers off, since they weren't framed for the emulated lens.
     */
    suspend fun import(uris: List<Uri>, app: CorkCamApp = CorkCamApp.instance): Int = withContext(Dispatchers.IO) {
        val folder = DevelopQueue.storage(app) ?: error("storage folder unavailable")
        var n = 0
        for (src in uris) {
            runCatching {
                val name = "IMPORT_" + System.currentTimeMillis() + "_" + n
                val dst = folder.createDng(name)
                app.contentResolver.openInputStream(src)!!.use { input ->
                    app.contentResolver.openOutputStream(dst)!!.use { input.copyTo(it) }
                }
                val dng = DevelopRunner.loadDng(dst, app)
                // Imports develop with the lens layer off, so the focal length only matters if it is turned on later.
                val eq = 24.0
                folder.writeRecipe(name, Recipe(mode = EmulationMode.FILM_ONLY, capture = Recipe().capture.copy(
                    dngEquivalentFocalMm = eq.toFloat(), iso = dng.iso, exposureSeconds = dng.exposureSeconds,
                    timestamp = System.currentTimeMillis(),
                )))
                n++
            }.onFailure { DebugLog.error("import", "could not import $src", it) }
        }
        DevelopQueue.refresh(app)
        n
    }

    /**
     * Deletes frames: the DNG and recipe in RAW, and with [withExports] their
     * PNG and JPG exports too. Exports from builds that named them by the
     * second are only removed when no other frame was shot in that second.
     */
    suspend fun delete(all: List<FrameFile>, withExports: Boolean, app: CorkCamApp = CorkCamApp.instance) = withContext(Dispatchers.IO) {
        val folder = DevelopQueue.storage(app) ?: return@withContext
        // A frame still being saved is skipped; deleting under the writer would just fail the save.
        val frames = all.filter { !DevelopQueue.isSaving(it.name) }
        DevelopQueue.forget(frames.map { it.name }.toSet())
        if (withExports) {
            runCatching {
                val names = frames.map { it.name }.toSet()
                fun legacy(f: FrameFile) = ExportNames.legacyBase((folder.readRecipe(f)?.capture?.timestamp ?: 0L).takeIf { it > 0 } ?: f.lastModified)
                val keptLegacy = folder.frames().filter { it.name !in names }.map(::legacy).toSet()
                val bases = frames.flatMap { f -> listOfNotNull(ExportNames.base(f.name), legacy(f).takeIf { it !in keptLegacy }) }
                val n = folder.deleteExports(bases)
                DebugLog.log("gallery", "deleted $n export files for ${frames.size} frames")
            }.onFailure { DebugLog.error("gallery", "could not delete exports", it) }
        }
        frames.forEach { runCatching { folder.delete(it) }.onFailure { e -> DebugLog.error("gallery", "could not delete ${it.name}", e) } }
        DevelopQueue.refresh(app)
    }

    /** Pastes the copied look onto frames, keeping each frame's own capture facts and crop. */
    suspend fun paste(frames: List<FrameFile>, app: CorkCamApp = CorkCamApp.instance) = withContext(Dispatchers.IO) {
        val src = RecipeClipboard.recipe ?: return@withContext
        val folder = DevelopQueue.storage(app) ?: return@withContext
        for (f in frames) {
            val own = folder.readRecipe(f) ?: Recipe()
            folder.writeRecipe(f.name, src.copy(capture = own.capture, crop = own.crop, rotationDeg = own.rotationDeg, grainOffsetEv = own.grainOffsetEv, simulatedAperture = own.simulatedAperture), f.recipe)
            DevelopQueue.enqueueThumb(f)
        }
    }

    /** Frames still being saved are skipped: their DNG isn't complete yet. */
    fun export(frames: List<FrameFile>) = frames.filter { !DevelopQueue.isSaving(it.name) }.forEach { DevelopQueue.enqueueExport(it) }

    /** The frame developed with no emulation, for the hold-to-compare view. */
    suspend fun neutral(frame: FrameFile, app: CorkCamApp = CorkCamApp.instance): Bitmap {
        val folder = DevelopQueue.storage(app) ?: error("storage folder unavailable")
        val r = withContext(Dispatchers.IO) { folder.readRecipe(frame) } ?: Recipe()
        val neutral = r.copy(mode = EmulationMode.FILM_ONLY, filmStyle = "", lutPath = "", grainAmount = 0f, overrides = emptyMap())
        return DevelopRunner.bitmap(frame.dng, neutral, DevelopOptions(longEdge = Constants.THUMB_LONG_EDGE * 2))
    }
}
