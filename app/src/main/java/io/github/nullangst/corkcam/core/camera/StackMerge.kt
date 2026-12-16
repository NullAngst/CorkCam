package io.github.nullangst.corkcam.core.camera

import kotlin.math.abs

/**
 * Multi-frame stack for low light: aligns 16-bit Bayer frames to the first one
 * in tiles and averages them with weights that drop where a tile differs, so
 * moving subjects don't smear. Offsets are kept even so the CFA phase holds.
 * Follows the outline of Google's published HDR+ burst merge, simplified.
 */
object StackMerge {

    private const val TILE = 64
    private const val SEARCH = 8
    private const val COARSE = 8

    /** Frames are row-major unsigned 16-bit samples, [width] x [height], [stride] samples per row. */
    fun merge(frames: List<ShortArray>, width: Int, height: Int, stride: Int, black: Float, white: Float): ShortArray {
        require(frames.isNotEmpty())
        val ref = frames[0]
        if (frames.size == 1) return compact(ref, width, height, stride)

        val refSmall = downsample(ref, width, height, stride, COARSE)
        val sw = width / COARSE
        val sh = height / COARSE
        val acc = FloatArray(width * height)
        val wsum = FloatArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            acc[y * width + x] = (ref[y * stride + x].toInt() and 0xffff).toFloat()
            wsum[y * width + x] = 1f
        }
        val noise = (white - black) * 0.02f

        for (f in 1 until frames.size) {
            val frame = frames[f]
            val small = downsample(frame, width, height, stride, COARSE)
            // Global offset from the coarse level, then per-tile refinement around it.
            val (gx, gy) = bestOffset(refSmall, small, sw, sh, 0, 0, sw, sh, 0, 0, 2)
            var ty = 0
            while (ty < height) {
                var tx = 0
                while (tx < width) {
                    val tw = minOf(TILE, width - tx)
                    val th = minOf(TILE, height - ty)
                    var best = Pair(gx * COARSE, gy * COARSE)
                    var bestCost = Double.MAX_VALUE
                    var dy = -SEARCH
                    while (dy <= SEARCH) {
                        var dx = -SEARCH
                        while (dx <= SEARCH) {
                            val ox = gx * COARSE + dx
                            val oy = gy * COARSE + dy
                            val c = tileCost(ref, frame, stride, width, height, tx, ty, tw, th, ox, oy)
                            if (c < bestCost) { bestCost = c; best = Pair(ox, oy) }
                            dx += 2
                        }
                        dy += 2
                    }
                    val meanDiff = (bestCost / (tw * th / 16)).toFloat()
                    val w = 1f / (1f + (meanDiff / noise) * (meanDiff / noise))
                    for (y in ty until ty + th) for (x in tx until tx + tw) {
                        val sx = (x + best.first).coerceIn(0, width - 1)
                        val sy = (y + best.second).coerceIn(0, height - 1)
                        // Keep the CFA phase if clamping broke it.
                        val px = if ((sx - x) and 1 == 0) sx else x
                        val py = if ((sy - y) and 1 == 0) sy else y
                        acc[y * width + x] += w * (frame[py * stride + px].toInt() and 0xffff)
                        wsum[y * width + x] += w
                    }
                    tx += TILE
                }
                ty += TILE
            }
        }
        return ShortArray(width * height) { i -> (acc[i] / wsum[i] + 0.5f).toInt().coerceIn(0, 65535).toShort() }
    }

    private fun compact(src: ShortArray, w: Int, h: Int, stride: Int): ShortArray {
        if (stride == w) return src.copyOf(w * h)
        val out = ShortArray(w * h)
        for (y in 0 until h) System.arraycopy(src, y * stride, out, y * w, w)
        return out
    }

    private fun downsample(src: ShortArray, w: Int, h: Int, stride: Int, f: Int): FloatArray {
        val sw = w / f
        val sh = h / f
        val out = FloatArray(sw * sh)
        for (y in 0 until sh) for (x in 0 until sw) {
            var s = 0
            for (yy in 0 until f step 2) for (xx in 0 until f step 2) s += src[(y * f + yy) * stride + x * f + xx].toInt() and 0xffff
            out[y * sw + x] = s.toFloat()
        }
        return out
    }

    private fun bestOffset(
        a: FloatArray, b: FloatArray, w: Int, h: Int,
        x0: Int, y0: Int, x1: Int, y1: Int, cx: Int, cy: Int, step: Int,
    ): Pair<Int, Int> {
        var best = Pair(cx, cy)
        var bestCost = Double.MAX_VALUE
        for (dy in -SEARCH..SEARCH) for (dx in -SEARCH..SEARCH) {
            var cost = 0.0
            var y = y0 + SEARCH
            while (y < y1 - SEARCH) {
                var x = x0 + SEARCH
                while (x < x1 - SEARCH) {
                    cost += abs(a[y * w + x] - b[(y + dy) * w + (x + dx)])
                    x += step
                }
                y += step
            }
            if (cost < bestCost) { bestCost = cost; best = Pair(dx, dy) }
        }
        return best
    }

    private fun tileCost(
        a: ShortArray, b: ShortArray, stride: Int, w: Int, h: Int,
        tx: Int, ty: Int, tw: Int, th: Int, ox: Int, oy: Int,
    ): Double {
        var cost = 0.0
        var y = ty
        while (y < ty + th) {
            var x = tx
            while (x < tx + tw) {
                val sx = (x + ox).coerceIn(0, w - 1)
                val sy = (y + oy).coerceIn(0, h - 1)
                cost += abs((a[y * stride + x].toInt() and 0xffff) - (b[sy * stride + sx].toInt() and 0xffff))
                x += 4
            }
            y += 4
        }
        return cost
    }
}
