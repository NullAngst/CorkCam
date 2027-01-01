package io.github.nullangst.corkcam.core.luts

import io.github.nullangst.corkcam.core.Constants
import kotlin.math.log10
import kotlin.math.pow

/**
 * A film simulation table: scene light in, a finished print out. It expects
 * Panasonic V-Log in and sRGB out, which is how
 * `spektrafilm-lut build --input vlog --output srgb` bakes one.
 *
 * The print's paper white is a little grey, which looks dull on a screen, so
 * it is lifted to [Constants.FILM_LUT_WHITE] the way a scanner's white point
 * would, by [outputGain]. [inputGain] takes back the brightening that causes,
 * so middle grey stays middle grey.
 */
class FilmLut(val lut: Lut3d) {

    val outputGain: Float
    val inputGain: Float

    init {
        require(lut.domainMin.all { it == 0f } && lut.domainMax.all { it == 1f }) { "a film LUT has to cover 0 to 1" }
        val white = luminanceAt(SCENE_WHITE)
        require(white > 0.2f) { "not a V-Log to sRGB film LUT: white comes out at ${"%.2f".format(white)}" }
        outputGain = Constants.FILM_LUT_WHITE / white
        // The table rises with the light, so halving the interval finds the gain.
        var lo = 0.25f
        var hi = 4f
        repeat(24) {
            val mid = (lo + hi) / 2
            if (luminanceAt(Constants.MIDDLE_GREY * mid) * outputGain < Constants.MIDDLE_GREY) lo = mid else hi = mid
        }
        inputGain = (lo + hi) / 2
    }

    /** Linear luminance the table gives a neutral of linear value [x]. */
    private fun luminanceAt(x: Float): Float {
        val v = vLog(x)
        val c = lut.lookup(floatArrayOf(v, v, v))
        return 0.2126f * srgbToLinear(c[0]) + 0.7152f * srgbToLinear(c[1]) + 0.0722f * srgbToLinear(c[2])
    }

    companion object {
        /** Bright enough to be past every film's shoulder, still inside V-Log's range. */
        private const val SCENE_WHITE = 40f

        /** Panasonic's V-Log curve. FilmSimulationStep has the same one in GLSL. */
        fun vLog(x: Float): Float =
            if (x < 0.01f) 5.6f * x + 0.125f else 0.241514f * log10(x + 0.00873f) + 0.598206f

        private fun srgbToLinear(v: Float): Float =
            if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }
}
