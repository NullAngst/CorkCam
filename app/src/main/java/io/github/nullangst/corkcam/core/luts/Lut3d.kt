package io.github.nullangst.corkcam.core.luts

/**
 * A 3D LUT of [size]^3 RGB entries, red changing fastest, values usually 0..1.
 * [domainMin] and [domainMax] map input values onto the cube (from .cube files).
 */
class Lut3d(
    val size: Int,
    val data: FloatArray,
    val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f),
    val title: String = "",
) {
    init {
        require(size >= 2) { "LUT size must be at least 2" }
        require(data.size == size * size * size * 3) {
            "LUT data has ${data.size} values, expected ${size * size * size * 3}"
        }
    }

    fun index(r: Int, g: Int, b: Int): Int = ((b * size + g) * size + r) * 3

    /** Trilinear lookup on the CPU, used by tests and thumbnails. */
    fun lookup(rgb: FloatArray): FloatArray {
        val n = size - 1
        val p = FloatArray(3) { c ->
            val t = (rgb[c] - domainMin[c]) / (domainMax[c] - domainMin[c])
            t.coerceIn(0f, 1f) * n
        }
        val i0 = IntArray(3) { minOf(p[it].toInt(), n - 1) }
        val f = FloatArray(3) { p[it] - i0[it] }
        val out = FloatArray(3)
        for (corner in 0 until 8) {
            val dr = corner and 1
            val dg = (corner shr 1) and 1
            val db = (corner shr 2) and 1
            val w = (if (dr == 1) f[0] else 1 - f[0]) *
                (if (dg == 1) f[1] else 1 - f[1]) *
                (if (db == 1) f[2] else 1 - f[2])
            val idx = index(i0[0] + dr, i0[1] + dg, i0[2] + db)
            for (c in 0 until 3) out[c] += w * data[idx + c]
        }
        return out
    }
}
