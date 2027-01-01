package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.storage.CropRect
import io.github.nullangst.corkcam.core.styles.ModuleStack
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.GalleryActions
import io.github.nullangst.corkcam.jobs.EditSession
import io.github.nullangst.corkcam.jobs.RecipeClipboard
import kotlinx.coroutines.launch

@Composable
fun EditScreen(frameName: String, onBack: () -> Unit, onDeleted: () -> Unit = onBack) {
    val app = CorkCamApp.instance
    val frames by DevelopQueue.frames.collectAsState()
    val item = frames.firstOrNull { it.file.name == frameName }
    if (item == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Frame not found") }
        return
    }

    val session = remember(frameName) { EditSession(item.file) }
    val recipe by session.recipe.collectAsState()
    val preview by session.preview.collectAsState()
    val original by session.original.collectAsState()
    val detail by session.detail.collectAsState()
    val error by session.error.collectAsState()
    val styles by app.styles.collectAsState()
    val profiles by app.cameraProfiles.collectAsState()
    val luts by app.luts.collectAsState()
    val scope = rememberCoroutineScope()
    var holding by remember { mutableStateOf(false) }
    var oneToOne by remember { mutableStateOf(false) }
    var center by remember { mutableStateOf(0.5f to 0.5f) }
    var menu by remember { mutableStateOf(false) }
    var showLook by remember { mutableStateOf(false) }
    var saveStyle by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }

    LaunchedEffect(frameName) { session.load() }
    DisposableEffect(frameName) { onDispose { session.release() } }
    LaunchedEffect(oneToOne, center, recipe) {
        if (oneToOne) {
            val w = 0.25f
            val (cx, cy) = center
            session.loadDetail(CropRect(
                (cx - w / 2).coerceIn(0f, 1 - w), (cy - w / 2).coerceIn(0f, 1 - w),
                (cx - w / 2).coerceIn(0f, 1 - w) + w, (cy - w / 2).coerceIn(0f, 1 - w) + w,
            ))
        } else session.clearDetail()
    }

    val look = remember(recipe, styles) { ModuleStack.build(recipe, styles) }
    val lens = if (recipe.mode.lens) profiles?.lens(recipe.lensId) else null
    fun change(f: (io.github.nullangst.corkcam.core.storage.Recipe) -> io.github.nullangst.corkcam.core.storage.Recipe) {
        session.change(f)
        version++
    }
    fun leave() {
        scope.launch { session.save(); onBack() }
    }
    // System back saves too; the app-level back handler would otherwise drop the edits.
    androidx.activity.compose.BackHandler { if (!deleting) leave() }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back") }
            Text(frameName, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
            IconButton(onClick = { session.undo(); version++ }, enabled = session.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
            IconButton(onClick = { session.redo(); version++ }, enabled = session.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
            IconButton(onClick = { oneToOne = !oneToOne }) {
                Icon(Icons.Filled.ZoomIn, contentDescription = if (oneToOne) "Fit" else "1:1 view", tint = if (oneToOne) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Export now") }, onClick = {
                        menu = false
                        scope.launch { session.save(); DevelopQueue.enqueueExport(item.file); message = "Exporting in the background" }
                    })
                    DropdownMenuItem(text = { Text("Copy recipe") }, onClick = { RecipeClipboard.recipe = recipe; menu = false; message = "Recipe copied" })
                    DropdownMenuItem(text = { Text("Save as style") }, onClick = { menu = false; saveStyle = true })
                    DropdownMenuItem(text = { Text("Reset to as shot") }, onClick = { menu = false; session.resetToShot(); version++ })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }

        // Image: hold for before and after, drag to pan the 1:1 view.
        Box(
            Modifier.fillMaxWidth().height(360.dp).background(Color.Black)
                .pointerInput(oneToOne) {
                    if (oneToOne) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            center = (center.first - drag.x / size.width * 0.25f).coerceIn(0f, 1f) to
                                (center.second - drag.y / size.height * 0.25f).coerceIn(0f, 1f)
                        }
                    } else {
                        detectTapGestures(onPress = {
                            holding = true
                            scope.launch { session.loadOriginal() }
                            tryAwaitRelease()
                            holding = false
                        })
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val bmp = when {
                oneToOne -> detail
                holding -> original ?: preview
                else -> preview
            }
            bmp?.let { Image(it.asImageBitmap(), contentDescription = "Developed frame", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                ?: Text("Developing...", color = Color.White)
            if (holding) Text("Before", color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
            if (oneToOne) Text("1:1", color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
        }
        listOfNotNull(error, message).forEach { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val lookLabel = buildString {
                append(recipe.mode.label)
                if (recipe.mode.filmColor) append(" · ").append(styles.get(recipe.filmStyle)?.style?.displayName ?: recipe.filmStyle.substringAfterLast('|'))
                if (recipe.mode.lens) lens?.let { append(" · ").append(it.name) }
            }
            BasicPanel(recipe, lens, luts, lookLabel, onLook = { showLook = true }, onChange = ::change)
            AdvancedPanel(recipe, look, ::change)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showLook) {
        LookSheet(
            choice = LookChoice(recipe.mode, recipe.filmStyle, recipe.grainStyle, recipe.bodyId, recipe.lensId),
            styles = styles, profiles = profiles, phoneCameras = emptyList(), phoneCameraEq = null,
            onChange = { c ->
                change {
                    // A slower lens can't open as far as the one the frame was shot with.
                    val f = profiles?.lens(c.lensId)?.clampAperture(it.simulatedAperture.toDouble())?.toFloat() ?: it.simulatedAperture
                    it.copy(mode = c.mode, filmStyle = c.filmStyle, grainStyle = c.grainStyle, bodyId = c.bodyId, lensId = c.lensId, simulatedAperture = f)
                }
            },
            onPhoneCamera = {},
            onDismiss = { showLook = false },
        )
    }

    if (confirmDelete) {
        DeleteFramesDialog(1, onDismiss = { confirmDelete = false }) { withExports ->
            confirmDelete = false
            if (!deleting) {
                deleting = true
                // No save on the way out: that would write the recipe back next to a deleted DNG.
                val file = item.file
                // The app scope, since this screen and its scope go away with onBack.
                app.scope.launch { GalleryActions.delete(listOf(file), withExports) }
                onDeleted()
            }
        }
    }

    if (saveStyle) {
        var name by remember { mutableStateOf("film|My look") }
        var desc by remember { mutableStateOf("Made in CorkCam") }
        AlertDialog(
            onDismissRequest = { saveStyle = false },
            title = { Text("Save as style") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (group|name)") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                    Text("Camera body and lens settings have no Darktable equivalent and are left out.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    saveStyle = false
                    scope.launch {
                        message = runCatching { "Saved ${session.saveAsStyle(name, desc)}" }.getOrElse { it.message }
                        io.github.nullangst.corkcam.jobs.FolderScanJob.run()
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { saveStyle = false }) { Text("Cancel") } },
        )
    }
}
