package io.github.nullangst.corkcam.jobs

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureResult
import androidx.exifinterface.media.ExifInterface
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.camera.CameraSession
import io.github.nullangst.corkcam.core.camera.CameraUnit
import io.github.nullangst.corkcam.core.camera.DngWriter
import io.github.nullangst.corkcam.core.camera.RawPath
import io.github.nullangst.corkcam.core.camera.StackMerge
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.AutoExposure
import io.github.nullangst.corkcam.core.emulation.BodyProfile
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.ExposureSolver
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.emulation.SolvedExposure
import io.github.nullangst.corkcam.core.storage.CaptureInfo
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The camera screen's settings at the moment the shutter is pressed. */
class ShotSettings(
    val mode: EmulationMode,
    val exposureMode: ExposureMode,
    val body: BodyProfile?,
    val lens: LensProfile?,
    val filmStyle: String,
    val grainStyle: String,
    val boxIso: Int,
    /** Shutter priority and manual: chosen seconds. */
    val seconds: Double,
    /** Manual: chosen ISO. Aperture priority: unused. */
    val iso: Int,
    /** Aperture priority: chosen simulated f-stop. */
    val fStop: Double,
    val compEv: Double,
    val stackFrames: Int,
    /** Auto may stack frames in low light. */
    val autoStack: Boolean,
    /** Device rotation in degrees clockwise from portrait, from the orientation listener. */
    val deviceRotation: Int,
    /** Equivalent focal length being framed (the lens profile, or the chosen phone camera). */
    val framedFocalMm: Double,
)

/**
 * The shutter: solve the exposure for the mode, capture, write the DNG and its
 * recipe into RAW, and queue the frame for developing.
 */
object CaptureJob {

    /**
     * [sensorIgnoredCrop] is true when the cropped RAW path was asked for but
     * the camera returned its whole view anyway, which some phones do while
     * still listing the feature.
     */
    class Outcome(val frame: FrameFile, val exposure: SolvedExposure, val path: RawPath, val sensorIgnoredCrop: Boolean = false)

    fun solve(session: CameraSession, s: ShotSettings): SolvedExposure {
        val meter = session.meter.value
        val unit = session.cameras.unit(meter.activePhysicalId)
        val n = unit.aperture.toDouble()
        val limits = unit.limits
        return when (s.exposureMode) {
            ExposureMode.AUTO -> AutoExposure.solve(
                meter.ev100, n, s.boxIso, s.framedFocalMm, limits, s.body, s.lens, s.compEv,
                stabilized = unit.ois, autoStack = s.autoStack,
            )
            ExposureMode.SHUTTER_PRIORITY -> ExposureSolver.shutterPriority(meter.ev100, n, s.seconds, s.boxIso, limits, s.lens, s.compEv)
            ExposureMode.APERTURE_PRIORITY -> ExposureSolver.aperturePriority(meter.ev100, n, s.fStop, s.boxIso, limits, s.body, s.lens, s.compEv)
            ExposureMode.MANUAL -> ExposureSolver.manual(meter.ev100, n, s.seconds, s.iso, s.boxIso, limits, s.lens)
        }
    }

    /**
     * [onSaveFailed] is called if a full-resolution frame's background save
     * fails after this returns (the DNG is already deleted by then).
     */
    suspend fun shoot(session: CameraSession, s: ShotSettings, app: CorkCamApp = CorkCamApp.instance, onSaveFailed: (Throwable) -> Unit = {}): Outcome {
        val folder = DevelopQueue.storage(app) ?: error("Pick a storage folder in Settings first")
        val exposure = solve(session, s)
        val meter = session.meter.value
        val chosen = if (s.stackFrames > 1) s.stackFrames.coerceIn(Constants.STACK_MIN_FRAMES, Constants.STACK_MAX_FRAMES) else 1
        val frames = maxOf(chosen, exposure.stackFrames)
        // Full-resolution frames save in the background; take a save slot first so
        // a burst can't pile up more 100 MB frames than the queue allows.
        var slot = session.path == RawPath.MAX_RES
        if (slot) SaveQueue.reserve()
        val raw = try {
            session.capture((exposure.seconds * 1e9).toLong(), exposure.iso, frames)
        } catch (e: Throwable) {
            if (slot) SaveQueue.release()
            throw e
        }
        val start = System.currentTimeMillis()
        try {
            val name = Constants.RAW_FILE_PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val orientation = exifOrientation(raw.unit, s.deviceRotation)
            // Motion around the shot, logged before the DNG write: a 50 MP write takes seconds
            // and the sensor buffer only reaches back a moment.
            app.sensorLogger.logCapture(name, raw.result.get(CaptureResult.SENSOR_TIMESTAMP) ?: 0L)
            val uri = withContext(Dispatchers.IO) { folder.createDng(name) }
            // A full-resolution frame is copied out of the camera buffer now and written later.
            val prepared = if (slot && raw.images.size == 1) withContext(Dispatchers.IO) { DngWriter.prepareFullRes(raw) } else null
            if (prepared == null && slot) { SaveQueue.release(); slot = false }
            // A failed write would leave an empty or partial DNG that breaks the gallery, so it goes.
            if (prepared == null) runCatching { withContext(Dispatchers.IO) {
                app.contentResolver.openOutputStream(uri)!!.buffered(1 shl 20).use { out ->
                    if (raw.images.size > 1) {
                        val img = raw.images.first()
                        val samples = raw.images.map { DngWriter.samplesOf(it) }
                        val black = raw.result.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)?.average()?.toFloat() ?: 64f
                        val white = raw.result.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL)?.toFloat() ?: 1023f
                        val merged = StackMerge.merge(samples.map { it.first }, img.width, img.height, samples.first().second, black, white)
                        DngWriter.writeMerged(raw, merged, img.width, img.height, orientation, out)
                    } else {
                        DngWriter.write(raw, orientation, out, app)
                    }
                }
            } }.onFailure { e ->
                withContext(Dispatchers.IO) { runCatching { androidx.documentfile.provider.DocumentFile.fromSingleUri(app, uri)?.delete() } }
                throw e
            }

            // How much of the captured view the frame keeps: the in-sensor crop for cropped RAW.
            val crop = DngWriter.rawCropRegion(raw)
            val dngEq = if (raw.path == RawPath.CROPPED && crop != null && crop.width() > 0) {
                raw.unit.equivalentFocalMm * raw.unit.activeArray.width() / crop.width().toFloat()
            } else raw.unit.equivalentFocalMm
            val ignoredCrop = raw.path == RawPath.CROPPED &&
                (crop == null || crop.width() >= raw.unit.activeArray.width() * 0.98f)
            if (ignoredCrop) {
                DebugLog.log("capture", "cropped RAW requested but the camera returned its full view (raw_crop=$crop, active=${raw.unit.activeArray}); cropping when developing")
            }

            val recipe = Recipe(
                mode = s.mode,
                bodyId = s.body?.id ?: Constants.BUNDLED_BODY_ID,
                lensId = s.lens?.id ?: Constants.BUNDLED_LENS_ID,
                filmStyle = s.filmStyle,
                grainStyle = s.grainStyle,
                grainOffsetEv = exposure.grainOffsetEv.toFloat(),
                simulatedAperture = exposure.simulatedAperture.toFloat(),
                // With flash the camera picks the exposure itself, so there is no bias of ours to lift.
                capture = CaptureInfo(
                    cameraId = session.cameras.logicalId,
                    physicalCameraId = raw.unit.id,
                    rawPath = raw.path.label,
                    dngEquivalentFocalMm = dngEq,
                    phoneAperture = raw.unit.aperture,
                    exposureSeconds = (raw.result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L) / 1e9,
                    iso = raw.result.get(CaptureResult.SENSOR_SENSITIVITY) ?: exposure.iso,
                    ev100 = meter.ev100,
                    timestamp = System.currentTimeMillis(),
                    stackFrames = raw.images.size,
                    boxIso = s.boxIso,
                    filmMarginEv = exposure.filmMarginEv.toFloat(),
                    filmMeterOffsetEv = (exposure.meterOffsetEv - exposure.biasEv).toFloat(),
                    exposureBiasEv = if (raw.result.get(CaptureResult.CONTROL_AE_MODE) == CameraMetadata.CONTROL_AE_MODE_OFF) exposure.biasEv.toFloat() else 0f,
                ),
            )
            val recipeUri = withContext(Dispatchers.IO) { folder.writeRecipe(name, recipe) }
            DebugLog.log(
                "capture",
                "$name path=${raw.path.label} physical=${raw.unit.id} frames=${raw.images.size} " +
                    "t=${exposure.seconds}s iso=${exposure.iso} film=${s.filmStyle.substringAfterLast('|')} at ${s.boxIso} " +
                    "film_t=${exposure.filmSeconds}s margin=${"%+.2f".format(exposure.filmMarginEv)}EV meter=${"%+.2f".format(exposure.meterOffsetEv)}EV " +
                    "grain=${"%+.2f".format(exposure.grainOffsetEv)}EV f/${"%.1f".format(exposure.simulatedAperture)} " +
                    "dng_eq=${dngEq}mm " + if (prepared != null) "copy=${System.currentTimeMillis() - start}ms, saving in background" else "write=${System.currentTimeMillis() - start}ms",
            )
            val frame = FrameFile(name, uri, recipeUri, System.currentTimeMillis())
            if (prepared != null) {
                SaveQueue.enqueue(SaveQueue.Task(frame, prepared, orientation, onSaveFailed), app)
                slot = false // the queue owns it now
            } else {
                DevelopQueue.enqueueThumb(frame)
            }
            return Outcome(frame, exposure, raw.path, ignoredCrop)
        } finally {
            raw.close()
            if (slot) SaveQueue.release()
        }
    }

    /** EXIF orientation from the sensor's mounting and how the phone is held. */
    fun exifOrientation(unit: CameraUnit, deviceRotation: Int): Int {
        val sensor = unit.chars.get(android.hardware.camera2.CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        return when ((sensor + deviceRotation + 360) % 360) {
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }
    }
}
