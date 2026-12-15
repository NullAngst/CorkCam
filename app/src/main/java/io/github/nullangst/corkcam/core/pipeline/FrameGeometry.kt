package io.github.nullangst.corkcam.core.pipeline

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.BodyProfile
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.storage.CropRect
import kotlin.math.roundToInt

/** Where the developed frame sits in the upright source, and how big it is at full resolution. */
data class Frame(
    /** Normalized upright source coordinates: left, top, right, bottom. */
    val crop: FloatArray,
    val fullWidth: Int,
    val fullHeight: Int,
    /** True when the lens profile is wider than the captured view, so its crop could not be applied. */
    val lensTooWide: Boolean,
)

/**
 * Works out the frame: the DNG's default crop, then the emulated lens's field
 * of view, then the body's aspect ratio, then the user's crop.
 */
object FrameGeometry {

    fun compute(
        sensorW: Int,
        sensorH: Int,
        orientation: Int,
        defaultCrop: IntArray,
        dngEquivalentFocalMm: Double,
        lens: LensProfile?,
        body: BodyProfile?,
        userCrop: CropRect,
    ): Frame {
        val swap = orientation == 6 || orientation == 8
        val upW = if (swap) sensorH else sensorW
        val upH = if (swap) sensorW else sensorH

        // Default crop in sensor pixels to upright normalized coordinates.
        val sx0 = defaultCrop[0].toFloat() / sensorW
        val sy0 = defaultCrop[1].toFloat() / sensorH
        val sx1 = (defaultCrop[0] + defaultCrop[2]).toFloat() / sensorW
        val sy1 = (defaultCrop[1] + defaultCrop[3]).toFloat() / sensorH
        var l: Float; var t: Float; var r: Float; var b: Float
        when (orientation) {
            6 -> { l = 1 - sy1; r = 1 - sy0; t = sx0; b = sx1 }
            8 -> { l = sy0; r = sy1; t = 1 - sx1; b = 1 - sx0 }
            3 -> { l = 1 - sx1; r = 1 - sx0; t = 1 - sy1; b = 1 - sy0 }
            else -> { l = sx0; r = sx1; t = sy0; b = sy1 }
        }

        // Lens field of view: a central crop by the ratio of equivalent focal lengths.
        var lensTooWide = false
        if (lens != null) {
            val frameDiag = body?.diagonalMm ?: Constants.EQUIVALENT_DIAGONAL_MM
            val lensEq = lens.focalMm * Constants.EQUIVALENT_DIAGONAL_MM / frameDiag
            val factor = lensEq / dngEquivalentFocalMm.coerceAtLeast(1.0)
            if (factor < 0.98) lensTooWide = true
            val f = factor.coerceAtLeast(1.0).toFloat()
            val cx = (l + r) / 2
            val cy = (t + b) / 2
            val hw = (r - l) / 2 / f
            val hh = (b - t) / 2 / f
            l = cx - hw; r = cx + hw; t = cy - hh; b = cy + hh
        }

        // Body aspect ratio, matching the frame's orientation.
        if (body != null) {
            val wPx = (r - l) * upW
            val hPx = (b - t) * upH
            val target = if (wPx >= hPx) body.aspect.toFloat() else (1 / body.aspect).toFloat()
            val cx = (l + r) / 2
            val cy = (t + b) / 2
            if (wPx / hPx > target) {
                val newW = hPx * target / upW
                l = cx - newW / 2; r = cx + newW / 2
            } else {
                val newH = wPx / target / upH
                t = cy - newH / 2; b = cy + newH / 2
            }
        }

        // User crop within that frame.
        val w = r - l
        val h = b - t
        val crop = floatArrayOf(
            l + userCrop.left * w, t + userCrop.top * h,
            l + userCrop.right * w, t + userCrop.bottom * h,
        )
        val fullW = ((crop[2] - crop[0]) * upW).roundToInt().coerceAtLeast(1)
        val fullH = ((crop[3] - crop[1]) * upH).roundToInt().coerceAtLeast(1)
        return Frame(crop, fullW, fullH, lensTooWide)
    }
}
