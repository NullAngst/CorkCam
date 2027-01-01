package io.github.nullangst.corkcam.core.pipeline

import io.github.nullangst.corkcam.core.camera.PreviewPicture

/**
 * Puts a still of the viewfinder through a film's color table on the CPU, for
 * the film list. The viewfinder itself does the same in its shader, so each
 * little preview matches what picking that film shows.
 */
object LutPicture {

    fun apply(lut: ViewfinderLut, picture: PreviewPicture): PreviewPicture {
        val n = lut.size
        val scale = (n - 1) / 255f
        val out = IntArray(picture.argb.size)
        for (i in out.indices) {
            val p = picture.argb[i]
            val r = (p shr 16 and 0xff) * scale
            val g = (p shr 8 and 0xff) * scale
            val b = (p and 0xff) * scale
            val r0 = r.toInt().coerceAtMost(n - 2)
            val g0 = g.toInt().coerceAtMost(n - 2)
            val b0 = b.toInt().coerceAtMost(n - 2)
            var packed = 0xff shl 24
            for (c in 0..2) {
                var v = 0f
                for (corner in 0..7) {
                    val dr = corner and 1
                    val dg = corner shr 1 and 1
                    val db = corner shr 2
                    val w = weight(r - r0, dr) * weight(g - g0, dg) * weight(b - b0, db)
                    if (w != 0f) v += w * (lut.rgba[(((b0 + db) * n + g0 + dg) * n + r0 + dr) * 4 + c].toInt() and 0xff)
                }
                packed = packed or ((v + 0.5f).toInt().coerceIn(0, 255) shl (16 - 8 * c))
            }
            out[i] = packed
        }
        return PreviewPicture(picture.width, picture.height, out)
    }

    private fun weight(t: Float, corner: Int) = if (corner == 1) t else 1f - t
}
