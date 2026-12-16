package io.github.nullangst.corkcam.core.camera

import android.content.Context
import android.os.Build

/**
 * RAW paths that didn't work on this phone, remembered across launches so
 * every session doesn't spend its first shot finding out again. Keyed by the
 * Android build, so a system update gets a fresh try.
 */
class RawPathMemory(context: Context) {

    private val prefs = context.getSharedPreferences("raw_paths", Context.MODE_PRIVATE)
    private val key = "failed_" + Build.FINGERPRINT

    fun load(): Set<RawPath> =
        prefs.getStringSet(key, emptySet()).orEmpty().mapNotNull { n -> RawPath.entries.firstOrNull { it.name == n } }.toSet()

    fun save(failed: Set<RawPath>) {
        // Only this build's entry is kept; older builds' results no longer apply.
        prefs.edit().clear().putStringSet(key, failed.map { it.name }.toSet()).apply()
    }

    fun forget() = prefs.edit().clear().apply()
}
