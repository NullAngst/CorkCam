package io.github.nullangst.corkcam.jobs

import androidx.documentfile.provider.DocumentFile
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.camera.DngWriter
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.storage.FrameFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

/**
 * Writes full-resolution DNGs in the background, so the shutter is ready
 * again as soon as the frame is copied out of the camera instead of after
 * the remosaic and the 100 MB write. One save at a time; each waiting save
 * holds its frame (about 100 MB at 50 MP), so at most [MAX_PENDING] are
 * held and a shot beyond that waits for a slot. The develop queue's
 * foreground service keeps the app alive while saves are pending.
 */
object SaveQueue {

    const val MAX_PENDING = 2

    class Task(
        val frame: FrameFile,
        val prepared: DngWriter.FullResFrame,
        val orientation: Int,
        /** Called on the save thread when the write fails, after the partial DNG is deleted. */
        val onFailure: (Throwable) -> Unit,
    )

    private val slots = Semaphore(MAX_PENDING)
    private val tasks = Channel<Task>(Channel.UNLIMITED)
    @Volatile private var started = false

    /** Takes a slot before capturing, waiting if [MAX_PENDING] saves are already held. */
    suspend fun reserve() = slots.acquire()

    /** Gives a reserved slot back when the shot didn't produce a save after all. */
    fun release() = slots.release()

    /** Queues a save for a reserved slot. The frame shows in the gallery as saving until it's done. */
    fun enqueue(task: Task, app: CorkCamApp = CorkCamApp.instance) {
        start(app)
        DevelopQueue.savingStarted(task.frame)
        tasks.trySend(task)
    }

    private fun start(app: CorkCamApp) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        app.scope.launch(Dispatchers.IO) {
            for (t in tasks) {
                val begin = System.currentTimeMillis()
                val result = runCatching {
                    app.contentResolver.openOutputStream(t.frame.dng)!!.buffered(1 shl 20).use { out ->
                        DngWriter.writeFullRes(t.prepared, t.orientation, out, app)
                    }
                }
                slots.release()
                result.onSuccess {
                    DebugLog.log("save", "${t.frame.name} saved in ${System.currentTimeMillis() - begin} ms")
                    DevelopQueue.savingDone(t.frame, null)
                }.onFailure { e ->
                    DebugLog.error("save", "saving ${t.frame.name} failed", e)
                    runCatching { DocumentFile.fromSingleUri(app, t.frame.dng)?.delete() }
                    t.frame.recipe?.let { r -> runCatching { DocumentFile.fromSingleUri(app, r)?.delete() } }
                    DevelopQueue.savingDone(t.frame, e)
                    runCatching { t.onFailure(e) }
                }
            }
        }
    }
}
