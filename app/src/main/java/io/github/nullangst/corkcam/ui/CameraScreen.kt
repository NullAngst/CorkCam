package io.github.nullangst.corkcam.ui

import android.hardware.camera2.CameraCharacteristics
import android.opengl.GLSurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Timer10
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.camera.FlashSetting
import io.github.nullangst.corkcam.core.camera.MeterPoint
import io.github.nullangst.corkcam.core.camera.PreviewRenderer
import io.github.nullangst.corkcam.core.camera.PreviewSettings
import io.github.nullangst.corkcam.core.camera.RawPath
import io.github.nullangst.corkcam.core.camera.ViewfinderOptions
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.emulation.ExposureMode
import io.github.nullangst.corkcam.core.emulation.FocusScreen
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.jobs.CameraController
import io.github.nullangst.corkcam.jobs.CaptureJob
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.DevelopRunner
import io.github.nullangst.corkcam.jobs.LevelSensor
import io.github.nullangst.corkcam.jobs.ShotSettings
import io.github.nullangst.corkcam.jobs.ThumbLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
    var showLook by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(0) }

    val mode = settings.mode
    val body = if (mode.body) profiles?.body(settings.bodyId) else null
    val lens = if (mode.lens) profiles?.lens(settings.lensId) else null
    val focal = controller.framedFocal(lens, body, phoneCam)
    val allowedModes = body?.exposureModes?.let { (listOf(ExposureMode.AUTO) + it).distinct() } ?: ExposureMode.entries
    val exposureMode = if (settings.exposureMode in allowedModes) settings.exposureMode else ExposureMode.AUTO
    val compEv = if (body?.backlightEv != null) (if (backlight) body.backlightEv else 0.0) else comp
    val aeStep = controller.cameras?.logicalChars?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toDouble() ?: (1.0 / 3)
    // The film's own speed, which the meter, the simulated aperture and the grain all follow.
    val boxIso = styles.filmFor(if (mode.filmColor) settings.filmStyle else settings.grainStyle).iso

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
        deviceRotation = controller.deviceRotation, framedFocalMm = focal,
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
                // The shot itself runs on the app's scope, so leaving the screen mid-save
                // doesn't cancel writing a frame that's already been captured.
                app.scope.async { controller.shoot(settingsNow) }.await()
            } finally {
                countdown = 0
                pressed = false
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        // Top bar.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // The chips share whatever the icons leave, and the look chip shortens its text
            // rather than pushing the icons off screen.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = { showLook = true }, modifier = Modifier.weight(1f, fill = false), label = {
                    Text(
                        if (mode.filmColor) "${mode.label} · ${styles.get(settings.filmStyle)?.style?.displayName ?: settings.filmStyle.substringAfterLast('|')}" else mode.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                })
                AssistChip(onClick = {
                    val next = allowedModes[(allowedModes.indexOf(exposureMode) + 1) % allowedModes.size]
                    app.settings.update { it.copy(exposureMode = next) }
                }, label = { Text(exposureMode.short) }, modifier = Modifier.semantics { contentDescription = "Exposure mode ${exposureMode.label}" })
            }
            if (settings.debug) Text("DBG", color = Color(0xFFE53935), style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = { flash = FlashSetting.entries[(flash.ordinal + 1) % FlashSetting.entries.size] }) {
                Icon(
                    when (flash) { FlashSetting.OFF -> Icons.Filled.FlashOff; FlashSetting.ON -> Icons.Filled.FlashOn; FlashSetting.AUTO -> Icons.Filled.FlashAuto },
                    contentDescription = "Flash ${flash.label}",
                )
            }
            IconButton(onClick = { timer = when (timer) { 0 -> 2; 2 -> 10; else -> 0 } }) {
                Icon(when (timer) { 0 -> Icons.Filled.TimerOff; 2 -> Icons.Filled.Timer; else -> Icons.Filled.Timer10 }, contentDescription = "Self-timer ${timer}s")
            }
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
        }

        // Viewfinder.
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(Color.Black)) {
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
                    detectTapGestures { o -> tapPoint = MeterPoint(o.y / size.height, 1f - o.x / size.width) }
                },
            )
            FrameOverlay(
                frameAspect = if (body != null && settings.showFrameLines) body.aspect.toFloat() else null,
                grid = settings.showGrid,
                focusScreen = body != null && settings.focusScreenOverlay && body.focusScreen != FocusScreen.PLAIN_MATTE,
            )
            if (settings.showLevel) LevelIndicator(roll)
            if (settings.showHistogram) Histogram(hist, Modifier.align(Alignment.TopStart).padding(8.dp))
            if (countdown > 0) Text("$countdown", style = MaterialTheme.typography.displayLarge, color = Color.White, modifier = Modifier.align(Alignment.Center))
            Column(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val warnings = listOfNotNull(
                    status.error,
                    status.message,
                    if (status.lowResolution) "This phone can't crop RAW in the sensor; this frame will be low resolution" else null,
                    if (status.lensTooWide) "This lens is wider than the phone's cameras" else null,
                    if (DevelopQueue.storage() == null) "Storage folder unavailable, pick it again in Settings" else null,
                )
                warnings.forEach { Text(it, color = Color(0xFFFFCC80), style = MaterialTheme.typography.bodySmall) }
                solved?.let { e ->
                    val readout = buildString {
                        // With a camera emulated, show what that camera is set to. In Manual you set the phone's ISO.
                        val filmCamera = mode.lens || body != null
                        append(shutterLabel(if (filmCamera) body?.snapShutter(e.filmSeconds) ?: e.filmSeconds else e.seconds))
                        append("   ISO ").append(if (filmCamera && exposureMode != ExposureMode.MANUAL) boxIso else e.iso)
                        if (filmCamera) append("   f/").append("%.1f".format(e.simulatedAperture))
                        e.warning?.let { append("   ").append(if (it == "over") "OVER" else "UNDER") }
                        // 50 MP never stacks (several frames that size don't fit in memory).
                        if (e.stackFrames > 1 && !settings.stackEnabled && status.path != RawPath.MAX_RES) append("   STACK ").append(e.stackFrames)
                    }
                    Text(readout, color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
        }

        // Dials, hidden in Auto.
        when (exposureMode) {
            ExposureMode.AUTO -> Spacer(Modifier.padding(4.dp))
            ExposureMode.SHUTTER_PRIORITY -> DialRow {
                HorizontalDial("Shutter", shutterStops(body), nearestStop(shutterStops(body), shutter), ::shutterLabel, { shutter = it })
            }
            ExposureMode.APERTURE_PRIORITY -> DialRow {
                val stops = APERTURE_STOPS.filter { lens == null || it in lens.apertureMax - 0.05..lens.apertureMin + 0.05 }
                HorizontalDial("Aperture", stops, nearestStop(stops, fStop), { "f/$it" }, { fStop = it })
            }
            ExposureMode.MANUAL -> DialRow {
                HorizontalDial("Shutter", shutterStops(body), nearestStop(shutterStops(body), shutter), ::shutterLabel, { shutter = it }, Modifier.weight(1f))
                HorizontalDial("ISO", ISO_STOPS, ISO_STOPS.minBy { kotlin.math.abs(it - iso) }, { "$it" }, { iso = it }, Modifier.weight(1f))
            }
        }
        if (exposureMode != ExposureMode.MANUAL) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (body?.backlightEv != null) {
                    FilterChip(selected = backlight, onClick = { backlight = !backlight }, label = { Text("Backlight +${body.backlightEv} EV") })
                } else {
                    Text("EV ${"%+.1f".format(comp)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
                    Slider(value = comp.toFloat(), onValueChange = { comp = (it * 3).roundToInt() / 3.0 }, valueRange = -3f..3f, modifier = Modifier.weight(1f))
                }
            }
        }
        manualFocus?.let { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Focus", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
                Slider(value = d, onValueChange = { manualFocus = it }, valueRange = 0f..10f, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.weight(1f))

        // Bottom row: last frame, shutter, focus mode or phone camera.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // The newest finished thumbnail stays up while the next shot develops.
            val latest = frames.firstOrNull { it.thumb != null }
            val thumb by produceState(initialValue = latest?.thumb?.let { ThumbLoader.cached(it) }, latest?.thumb) {
                value = latest?.thumb?.let { ThumbLoader.load(it) }
            }
            val waiting = queue.developing + queue.exporting + queue.saving
            Box(
                Modifier.size(56.dp).clickable(onClick = onGallery)
                    .semantics { contentDescription = if (waiting > 0) "Gallery, $waiting processing" else "Gallery" },
            ) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                if (waiting > 0) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), strokeWidth = 3.dp)
                    Text(
                        "$waiting",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            Box(
                Modifier.size(76.dp).border(4.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(8.dp).clip(CircleShape)
                    .background(if (status.shooting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    .clickable(enabled = status.ready) { press() }
                    .semantics { contentDescription = "Shutter" },
            )
            IconButton(onClick = {
                manualFocus = if (manualFocus == null) meter.focusDiopters.coerceIn(0f, 10f) else null
                if (manualFocus == null) DebugLog.log("ui", "autofocus")
            }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Filled.CenterFocusStrong, contentDescription = if (manualFocus == null) "Switch to manual focus" else "Switch to autofocus",
                    tint = if (manualFocus != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        }
        if (status.path != RawPath.STANDARD && settings.debug) {
            Text("RAW: ${status.path.label}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
        }
    }

    if (showLook) {
        LookSheet(
            choice = LookChoice(settings.mode, settings.filmStyle, settings.grainStyle, settings.bodyId, settings.lensId),
            styles = styles,
            profiles = profiles,
            phoneCameras = controller.cameras?.units ?: emptyList(),
            phoneCameraEq = phoneCam,
            onChange = { c ->
                app.settings.update { it.copy(mode = c.mode, filmStyle = c.filmStyle, grainStyle = c.grainStyle, bodyId = c.bodyId, lensId = c.lensId) }
            },
            onPhoneCamera = { phoneCam = it },
            onDismiss = { showLook = false },
        )
    }
}

private fun shutterStops(body: io.github.nullangst.corkcam.core.emulation.BodyProfile?): List<Double> =
    body?.shutterSpeeds ?: PHONE_SHUTTER_STOPS
