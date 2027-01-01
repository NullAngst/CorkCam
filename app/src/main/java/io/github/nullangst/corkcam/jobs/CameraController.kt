package io.github.nullangst.corkcam.jobs

import android.hardware.camera2.CameraManager
import android.view.OrientationEventListener
import android.view.Surface
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.camera.CameraDiscovery
import io.github.nullangst.corkcam.core.camera.CameraSession
import io.github.nullangst.corkcam.core.camera.MeterState
import io.github.nullangst.corkcam.core.camera.PhoneTurn
import io.github.nullangst.corkcam.core.camera.PreviewSettings
import io.github.nullangst.corkcam.core.camera.RawPath
import io.github.nullangst.corkcam.core.camera.RawPathMemory
import io.github.nullangst.corkcam.core.camera.RawStreamSetup
import io.github.nullangst.corkcam.core.camera.RearCameras
import io.github.nullangst.corkcam.core.debug.CameraDump
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.BodyProfile
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.emulation.SolvedExposure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the camera screen shows about the camera itself. */
data class CameraStatus(
    val ready: Boolean = false,
    val error: String? = null,
    val path: RawPath = RawPath.STANDARD,
    val lowResolution: Boolean = false,
    val lensTooWide: Boolean = false,
    val shooting: Boolean = false,
    val lastExposure: SolvedExposure? = null,
    val message: String? = null,
)

/**
 * Runs the camera for the camera screen: opens the session, frames the
 * emulated lens with the zoom ratio, picks the RAW path, and shoots. The
 * screen only draws and calls this.
 */
class CameraController(private val app: CorkCamApp = CorkCamApp.instance) {

    private val manager = app.getSystemService(CameraManager::class.java)
    private var session: CameraSession? = null
    private var surface: Surface? = null
    private val lock = Mutex()
    private val pathMemory = RawPathMemory(app)
    // Written from the camera coroutine and from the save thread's failure callback.
    private val failedPaths: MutableSet<RawPath> = java.util.Collections.synchronizedSet(pathMemory.load().toMutableSet())
    /** Bumped whenever the camera closes, so a shot cut off by leaving the screen isn't blamed on its RAW path. */
    @Volatile private var generation = 0
    /** True between a successful start and stop: whether reopening the camera is wanted at all. */
    @Volatile private var running = false

    private fun markFailed(path: RawPath) {
        failedPaths += path
        pathMemory.save(synchronized(failedPaths) { failedPaths.toSet() })
        DebugLog.log("camera", "RAW path ${path.label} doesn't work here; skipping it from now on")
    }

    /**
     * Opens [s] on the best path for [focal], falling back when a path's
     * session won't configure, which the experimental full-resolution path
     * can do on phones that don't officially support it.
     */
    private suspend fun openWithFallback(s: CameraSession, preview: Surface, focal: Double): RawPath {
        while (true) {
            val path = pathFor(s.cameras, focal)
            val r = runCatching { s.open(preview, path) }
            if (r.isSuccess) return path
            DebugLog.error("camera", "session on ${path.label} failed", r.exceptionOrNull())
            if (path != RawPath.CROPPED && path != RawPath.MAX_RES) throw r.exceptionOrNull()!!
            markFailed(path)
        }
    }
    private val _turn = MutableStateFlow(0)
    /** Quarter turns clockwise from upright that the phone is held at, in degrees. */
    val turn: StateFlow<Int> = _turn

    private val _meter = MutableStateFlow(MeterState())
    /** The live meter, mirrored from the session so the screen can collect it before the camera opens. */
    val meter: StateFlow<MeterState> = _meter
    private var meterJob: kotlinx.coroutines.Job? = null

    private val _status = MutableStateFlow(CameraStatus())
    val status: StateFlow<CameraStatus> = _status
    val cameras: RearCameras? get() = session?.cameras
    val currentSession: CameraSession? get() = session

    private val orientation = object : OrientationEventListener(app) {
        override fun onOrientationChanged(deg: Int) {
            if (deg == ORIENTATION_UNKNOWN) return
            _turn.value = PhoneTurn.next(_turn.value, deg)
        }
    }

    /** Equivalent focal length being framed: the lens profile on its body, or a phone camera. */
    fun framedFocal(lens: LensProfile?, body: BodyProfile?, phoneCameraEq: Double?): Double {
        val cams = cameras
        return when {
            lens != null -> lens.focalMm * Constants.EQUIVALENT_DIAGONAL_MM / (body?.diagonalMm ?: Constants.EQUIVALENT_DIAGONAL_MM)
            phoneCameraEq != null -> phoneCameraEq
            else -> cams?.main?.equivalentFocalMm?.toDouble() ?: 24.0
        }
    }

    suspend fun start(preview: Surface, focal: Double, settings: PreviewSettings) = lock.withLock {
        surface = preview
        // Settings can clear the memory to retry a path, so reload it each time the camera opens.
        failedPaths.clear()
        failedPaths += pathMemory.load()
        runCatching {
            val s = session ?: CameraSession(manager, CameraDiscovery.discover(manager)).also {
                session = it
                CameraDump.dumpAll(manager)
            }
            meterJob?.cancel()
            meterJob = app.scope.launch { s.meter.collect { m -> _meter.value = m } }
            val path = openWithFallback(s, preview, focal)
            s.updatePreview(settings.copy(zoomRatio = s.cameras.zoomFor(focal)))
            orientation.enable()
            app.sensorLogger.start()
            running = true
            publish(s.cameras, focal, path)
        }.onFailure {
            DebugLog.error("camera", "could not start the camera", it)
            _status.value = _status.value.copy(ready = false, error = it.message)
        }
    }

    /** Called when the look or the phone camera changes: reframe, and reconfigure if the RAW path changes. */
    suspend fun reframe(focal: Double, settings: PreviewSettings) = lock.withLock {
        val s = session ?: return@withLock
        val preview = surface ?: return@withLock
        val wanted = pathFor(s.cameras, focal)
        val path = if (wanted != s.path) runCatching { openWithFallback(s, preview, focal) }
            .onFailure { DebugLog.error("camera", "reconfigure failed", it) }.getOrDefault(s.path) else wanted
        s.updatePreview(settings.copy(zoomRatio = s.cameras.zoomFor(focal)))
        publish(s.cameras, focal, path)
    }

    fun updatePreview(settings: PreviewSettings, focal: Double) {
        val s = session ?: return
        s.updatePreview(settings.copy(zoomRatio = s.cameras.zoomFor(focal)))
    }

    suspend fun shoot(shot: ShotSettings): Result<CaptureJob.Outcome> {
        val s = session ?: return Result.failure(IllegalStateException("camera not ready"))
        _status.value = _status.value.copy(shooting = true, message = null)
        val startedIn = generation
        val result = runCatching {
            // Under the lock, so a lens change can't reconfigure the session mid-capture.
            lock.withLock {
                CaptureJob.shoot(s, shot, app, onSaveFailed = { e ->
                    // A full-resolution save failed after the shutter came back: fall back like a failed shot.
                    app.scope.launch {
                        DebugLog.error("capture", "background save failed on ${RawPath.MAX_RES.label}", e)
                        markFailed(RawPath.MAX_RES)
                        // Only reconfigure a camera that's still running; not one the user has left.
                        if (running && session === s) {
                            lock.withLock { surface?.let { surf -> runCatching { openWithFallback(s, surf, shot.framedFocalMm) } } }
                            publish(s.cameras, shot.framedFocalMm, s.path)
                        }
                        _status.value = _status.value.copy(message = "Saving a 50 MP frame failed; 50 MP is off for this phone now. That shot was lost.")
                    }
                })
            }
        }
        result.onSuccess { o ->
            _status.value = _status.value.copy(shooting = false, lastExposure = o.exposure)
            if (o.sensorIgnoredCrop) {
                // The frame is fine (it crops when developing), but the camera won't crop
                // in the sensor, so stop claiming it does and show the low-resolution warning.
                markFailed(RawPath.CROPPED)
                lock.withLock {
                    surface?.let { surf -> runCatching { openWithFallback(s, surf, shot.framedFocalMm) } }
                }
                publish(s.cameras, shot.framedFocalMm, s.path)
                _status.value = _status.value.copy(
                    message = if (s.path == RawPath.MAX_RES) "This phone's camera won't crop RAW in the sensor; switched to full-resolution RAW (experimental)."
                    else "This phone's camera won't crop RAW in the sensor, so tighter lenses are cropped from the full frame at lower resolution.",
                )
            }
        }
        result.onFailure { e ->
            DebugLog.error("capture", "shot failed on path ${s.path.label}", e)
            val path = s.path
            if (generation != startedIn || !running) {
                // The camera closed during the shot (the app went to the background): not the RAW path's fault.
                _status.value = _status.value.copy(shooting = false, message = "The shot was interrupted.")
            } else if (path == RawPath.CROPPED || path == RawPath.MAX_RES) {
                // This path doesn't work on this phone: fall back for the rest of the session.
                markFailed(path)
                lock.withLock {
                    surface?.let { surf -> runCatching { openWithFallback(s, surf, shot.framedFocalMm) } }
                }
                publish(s.cameras, shot.framedFocalMm, s.path)
                _status.value = _status.value.copy(shooting = false, message = "That RAW mode failed on this phone; switched to ${s.path.label}. Try again.")
            } else {
                _status.value = _status.value.copy(shooting = false, message = e.message)
            }
        }
        return result
    }

    private fun pathFor(cams: RearCameras, focal: Double): RawPath {
        val unit = cams.unitForFocal(focal)
        return RawStreamSetup.choose(cams, focal / unit.equivalentFocalMm, unit, failedPaths, app.settings.current.experimentalFullRes)
    }

    private fun publish(cams: RearCameras, focal: Double, path: RawPath) {
        val unit = cams.unitForFocal(focal)
        val ratio = focal / unit.equivalentFocalMm
        _status.value = _status.value.copy(
            ready = true, error = null, path = path,
            lowResolution = RawStreamSetup.isLowResolution(path, cams, ratio),
            lensTooWide = ratio < 0.98,
        )
    }

    fun stop() {
        running = false
        generation++
        orientation.disable()
        app.sensorLogger.stop()
        session?.close()
        _status.value = _status.value.copy(ready = false)
    }

    fun shutdown() {
        stop()
        session?.shutdown()
        session = null
    }
}
