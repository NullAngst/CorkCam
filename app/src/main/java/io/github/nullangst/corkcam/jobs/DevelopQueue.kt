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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A frame in the gallery: its files, its cached developed thumbnail, and whether it is still queued. */
data class FrameItem(val file: FrameFile, val thumb: File?, val pending: Boolean)

/**
 * What the queue is doing, for the progress bar in the gallery, the ring on
 * the camera screen's gallery button and the notification. [batchTotal] and
 * [batchDone] count jobs since the queue was last idle.
 */
data class QueueStatus(
    val developing: Int = 0,
    val exporting: Int = 0,
    /** Full-resolution DNGs still being written in the background. */
    val saving: Int = 0,
    val current: String = "",
    val lastError: String? = null,
    val batchTotal: Int = 0,
    val batchDone: Int = 0,
) {
    val busy: Boolean get() = developing + exporting + saving > 0
    /** Finished share of the current batch, 0 to 1. */
    val progress: Float get() = if (batchTotal == 0) 0f else batchDone.toFloat() / batchTotal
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
    @Volatile private var started = false
    /** Frames with a thumbnail job waiting, so a rescan doesn't queue them twice. */
    private val queuedThumbs = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val exportFile by lazy { ExportQueueFile(File(CorkCamApp.instance.filesDir, "export_queue.txt")) }
    @Volatile private var exportsResumed = false

    private fun thumbDir(app: CorkCamApp) = File(app.cacheDir, "thumbs").apply { mkdirs() }

    fun thumbFor(app: CorkCamApp, name: String, recipeHash: Int) = File(thumbDir(app), "${name}_$recipeHash.jpg")

    fun storage(app: CorkCamApp = CorkCamApp.instance): StorageFolder? {
        val uri = app.settings.current.storageUri
        if (!FolderGrants.isGranted(app.contentResolver, uri, write = true)) return null
        return runCatching { StorageFolder(app, Uri.parse(uri)) }.getOrNull()
    }

    fun start(app: CorkCamApp = CorkCamApp.instance) {
        // Called from the main thread, the camera coroutine and the save thread: one consumer only.
        synchronized(this) {
            if (started) return
            started = true
        }
        app.scope.launch {
            for (job in jobs) {
                // Removed before it develops, so a recipe change queued meanwhile runs again.
                if (job is Job.Thumb) queuedThumbs.remove(job.frame.name)
                runCatching { process(app, job) }.onFailure { e ->
                    DebugLog.error("queue", "job failed: $job", e)
                    _status.update { it.copy(lastError = e.message) }
                }
                // Done or failed with an error, either way it isn't resumed.
                if (job is Job.Export) runCatching { exportFile.remove(job.frame.name) }
                finishOne { s ->
                    when (job) {
                        is Job.Thumb -> s.copy(developing = (s.developing - 1).coerceAtLeast(0))
                        is Job.Export -> s.copy(exporting = (s.exporting - 1).coerceAtLeast(0))
                    }
                }
                // The service stops itself once the queue is idle. Stopping it from here
                // could land before it called startForeground, which Android treats as a crash.
            }
        }
    }

    /**
     * Starts the foreground service unless it's already running. Android 12+
     * refuses to start one from the background (a background save finishing
     * after the user left the app), and that refusal is an exception that
     * would crash the app; the work still runs, just without the service.
     */
    private fun ensureService(app: CorkCamApp) {
        if (DevelopQueueService.running) return
        runCatching { app.startForegroundService(Intent(app, DevelopQueueService::class.java)) }
            .onFailure { DebugLog.error("queue", "could not start the background service", it) }
    }

    /** Counts one job done; an idle queue starts its next batch from zero. */
    private fun finishOne(change: (QueueStatus) -> QueueStatus) = _status.update { s ->
        val next = change(s).let { it.copy(batchDone = it.batchDone + 1) }
        if (next.busy) next else next.copy(current = "", batchTotal = 0, batchDone = 0)
    }

    /** Frames whose DNG is still being written; no thumbnail until it's done. */
    private val saving = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** True while the frame's DNG is still being written. */
    fun isSaving(name: String): Boolean = name in saving

    /** A background save started: the frame shows at once, pending, and the service holds the app alive. */
    fun savingStarted(frame: FrameFile) {
        val app = CorkCamApp.instance
        start(app)
        saving += frame.name
        _frames.update { list ->
            if (list.any { it.file.name == frame.name }) list else listOf(FrameItem(frame, thumb = null, pending = true)) + list
        }
        _status.update { it.copy(saving = it.saving + 1, batchTotal = it.batchTotal + 1, current = "Saving ${frame.name}", lastError = null) }
        ensureService(app)
    }

    /** A background save finished; [error] is null on success, which queues the thumbnail. */
    fun savingDone(frame: FrameFile, error: Throwable?) {
        saving -= frame.name
        if (error == null) {
            enqueueThumb(frame)
        } else {
            _frames.update { list -> list.filter { it.file.name != frame.name } }
            _status.update { it.copy(lastError = "saving ${frame.name} failed: ${error.message}") }
        }
        finishOne { s -> s.copy(saving = (s.saving - 1).coerceAtLeast(0)) }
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
        // A frame still being saved keeps its pending tile; its thumbnail comes when the save ends.
        val savingNow = synchronized(saving) { saving.toSet() }
        val listed = items.map { if (it.file.name in savingNow) it.copy(pending = true) else it }
        val missing = _frames.value.filter { it.file.name in savingNow && listed.none { l -> l.file.name == it.file.name } }
        _frames.value = missing + listed
        listed.filter { it.thumb == null && it.file.name !in savingNow }.forEach { enqueueThumb(it.file) }
        resumeExports(items)
    }

    /**
     * Queues a thumbnail. A frame the gallery doesn't list yet (a fresh
     * capture) goes in at the top straight away, marked pending, so it shows
     * while it develops instead of after the next folder scan.
     */
    fun enqueueThumb(frame: FrameFile) {
        val app = CorkCamApp.instance
        start(app)
        val fresh = queuedThumbs.add(frame.name)
        _frames.update { list ->
            if (list.none { it.file.name == frame.name }) {
                listOf(FrameItem(frame, thumb = null, pending = true)) + list
            } else {
                list.map { if (it.file.name == frame.name) it.copy(pending = true) else it }
            }
        }
        if (!fresh) return
        _status.update { it.copy(developing = it.developing + 1, batchTotal = it.batchTotal + 1, lastError = null) }
        ensureService(app)
        jobs.trySend(Job.Thumb(frame))
    }

    /** Re-queues exports a killed run didn't finish. Once per process, after the first folder listing. */
    private fun resumeExports(items: List<FrameItem>) {
        if (exportsResumed) return
        exportsResumed = true
        val (names, dropped) = runCatching { exportFile.takeForResume() }.getOrDefault(emptyList<String>() to emptyList())
        dropped.forEach { DebugLog.log("queue", "gave up resuming export of $it after ${ExportQueueFile.MAX_RESUMES} tries") }
        val byName = items.associateBy { it.file.name }
        for (name in names) {
            val item = byName[name]
            if (item == null) { exportFile.remove(name); continue }
            DebugLog.log("queue", "resuming export of $name")
            enqueueExport(item.file, persist = false)
        }
    }

    fun enqueueExport(frame: FrameFile, persist: Boolean = true) {
        val app = CorkCamApp.instance
        if (persist) runCatching { exportFile.add(frame.name) }
        start(app)
        _status.update { it.copy(exporting = it.exporting + 1, batchTotal = it.batchTotal + 1, lastError = null) }
        ensureService(app)
        jobs.trySend(Job.Export(frame))
    }

    /** Takes deleted frames off the list right away, before the folder rescan. */
    fun forget(names: Set<String>) {
        _frames.update { list -> list.filter { it.file.name !in names } }
    }

    private suspend fun process(app: CorkCamApp, job: Job) {
        val folder = storage(app) ?: error("storage folder is not available")
        when (job) {
            is Job.Thumb -> {
                _status.update { it.copy(current = "Developing ${job.frame.name}") }
                // Deleted while it waited in the queue.
                if (_frames.value.none { it.file.name == job.frame.name }) return
                val recipe = withContext(Dispatchers.IO) { folder.readRecipe(job.frame) } ?: Recipe()
                val bmp = DevelopRunner.bitmap(job.frame.dng, recipe, DevelopOptions(longEdge = Constants.THUMB_LONG_EDGE * 2))
                val file = thumbFor(app, job.frame.name, RecipeSchema.toJson(recipe).hashCode())
                withContext(Dispatchers.IO) {
                    thumbDir(app).listFiles()?.filter { it.name.startsWith(job.frame.name + "_") }?.forEach { it.delete() }
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                }
                bmp.recycle()
                _frames.update { list ->
                    list.map { if (it.file.name == job.frame.name) it.copy(thumb = file, pending = false) else it }
                }
            }
            is Job.Export -> {
                _status.update { it.copy(current = "Exporting ${job.frame.name}") }
                ExportJob.export(app, folder, job.frame)
            }
        }
    }
}
