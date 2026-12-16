package io.github.nullangst.corkcam.core.luts

import java.io.BufferedReader
import java.io.InputStream
import kotlin.math.round

/**
 * Parses Autodesk/Lustre `.3dl` LUTs. The first numeric line lists the input
 * mesh; the cube edge length is its count. Entries are integer triplets with
 * blue changing fastest, scaled by the bit depth the values imply.
 */
object ThreeDlParser {

    fun parse(input: InputStream): Lut3d {
        val rows = mutableListOf<IntArray>()
        var mesh: List<Int>? = null
        BufferedReader(input.reader()).useLines { lines ->
            for (raw in lines) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                val nums = line.split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
                if (nums.isEmpty()) continue
                if (mesh == null && nums.size > 3) {
                    mesh = nums
                    continue
                }
                if (nums.size == 3) rows += nums.toIntArray()
            }
        }
        val total = rows.size
        val size = mesh?.size ?: round(Math.cbrt(total.toDouble())).toInt()
        require(size >= 2 && size * size * size == total) {
            "3dl has $total entries, which is not a cube of the mesh size $size"
        }
        val maxValue = rows.maxOf { maxOf(it[0], it[1], it[2]) }
        val scale = when {
            maxValue > 4095 -> 65535f
            maxValue > 1023 -> 4095f
            else -> 1023f
        }
        val data = FloatArray(total * 3)
        var i = 0
        for (r in 0 until size) for (g in 0 until size) for (b in 0 until size) {
            val row = rows[i++]
            val idx = ((b * size + g) * size + r) * 3
            data[idx] = row[0] / scale
            data[idx + 1] = row[1] / scale
            data[idx + 2] = row[2] / scale
        }
        return Lut3d(size, data)
    }
}
