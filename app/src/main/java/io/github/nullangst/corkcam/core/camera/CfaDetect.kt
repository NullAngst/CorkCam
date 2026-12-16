package io.github.nullangst.corkcam.core.camera

import java.nio.ByteBuffer
import kotlin.math.ln

/**
 * Works out a full-resolution frame's color filter layout from its samples.
 * Phones report one layout for the sensor, but a quad-Bayer sensor's
 * full-resolution (remosaiced) output can be shifted from it, and a wrong
 * layout reads greens as red and blue: the whole frame turns magenta.
 *
 * Green: in raw data green is the brightest channel, and the two greens of
 * each 2x2 block share a diagonal, so the brighter diagonal is green.
 * Red and blue: the frame's average color should sit near the white point the
 * camera reported for this shot (a gray-world guess), so the assignment of
 * the two remaining sites that fits it better wins.
 */
object CfaDetect {

    /** Layout as DNG CFAPattern codes (0 red, 1 green, 2 blue) for sites (0,0), (0,1), (1,0), (1,1). */
    /**
     * [redBlueConfidence] is 1 when the frame's color matches the white point
     * exactly and 0 when both assignments fit equally. [whitePointSpread] is
     * how far apart red and blue are in this light; near zero (some daylight)
     * nothing can be told, so the result isn't trusted for memory.
     */
    class Result(
        val pattern: ByteArray,
        val greenConfidence: Double,
        val redBlueConfidence: Double,
        val siteMeans: DoubleArray,
        val whitePointSpread: Double = 1.0,
        /**
         * Neighbour difference across 2x2 block edges over the difference
         * inside blocks. About 1 for Bayer data, where every neighbour is
         * another color; well above 1 for quad-Bayer, where a block's four
         * pixels share a color.
         */
        val quadScore: Double = 1.0,
    ) {
        val quad: Boolean get() = quadScore > 1.5
        val confident: Boolean get() = greenConfidence > 1.15 && redBlueConfidence > 0.5 && whitePointSpread > 0.15
        override fun toString() =
            "pattern=${pattern.joinToString("") { "RGB"[it.toInt()].toString() }} green=${"%.2f".format(greenConfidence)} " +
                "quad=${"%.2f".format(quadScore)} redblue=${"%.2f".format(redBlueConfidence)} spread=${"%.2f".format(whitePointSpread)} means=${siteMeans.joinToString(",") { "%.1f".format(it) }}"
    }

    /**
     * [samples] are [width] x [height] 16-bit samples in their buffer's byte
     * order. [neutral] is the camera's white point (red, green, blue), as in
     * CaptureResult.SENSOR_NEUTRAL_COLOR_POINT.
     */
    fun detect(samples: ByteBuffer, width: Int, height: Int, black: Float, white: Float, neutral: FloatArray): Result {
        val sb = samples.duplicate().order(samples.order()).also { it.position(0) }.asShortBuffer()
        val sums = DoubleArray(4)
        var n = 0
        var inside = 0.0
        var across = 0.0
        val step = 16
        // The middle 60% of the frame, every 16th block: plenty of samples, a few milliseconds.
        val y0 = (height * 0.2).toInt() and 1.inv()
        val y1 = (height * 0.8).toInt()
        val x0 = (width * 0.2).toInt() and 1.inv()
        val x1 = (width * 0.8).toInt()
        val clip = white * 0.9f
        var y = y0
        while (y + 2 < y1) {
            var x = x0
            while (x + 2 < x1) {
                val v = FloatArray(4) { i -> (sb.get((y + (i shr 1)) * width + x + (i and 1)).toInt() and 0xffff).toFloat() }
                if (v.all { it < clip } && v.any { it > black + 4 }) {
                    for (i in 0 until 4) sums[i] += (v[i] - black).coerceAtLeast(0f)
                    n++
                    // Pairs inside this 2x2 block, and pairs reaching into the next block right and below.
                    val right = (sb.get(y * width + x + 2).toInt() and 0xffff).toFloat()
                    val below = (sb.get((y + 2) * width + x).toInt() and 0xffff).toFloat()
                    inside += kotlin.math.abs(v[0] - v[1]) + kotlin.math.abs(v[0] - v[2])
                    across += kotlin.math.abs(v[1] - right) + kotlin.math.abs(v[2] - below)
                }
                x += step
            }
            y += step
        }
        val means = DoubleArray(4) { if (n == 0) 0.0 else sums[it] / n }
        val quadScore = across / inside.coerceAtLeast(1e-6)
        val r = decide(means, neutral)
        return Result(r.pattern, r.greenConfidence, r.redBlueConfidence, r.siteMeans, r.whitePointSpread, quadScore)
    }

    /** The decision on site means, separate for testing. */
    fun decide(means: DoubleArray, neutral: FloatArray): Result {
        val diagA = means[0] + means[3]
        val diagB = means[1] + means[2]
        val greenSites = if (diagA >= diagB) intArrayOf(0, 3) else intArrayOf(1, 2)
        val other = if (diagA >= diagB) intArrayOf(1, 2) else intArrayOf(0, 3)
        val greenConfidence = maxOf(diagA, diagB) / minOf(diagA, diagB).coerceAtLeast(1e-6)

        val g = (means[greenSites[0]] + means[greenSites[1]]) / 2
        val nr = ln((neutral[0] / neutral[1]).toDouble().coerceAtLeast(1e-4))
        val nb = ln((neutral[2] / neutral[1]).toDouble().coerceAtLeast(1e-4))
        fun ratio(i: Int) = ln((means[i] / g).coerceAtLeast(1e-4))
        val a = ratio(other[0])
        val b = ratio(other[1])
        val errAisRed = (a - nr) * (a - nr) + (b - nb) * (b - nb)
        val errAisBlue = (a - nb) * (a - nb) + (b - nr) * (b - nr)
        val redSite = if (errAisRed <= errAisBlue) other[0] else other[1]
        val pattern = ByteArray(4) { i -> if (i in greenSites) 1 else if (i == redSite) 0 else 2 }
        val best = 2 * (nr - nb) * (nr - nb)
        val redBlue = (kotlin.math.abs(errAisRed - errAisBlue) / best.coerceAtLeast(1e-6)).coerceAtMost(1.0)
        return Result(pattern, greenConfidence, redBlue, means, kotlin.math.abs(nr - nb))
    }

    /** Old site to new site for each color, so per-site metadata (gain maps) follows its color. */
    fun siteMap(old: ByteArray, new: ByteArray): IntArray {
        val map = IntArray(4) { it }
        for (color in 0..2) {
            val from = (0 until 4).filter { old[it].toInt() == color }
            val to = (0 until 4).filter { new[it].toInt() == color }
            from.zip(to).forEach { (f, t) -> map[f] = t }
        }
        return map
    }
}
