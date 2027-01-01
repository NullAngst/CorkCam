package io.github.nullangst.corkcam.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.BuildConfig
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.pipeline.steps.OutputSpace
import io.github.nullangst.corkcam.core.storage.AppSettings
import io.github.nullangst.corkcam.core.storage.ExportSize
import io.github.nullangst.corkcam.core.storage.FolderGrants
import io.github.nullangst.corkcam.core.storage.Libraries
import io.github.nullangst.corkcam.core.storage.StorageFolder
import io.github.nullangst.corkcam.core.storage.ThemeChoice
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.FolderScanJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val app = CorkCamApp.instance
    val s by app.settings.state.collectAsState()
    val styleErrors by app.styleErrors.collectAsState()
    val profiles by app.cameraProfiles.collectAsState()
    val luts by app.luts.collectAsState()
    val styles by app.styles.collectAsState()
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    fun update(f: (AppSettings) -> AppSettings) = app.settings.update(f)

    fun granted(uri: Uri?, write: Boolean, apply: (AppSettings, String) -> AppSettings, after: (Uri) -> Unit = {}) {
        if (uri == null) return
        runCatching {
            FolderGrants.persist(app.contentResolver, uri, write)
            update { apply(it, uri.toString()) }
            after(uri)
            scope.launch { FolderScanJob.run(); DevelopQueue.refresh() }
        }.onFailure { note = it.message }
    }
    val storagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        granted(uri, true, { a, u -> a.copy(storageUri = u) }) { StorageFolder(app, it).ensureLayout() }
    }
    val lutPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        granted(uri, false, { a, u -> a.copy(lutUri = u) })
    }
    val profilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        granted(uri, true, { a, u -> a.copy(profileUri = u) })
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        granted(uri, false, { a, u -> a.copy(cameraProfileUri = u) })
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { scope.launch { FolderScanJob.run(); note = "Folders rescanned" } }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Rescan folders")
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            note?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }

            PanelTitle("Folders")
            FolderRow("Storage", "RAW, PNG-Export and JPG-Export live here", s.storageUri, true) { storagePicker.launch(null) }
            FolderRow("LUTs", "${luts.size} LUTs (.cube, .3dl, HaldCLUT .png)", s.lutUri, false) { lutPicker.launch(null) }
            FolderRow("Profiles", "${styles.all.size} styles, ${styleErrors.size} unreadable", s.profileUri, true) { profilePicker.launch(null) }
            FolderRow("Camera profiles", "${profiles?.bodies?.size ?: 0} bodies, ${profiles?.lenses?.size ?: 0} lenses", s.cameraProfileUri, false) { cameraPicker.launch(null) }
            if (s.profileUri.isNotBlank()) {
                OutlinedButton(onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { runCatching { Libraries.copyBundledStyles(app, s.profileUri) }.getOrDefault(0) }
                        note = "Copied $n bundled files into the profile folder"
                        FolderScanJob.run()
                    }
                }) { Text("Copy bundled styles to profile folder") }
            }
            (styleErrors + (profiles?.errors ?: emptyList())).forEach {
                Text("${it.name}: ${it.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            styles.all.filter { it.report.hasWarnings }.forEach { d ->
                Text("${d.style.fullName}: ${d.report.skipped.joinToString("; ")}", style = MaterialTheme.typography.bodySmall)
            }

            PanelTitle("Theme")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeChoice.entries.forEach { t ->
                    FilterChip(selected = !s.followSystem && s.theme == t, onClick = { update { it.copy(theme = t, followSystem = false) } }, label = { Text(t.label) })
                }
            }
            Toggle("Follow system light and dark", s.followSystem) { v -> update { it.copy(followSystem = v) } }
            if (s.followSystem) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ThemeChoice.DARK, ThemeChoice.OLED).forEach { t ->
                        FilterChip(selected = s.darkVariant == t, onClick = { update { it.copy(darkVariant = t) } }, label = { Text("Dark: ${t.label}") })
                    }
                }
            }
            Toggle("Keep the camera screen dark", s.cameraAlwaysDark) { v -> update { it.copy(cameraAlwaysDark = v) } }

            PanelTitle("Capture")
            Toggle("Stack automatically in low light (Auto mode)", s.autoStack) { v -> update { it.copy(autoStack = v) } }
            Toggle("Always stack (multi-frame stack for low light)", s.stackEnabled) { v -> update { it.copy(stackEnabled = v) } }
            if (s.stackEnabled) {
                SliderRow("Frames", s.stackFrames.toFloat(), Constants.STACK_MIN_FRAMES.toFloat()..Constants.STACK_MAX_FRAMES.toFloat(), { v -> update { it.copy(stackFrames = v.toInt()) } }, default = Constants.STACK_DEFAULT_FRAMES.toFloat()) { "${it.toInt()}" }
            }
            Toggle("Film look in the viewfinder", s.livePreviewLook) { v -> update { it.copy(livePreviewLook = v) } }
            Toggle("Experimental: 50 MP RAW for tight lenses", s.experimentalFullRes) { v ->
                // Turning it on again retries any RAW mode that failed on this phone.
                if (v) {
                    val app = io.github.nullangst.corkcam.CorkCamApp.instance
                    io.github.nullangst.corkcam.core.camera.RawPathMemory(app).forget()
                    io.github.nullangst.corkcam.core.camera.CfaMemory(app).forget()
                }
                update { it.copy(experimentalFullRes = v) }
            }
            Text(
                "For lenses longer than the phone camera (like the 50mm), shoots the main camera's full-resolution RAW and crops it, " +
                    "instead of cropping the normal 12 MP RAW. Not every phone allows it; if it fails, CorkCam falls back on its own. " +
                    "No stacking at full resolution. DNGs are about 100 MB each.",
                style = MaterialTheme.typography.bodySmall,
            )

            PanelTitle("Viewfinder")
            Toggle("Histogram", s.showHistogram) { v -> update { it.copy(showHistogram = v) } }
            Toggle("Highlight zebras", s.showZebras) { v -> update { it.copy(showZebras = v) } }
            Toggle("Level", s.showLevel) { v -> update { it.copy(showLevel = v) } }
            Toggle("Rule-of-thirds grid", s.showGrid) { v -> update { it.copy(showGrid = v) } }
            Toggle("Frame lines", s.showFrameLines) { v -> update { it.copy(showFrameLines = v) } }
            Toggle("Focus peaking in manual focus", s.focusPeaking) { v -> update { it.copy(focusPeaking = v) } }
            Toggle("Focusing screen overlay", s.focusScreenOverlay) { v -> update { it.copy(focusScreenOverlay = v) } }

            PanelTitle("Export")
            Toggle("PNG (to PNG-Export)", s.exportPng) { v -> update { it.copy(exportPng = v || !it.exportJpg) } }
            if (s.exportPng) Toggle("16-bit PNG", s.pngSixteenBit) { v -> update { it.copy(pngSixteenBit = v) } }
            Toggle("JPG (to JPG-Export)", s.exportJpg) { v -> update { it.copy(exportJpg = v || !it.exportPng) } }
            if (s.exportJpg) {
                SliderRow("JPG quality", s.jpgQuality.toFloat(), 80f..100f, { v -> update { it.copy(jpgQuality = v.toInt()) } }, default = Constants.JPG_DEFAULT_QUALITY.toFloat()) { "${it.toInt()}" }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutputSpace.entries.forEach { o ->
                    FilterChip(selected = s.outputSpace == o, onClick = { update { it.copy(outputSpace = o) } }, label = { Text(if (o == OutputSpace.SRGB) "sRGB" else "Display P3") })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ExportSize.entries.forEach { e ->
                    FilterChip(selected = s.exportSize == e, onClick = { update { it.copy(exportSize = e) } }, label = { Text(e.label) })
                }
            }

            PanelTitle("Debug")
            DebugSettings()

            PanelTitle("About")
            Text("CorkCam ${BuildConfig.VERSION_NAME}. GPL-3.0. No network access, no accounts, no analytics.", style = MaterialTheme.typography.bodySmall)
            Text("Source: https://github.com/NullAngst/CorkCam", style = MaterialTheme.typography.bodySmall)
            // Both licenses ask for these credits wherever their data ships.
            Text(
                "Portra 400 and CineStill 800T use film LUTs by Andrea Volpato, baked with spektrafilm " +
                    "(https://github.com/andreavolpato/spektrafilm), CC BY-SA 4.0.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Lens falloff, distortion and fringing are worked out from the Lensfun database (https://lensfun.github.io), CC BY-SA 3.0.",
                style = MaterialTheme.typography.bodySmall,
            )
            HorizontalDivider(Modifier.padding(vertical = 24.dp))
        }
    }
}

@Composable
private fun FolderRow(title: String, detail: String, uri: String, write: Boolean, onPick: () -> Unit) {
    val app = CorkCamApp.instance
    val ok = FolderGrants.isGranted(app.contentResolver, uri, write)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                when {
                    uri.isBlank() -> "Not set"
                    !ok -> "Access lost: the folder was moved, deleted or its permission removed"
                    else -> Uri.parse(uri).lastPathSegment?.substringAfter(':') ?: uri
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (uri.isNotBlank() && !ok) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            if (ok) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = onPick) { Text(if (uri.isBlank()) "Pick" else "Change") }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
