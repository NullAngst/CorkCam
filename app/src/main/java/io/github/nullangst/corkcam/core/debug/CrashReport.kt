package io.github.nullangst.corkcam.core.debug

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps the last crash whether or not debug logging is on, so a tester can
 * send it in. Java crashes are written by the uncaught-exception handler as
 * they happen; native crashes and ANRs are picked up from Android's exit
 * records on the next launch. The camera screen offers to save the report
 * to Downloads, then deletes it.
 */
object CrashReport {

    private const val FILE = "last_crash.txt"
    private const val PREFS = "crash_report"
    private const val SEEN_KEY = "exit_seen_until"

    private fun file(context: Context) = File(context.filesDir, FILE)
    private fun stamp(t: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(t))

    /** Called from the uncaught-exception handler: keep it short and never throw. */
    fun record(context: Context, thread: Thread, e: Throwable) {
        runCatching {
            file(context).writeText(buildString {
                append("CorkCam crash report\n")
                append("time: ${stamp(System.currentTimeMillis())}\n")
                append(DebugLog.deviceSummary(context)).append('\n')
                append("thread: ${thread.name}\n\n")
                append(DebugLog.trace(e))
                append("\nRecent log:\n")
                append(DebugLog.recentLines())
            })
        }
    }

    /**
     * Turns a native crash or ANR since the last launch into a report, when
     * there isn't one already. Call once at startup.
     */
    fun checkExitRecords(context: Context) {
        runCatching {
            val seen = prefs(context).getLong(SEEN_KEY, 0L)
            val am = context.getSystemService(ActivityManager::class.java)
            val latest = am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                .filter { it.timestamp > seen }
                .firstOrNull { it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || it.reason == ApplicationExitInfo.REASON_ANR }
            if (latest != null && !file(context).exists()) {
                val kind = if (latest.reason == ApplicationExitInfo.REASON_ANR) "app not responding (ANR)" else "native crash"
                val trace = runCatching { latest.traceInputStream?.bufferedReader()?.use { it.readText().take(200_000) } }.getOrNull()
                file(context).writeText(buildString {
                    append("CorkCam crash report: $kind\n")
                    append("time: ${stamp(latest.timestamp)}\n")
                    append(DebugLog.deviceSummary(context)).append('\n')
                    append("description: ${latest.description}\n\n")
                    append(trace ?: "Android kept no trace for this exit.")
                })
            }
            prefs(context).edit().putLong(SEEN_KEY, maxOf(seen, System.currentTimeMillis())).apply()
        }
    }

    fun pending(context: Context): Boolean = file(context).exists()

    /** Saves the report to Downloads and deletes it here. Returns the saved file, or null on failure. */
    fun saveToDownloads(context: Context): Uri? {
        val f = file(context)
        if (!f.exists()) return null
        val name = "CorkCam_crash_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(f.lastModified())) + ".txt"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = runCatching {
            val resolver = context.contentResolver
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.also { u ->
                resolver.openOutputStream(u)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
            }
        }.getOrNull()
        if (uri != null) f.delete()
        return uri
    }

    fun dismiss(context: Context) {
        file(context).delete()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
