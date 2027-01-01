package io.github.nullangst.corkcam.jobs

import android.graphics.Bitmap
import android.net.Uri
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.luts.FilmLutStore
import io.github.nullangst.corkcam.core.luts.Lut3d
import io.github.nullangst.corkcam.core.pipeline.Developed
import io.github.nullangst.corkcam.core.pipeline.DevelopInputs
import io.github.nullangst.corkcam.core.pipeline.DevelopOptions
import io.github.nullangst.corkcam.core.pipeline.DngImage
import io.github.nullangst.corkcam.core.pipeline.DngReader
import io.github.nullangst.corkcam.core.pipeline.GlContext
import io.github.nullangst.corkcam.core.pipeline.PipelineOrder
import io.github.nullangst.corkcam.core.pipeline.ViewfinderLook
import io.github.nullangst.corkcam.core.pipeline.ViewfinderLut
import io.github.nullangst.corkcam.core.pipeline.steps.OutputEncode
import io.github.nullangst.corkcam.core.pipeline.steps.OutputSpace
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.styles.EffectiveLook
import io.github.nullangst.corkcam.core.styles.ModuleStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.nio.channels.FileChannel

/**
 * Loads DNGs and runs the pipeline on the GL thread. Shared by the develop
 * queue, edit mode and export. Keeps the last DNG loaded, since edit mode
 * develops the same frame over and over.
 */
object DevelopRunner {

    private var lastUri: Uri? = null
    private var lastDng: DngImage? = null

    suspend fun loadDng(uri: Uri, app: CorkCamApp = CorkCamApp.instance): DngImage = withContext(Dispatchers.IO) {
        synchronized(this@DevelopRunner) {
            if (uri == lastUri) lastDng?.let { return@withContext it }
        }
        val dng = app.contentResolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                DngReader.read(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()))
            }
        }
        synchronized(this@DevelopRunner) {
            lastUri = uri
            lastDng = dng
        }
        dng
    }

    private suspend fun inputs(uri: Uri, recipe: Recipe, app: CorkCamApp): DevelopInputs {
        val dng = loadDng(uri, app)
        val profiles = app.cameraProfiles.value
        val look = ModuleStack.build(recipe, app.styles.value)
        var lut: Lut3d? = null
        var lutKey = ""
        look.lut?.let { choice ->
            val file = app.luts.value.firstOrNull { it.relativePath == choice.path }
            if (file == null) {
                DebugLog.log("lut", "LUT ${choice.path} not found in the LUT folder; skipped")
            } else {
                lut = withContext(Dispatchers.IO) {
                    runCatching { app.lutCache.load(file.uri, file.name, file.lastModified) }
                        .onFailure { DebugLog.error("lut", "could not load ${file.name}", it) }
                        .getOrNull()
                }
                lutKey = "${file.uri}@${file.lastModified}"
            }
        }
        return DevelopInputs(
            dng, uri.toString(), recipe, look,
            profiles?.body(recipe.bodyId), profiles?.lens(recipe.lensId), lut, lutKey, filmLut(look, app),
        )
    }

    /** The look's film simulation table. Without one that loads, the stock falls back to the plain tone curve. */
    private suspend fun filmLut(look: EffectiveLook, app: CorkCamApp): FilmLutStore.Entry? {
        if (look.filmLut.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            runCatching { app.filmLuts.load(look.filmLut, app.luts.value) }
                .onSuccess { if (it == null) DebugLog.log("lut", "film LUT ${look.filmLut} not found; using the plain tone curve") }
                .onFailure { DebugLog.error("lut", "could not load film LUT ${look.filmLut}", it) }
                .getOrNull()
        }
    }

    /** The color table that shows a stock in the viewfinder; null when the mode has no film color. */
    suspend fun viewfinderLut(recipe: Recipe, app: CorkCamApp = CorkCamApp.instance): ViewfinderLut? {
        if (!recipe.mode.filmColor) return null
        val look = ModuleStack.build(recipe, app.styles.value)
        val film = filmLut(look, app)
        return withContext(GlContext.dispatcher) { ViewfinderLook.bake(look, film) }
    }

    /** A preview bitmap of the frame at [longEdge], or the 1:1 region view. */
    suspend fun bitmap(uri: Uri, recipe: Recipe, options: DevelopOptions, space: OutputSpace = OutputSpace.SRGB): Bitmap {
        val app = CorkCamApp.instance
        val inp = inputs(uri, recipe, app)
        return withContext(GlContext.dispatcher) {
            val start = System.currentTimeMillis()
            val dev = PipelineOrder.develop(inp, options)
            val enc = OutputEncode.encode(dev.texture, space, eightBit = true)
            dev.release()
            val bmp = OutputEncode.toBitmap(enc)
            enc.release()
            DebugLog.log("develop", "preview ${bmp.width}x${bmp.height} in ${System.currentTimeMillis() - start} ms")
            bmp
        }
    }

    /** Full-resolution develop for export; [block] gets the developed texture on the GL thread. */
    suspend fun <T> full(uri: Uri, recipe: Recipe, longEdge: Int?, block: (Developed) -> T): T {
        val app = CorkCamApp.instance
        val inp = inputs(uri, recipe, app)
        return withContext(GlContext.dispatcher) {
            val start = System.currentTimeMillis()
            val dev = PipelineOrder.develop(inp, DevelopOptions(longEdge = longEdge))
            DebugLog.log("develop", "full ${dev.texture.width}x${dev.texture.height} in ${System.currentTimeMillis() - start} ms, gpu=${GlContext.renderer}")
            try { block(dev) } finally { dev.release() }
        }
    }

    suspend fun clearCache() = withContext(GlContext.dispatcher) { PipelineOrder.clearCache() }
}
