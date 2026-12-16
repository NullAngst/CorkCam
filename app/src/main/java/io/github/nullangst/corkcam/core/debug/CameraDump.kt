package io.github.nullangst.corkcam.core.debug

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult

/** Writes camera capabilities and capture metadata into the debug log. */
object CameraDump {

    fun dumpAll(manager: CameraManager) {
        if (!DebugLog.enabled) return
        val ids = manager.cameraIdList.toMutableList()
        ids.toList().forEach { id ->
            runCatching { manager.getCameraCharacteristics(id).physicalCameraIds }.getOrNull()?.forEach { if (it !in ids) ids += it }
        }
        for (id in ids) {
            val c = runCatching { manager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val sb = StringBuilder("characteristics for camera $id\n")
            for (key in c.keys) sb.append("  ").append(key.name).append(" = ").append(format(c.get(key))).append('\n')
            DebugLog.log("camera", sb.toString())
        }
    }

    fun request(label: String, r: CaptureRequest) {
        if (!DebugLog.enabled) return
        val sb = StringBuilder("$label request\n")
        for (key in r.keys) sb.append("  ").append(key.name).append(" = ").append(format(r.get(key))).append('\n')
        DebugLog.log("capture", sb.toString())
    }

    fun result(label: String, r: CaptureResult) {
        if (!DebugLog.enabled) return
        val sb = StringBuilder("$label result\n")
        for (key in r.keys) sb.append("  ").append(key.name).append(" = ").append(format(r.get(key))).append('\n')
        DebugLog.log("capture", sb.toString())
    }

    fun format(v: Any?): String = when (v) {
        null -> "null"
        is IntArray -> v.contentToString()
        is FloatArray -> v.contentToString()
        is LongArray -> v.contentToString()
        is BooleanArray -> v.contentToString()
        is ByteArray -> "${v.size} bytes"
        is Array<*> -> v.joinToString(prefix = "[", postfix = "]") { format(it) }
        else -> v.toString()
    }
}
