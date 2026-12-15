package io.github.nullangst.corkcam.jobs

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.luts.LutCache
import io.github.nullangst.corkcam.core.storage.FolderGrants
import io.github.nullangst.corkcam.core.storage.Libraries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Rescans the profile, camera profile and LUT folders. Runs on start, on resume and from the refresh button. */
object FolderScanJob {

    suspend fun run(app: CorkCamApp = CorkCamApp.instance) = withContext(Dispatchers.IO) {
        val s = app.settings.current
        val (styles, errors) = Libraries.loadStyles(app, s.profileUri)
        app.styles.value = styles
        app.styleErrors.value = errors
        val profiles = Libraries.loadCameraProfiles(app, s.cameraProfileUri)
        app.cameraProfiles.value = profiles
        app.luts.value = if (FolderGrants.isGranted(app.contentResolver, s.lutUri, write = false)) {
            FolderGrants.scan(DocumentFile.fromTreeUri(app, Uri.parse(s.lutUri)), LutCache.EXTENSIONS)
        } else emptyList()
        DebugLog.log(
            "folders",
            "rescan: ${styles.all.size} styles (${errors.size} unreadable), ${profiles.bodies.size} bodies, " +
                "${profiles.lenses.size} lenses (${profiles.errors.size} unreadable), ${app.luts.value.size} LUTs",
        )
        styles.all.filter { it.report.hasWarnings }.forEach {
            DebugLog.log("styles", "${it.style.fullName}: skipped ${it.report.skipped}")
        }
    }
}
