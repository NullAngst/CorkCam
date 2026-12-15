package io.github.nullangst.corkcam.jobs

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.pipeline.DevelopOptions
import io.github.nullangst.corkcam.core.storage.FolderGrants
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.RecipeSchema
import io.github.nullangst.corkcam.core.storage.StorageFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A frame in the gallery: its files, its cached developed thumbnail, and whether it is still queued. */
data class FrameItem(val file: FrameFile, val thumb: File?, val pending: Boolean)

/** What the queue is doing, for the progress notification and the gallery badge. */
data class QueueStatus(val developing: Int = 0, val exporting: Int = 0, val current: String = "", val lastError: String? = null) {
    val busy: Boolean get() = developing + exporting > 0
}

/**
 * The develop queue: thumbnails develop in the background while you keep
 * shooting, and exports run here too. A foreground service keeps the process
 * alive while there is work, so leaving the app doesn't stop it.
 */
object DevelopQueue {

    private sealed interface Job {
        data class Thumb(val frame: FrameFile) : Job
        data class Export(val frame: FrameFile) : Job
    }

    private val jobs = Channel<Job>(Channel.UNLIMITED)
    private val _frames = MutableStateFlow<List<FrameItem>>(emptyList())
    val frames: StateFlow<List<FrameItem>> = _frames
    private val _status = MutableStateFlow(QueueStatus())
    val status: StateFlow<QueueStatus> = _status
    private var started = false

    private fun thumbDir(app: CorkCamApp) = File(app.cacheDir, "thumbs").apply { mkdirs() }

    fun thumbFor(app: CorkCamApp, name: String, recipeHash: Int) = File(thumbDir(app), "${name}_$recipeHash.jpg")

    fun storage(app: CorkCamApp = CorkCamApp.instance): StorageFolder? {
        val uri = app.settings.current.storageUri
        if (!FolderGrants.isGranted(app.contentResolver, uri, write = true)) return null
        return runCatching { StorageFolder(app, Uri.parse(uri)) }.getOrNull()
    }

    fun start(app: CorkCamApp = CorkCamApp.instance) {
        if (started) return
        started = true
        app.scope.launch {
            for (job in jobs) {
                runCatching { process(app, job) }.onFailure { e ->
                    DebugLog.error("queue", "job failed: $job", e)
                    _status.value = _status.value.copy(lastError = e.message)
                }
                val s = _status.value
                _status.value = when (job) {
                    is Job.Thumb -> s.copy(developing = (s.developing - 1).coerceAtLeast(0))
                    is Job.Export -> s.copy(exporting = (s.exporting - 1).coerceAtLeast(0))
                }
                if (!_status.value.busy) app.stopService(Intent(app, DevelopQueueService::class.java))
            }
        }
    }

    /** Re-lists the RAW folder and queues thumbnails for frames that have none. */
    suspend fun refresh(app: CorkCamApp = CorkCamApp.instance) {
        val folder = storage(app) ?: run { _frames.value = emptyList(); return }
        val list = withContext(Dispatchers.IO) { runCatching { folder.frames() }.getOrDefault(emptyList()) }
        val items = withContext(Dispatchers.IO) {
            list.map { f ->
                val recipe = folder.readRecipe(f) ?: Recipe()
                val thumb = thumbFor(app, f.name, RecipeSchema.toJson(recipe).hashCode())
                FrameItem(f, thumb.takeIf { it.exists() }, pending = !thumb.exists())
            }
        }
        _frames.value = items
        items.filter { it.thumb == null }.forEach { enqueueThumb(it.file) }
    }

    fun enqueueThumb(frame: FrameFile) {
        val app = CorkCamApp.instance
        start(app)
        _status.value = _status.value.copy(developing = _status.value.developing + 1)
        app.startForegroundService(Intent(app, DevelopQueueService::class.java))
        jobs.trySend(Job.Thumb(frame))
    }

    fun enqueueExport(frame: FrameFile) {
        val app = CorkCamApp.instance
        start(app)
        _status.value = _status.value.copy(exporting = _status.value.exporting + 1)
        app.startForegroundService(Intent(app, DevelopQueueService::class.java))
        jobs.trySend(Job.Export(frame))
    }

    private suspend fun process(app: CorkCamApp, job: Job) {
        val folder = storage(app) ?: error("storage folder is not available")
        when (job) {
            is Job.Thumb -> {
                _status.value = _status.value.copy(current = "Developing ${job.frame.name}")
                val recipe = withContext(Dispatchers.IO) { folder.readRecipe(job.frame) } ?: Recipe()
                val bmp = DevelopRunner.bitmap(job.frame.dng, recipe, DevelopOptions(longEdge = Constants.THUMB_LONG_EDGE * 2))
                val file = thumbFor(app, job.frame.name, RecipeSchema.toJson(recipe).hashCode())
                withContext(Dispatchers.IO) {
                    thumbDir(app).listFiles()?.filter { it.name.startsWith(job.frame.name + "_") }?.forEach { it.delete() }
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                }
                bmp.recycle()
                _frames.value = _frames.value.map {
                    if (it.file.name == job.frame.name) it.copy(thumb = file, pending = false) else it
                }
            }
            is Job.Export -> {
                _status.value = _status.value.copy(current = "Exporting ${job.frame.name}")
                ExportJob.export(app, folder, job.frame)
            }
        }
    }
}
