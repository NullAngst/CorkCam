package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.FrameItem
import io.github.nullangst.corkcam.jobs.GalleryActions
import io.github.nullangst.corkcam.jobs.ShareExport
import io.github.nullangst.corkcam.jobs.ThumbLoader
import io.github.nullangst.corkcam.jobs.ViewerImage
import io.github.nullangst.corkcam.jobs.ViewerImages
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-screen viewer: swipe between frames, pinch or double-tap to zoom, and
 * Edit, Export, Share and Delete for the frame on screen. Shows the gallery
 * thumbnail at once and swaps in a sharper develop when it's ready.
 */
@Composable
fun ViewerScreen(startFrame: String, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val frames by DevelopQueue.frames.collectAsState()
    val queue by DevelopQueue.status.collectAsState()
    if (frames.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val startIndex = remember { frames.indexOfFirst { it.file.name == startFrame }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = startIndex) { frames.size }
    val current = frames.getOrNull(pager.currentPage.coerceAtMost(frames.size - 1))
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoomed by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pager.currentPage) { zoomed = false; message = null }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to gallery", tint = Color.White) }
            Text(
                current?.file?.name ?: "",
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${pager.currentPage + 1} / ${frames.size}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 12.dp))
        }

        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            key = { frames.getOrNull(it)?.file?.name ?: it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
            frames.getOrNull(page)?.let { item ->
                ZoomablePage(item, active = page == pager.currentPage, onZoomed = { if (page == pager.currentPage) zoomed = it })
            }
        }

        current?.let { item -> CaptionFor(item) }
        QueueProgress(queue)
        message?.let { Text(it, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }

        // Nothing can read a DNG that's still being written.
        // Not observable itself, but a save ending updates the frame list, which recomposes this.
        val ready = current != null && !DevelopQueue.isSaving(current.file.name)
        if (current != null && DevelopQueue.isSaving(current.file.name)) {
            Text("Saving the full-resolution DNG...", color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            ViewerAction(Icons.Filled.Edit, "Edit", enabled = ready) { current?.let { onEdit(it.file.name) } }
            ViewerAction(Icons.Filled.FileDownload, "Export", enabled = ready) {
                current?.let { DevelopQueue.enqueueExport(it.file); message = "Exporting ${it.file.name}" }
            }
            Box(contentAlignment = Alignment.Center) {
                ViewerAction(Icons.Filled.Share, "Share", enabled = !sharing && ready) {
                    val item = current ?: return@ViewerAction
                    sharing = true
                    message = "Getting ${item.file.name} ready to share"
                    scope.launch {
                        val s = ShareExport.prepare(item.file)
                        sharing = false
                        if (s == null) message = "Couldn't export this frame to share it"
                        else { message = null; context.startActivity(ShareExport.intent(s)) }
                    }
                }
                if (sharing) CircularProgressIndicator(Modifier.size(40.dp), color = Color.White, strokeWidth = 2.dp)
            }
            ViewerAction(Icons.Filled.Delete, "Delete") { confirmDelete = true }
        }
    }

    if (confirmDelete && current != null) {
        DeleteFramesDialog(1, onDismiss = { confirmDelete = false }) { withExports ->
            confirmDelete = false
            val file = current.file
            CorkCamApp.instance.scope.launch { GalleryActions.delete(listOf(file), withExports) }
            // The pager moves to the neighbour on its own; with nothing left, back to the gallery.
            if (frames.size <= 1) onBack()
        }
    }
}

@Composable
private fun ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label, tint = Color.White) }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ZoomablePage(item: FrameItem, active: Boolean, onZoomed: (Boolean) -> Unit) {
    val thumb by produceState(initialValue = item.thumb?.let { ThumbLoader.cached(it) }, item.thumb) {
        value = item.thumb?.let { ThumbLoader.load(it) }
    }
    // Only the page on screen and its neighbours develop; the pager composes neighbours.
    // A frame still saving has a partial DNG, so it waits; the thumbnail landing re-runs this.
    val sharp by produceState<ViewerImage?>(null, item.file.name, item.thumb) {
        value = if (DevelopQueue.isSaving(item.file.name)) null else runCatching { ViewerImages.load(item.file) }.getOrNull()
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    LaunchedEffect(active) { if (!active) { scale = 1f; offset = Offset.Zero } }

    fun clamp(o: Offset): Offset {
        val maxX = (scale - 1f) * size.width / 2f
        val maxY = (scale - 1f) * size.height / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                    onZoomed(scale > 1f)
                })
            }
            .pointerInput(Unit) {
                // Pinch always zooms; one finger pans only when zoomed, so swiping still changes frames.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pinch = event.changes.count { it.pressed } > 1
                        if (pinch || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                            offset = if (scale == 1f) Offset.Zero else clamp(offset + event.calculatePan())
                            onZoomed(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val bmp = sharp?.bitmap ?: thumb
        if (bmp != null) {
            Image(
                bmp,
                contentDescription = item.file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
        }
        if (sharp == null) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White.copy(alpha = 0.7f), strokeWidth = 2.dp)
    }
}

/** Mode and capture settings under the photo, so you can see what Auto did. */
@Composable
private fun CaptionFor(item: FrameItem) {
    val recipe by produceState<Recipe?>(null, item.file.name, item.thumb) {
        value = DevelopQueue.storage()?.let { f -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { f.readRecipe(item.file) } }
    }
    val r = recipe ?: return
    val c = r.capture
    val parts = buildList {
        add(r.mode.label)
        if (c.exposureSeconds > 0) add(if (c.exposureSeconds >= 0.3) "%.1f s".format(c.exposureSeconds) else "1/${(1 / c.exposureSeconds).roundToInt()}")
        if (c.iso > 0) add("ISO ${c.iso}")
        if (c.stackFrames > 1) add("${c.stackFrames} frames stacked")
        if (c.rawPath.isNotBlank()) add("RAW ${c.rawPath}")
    }
    Text(
        parts.joinToString("  ·  "),
        color = Color.White.copy(alpha = 0.8f),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
