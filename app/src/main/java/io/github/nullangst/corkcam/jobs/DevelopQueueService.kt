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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always first: every startForegroundService must be answered with startForeground.
        startForeground(NOTIFICATION_ID, build(DevelopQueue.status.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        lastStartId = startId
        DevelopQueue.start()
        // The work may already be done (a quick thumbnail); the watcher only hears about changes.
        if (!DevelopQueue.status.value.busy) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelfResult(startId)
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
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelfResult(lastStartId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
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
        private const val NOTIFICATION_ID = 1
    }
}
