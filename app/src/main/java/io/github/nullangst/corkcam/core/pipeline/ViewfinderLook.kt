package io.github.nullangst.corkcam.core.pipeline

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.luts.FilmLutStore
import io.github.nullangst.corkcam.core.pipeline.steps.OutputEncode
import io.github.nullangst.corkcam.core.pipeline.steps.OutputSpace
import io.github.nullangst.corkcam.core.pipeline.steps.Sigmoid
import io.github.nullangst.corkcam.core.styles.EffectiveLook
import io.github.nullangst.corkcam.core.styles.ModuleStack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

/** A color table for the viewfinder: [size] points a side, RGBA bytes, red changing fastest. */
class ViewfinderLut(val size: Int, val rgba: ByteArray)

/**
 * Turns any film look into one color table, by sending a grid of every color
 * through the same film steps a develop uses. The viewfinder then shows the
 * loaded stock, whichever it is, for the price of one texture lookup.
 *
 * The phone's preview is already a finished picture, so the grid is first
 * taken back to scene light with the inverse of the neutral tone curve.
 * Without that the film's curve would land on top of the phone's.
 */
object ViewfinderLook {

    /** Brightest scene value the grid reaches; the phone's white holds no more than this. */
    private const val MAX_SCENE = 6.0

    /** Runs on [GlContext.dispatcher]. */
    fun bake(look: EffectiveLook, film: FilmLutStore.Entry?): ViewfinderLut {
        GlContext.ensure()
        val n = Constants.VIEWFINDER_LUT_SIZE
        val grid = ByteBuffer.allocateDirect(n * n * n * 16).order(ByteOrder.nativeOrder())
        val values = grid.asFloatBuffer()
        val linear = FloatArray(n) { srgbToLinear(it.toDouble() / (n - 1)).toFloat() }
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
            values.put(sceneLight(ColorScience.srgbToRec2020(linear[r], linear[g], linear[b]))).put(1f)
        }
        // One slice under the other, so the picture's rows are already in table order.
        val input = GlTexture.rgba32fData(n, n * n, grid)
        val finished = PipelineOrder.filmColor(input, look, film)
        val encoded = OutputEncode.encode(finished, OutputSpace.SRGB, eightBit = true)
        finished.release()
        val out = OutputEncode.readRgba8(encoded)
        encoded.release()
        return ViewfinderLut(n, out)
    }

    private val neutral by lazy { Sigmoid.solve(ModuleStack.defaultSigmoid(film = false)) }

    /**
     * Scene light behind a linear Rec.2020 color of the phone's preview. Undoes
     * Sigmoid step by step: the brightest and darkest channels went through the
     * curve, and the middle one was placed between them to keep the hue.
     */
    internal fun sceneLight(shown: FloatArray): FloatArray {
        val lo = shown.min()
        val hi = shown.max()
        val sceneLo = undoCurve(lo)
        val sceneHi = undoCurve(hi)
        if (hi - lo < 1e-6f) return FloatArray(3) { sceneLo }
        return FloatArray(3) { sceneLo + (sceneHi - sceneLo) * (shown[it] - lo) / (hi - lo) }
    }

    private fun undoCurve(y: Float): Float {
        val q = (y / neutral.white).toDouble().coerceIn(0.0, 0.999999).pow(1.0 / neutral.paper)
        return ((neutral.exposure * q / (1.0 - q)).pow(1.0 / neutral.power) - neutral.fog).coerceIn(0.0, MAX_SCENE).toFloat()
    }

    private fun srgbToLinear(v: Double): Double = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
}
