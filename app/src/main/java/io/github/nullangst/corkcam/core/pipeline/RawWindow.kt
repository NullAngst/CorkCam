package io.github.nullangst.corkcam.core.pipeline

import kotlin.math.roundToInt

/**
 * The part of the sensor a develop actually needs. A 50mm frame on a 24mm
 * phone camera uses about a quarter of the sensor, so the raw steps (upload,
 * shading, demosaic) only run on that window plus a margin for straightening
 * and lens correction. On a 50 MP RAW this is what keeps GPU memory sane.
 *
 * Coordinates are sensor pixels, x and y even so the CFA phase is unchanged.
 */
class RawWindow(val x: Int, val y: Int, val width: Int, val height: Int, val fullWidth: Int, val fullHeight: Int) {

    /** Normalized offset and size within the full sensor, for shaders: x, y, w, h. */
    fun normalized() = floatArrayOf(
        x.toFloat() / fullWidth, y.toFloat() / fullHeight,
        width.toFloat() / fullWidth, height.toFloat() / fullHeight,
    )

    val key: String get() = "$x,$y,$width,$height"

    companion object {
        /** Margin on each side, as a share of the frame's longer side: covers 10 degrees of straightening and lens correction. */
        private const val MARGIN = 0.15f
        /** Windows bigger than this share of the sensor aren't worth the bookkeeping. */
        private const val MAX_AREA = 0.85f

        fun full(w: Int, h: Int) = RawWindow(0, 0, w, h, w, h)

        /**
         * [uprightCrop] is the frame in upright normalized coordinates (left,
         * top, right, bottom) before the user's crop, so crop edits keep the
         * cached raw steps.
         */
        fun forFrame(sensorW: Int, sensorH: Int, orientation: Int, uprightCrop: FloatArray): RawWindow {
            val (l, t, r, b) = uprightCrop.toList()
            // Upright rectangle to sensor rectangle, the inverse of FrameGeometry's mapping.
            val (sx0, sy0, sx1, sy1) = when (orientation) {
                6 -> listOf(t, 1 - r, b, 1 - l)
                8 -> listOf(1 - b, l, 1 - t, r)
                3 -> listOf(1 - r, 1 - b, 1 - l, 1 - t)
                else -> listOf(l, t, r, b)
            }
            val wPx = (sx1 - sx0) * sensorW
            val hPx = (sy1 - sy0) * sensorH
            val m = MARGIN * maxOf(wPx, hPx)
            fun even(v: Float, max: Int) = ((v / 2f).roundToInt() * 2).coerceIn(0, max)
            val x0 = even(sx0 * sensorW - m, sensorW)
            val y0 = even(sy0 * sensorH - m, sensorH)
            val x1 = even(sx1 * sensorW + m, sensorW)
            val y1 = even(sy1 * sensorH + m, sensorH)
            val w = x1 - x0
            val h = y1 - y0
            if (w < 16 || h < 16 || w.toLong() * h > MAX_AREA * sensorW.toLong() * sensorH) return full(sensorW, sensorH)
            return RawWindow(x0, y0, w, h, sensorW, sensorH)
        }
    }
}
