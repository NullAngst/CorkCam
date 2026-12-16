package io.github.nullangst.corkcam

import io.github.nullangst.corkcam.core.camera.CfaDetect
import io.github.nullangst.corkcam.core.camera.QuadRemosaic
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import kotlin.math.sqrt

class QuadRemosaicTest {

    private val gbrg = byteArrayOf(1, 2, 0, 1)
    private val w = 96
    private val h = 64
    private val black = 64f

    /** A scene with smooth color, an edge and fine stripes, as raw levels per color above black. */
    private fun scene(c: Int, x: Int, y: Int): Float {
        val base = floatArrayOf(180f, 400f, 250f)[c]
        val edge = if (x > 40 + y / 4) 1.6f else 1f
        val stripes = 1f + 0.25f * sin(x * 0.9f + y * 0.3f)
        val tint = 1f + 0.3f * c * (y.toFloat() / h)
        return base * edge * stripes * tint
    }

    private fun mosaic(colorAt: (Int, Int) -> Int): ByteBuffer {
        val b = ByteBuffer.allocateDirect(w * h * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (y in 0 until h) for (x in 0 until w) b.putShort((scene(colorAt(x, y), x, y) + black).toInt().toShort())
        b.position(0)
        return b
    }

    private fun bayer(x: Int, y: Int) = gbrg[(y and 1) * 2 + (x and 1)].toInt()
    private fun quad(x: Int, y: Int) = gbrg[((y shr 1) and 1) * 2 + ((x shr 1) and 1)].toInt()

    private fun rmse(a: ByteBuffer, b: ByteBuffer): Double {
        val sa = a.duplicate().order(a.order()).also { it.position(0) }.asShortBuffer()
        val sb = b.duplicate().order(b.order()).also { it.position(0) }.asShortBuffer()
        var e = 0.0
        var n = 0
        // Interior only: edges have fewer neighbours by design.
        for (y in 6 until h - 6) for (x in 6 until w - 6) {
            val d = (sa.get(y * w + x) - sb.get(y * w + x)).toDouble()
            e += d * d; n++
        }
        return sqrt(e / n)
    }

    @Test
    fun remosaicIsMuchCloserToBayerThanTheRawQuadData() {
        val truth = mosaic(::bayer)
        val quadData = mosaic(::quad)
        val out = QuadRemosaic.remosaic(quadData, w, h, gbrg, black, 1023)
        val fixed = rmse(out, truth)
        val naive = rmse(quadData, truth)
        assertTrue("remosaic $fixed vs quad-as-bayer $naive", fixed < naive / 3)
    }

    @Test
    fun keepsPixelsThatAlreadyHaveTheRightColor() {
        val quadData = mosaic(::quad)
        val out = QuadRemosaic.remosaic(quadData, w, h, gbrg, black, 1023)
        val a = quadData.duplicate().order(ByteOrder.LITTLE_ENDIAN).also { it.position(0) }.asShortBuffer()
        val b = out.duplicate().order(ByteOrder.LITTLE_ENDIAN).also { it.position(0) }.asShortBuffer()
        for (y in 0 until h) for (x in 0 until w) if (bayer(x, y) == quad(x, y)) {
            assertTrue(a.get(y * w + x) == b.get(y * w + x))
        }
    }

    @Test
    fun detectorTellsQuadFromBayer() {
        val neutral = floatArrayOf(0.45f, 1f, 0.62f)
        val q = CfaDetect.detect(mosaic(::quad), w, h, black, 1023f, neutral)
        assertTrue("quad score ${q.quadScore}", q.quad)
        val b = CfaDetect.detect(mosaic(::bayer), w, h, black, 1023f, neutral)
        assertFalse("bayer score ${b.quadScore}", b.quad)
        assertArrayEquals(gbrg, b.pattern)
    }
}
