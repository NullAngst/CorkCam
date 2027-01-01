package io.github.nullangst.corkcam

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.debug.CrashReport
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.debug.SensorLogger
import io.github.nullangst.corkcam.core.luts.FilmLutStore
import io.github.nullangst.corkcam.core.luts.LutCache
import io.github.nullangst.corkcam.core.storage.CameraProfiles
import io.github.nullangst.corkcam.core.storage.FolderFile
import io.github.nullangst.corkcam.core.storage.LoadError
import io.github.nullangst.corkcam.core.storage.SettingsStore
import io.github.nullangst.corkcam.core.styles.StyleLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers

/** App-wide state the jobs and screens share. */
class CorkCamApp : Application() {

    lateinit var settings: SettingsStore
        private set
    lateinit var lutCache: LutCache
        private set
    lateinit var filmLuts: FilmLutStore
        private set
    lateinit var sensorLogger: SensorLogger
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val styles = MutableStateFlow(StyleLibrary(emptyList()))
    val styleErrors = MutableStateFlow<List<LoadError>>(emptyList())
    val cameraProfiles = MutableStateFlow<CameraProfiles?>(null)
    val luts = MutableStateFlow<List<FolderFile>>(emptyList())

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        lutCache = LutCache(contentResolver)
        filmLuts = FilmLutStore(assets, lutCache)
        sensorLogger = SensorLogger(this)
        DebugLog.init(this, settings.current.debug)
        CrashReport.checkExitRecords(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Constants.NOTIFICATION_CHANNEL, "Developing and exporting", NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        lateinit var instance: CorkCamApp
            private set
    }
}
