package io.github.nullangst.corkcam.jobs

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import io.github.nullangst.corkcam.core.Constants

/**
 * Keeps the process in the foreground while the develop queue has work, so
 * developing and exporting continue after you leave the app. The queue does
 * the work; this only holds the notification.
 */
class DevelopQueueService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val status = DevelopQueue.status.value
        val text = status.current.ifBlank { "Working" }
        val n = Notification.Builder(this, Constants.NOTIFICATION_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("CorkCam")
            .setContentText(text)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        DevelopQueue.start()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1
    }
}
