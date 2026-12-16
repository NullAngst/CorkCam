package io.github.nullangst.corkcam.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.FrameItem
import io.github.nullangst.corkcam.jobs.GalleryActions
import io.github.nullangst.corkcam.jobs.RecipeClipboard
import io.github.nullangst.corkcam.jobs.ThumbLoader
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val frames by DevelopQueue.frames.collectAsState()
    val queue by DevelopQueue.status.collectAsState()
    val scope = rememberCoroutineScope()
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var compare by remember { mutableStateOf<FrameItem?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch { GalleryActions.import(uris) }
    }
    val chosen = frames.filter { it.file.name in selected }.map { it.file }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selecting) { selecting = false; selected = emptySet() } else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(if (selecting) "${selected.size} selected" else "Gallery", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (selecting) {
                IconButton(onClick = { GalleryActions.export(chosen); selecting = false; selected = emptySet() }, enabled = chosen.isNotEmpty()) {
                    Icon(Icons.Filled.FileDownload, contentDescription = "Export selected")
                }
                if (RecipeClipboard.recipe != null) {
                    IconButton(onClick = { scope.launch { GalleryActions.paste(chosen) }; selecting = false; selected = emptySet() }, enabled = chosen.isNotEmpty()) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste recipe onto selected")
                    }
                }
                IconButton(onClick = { confirmDelete = true }, enabled = chosen.isNotEmpty()) { Icon(Icons.Filled.Delete, contentDescription = "Delete selected") }
            } else {
                TextButton(onClick = { selecting = true }) { Text("Select") }
                IconButton(onClick = { selecting = true }, enabled = frames.isNotEmpty()) {
                    Icon(Icons.Filled.Delete, contentDescription = "Select frames to delete")
                }
                IconButton(onClick = { importer.launch(arrayOf("image/x-adobe-dng", "image/dng", "application/octet-stream")) }) {
                    Icon(Icons.Filled.Upload, contentDescription = "Import DNG files")
                }
            }
        }
        QueueProgress(queue)
        if (frames.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No frames yet. Go take some.") }
        }
        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)) {
            items(frames, key = { it.file.name }) { item ->
                val thumb by produceState(initialValue = item.thumb?.let { ThumbLoader.cached(it) }, item.thumb) {
                    value = item.thumb?.let { ThumbLoader.load(it) }
                }
                val isSel = item.file.name in selected
                Box(
                    Modifier.padding(2.dp).aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary) else Modifier)
                        .combinedClickable(
                            onClick = {
                                if (selecting) selected = if (isSel) selected - item.file.name else selected + item.file.name
                                else onOpen(item.file.name)
                            },
                            onLongClick = { compare = item },
                        ),
                ) {
                    thumb?.let { Image(it, contentDescription = item.file.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    if (item.pending) {
                        // Still developing: dim whatever is there and spin until the thumbnail lands.
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                        CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), strokeWidth = 3.dp)
                    }
                    if (isSel) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
        }
    }

    compare?.let { item ->
        val developed by produceState(initialValue = item.thumb?.let { ThumbLoader.cached(it) }, item) { value = item.thumb?.let { ThumbLoader.load(it) } }
        val neutral by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, item) {
            value = runCatching { GalleryActions.neutral(item.file).asImageBitmap() }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { compare = null },
            confirmButton = { TextButton(onClick = { compare = null }) { Text("Close") } },
            title = { Text(item.file.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Neutral", style = MaterialTheme.typography.labelMedium)
                    neutral?.let { Image(it, contentDescription = "Neutral develop", modifier = Modifier.fillMaxWidth()) } ?: Text("Developing...")
                    Text("Developed", style = MaterialTheme.typography.labelMedium)
                    developed?.let { Image(it, contentDescription = "Developed", modifier = Modifier.fillMaxWidth()) }
                }
            },
        )
    }

    if (confirmDelete) {
        DeleteFramesDialog(chosen.size, onDismiss = { confirmDelete = false }) { withExports ->
            val doomed = chosen
            io.github.nullangst.corkcam.CorkCamApp.instance.scope.launch { GalleryActions.delete(doomed, withExports) }
            confirmDelete = false; selecting = false; selected = emptySet()
        }
    }
}
