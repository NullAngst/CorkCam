package io.github.nullangst.corkcam.core.debug

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import io.github.nullangst.corkcam.BuildConfig
import io.github.nullangst.corkcam.core.Constants
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The Debug menu's log. While on, everything worth knowing is appended with
 * millisecond timestamps to two rotating files in app storage, capped at
 * [Constants.DEBUG_LOG_MAX_BYTES] together. "Download log and turn off debug"
 * writes both to one .txt in Downloads and deletes them.
 */
object DebugLog {

    @Volatile
    var enabled = false
        private set

    private lateinit var dir: File
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "corkcam-debug").apply { isDaemon = true } }
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    /** The last lines logged, kept even with debug off, so a crash report has some context. */
    private val recent = ArrayDeque<String>()
    private const val RECENT_LINES = 150

    private val current get() = File(dir, "debug_current.log")
    private val previous get() = File(dir, "debug_previous.log")

    fun init(context: Context, on: Boolean) {
        dir = context.filesDir
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            if (enabled) appendNow("CRASH", "uncaught on ${t.name}\n${trace(e)}")
            CrashReport.record(context, t, e)
            previousHandler?.uncaughtException(t, e)
        }
        if (on) start(context, fresh = false)
    }

    fun start(context: Context, fresh: Boolean = true) {
        if (fresh) { current.delete(); previous.delete() }
        enabled = true
        log("debug", "debug logging on")
        log("device", deviceSummary(context))
        logExitReasons(context)
    }

    fun log(tag: String, message: String) {
        val line = "${synchronized(stamp) { stamp.format(Date()) }} [$tag] $message\n"
        synchronized(recent) {
            recent.addLast(line)
            while (recent.size > RECENT_LINES) recent.removeFirst()
        }
        if (!enabled) return
        writer.execute { write(line) }
    }

    /** The recent lines, oldest first, for crash reports. */
    fun recentLines(): String = synchronized(recent) { recent.joinToString("") }

    fun error(tag: String, message: String, e: Throwable? = null) =
        log("$tag:ERROR", if (e == null) message else "$message\n${trace(e)}")

    /** Writes the log to Downloads, turns debug off and deletes the working files. */
    fun downloadAndStop(context: Context): Uri? {
        log("debug", "debug logging off, log downloaded")
        enabled = false
        writer.submit {}.get()
        val name = Constants.DEBUG_LOG_PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".txt"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)!!.use { out ->
            for (f in listOf(previous, current)) if (f.exists()) f.inputStream().use { it.copyTo(out) }
        }
        current.delete()
        previous.delete()
        return uri
    }

    private fun write(line: String) {
        val f = current
        FileWriter(f, true).use { it.write(line) }
        if (f.length() > Constants.DEBUG_LOG_MAX_BYTES / 2) {
            previous.delete()
            f.renameTo(previous)
        }
    }

    private fun appendNow(tag: String, message: String) {
        runCatching { write("${synchronized(stamp) { stamp.format(Date()) }} [$tag] $message\n") }
    }

    fun trace(e: Throwable): String = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()

    fun deviceSummary(context: Context): String {
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val stat = StatFs(context.filesDir.path)
        return buildString {
            append("model=${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) ")
            append("android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT} patch=${Build.VERSION.SECURITY_PATCH} ")
            append("app=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ")
            append("ram_total=${mem.totalMem / 1_048_576}MB ram_avail=${mem.availMem / 1_048_576}MB ")
            append("storage_free=${stat.availableBytes / 1_048_576}MB")
        }
    }

    /** Crashes, native crashes and ANRs from earlier runs, which the in-process handler can't see. */
    private fun logExitReasons(context: Context) {
        val am = context.getSystemService(ActivityManager::class.java)
        val reasons = runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, 5) }.getOrDefault(emptyList())
        for (r in reasons) {
            if (r.reason == ApplicationExitInfo.REASON_CRASH || r.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || r.reason == ApplicationExitInfo.REASON_ANR) {
                log("exit", "earlier exit reason=${r.reason} time=${stamp.format(Date(r.timestamp))} desc=${r.description}")
            }
        }
    }
}
