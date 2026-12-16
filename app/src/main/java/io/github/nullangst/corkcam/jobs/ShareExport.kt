package io.github.nullangst.corkcam.jobs

import android.content.Intent
import android.net.Uri
import io.github.nullangst.corkcam.CorkCamApp
import io.github.nullangst.corkcam.core.debug.DebugLog
import io.github.nullangst.corkcam.core.storage.ExportNames
import io.github.nullangst.corkcam.core.storage.FrameFile
import io.github.nullangst.corkcam.core.storage.StorageFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sharing a frame sends its export, never the DNG: the JPG when there is one
 * (smaller, and what social apps want), otherwise the PNG. A frame with no
 * export yet is exported first with the current export settings.
 */
object ShareExport {

    class Shareable(val uri: Uri, val mime: String)

    /** The file to share, exporting first when needed. Null when the export failed. */
    suspend fun prepare(frame: FrameFile, app: CorkCamApp = CorkCamApp.instance): Shareable? {
        val folder = DevelopQueue.storage(app) ?: return null
        find(folder, frame)?.let { return it }
        runCatching { ExportJob.export(app, folder, frame) }
            .onFailure { DebugLog.error("share", "export for sharing failed: ${frame.name}", it); return null }
        return find(folder, frame)
    }

    private suspend fun find(folder: StorageFolder, frame: FrameFile): Shareable? = withContext(Dispatchers.IO) {
        val timestamp = folder.readRecipe(frame)?.capture?.timestamp?.takeIf { it > 0 } ?: frame.lastModified
        val found = folder.findExports(listOf(ExportNames.base(frame.name), ExportNames.legacyBase(timestamp)))
        // Prefer the new name over a legacy one, which could belong to another frame shot that second.
        val best = found.sortedBy { if (it.name?.startsWith(ExportNames.base(frame.name)) == true) 0 else 1 }.firstOrNull()
            ?: return@withContext null
        Shareable(best.uri, if (best.name!!.endsWith(".jpg")) "image/jpeg" else "image/png")
    }

    /** The share sheet for [s]. The receiving app gets read access to that one file only. */
    fun intent(s: Shareable): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType(s.mime)
            .putExtra(Intent.EXTRA_STREAM, s.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, null)
    }
}
