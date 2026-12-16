package io.github.nullangst.corkcam.core.camera

import android.content.Context
import android.os.Build

/**
 * The full-resolution color filter layout once CfaDetect has been sure of it,
 * so later frames don't depend on their own scene (a red-lit room can fool
 * the detector). Keyed by the Android build, like RawPathMemory.
 */
class CfaMemory(context: Context) {

    private val prefs = context.getSharedPreferences("raw_cfa", Context.MODE_PRIVATE)
    private val key = "full_res_" + Build.FINGERPRINT

    fun get(): ByteArray? = prefs.getString(key, null)?.takeIf { it.length == 4 && it.all { c -> c in "012" } }
        ?.map { (it - '0').toByte() }?.toByteArray()

    fun save(pattern: ByteArray) {
        prefs.edit().clear().putString(key, pattern.joinToString("")).apply()
    }

    fun forget() = prefs.edit().clear().apply()
}
