package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.camera.CfaDetect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CfaDetectTest {

    // Daylight-ish white point: red at 0.5 of green, blue at 0.65.
    private val neutral = floatArrayOf(0.5f, 1f, 0.65f)

    @Test
    fun findsShiftedLayoutFromSiteMeans() {
        // RGGB: red 50, greens 100, blue 65 above black.
        val r = CfaDetect.decide(doubleArrayOf(50.0, 100.0, 100.0, 65.0), neutral)
        assertArrayEquals(byteArrayOf(0, 1, 1, 2), r.pattern)
        assertTrue(r.confident)
    }

    @Test
    fun findsGrbg() {
        val r = CfaDetect.decide(doubleArrayOf(100.0, 50.0, 65.0, 100.0), neutral)
        assertArrayEquals(byteArrayOf(1, 0, 2, 1), r.pattern)
    }

    @Test
    fun tungstenSwapsTheBalance() {
        // Warm light: red near green, blue low. BGGR here.
        val warm = floatArrayOf(0.8f, 1f, 0.35f)
        val r = CfaDetect.decide(doubleArrayOf(35.0, 100.0, 100.0, 80.0), warm)
        assertArrayEquals(byteArrayOf(2, 1, 1, 0), r.pattern)
    }

    @Test
    fun detectsFromSamples() {
        val w = 64; val h = 64
        val buf = ByteBuffer.allocate(w * h * 2).order(ByteOrder.LITTLE_ENDIAN)
        val level = intArrayOf(64 + 50, 64 + 100, 64 + 100, 64 + 65) // RGGB above black 64
        for (y in 0 until h) for (x in 0 until w) buf.putShort((level[(y and 1) * 2 + (x and 1)] + (x + y) % 3).toShort())
        val r = CfaDetect.detect(buf, w, h, 64f, 1023f, neutral)
        assertArrayEquals(byteArrayOf(0, 1, 1, 2), r.pattern)
    }

    @Test
    fun siteMapFollowsColors() {
        // GRBG to RGGB: G(0)->1, R(1)->0, B(2)->3, G(3)->2.
        assertArrayEquals(intArrayOf(1, 0, 3, 2), CfaDetect.siteMap(byteArrayOf(1, 0, 2, 1), byteArrayOf(0, 1, 1, 2)))
    }
}
