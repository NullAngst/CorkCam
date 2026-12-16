package io.github.nullangst.corkcam.core.pipeline

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.BodyProfile
import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.luts.Lut3d
import io.github.nullangst.corkcam.core.pipeline.steps.CameraToWorking
import io.github.nullangst.corkcam.core.pipeline.steps.Demosaic
import io.github.nullangst.corkcam.core.pipeline.steps.Exposure
import io.github.nullangst.corkcam.core.pipeline.steps.FilmColor
import io.github.nullangst.corkcam.core.pipeline.steps.GeometryWarp
import io.github.nullangst.corkcam.core.pipeline.steps.Grain
import io.github.nullangst.corkcam.core.pipeline.steps.Halation
import io.github.nullangst.corkcam.core.pipeline.steps.HighlightReconstruction
import io.github.nullangst.corkcam.core.pipeline.steps.LensEmulation
import io.github.nullangst.corkcam.core.pipeline.steps.LensShading
import io.github.nullangst.corkcam.core.pipeline.steps.Lut3dApply
import io.github.nullangst.corkcam.core.pipeline.steps.NoiseReduction
import io.github.nullangst.corkcam.core.pipeline.steps.RawDecode
import io.github.nullangst.corkcam.core.pipeline.steps.RgbLevelsStep
import io.github.nullangst.corkcam.core.pipeline.steps.Sigmoid
import io.github.nullangst.corkcam.core.pipeline.steps.VignetteStep
import io.github.nullangst.corkcam.core.storage.CropRect
import io.github.nullangst.corkcam.core.storage.Recipe
import io.github.nullangst.corkcam.core.storage.WbPreset
import io.github.nullangst.corkcam.core.styles.EffectiveLook
import io.github.nullangst.corkcam.core.styles.decoders.LutColorSpace
import io.github.nullangst.corkcam.core.styles.decoders.LutInterpolation
import kotlin.math.roundToInt

/** What to develop. [dngKey] identifies the DNG for caching (its uri). */
class DevelopInputs(
    val dng: DngImage,
    val dngKey: String,
    val recipe: Recipe,
    val look: EffectiveLook,
    val body: BodyProfile?,
    val lens: LensProfile?,
    val lut: Lut3d?,
    val lutKey: String = "",
)

/**
 * [longEdge] scales the frame down for previews; null is full resolution.
 * [region] renders only part of the frame at full resolution (the 1:1 view).
 */
class DevelopOptions(val longEdge: Int? = null, val region: CropRect? = null)

class Developed(val texture: GlTexture, val frame: Frame, val color: ColorSolution) {
    fun release() = texture.release()
}

/**
 * The one place that owns the order of develop steps. Each step does one
 * thing and never calls another. Runs on [GlContext.dispatcher].
 *
 * The steps up to the working-space conversion depend only on the DNG, white
 * balance and highlight recovery, so their result is cached between edits.
 */
object PipelineOrder {

    private var baseKey: String? = null
    private var base: GlTexture? = null
    private var baseColor: ColorSolution? = null
    private var baseWindow: RawWindow? = null
    private var lutKey: String? = null
    private var lutTex: GlTexture3d? = null

    fun develop(inp: DevelopInputs, opt: DevelopOptions): Developed {
        GlContext.ensure()
        val r = inp.recipe
        val dng = inp.dng
        val mode = r.mode

        val frame = FrameGeometry.compute(
            dng.width, dng.height, dng.orientation, dng.defaultCrop,
            r.capture.dngEquivalentFocalMm.toDouble(),
            if (mode.lens) inp.lens else null,
            if (mode.body) inp.body else null,
            r.crop,
        )

        // Output size and the part of the frame being rendered.
        val region = opt.region
        val frameArr = if (region != null) floatArrayOf(region.left, region.top, region.width, region.height) else floatArrayOf(0f, 0f, 1f, 1f)
        val (outW, outH) = when {
            region != null -> (frame.fullWidth * region.width).roundToInt().coerceAtLeast(1) to
                (frame.fullHeight * region.height).roundToInt().coerceAtLeast(1)
            opt.longEdge != null && maxOf(frame.fullWidth, frame.fullHeight) > opt.longEdge -> {
                val s = opt.longEdge.toFloat() / maxOf(frame.fullWidth, frame.fullHeight)
                (frame.fullWidth * s).roundToInt().coerceAtLeast(1) to (frame.fullHeight * s).roundToInt().coerceAtLeast(1)
            }
            else -> frame.fullWidth to frame.fullHeight
        }
        val maxTex = GlContext.maxTextureSize
        require(outW <= maxTex && outH <= maxTex) { "frame ${outW}x$outH exceeds this GPU's ${maxTex}px texture limit" }

        val crop = if (region != null) {
            val c = frame.crop
            val w = c[2] - c[0]
            val h = c[3] - c[1]
            floatArrayOf(c[0] + region.left * w, c[1] + region.top * h, c[0] + region.right * w, c[1] + region.bottom * h)
        } else frame.crop

        // Half-size demosaic is enough when the output is under half the sensor.
        val halfSize = region == null && maxOf(outW, outH) * 2 <= maxOf(dng.width, dng.height)
        val whiteXy = when (r.wbPreset) {
            WbPreset.AS_SHOT -> ColorScience.asShotXy(dng)
            WbPreset.CUSTOM -> ColorScience.tempTintToXy(r.wbKelvin.toDouble(), r.wbTint.toDouble())
            else -> ColorScience.tempTintToXy(r.wbPreset.kelvin!!.toDouble(), r.wbPreset.tint.toDouble())
        }
        // Only the sensor area this frame can reach goes through the raw steps. Worked out
        // without the user's crop so crop edits keep the cached base.
        val lensFrame = FrameGeometry.compute(
            dng.width, dng.height, dng.orientation, dng.defaultCrop,
            r.capture.dngEquivalentFocalMm.toDouble(),
            if (mode.lens) inp.lens else null,
            if (mode.body) inp.body else null,
            CropRect(),
        )
        val window = RawWindow.forFrame(dng.width, dng.height, dng.orientation, lensFrame.crop)
        val key = "${inp.dngKey}|${whiteXy[0]}|${whiteXy[1]}|${r.highlightRecovery}|$halfSize|${window.key}"
        if (key != baseKey || base == null) {
            base?.release()
            base = null
            val color = ColorScience.solve(dng, whiteXy)
            var raw = RawDecode.upload(dng, window)
            if (dng.gainMaps.isNotEmpty()) raw = swap(raw, LensShading.run(raw, dng.gainMaps, window))
            var t = Demosaic.run(raw, dng.cfa, color.wb, halfSize)
            raw.release()
            val clip = FloatArray(3) { color.wb[it] * Constants.HIGHLIGHT_CLIP }
            t = swap(t, HighlightReconstruction.run(t, clip, r.highlightRecovery))
            t = swap(t, CameraToWorking.run(t, color.cameraToRec2020))
            base = t
            baseColor = color
            baseWindow = window
            baseKey = key
        }

        val look = inp.look
        val lens = if (mode.lens) inp.lens else null
        val f = r.simulatedAperture.toDouble()
        var t = GeometryWarp.run(
            base!!,
            GeometryWarp.Params(
                crop = crop,
                orientation = dng.orientation,
                rotationRad = Math.toRadians(r.rotationDeg.toDouble()).toFloat(),
                warp = if (r.lensCorrection) dng.warp else null,
                lensDistortion = lens?.distortion?.toFloat() ?: 0f,
                lateralRed = lens?.lateralColorRed?.toFloat() ?: 1f,
                lateralBlue = lens?.lateralColorBlue?.toFloat() ?: 1f,
                window = baseWindow,
            ),
            outW, outH,
        )
        t = swap(t, Exposure.run(t, look.exposureEv, look.exposureBlack))
        if (r.noiseLuma > 0f || r.noiseChroma > 0f) t = swap(t, NoiseReduction.run(t, r.noiseLuma, r.noiseChroma))
        if (lens != null) {
            val p = LensEmulation.Params(lens.vignettingAt(f).toFloat(), lens.softnessAt(f).toFloat(), lens.flare.toFloat())
            t = swap(t, LensEmulation.run(t, p, frameArr, frame.fullWidth, frame.fullHeight))
        }
        for (m in look.colorModules) t = swap(t, FilmColor.run(t, m))
        if (!RgbLevelsStep.isIdentity(look.levels)) t = swap(t, RgbLevelsStep.run(t, look.levels))
        if (look.halationStrength > 0f) {
            t = swap(t, Halation.run(t, look.halationStrength, look.halationRadius, minOf(frame.fullWidth, frame.fullHeight)))
        }
        t = swap(t, Sigmoid.run(t, look.sigmoid))
        val lut = inp.lut
        val choice = look.lut
        if (lut != null && choice != null) {
            if (lutKey != inp.lutKey || lutTex == null) {
                lutTex?.release()
                lutTex = GlTexture3d.fromLut(lut)
                lutKey = inp.lutKey
            }
            t = swap(t, Lut3dApply.run(t, lut, lutTex!!, LutColorSpace.of(choice.colorSpace), LutInterpolation.of(choice.interpolation), choice.strength))
        }
        look.vignette?.let { v -> t = swap(t, VignetteStep.run(t, v.params, v.opacity, frameArr, frame.fullWidth, frame.fullHeight)) }
        look.grain?.let { g ->
            val seed = ((r.capture.timestamp % 997L) + 1L).toFloat()
            t = swap(t, Grain.run(t, g, frameArr, frame.fullWidth, frame.fullHeight, seed))
        }
        return Developed(t, frame, baseColor!!)
    }

    /** Drops the cached base, e.g. when leaving edit mode, to free GPU memory. */
    fun clearCache() {
        base?.release()
        base = null
        baseKey = null
        lutTex?.release()
        lutTex = null
        lutKey = null
    }

    private fun swap(old: GlTexture, new: GlTexture): GlTexture {
        if (old !== base) old.release()
        return new
    }
}
