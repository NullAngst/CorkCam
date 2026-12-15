package io.github.nullangst.corkcam.jobs

import android.graphics.Bitmap
import android.graphics.ColorSpace
import io.github.nullangst.corkcam.BuildConfig
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.GrainPin
import io.github.nullangst.corkcam.core.pipeline.steps.OutputEncode
import io.github.nullangst.corkcam.core.pipeline.steps.OutputSpace
import io.github.nullangst.corkcam.core.storage.ExifBuilder
import io.github.nullangst.corkcam.core.storage.ExportMetadata
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.JpgExport
import io.github.nullangst.corkcam.core.storage.PngExport
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.StorageFolder
import io.github.nullangst.corkcam.core.storage.XmpBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Exports one frame as PNG, JPG or both, each into its own folder. */
object ExportJob {

    suspend fun export(app: CorkCamApp, folder: StorageFolder, frame: FrameFile) {
        val s = app.settings.current
        val recipe = folder.readRecipe(frame) ?: Recipe()
        val dng = DevelopRunner.loadDng(frame.dng, app)
        val profiles = app.cameraProfiles.value
        val time = recipe.capture.timestamp.takeIf { it > 0 } ?: frame.lastModified
        val base = Constants.EXPORT_FILE_PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(time))
        val meta = ExportMetadata(
            make = dng.make.ifBlank { "Google" },
            model = dng.model,
            software = "CorkCam ${BuildConfig.VERSION_NAME}",
            timestamp = time,
            exposureSeconds = dng.exposureSeconds,
            fNumber = dng.fNumber,
            iso = dng.iso,
            focalLengthMm = dng.focalLengthMm,
            body = if (recipe.mode.body) profiles?.body(recipe.bodyId)?.name ?: "" else "",
            lens = if (recipe.mode.lens) profiles?.lens(recipe.lensId)?.name ?: "" else "",
            film = if (recipe.mode.filmColor) recipe.filmStyle else "",
            simulatedAperture = recipe.simulatedAperture,
            grain = if (recipe.grainPin == GrainPin.AUTO) "auto, ${"%+.2f".format(recipe.grainOffsetEv)} EV" else recipe.grainPin.label,
        )
        val p3 = s.outputSpace == OutputSpace.DISPLAY_P3

        DevelopRunner.full(frame.dng, recipe, s.exportSize.longEdge) { dev ->
            val w = dev.texture.width
            val h = dev.texture.height
            if (s.exportPng) {
                val uri = folder.createExport(folder.png, "$base.png", "image/png")
                val enc = OutputEncode.encode(dev.texture, s.outputSpace, eightBit = false)
                app.contentResolver.openOutputStream(uri)!!.buffered(1 shl 20).use { out ->
                    val png = PngExport(out, w, h, s.pngSixteenBit, p3, ExifBuilder.build(meta), XmpBuilder.build(meta))
                    var y = 0
                    while (y < h) {
                        val rows = minOf(STRIP, h - y)
                        png.writeRows(OutputEncode.readRows16(enc, y, rows), rows)
                        y += rows
                    }
                    png.finish()
                }
                enc.release()
                DebugLog.log("export", "PNG $base.png ${w}x$h ${if (s.pngSixteenBit) 16 else 8}-bit ${s.outputSpace}")
            }
            if (s.exportJpg) {
                val uri = folder.createExport(folder.jpg, "$base.jpg", "image/jpeg")
                val enc = OutputEncode.encode(dev.texture, s.outputSpace, eightBit = true)
                val srgb = OutputEncode.toBitmap(enc)
                enc.release()
                val bmp = if (p3) {
                    // Same pixels, tagged as Display P3 so the encoder embeds the P3 profile.
                    Bitmap.createBitmap(srgb.width, srgb.height, Bitmap.Config.ARGB_8888, false, ColorSpace.get(ColorSpace.Named.DISPLAY_P3)).also {
                        val px = IntArray(srgb.width * srgb.height)
                        srgb.getPixels(px, 0, srgb.width, 0, 0, srgb.width, srgb.height)
                        it.setPixels(px, 0, srgb.width, 0, 0, srgb.width, srgb.height)
                        srgb.recycle()
                    }
                } else srgb
                app.contentResolver.openOutputStream(uri)!!.use { JpgExport.write(bmp, s.jpgQuality, it) }
                bmp.recycle()
                app.contentResolver.openFileDescriptor(uri, "rw")?.use { JpgExport.addMetadata(it, meta) }
                DebugLog.log("export", "JPG $base.jpg ${w}x$h q${s.jpgQuality} ${s.outputSpace}")
            }
        }
    }

    private const val STRIP = 256
}
