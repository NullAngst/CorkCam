package io.github.nullangst.corkcam.ui

import android.hardware.camera2.CameraCharacteristics
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.camera.FlashSetting
import io.github.nullangst.corkcam.core.camera.MeterPoint
import io.github.nullangst.corkcam.core.camera.PhoneTurn
import io.github.nullangst.corkcam.core.camera.PreviewCrop
import io.github.nullangst.corkcam.core.camera.PreviewRenderer
import io.github.nullangst.corkcam.core.camera.PreviewSettings
import io.github.nullangst.corkcam.core.camera.RawPath
import io.github.nullangst.corkcam.core.camera.ViewfinderOptions
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.EmulationMode
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.ExposureStops
import io.github.nullangst.corkcam.core.emulation.FocusScreen
import io.github.nullangst.corkcam.core.emulation.MeterScale
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.ThemeChoice
import io.github.nullangst.corkcam.jobs.CameraController
import io.github.nullangst.corkcam.jobs.CaptureJob
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.DevelopRunner
import io.github.nullangst.corkcam.jobs.FilmPreviews
import io.github.nullangst.corkcam.jobs.LevelSensor
import io.github.nullangst.corkcam.jobs.ShotSettings
import io.github.nullangst.corkcam.jobs.ThumbLoader
import io.github.nullangst.corkcam.jobs.toImageBitmap
import io.github.nullangst.corkcam.ui.finder.CLOSEST_FOCUS
import io.github.nullangst.corkcam.ui.finder.FilmChoice
import io.github.nullangst.corkcam.ui.finder.Finder
import io.github.nullangst.corkcam.ui.finder.FinderActions
import io.github.nullangst.corkcam.ui.finder.FinderState
import io.github.nullangst.corkcam.ui.finder.LensChoice
import io.github.nullangst.corkcam.ui.finder.LookPanel
import io.github.nullangst.corkcam.ui.finder.MeterReading
import io.github.nullangst.corkcam.ui.finder.TextButtonState
import io.github.nullangst.corkcam.ui.finder.Tray
import io.github.nullangst.corkcam.ui.finder.WheelKind
import io.github.nullangst.corkcam.ui.finder.WheelModel
import io.github.nullangst.corkcam.ui.finder.glassShare
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** A shot on its way: how the viewfinder looked, and the newest finished frame at that moment. */
private class Negative(val picture: ImageBitmap, val after: String?)

/**
 * The camera: keeps what's set, runs the camera and the preview, and turns all
 * of it into a [FinderState] for [Finder] to draw.
 */
@Composable
fun CameraScreen(onGallery: () -> Unit, onSettings: () -> Unit) {
    val app = CorkCamApp.instance
    val settings by app.settings.state.collectAsState()
    val profiles by app.cameraProfiles.collectAsState()
    val styles by app.styles.collectAsState()
    val frames by DevelopQueue.frames.collectAsState()
    val queue by DevelopQueue.status.collectAsState()
    val controller = remember { CameraController() }
    val status by controller.status.collectAsState()
    val meter by controller.meter.collectAsState()
    val turn by controller.turn.collectAsState()
    val level = remember { LevelSensor(app) }
    val roll by level.roll.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var hist by remember { mutableStateOf(IntArray(64)) }
    var shutter by remember { mutableStateOf(1.0 / 125) }
    var iso by remember { mutableStateOf(200) }
    var fStop by remember { mutableStateOf(5.6) }
    var comp by remember { mutableStateOf(0.0) }
    var backlight by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(FlashSetting.OFF) }
    var timer by remember { mutableStateOf(0) }
    var phoneCam by remember { mutableStateOf<Double?>(null) }
    var manualFocus by remember { mutableStateOf<Float?>(null) }
    var tapPoint by remember { mutableStateOf<MeterPoint?>(null) }
    var tray by remember { mutableStateOf<Tray?>(null) }
    var showLook by remember { mutableStateOf(false) }
    var wheelKind by remember { mutableStateOf(WheelKind.SPEED) }
    var countdown by remember { mutableStateOf(0) }
    var previews by remember { mutableStateOf(emptyMap<String, ImageBitmap>()) }
    var negative by remember { mutableStateOf<Negative?>(null) }

    val mode = settings.mode
    val body = if (mode.body) profiles?.body(settings.bodyId) else null
    val lens = if (mode.lens) profiles?.lens(settings.lensId) else null
    val focal = controller.framedFocal(lens, body, phoneCam)
    val screenRotation = PhoneTurn.screenRotation(turn)
    // The phone's own aperture never changes, so aperture priority needs a camera that has it.
    val allowedModes = (listOf(ExposureMode.AUTO) + (body?.exposureModes ?: listOf(ExposureMode.SHUTTER_PRIORITY, ExposureMode.MANUAL))).distinct()
    val exposureMode = if (settings.exposureMode in allowedModes) settings.exposureMode else ExposureMode.AUTO
    val compEv = if (body?.backlightEv != null) (if (backlight) body.backlightEv else 0.0) else comp
    val aeStep = controller.cameras?.logicalChars?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toDouble() ?: (1.0 / 3)
    // The film's own speed, which the meter, the simulated aperture and the grain all follow.
    val loaded = if (mode.filmColor) settings.filmStyle else settings.grainStyle
    val boxIso = styles.filmFor(loaded).iso

    fun setMode(m: ExposureMode) {
        if (m != settings.exposureMode) app.settings.update { it.copy(exposureMode = m) }
    }

    val previewSettings = PreviewSettings(
        manualExposureNs = if (exposureMode == ExposureMode.MANUAL) (shutter * 1e9).toLong() else null,
        manualIso = if (exposureMode == ExposureMode.MANUAL) iso else null,
        exposureCompSteps = (compEv / aeStep).roundToInt(),
        centerWeighted = body != null,
        meterPoint = if (body == null) tapPoint else null,
        focusDiopters = manualFocus,
        focusPoint = tapPoint,
        flash = flash,
    )

    fun shot() = ShotSettings(
        mode = mode, exposureMode = exposureMode, body = body, lens = lens,
        filmStyle = settings.filmStyle, grainStyle = settings.grainStyle, boxIso = boxIso,
        seconds = shutter, iso = iso, fStop = fStop, compEv = compEv,
        stackFrames = if (settings.stackEnabled) settings.stackFrames else 1,
        autoStack = settings.autoStack,
        deviceRotation = turn, framedFocalMm = focal,
    )

    val evKey = (meter.ev100 * 10).roundToInt()
    val solved = remember(evKey, exposureMode, shutter, iso, fStop, compEv, focal, body, lens, boxIso, status.ready, settings.autoStack, settings.stackEnabled) {
        controller.currentSession?.let { runCatching { CaptureJob.solve(it, shot()) }.getOrNull() }
    }

    val glView = remember { mutableStateOf<GLSurfaceView?>(null) }
    val focalNow = rememberUpdatedState(focal)
    val previewNow = rememberUpdatedState(previewSettings)
    val renderer = remember {
        PreviewRenderer(
            onSurface = { surface, _ -> scope.launch { controller.start(surface, focalNow.value, previewNow.value) } },
            onHistogram = { hist = it },
            requestRender = { glView.value?.requestRender() },
        )
    }
    // The loaded stock's colors, worked out by the same steps that develop it.
    LaunchedEffect(settings.livePreviewLook, mode, settings.filmStyle, styles) {
        renderer.look = if (!settings.livePreviewLook) null else runCatching {
            DevelopRunner.viewfinderLut(Recipe(mode = mode, filmStyle = settings.filmStyle))
        }.onFailure { if (it is CancellationException) throw it else DebugLog.error("viewfinder", "could not work out the film look", it) }.getOrNull()
    }
    val filmPreviews = remember(styles) { FilmPreviews(renderer) }
    LaunchedEffect(tray, mode, filmPreviews, screenRotation) {
        previews = emptyMap()
        val names = styles.filmStyles.map { it.style.fullName }
        while (tray == Tray.FILM && mode.filmColor) {
            val taken = filmPreviews.take(names, screenRotation)
            if (taken != null) previews = taken
            if (taken == null || filmPreviews.isReady(names)) delay(Constants.FILM_PREVIEW_MS)
        }
    }
    LaunchedEffect(settings.showZebras, settings.focusPeaking, settings.showHistogram, manualFocus) {
        renderer.options = ViewfinderOptions(
            zebras = settings.showZebras,
            peaking = settings.focusPeaking && manualFocus != null,
            histogram = settings.showHistogram,
        )
    }
    LaunchedEffect(focal) { controller.reframe(focal, previewSettings) }
    LaunchedEffect(previewSettings) { controller.updatePreview(previewSettings, focal) }
    DisposableEffect(Unit) {
        if (settings.showLevel) level.start()
        onDispose {
            level.stop()
            controller.shutdown()
            renderer.release()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        controller.stop()
        glView.value?.onPause()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { glView.value?.onResume() }
    LightStatusBarIcons()
    BackHandler(enabled = tray != null || showLook) {
        if (showLook) showLook = false else tray = null
    }

    // The newest finished picture. A negative stays in its place until a newer one is ready.
    val latest = frames.firstOrNull { it.thumb != null }
    val thumb by produceState(initialValue = latest?.thumb?.let { ThumbLoader.cached(it) }, latest?.thumb) {
        value = latest?.thumb?.let { ThumbLoader.load(it) }
    }
    val waiting = queue.developing + queue.exporting + queue.saving
    val undeveloped = negative?.takeIf { it.after == latest?.file?.name }
    LaunchedEffect(negative, waiting, status.shooting) {
        if (negative != null && waiting == 0 && !status.shooting) {
            delay(Constants.NEGATIVE_KEEP_MS)
            negative = null
        }
    }

    // Set on the press itself: status.shooting only turns on once the capture coroutine
    // runs, so a quick double tap could otherwise start two captures.
    var pressed by remember { mutableStateOf(false) }
    fun press() {
        if (pressed || status.shooting || countdown > 0) return
        pressed = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            try {
                for (s in timer downTo 1) { countdown = s; delay(1000) }
                countdown = 0
                val settingsNow = shot()
                val newest = frames.firstOrNull { it.thumb != null }?.file?.name
                renderer.picture { negative = Negative(it.upright(PhoneTurn.screenRotation(settingsNow.deviceRotation)).toImageBitmap(), newest) }
                // The shot itself runs on the app's scope, so leaving the screen mid-save
                // doesn't cancel writing a frame that's already been captured.
                val result = app.scope.async { controller.shoot(settingsNow) }.await()
                if (result.isFailure) negative = null
            } finally {
                countdown = 0
                pressed = false
            }
        }
    }

    val speeds = when {
        ExposureMode.SHUTTER_PRIORITY !in allowedModes && ExposureMode.MANUAL !in allowedModes -> emptyList()
        else -> body?.shutterSpeeds ?: ExposureStops.PHONE_SPEEDS
    }
    // With a camera emulated, the speed is that camera's. Otherwise it's the phone's.
    val picked = solved?.let { if (body != null) body.snapShutter(it.filmSeconds) else it.seconds }
    val wheel = when {
        wheelKind == WheelKind.ISO && exposureMode == ExposureMode.MANUAL -> WheelModel.isos(iso)
        wheelKind == WheelKind.COMPENSATION && exposureMode != ExposureMode.MANUAL && body?.backlightEv == null -> WheelModel.compensation(comp)
        else -> WheelModel.speeds(speeds, exposureMode, shutter, picked, ExposureMode.MANUAL in allowedModes)
    }
    fun onWheel(i: Int) {
        when (wheel.kind) {
            WheelKind.ISO -> iso = ExposureStops.ISOS[i]
            WheelKind.COMPENSATION -> comp = ExposureStops.COMPENSATION[i]
            WheelKind.SPEED -> if (i == 0) setMode(ExposureMode.AUTO) else {
                shutter = speeds[i - 1]
                if (exposureMode != ExposureMode.MANUAL) setMode(if (ExposureMode.SHUTTER_PRIORITY in allowedModes) ExposureMode.SHUTTER_PRIORITY else ExposureMode.MANUAL)
            }
        }
    }
    fun onManual() {
        // ISO and EV each belong to one side of this switch, and the speed to both.
        wheelKind = WheelKind.SPEED
        if (exposureMode == ExposureMode.MANUAL) return setMode(ExposureMode.AUTO)
        // Starts from what the camera had picked, so the picture doesn't jump.
        solved?.let { e ->
            shutter = ExposureStops.nearest(speeds, e.seconds)
            iso = nearestIso(e.iso)
        }
        setMode(ExposureMode.MANUAL)
    }

    val compensation = when {
        exposureMode == ExposureMode.MANUAL -> TextButtonState("ISO", "$iso", wheel.kind == WheelKind.ISO)
        body?.backlightEv != null -> TextButtonState("Backlight", "${WheelModel.evMark(body.backlightEv)} EV", backlight)
        else -> TextButtonState("EV", WheelModel.evMark(comp), wheel.kind == WheelKind.COMPENSATION || comp != 0.0)
    }
    fun onCompensation() {
        when {
            exposureMode == ExposureMode.MANUAL -> wheelKind = if (wheel.kind == WheelKind.ISO) WheelKind.SPEED else WheelKind.ISO
            body?.backlightEv != null -> backlight = !backlight
            else -> wheelKind = if (wheel.kind == WheelKind.COMPENSATION) WheelKind.SPEED else WheelKind.COMPENSATION
        }
    }

    val units = controller.cameras?.units ?: emptyList()
    val lenses = if (mode.lens) {
        profiles?.lenses.orEmpty().map { LensChoice(it.id, "${it.focalMm.roundToInt()}mm", "f/${MeterScale.mark(it.apertureMax)}", it.focalMm, glassShare(it.focalMm, it.apertureMax)) }
    } else {
        units.map { u -> u.equivalentFocalMm.toDouble().let { LensChoice(u.id, "${it.roundToInt()}mm", "phone", it, 0.5f) } }
    }
    val lensId = if (mode.lens) lens?.id ?: "" else units.minByOrNull { abs(it.equivalentFocalMm - focal) }?.id ?: ""

    val reading = body?.let {
        val phoneAperture = controller.cameras?.unit(meter.activePhysicalId)?.aperture?.toDouble() ?: 1.7
        val scale = MeterScale(lens?.apertureMax ?: phoneAperture, lens?.apertureMin ?: Constants.NARROWEST_F_STOP)
        val held = exposureMode == ExposureMode.APERTURE_PRIORITY
        MeterReading(
            scale = scale,
            fStop = if (held) fStop else solved?.simulatedAperture ?: scale.widest,
            outside = when (solved?.warning) { "under" -> -1; "over" -> 1; else -> 0 },
            held = held,
            canHold = ExposureMode.APERTURE_PRIORITY in allowedModes,
        )
    }

    val state = FinderState(
        screenRotation = screenRotation,
        aspect = body?.aspect?.toFloat() ?: PHONE_ASPECT,
        films = (if (mode.filmColor) styles.filmStyles else styles.grainStyles).map { FilmChoice(it.style.fullName, styles.labelFor(it.style.fullName), it.report.hasWarnings) },
        filmId = loaded,
        previews = previews,
        lenses = lenses,
        lensId = lensId,
        lookName = when (mode) {
            EmulationMode.FULL -> "All on"
            EmulationMode.NO_LENS -> "No lens"
            EmulationMode.FILM_ONLY -> "Film only"
            EmulationMode.GRAIN_ONLY -> "Grain only"
        },
        tray = tray,
        reading = reading,
        phoneReadout = solved?.let { listOf(ExposureStops.speed(it.seconds), "ISO ${it.iso}") } ?: emptyList(),
        wheel = wheel,
        compensation = compensation,
        focus = manualFocus,
        flash = flash,
        timerSeconds = timer,
        countdown = countdown,
        ready = status.ready,
        shooting = status.shooting,
        lastFrame = thumb,
        negative = undeveloped?.picture,
        waiting = waiting,
        messages = listOfNotNull(
            status.error,
            status.message,
            if (status.lowResolution) "This phone can't crop RAW in the sensor; this frame will be low resolution" else null,
            if (status.lensTooWide) "This lens is wider than the phone's cameras" else null,
            if (DevelopQueue.storage() == null) "Storage folder unavailable, pick it again in Settings" else null,
        ),
        notes = listOfNotNull(
            // 50 MP never stacks (several frames that size don't fit in memory).
            solved?.takeIf { it.stackFrames > 1 && !settings.stackEnabled && status.path != RawPath.MAX_RES }?.let { "Stack ${it.stackFrames}" },
            solved?.takeIf { exposureMode == ExposureMode.MANUAL && abs(it.meterOffsetEv) >= 0.3 }?.let { "${WheelModel.evMark(it.meterOffsetEv)} EV" },
        ),
        debug = if (settings.debug) "Debug" + (if (status.path != RawPath.STANDARD) ", ${status.path.label}" else "") else null,
        grid = settings.showGrid,
        splitImage = settings.focusScreenOverlay && body != null && body.focusScreen != FocusScreen.PLAIN_MATTE,
        lean = if (settings.showLevel) leanFrom(roll, screenRotation) else null,
        histogram = if (settings.showHistogram) hist else null,
    )
    val actions = FinderActions(
        onShutter = ::press,
        onGallery = onGallery,
        onSettings = onSettings,
        onFlash = { flash = FlashSetting.entries[(flash.ordinal + 1) % FlashSetting.entries.size] },
        onTimer = { timer = when (timer) { 0 -> 2; 2 -> 10; else -> 0 } },
        onTray = { tray = it },
        onFilm = { id -> app.settings.update { if (mode.filmColor) it.copy(filmStyle = id) else it.copy(grainStyle = id) } },
        onLens = { id ->
            if (mode.lens) app.settings.update { it.copy(lensId = id) }
            else phoneCam = units.firstOrNull { it.id == id }?.equivalentFocalMm?.toDouble()
        },
        onLook = { tray = null; showLook = true },
        onWheel = ::onWheel,
        onManual = ::onManual,
        onHoldStop = { fStop = it; setMode(ExposureMode.APERTURE_PRIORITY) },
        onCompensation = ::onCompensation,
        onFocusMode = {
            manualFocus = if (manualFocus == null) meter.focusDiopters.coerceIn(0f, CLOSEST_FOCUS) else null
            if (manualFocus == null) DebugLog.log("ui", "autofocus")
        },
        onFocus = { manualFocus = it },
    )

    CorkCamTheme(ThemeChoice.OLED) {
        Finder(
            state,
            actions,
            panel = if (!showLook) null else {
                {
                    LookPanel(onDismiss = { showLook = false }) {
                        LookOptions(
                            choice = LookChoice(settings.mode, settings.filmStyle, settings.grainStyle, settings.bodyId, settings.lensId),
                            styles = styles,
                            profiles = profiles,
                            phoneCameras = units,
                            phoneCameraEq = phoneCam,
                            onChange = { c ->
                                app.settings.update { it.copy(mode = c.mode, filmStyle = c.filmStyle, grainStyle = c.grainStyle, bodyId = c.bodyId, lensId = c.lensId) }
                            },
                            onPhoneCamera = { phoneCam = it },
                        )
                    }
                }
            },
        ) {
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(3)
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                        glView.value = this
                    }
                },
                modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { o ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        tapPoint = PreviewCrop(w, h).meterPoint(o.x / w, o.y / h)
                    }
                },
            )
        }
    }
}

/** The phone's sensors are 4:3. */
private const val PHONE_ASPECT = 4f / 3f

private fun nearestIso(iso: Int): Int = ExposureStops.nearest(ExposureStops.ISOS.map { it.toDouble() }, iso.toDouble()).roundToInt()

/**
 * How far to turn the level line clockwise so it stays level in the world.
 * [roll] is the phone's own turn, counted from upright and growing
 * counterclockwise, so the line goes the other way.
 */
internal fun leanFrom(roll: Float, screenRotation: Int): Float {
    val held = when (screenRotation) { 90 -> 90f; 270 -> -90f; else -> 0f }
    val lean = roll - held
    return if (lean > 180f) lean - 360f else if (lean < -180f) lean + 360f else lean
}

/** The screen is black whatever the system's theme is, so the status bar's icons have to be light. */
@Composable
private fun LightStatusBarIcons() {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, view)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}
