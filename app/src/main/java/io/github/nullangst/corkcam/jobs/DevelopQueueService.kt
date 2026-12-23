package io.github.nullangst.corkcam.jobs

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.Constants
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Keeps the process in the foreground while the develop queue has work, so
 * developing and exporting continue after you leave the app. The queue does
 * the work; this only holds the notification.
 */
class DevelopQueueService : Service() {

    private var watcher: Job? = null
    @Volatile private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    /** Stops unless a newer start is on its way, keeping [running] in step either way. */
    private fun stopIfIdle(startId: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        running = false
        if (!stopSelfResult(startId)) running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always first: every startForegroundService must be answered with startForeground.
        startForeground(NOTIFICATION_ID, build(DevelopQueue.status.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        lastStartId = startId
        DevelopQueue.start()
        // The work may already be done (a quick thumbnail); the watcher only hears about changes.
        if (!DevelopQueue.status.value.busy) {
            stopIfIdle(startId)
            return START_NOT_STICKY
        }
        if (watcher == null) {
            watcher = CorkCamApp.instance.scope.launch {
                DevelopQueue.status.collect { s ->
                    if (s.busy) {
                        // Re-posting through startForeground updates the notification without
                        // the notification permission, which the app doesn't ask for.
                        runCatching { startForeground(NOTIFICATION_ID, build(s), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
                    } else {
                        // Idle: stop, unless a newer start is already on its way (stopSelfResult
                        // with the last start id leaves the service running in that case).
                        stopIfIdle(lastStartId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        watcher?.cancel()
        watcher = null
        super.onDestroy()
    }

    private fun build(s: QueueStatus): Notification {
        val b = Notification.Builder(this, Constants.NOTIFICATION_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(if (s.batchTotal > 1) "CorkCam: ${s.batchDone + 1} of ${s.batchTotal}" else "CorkCam")
            .setContentText(s.current.ifBlank { "Working" })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (s.batchTotal > 1) b.setProgress(s.batchTotal, s.batchDone, false) else b.setProgress(0, 0, true)
        return b.build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** Whether the service exists, so the queue only starts it when it has to. */
        @Volatile var running = false
            private set

        private const val NOTIFICATION_ID = 1
    }
}
