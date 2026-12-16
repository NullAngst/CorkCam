package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.camera.DngWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class Raw10Test {

    @Test
    fun unpacksFourPixelsFromFiveBytes() {
        // Pixels 1023, 0, 512, 3: high bytes 0xFF 0x00 0x80 0x00, low bits 11 00 00 11.
        val row = byteArrayOf(0xFF.toByte(), 0x00, 0x80.toByte(), 0x00, 0b11_00_00_11.toByte())
        val out = ShortArray(4)
        DngWriter.unpackRaw10Row(row, out, 4)
        assertArrayEquals(shortArrayOf(1023, 0, 512, 3), out)
    }

    @Test
    fun unpacksAWholeRow() {
        val px = IntArray(8) { (it * 131 + 7) % 1024 }
        val row = ByteArray(10)
        for (g in 0 until 2) {
            var lo = 0
            for (k in 0 until 4) {
                val v = px[g * 4 + k]
                row[g * 5 + k] = (v shr 2).toByte()
                lo = lo or ((v and 3) shl (2 * k))
            }
            row[g * 5 + 4] = lo.toByte()
        }
        val out = ShortArray(8)
        DngWriter.unpackRaw10Row(row, out, 8)
        assertArrayEquals(ShortArray(8) { px[it].toShort() }, out)
    }
}
