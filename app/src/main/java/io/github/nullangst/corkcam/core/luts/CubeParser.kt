package io.github.nullangst.corkcam.core.luts

import java.io.BufferedReader
import java.io.InputStream

/** Parses Adobe/Resolve `.cube` 3D LUTs. 1D LUTs are rejected with a clear message. */
object CubeParser {

    fun parse(input: InputStream): Lut3d {
        var size = 0
        var title = ""
        val dMin = floatArrayOf(0f, 0f, 0f)
        val dMax = floatArrayOf(1f, 1f, 1f)
        var values: FloatArray? = null
        var count = 0

        BufferedReader(input.reader()).useLines { lines ->
            for (raw in lines) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                val parts = line.split(Regex("\\s+"))
                when (parts[0].uppercase()) {
                    "TITLE" -> title = line.substringAfter(' ').trim().trim('"')
                    "LUT_3D_SIZE" -> {
                        size = parts[1].toInt()
                        require(size in 2..256) { "LUT_3D_SIZE $size out of range" }
                        values = FloatArray(size * size * size * 3)
                    }
                    "LUT_1D_SIZE" -> throw IllegalArgumentException("1D .cube LUTs are not supported")
                    "DOMAIN_MIN" -> for (c in 0 until 3) dMin[c] = parts[c + 1].toFloat()
                    "DOMAIN_MAX" -> for (c in 0 until 3) dMax[c] = parts[c + 1].toFloat()
                    "LUT_3D_INPUT_RANGE" -> {
                        val lo = parts[1].toFloat()
                        val hi = parts[2].toFloat()
                        for (c in 0 until 3) { dMin[c] = lo; dMax[c] = hi }
                    }
                    else -> {
                        val v = values ?: continue
                        if (parts.size < 3 || parts[0].toFloatOrNull() == null) continue
                        require(count + 3 <= v.size) { "more entries than LUT_3D_SIZE allows" }
                        v[count++] = parts[0].toFloat()
                        v[count++] = parts[1].toFloat()
                        v[count++] = parts[2].toFloat()
                    }
                }
            }
        }
        val v = values ?: throw IllegalArgumentException("no LUT_3D_SIZE line")
        require(count == v.size) { "LUT has ${count / 3} entries, expected ${v.size / 3}" }
        // .cube data is already red-fastest, matching Lut3d.
        return Lut3d(size, v, dMin, dMax, title)
    }
}
