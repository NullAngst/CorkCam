package io.github.nullangst.corkcam.core.camera

import android.annotation.SuppressLint
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import io.github.nullangst.corkcam.core.debug.CameraDump
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.ExposureSolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What the meter sees in the live preview. */
data class MeterState(
    val ev100: Double = 10.0,
    val exposureNs: Long = 0,
    val iso: Int = 0,
    val activePhysicalId: String? = null,
    val focusDiopters: Float = 0f,
    val aeConverged: Boolean = false,
    val previewFrames: Long = 0,
)

/** One still capture's raw frames, metadata and the camera that took them. */
class CapturedRaw(
    val images: List<Image>,
    val result: TotalCaptureResult,
    val unit: CameraUnit,
    val path: RawPath,
) {
    fun close() = images.forEach { it.close() }
}

/**
 * Owns the camera: the logical rear camera, a preview stream into the
 * viewfinder's surface, and a RAW stream. Runs AE in the preview so the meter
 * always has a reading; stills are taken with the solved exposure, AE off.
 */
class CameraSession(private val manager: CameraManager, val cameras: RearCameras) {

    private val thread = HandlerThread("corkcam-camera").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }

    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var rawReader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var previewSettings = PreviewSettings()
    var path: RawPath = RawPath.STANDARD
        private set

    private val _meter = MutableStateFlow(MeterState())
    val meter: StateFlow<MeterState> = _meter
    private var lastDebugSample = 0L

    @SuppressLint("MissingPermission")
    suspend fun open(preview: Surface, rawPath: RawPath) {
        previewSurface = preview
        path = rawPath
        val dev = device ?: suspendCancellableCoroutine { cont ->
            manager.openCamera(cameras.logicalId, executor, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) { device = camera; cont.resume(camera) }
                override fun onDisconnected(camera: CameraDevice) { camera.close(); device = null }
                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    device = null
                    if (cont.isActive) cont.resumeWithException(IllegalStateException("camera error $error"))
                }
            })
        }
        configure(dev, preview, rawPath)
    }

    private suspend fun configure(dev: CameraDevice, preview: Surface, rawPath: RawPath) {
        // Cleared first so a preview update arriving mid-reconfigure is skipped, not an error.
        val old = session
        session = null
        old?.close()
        rawReader?.close()
        val maxRes = rawPath == RawPath.MAX_RES && cameras.maxResRawSize != null
        val size = if (maxRes) cameras.maxResRawSize!! else cameras.rawSize
        val format = if (maxRes) cameras.maxResRawFormat else ImageFormat.RAW_SENSOR
        // Full-resolution frames are big (about 60 MB each at 50 MP), so only a couple are held.
        val reader = ImageReader.newInstance(size.width, size.height, format, if (maxRes) MAX_IMAGES_FULL_RES else MAX_IMAGES)
        rawReader = reader

        val previewOut = OutputConfiguration(preview)
        val rawOut = OutputConfiguration(reader.surface)
        if (rawPath == RawPath.CROPPED) {
            previewOut.streamUseCase = CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW.toLong()
            rawOut.streamUseCase = CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_CROPPED_RAW.toLong()
        }
        if (rawPath == RawPath.MAX_RES) {
            rawOut.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
        }
        val s = suspendCancellableCoroutine { cont ->
            val config = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR, listOf(previewOut, rawOut), executor,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) = cont.resume(session)
                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        if (cont.isActive) cont.resumeWithException(IllegalStateException("session configuration failed for ${rawPath.label}"))
                    }
                },
            )
            dev.createCaptureSession(config)
        }
        session = s
        DebugLog.log("camera", "session configured: path=${rawPath.label} raw=${size.width}x${size.height} format=$format")
        startPreview()
    }

    fun updatePreview(settings: PreviewSettings) {
        previewSettings = settings
        startPreview()
    }

    private fun startPreview() {
        val dev = device ?: return
        val s = session ?: return
        val surface = previewSurface ?: return
        val b = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
        b.addTarget(surface)
        ManualControls.apply(b, previewSettings, cameras.main.activeArray)
        runCatching { s.setRepeatingRequest(b.build(), previewCallback, handler) }
            .onFailure { DebugLog.error("camera", "preview request failed", it) }
    }

    private val previewCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            val t = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: return
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: return
            val physical = result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
            val unit = cameras.unit(physical)
            val aperture = result.get(CaptureResult.LENS_APERTURE) ?: unit.aperture
            val boost = (result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100) / 100.0
            // The meter reading: what this preview exposure says about the scene, minus any AE compensation.
            val comp = (result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION) ?: 0) *
                (cameras.logicalChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toDouble() ?: 0.0)
            val ev = ExposureSolver.ev100(aperture.toDouble(), t / 1e9, iso * boost) + if (previewSettings.manualExposureNs == null) comp else 0.0
            val prev = _meter.value
            _meter.value = MeterState(
                ev100 = ev,
                exposureNs = t,
                iso = iso,
                activePhysicalId = physical,
                focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f,
                aeConverged = result.get(CaptureResult.CONTROL_AE_STATE) == CameraMetadata.CONTROL_AE_STATE_CONVERGED,
                previewFrames = prev.previewFrames + 1,
            )
            val now = System.currentTimeMillis()
            if (DebugLog.enabled && now - lastDebugSample > io.github.nullangst.corkcam.core.Constants.DEBUG_PREVIEW_SAMPLE_MS) {
                lastDebugSample = now
                DebugLog.log("preview", "ev100=${"%.2f".format(ev)} t=${t}ns iso=$iso physical=$physical")
            }
        }
    }

    /**
     * Takes [frames] RAW frames at the given exposure (more than one only for
     * stack mode). With flash on, the camera's AE and flash metering decide the
     * exposure instead.
     */
    suspend fun capture(exposureNs: Long, iso: Int, frames: Int): CapturedRaw {
        val dev = device ?: error("camera not open")
        val s = session ?: error("no session")
        val reader = rawReader ?: error("no raw stream")
        val flash = previewSettings.flash != FlashSetting.OFF

        if (flash) precapture(dev, s)

        // Frames a timed-out shot left in the reader would otherwise be taken as this shot's.
        drain(reader)
        val b = dev.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
        b.addTarget(reader.surface)
        if (flash) {
            ManualControls.apply(b, previewSettings, cameras.main.activeArray)
            b.set(
                CaptureRequest.CONTROL_AE_MODE,
                if (previewSettings.flash == FlashSetting.ON) CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH else CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH,
            )
        } else {
            ManualControls.applyStill(b, previewSettings, exposureNs, iso, cameras.main.activeArray)
        }
        if (path == RawPath.MAX_RES) {
            b.set(CaptureRequest.SENSOR_PIXEL_MODE, CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
            // Whole sensor on the main camera; the lens crop happens when developing.
            b.set(CaptureRequest.CONTROL_ZOOM_RATIO, 1f)
        }
        b.set(CaptureRequest.NOISE_REDUCTION_MODE, CameraMetadata.NOISE_REDUCTION_MODE_OFF)
        val request = b.build()
        CameraDump.request("still", request)

        // No stacking at full resolution: several 50 MP frames don't fit in memory.
        val n = if (path == RawPath.MAX_RES) 1 else frames.coerceIn(1, MAX_IMAGES - 1)
        val images = mutableListOf<Image>()
        val gotImages = CompletableDeferred<Unit>()
        val gotResult = CompletableDeferred<TotalCaptureResult>()
        reader.setOnImageAvailableListener({ r ->
            // Throwing here would crash the camera thread (for example when the reader is full).
            val img = runCatching { r.acquireNextImage() }.getOrNull() ?: return@setOnImageAvailableListener
            synchronized(images) {
                if (images.size < n) {
                    images += img
                    if (images.size == n) gotImages.complete(Unit)
                } else {
                    img.close()
                }
            }
        }, handler)
        val callback = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                if (!gotResult.isCompleted) gotResult.complete(result)
            }
            override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                gotResult.completeExceptionally(IllegalStateException("capture failed, reason ${failure.reason}"))
            }
        }
        if (n == 1) s.capture(request, callback, handler) else s.captureBurst(List(n) { request }, callback, handler)

        val timeoutMs = 5_000L + (exposureNs / 1_000_000L) * n
        val result = try {
            withTimeout(timeoutMs) {
                val r = gotResult.await()
                gotImages.await()
                r
            }
        } catch (e: Throwable) {
            // A failed or timed-out shot gives its frames back, or the reader runs out of buffers.
            synchronized(images) { images.forEach { runCatching { it.close() } }; images.clear() }
            throw e
        } finally {
            reader.setOnImageAvailableListener(null, null)
            startPreview()
        }
        CameraDump.result("still", result)
        val unit = cameras.unit(result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID))
        return CapturedRaw(synchronized(images) { images.toList() }, result, unit, path)
    }

    /** Closes any frames waiting in the reader. */
    private fun drain(reader: ImageReader) {
        while (true) {
            val img = runCatching { reader.acquireNextImage() }.getOrNull() ?: return
            img.close()
        }
    }

    private suspend fun precapture(dev: CameraDevice, s: CameraCaptureSession) {
        val surface = previewSurface ?: return
        val b = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
        b.addTarget(surface)
        ManualControls.apply(b, previewSettings, cameras.main.activeArray)
        b.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH)
        b.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START)
        val done = CompletableDeferred<Unit>()
        s.capture(b.build(), object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                done.complete(Unit)
            }
        }, handler)
        runCatching { withTimeout(1500) { done.await() } }
        // Give AE a moment to settle with the pre-flash.
        kotlinx.coroutines.delay(400)
    }

    fun close() {
        runCatching { session?.close() }
        runCatching { device?.close() }
        runCatching { rawReader?.close() }
        session = null
        device = null
        rawReader = null
    }

    fun shutdown() {
        close()
        thread.quitSafely()
    }

    companion object {
        const val MAX_IMAGES = 10
        const val MAX_IMAGES_FULL_RES = 2
    }
}
