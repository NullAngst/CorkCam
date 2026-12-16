package io.github.nullangst.corkcam.core.camera

import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Quad-Bayer to Bayer. On quad-Bayer sensors each 2x2 block of pixels shares
 * one color (G G B B / G G B B / R R G G / R R G G for a GBRG sensor). The
 * binned 12 MP mode averages each block into one Bayer pixel, but the 50 MP
 * mode on phones like the Pixel 11 Pro XL hands other apps the blocks as they
 * are, which Darktable and CorkCam would read as an ordinary Bayer frame and
 * develop magenta. This rebuilds a full-resolution Bayer frame in the binned
 * layout:
 *
 *  1. green everywhere: kept on green blocks, elsewhere interpolated from the
 *     nearest greens left, right, above and below, leaning on the direction
 *     with the smaller difference so edges stay sharp
 *  2. red or blue where the Bayer site needs it but the block has another
 *     color: green plus the color difference of the same-color pixels in a
 *     7x7 window, weighted by distance
 *
 * Luminance detail improves over binning; color detail stays about the same,
 * since the sensor samples color as coarsely as binning does. Works in strips
 * so memory stays small. The neighbour offsets depend only on a pixel's place
 * in the 4x4 tile, so they're worked out once per tile position.
 */
object QuadRemosaic {

    private const val STRIP = 128
    private const val WINDOW = 3
    private const val GREEN_REACH = 3
    private const val MARGIN = WINDOW + GREEN_REACH

    /** Same-color neighbours for a tile position and color: offsets and weights. */
    private class Taps(val dx: IntArray, val dy: IntArray, val w: FloatArray)

    /**
     * [samples] are [width] x [height] 16-bit samples in the buffer's byte
     * order, [pattern] the binned Bayer layout as DNG codes for sites (0,0),
     * (0,1), (1,0), (1,1). Returns a new buffer, same size and order, in that
     * Bayer layout.
     */
    fun remosaic(samples: ByteBuffer, width: Int, height: Int, pattern: ByteArray, black: Float, white: Int): ByteBuffer {
        val order = samples.order()
        val src = samples.duplicate().order(order).also { it.position(0) }.asShortBuffer()
        val out = ByteBuffer.allocateDirect(width * height * 2).order(order)
        val dst = out.asShortBuffer()

        fun quadColor(x: Int, y: Int) = pattern[((y shr 1) and 1) * 2 + ((x shr 1) and 1)].toInt()
        fun bayerColor(x: Int, y: Int) = pattern[(y and 1) * 2 + (x and 1)].toInt()

        // Per 4x4 tile position: nearest green distance in each direction, and the chroma taps.
        val gLeft = IntArray(16); val gRight = IntArray(16); val gUp = IntArray(16); val gDown = IntArray(16)
        val taps = Array(16) { arrayOfNulls<Taps>(3) }
        for (ty in 0 until 4) for (tx in 0 until 4) {
            val p = ty * 4 + tx
            val bx = tx + 8; val by = ty + 8 // away from zero so the modular color lookups are simple
            fun nearest(sx: Int, sy: Int): Int {
                for (d in 1..GREEN_REACH) if (quadColor(bx + sx * d, by + sy * d) == 1) return d
                return 0
            }
            gLeft[p] = nearest(-1, 0); gRight[p] = nearest(1, 0); gUp[p] = nearest(0, -1); gDown[p] = nearest(0, 1)
            for (c in intArrayOf(0, 2)) {
                val dxs = ArrayList<Int>(); val dys = ArrayList<Int>(); val ws = ArrayList<Float>()
                for (dy in -WINDOW..WINDOW) for (dx in -WINDOW..WINDOW) {
                    if (quadColor(bx + dx, by + dy) == c) { dxs += dx; dys += dy; ws += 1f / (dx * dx + dy * dy + 0.5f) }
                }
                taps[p][c] = Taps(dxs.toIntArray(), dys.toIntArray(), ws.toFloatArray())
            }
        }

        var y0 = 0
        while (y0 < height) {
            val y1 = minOf(height, y0 + STRIP)
            val top = maxOf(0, y0 - MARGIN)
            val bottom = minOf(height, y1 + MARGIN)
            val rows = bottom - top
            // Black-subtracted samples and the green plane for the strip and its margin.
            val v = FloatArray(rows * width)
            for (r in 0 until rows) for (x in 0 until width) {
                v[r * width + x] = (src.get((top + r) * width + x).toInt() and 0xffff) - black
            }
            fun at(x: Int, y: Int) = v[(y - top) * width + x]
            val g = FloatArray(rows * width)
            for (y in top until bottom) for (x in 0 until width) {
                if (quadColor(x, y) == 1) { g[(y - top) * width + x] = at(x, y); continue }
                val p = (y and 3) * 4 + (x and 3)
                val l = gLeft[p]; val r = gRight[p]; val u = gUp[p]; val d = gDown[p]
                var sum = 0f
                var wsum = 0f
                if (l > 0 && r > 0 && x - l >= 0 && x + r < width) {
                    val a = at(x - l, y); val b = at(x + r, y)
                    val w = 1f / (abs(a - b) + 1e-3f)
                    sum += w * (a * r + b * l) / (l + r); wsum += w
                }
                if (u > 0 && d > 0 && y - u >= top && y + d < bottom) {
                    val a = at(x, y - u); val b = at(x, y + d)
                    val w = 1f / (abs(a - b) + 1e-3f)
                    sum += w * (a * d + b * u) / (u + d); wsum += w
                }
                // Frame edges: whichever single green is in reach.
                g[(y - top) * width + x] = if (wsum > 0f) sum / wsum else when {
                    l > 0 && x - l >= 0 -> at(x - l, y)
                    r > 0 && x + r < width -> at(x + r, y)
                    u > 0 && y - u >= top -> at(x, y - u)
                    d > 0 && y + d < bottom -> at(x, y + d)
                    else -> at(x, y)
                }
            }
            fun green(x: Int, y: Int) = g[(y - top) * width + x]

            for (y in y0 until y1) for (x in 0 until width) {
                val want = bayerColor(x, y)
                val have = quadColor(x, y)
                val value = when {
                    want == have -> at(x, y)
                    want == 1 -> green(x, y)
                    else -> {
                        val t = taps[(y and 3) * 4 + (x and 3)][want]!!
                        var sd = 0f
                        var sw = 0f
                        for (i in t.dx.indices) {
                            val qx = x + t.dx[i]; val qy = y + t.dy[i]
                            if (qx < 0 || qx >= width || qy < top || qy >= bottom) continue
                            sd += t.w[i] * (at(qx, qy) - green(qx, qy))
                            sw += t.w[i]
                        }
                        green(x, y) + if (sw > 0f) sd / sw else 0f
                    }
                }
                dst.put(y * width + x, (value + black + 0.5f).toInt().coerceIn(0, white).toShort())
            }
            y0 = y1
        }
        out.position(0)
        return out
    }
}
