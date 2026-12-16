package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.DngImage
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.RawWindow
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Step 1: DNG samples to a normalized R32F texture, black subtracted, white
 * at 1.0. Only the [window] is uploaded; its offset is even, so the CFA
 * pattern lines up as in the full frame.
 */
object RawDecode {

    fun upload(dng: DngImage, window: RawWindow = RawWindow.full(dng.width, dng.height)): GlTexture {
        val w = window.width
        val h = window.height
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        val fb = buf.asFloatBuffer()
        val scale = FloatArray(4) { 1f / (dng.whiteLevel - dng.blackLevels[it]).coerceAtLeast(1f) }
        val row = FloatArray(w)
        for (y in 0 until h) {
            val base = (y + window.y) * dng.width + window.x
            val site = (y and 1) * 2
            for (x in 0 until w) {
                val s = site + (x and 1)
                val v = (dng.samples[base + x].toInt() and 0xffff) - dng.blackLevels[s]
                row[x] = v * scale[s]
            }
            fb.put(row)
        }
        buf.position(0)
        return GlTexture.r32f(w, h, buf)
    }
}
