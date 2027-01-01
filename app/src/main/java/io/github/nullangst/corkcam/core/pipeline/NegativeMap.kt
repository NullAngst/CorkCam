package io.github.nullangst.corkcam.core.pipeline

import kotlin.math.hypot

/**
 * Where the picture being rendered sits on the whole negative, before the
 * user's crop. The lens's falloff, distortion and softness belong to the
 * negative and stay put on it, and grain and glow have a size on the film, so
 * cropping into a frame enlarges them like a darkroom print would.
 */
class NegativeMap(
    /** The rendered area in normalized upright source coordinates: left, top, right, bottom. */
    val crop: FloatArray,
    val rotationRad: Float,
    /** Size of the whole upright source, in source pixels. */
    val sourceWidth: Int,
    val sourceHeight: Int,
    /** The uncropped frame. */
    negative: Frame,
    /** Width of the rendered picture, in output pixels. */
    outWidth: Int,
) {
    /** Short side of the negative in source pixels. */
    val shortSide: Int = minOf(negative.fullWidth, negative.fullHeight)
    /** Distance from the center of the negative to its corner, in source pixels. */
    val corner: Float = hypot(negative.fullWidth.toDouble(), negative.fullHeight.toDouble()).toFloat() / 2
    /** Output pixels per source pixel. */
    val scale: Float = outWidth / ((crop[2] - crop[0]) * sourceWidth)
    /** Short side of the negative in output pixels. */
    val shortSideOut: Float get() = shortSide * scale
    /** [corner] as a share of half the source's diagonal, for the geometry step. */
    val cornerShare: Float get() = corner / (hypot(sourceWidth.toDouble(), sourceHeight.toDouble()).toFloat() / 2)

    fun bind(p: GlProgram): GlProgram = p
        .set("uCrop", crop[0], crop[1], crop[2], crop[3])
        .set("uRot", rotationRad)
        .set("uUpSize", sourceWidth.toFloat(), sourceHeight.toFloat())
        .set("uCorner", corner)

    companion object {
        /** `negativeRadius(vUv)`: 0 at the lens's axis, 1 at the negative's corner. */
        const val GLSL = """
uniform vec4 uCrop;
uniform float uRot;
uniform vec2 uUpSize;
uniform float uCorner;
float negativeRadius(vec2 uv) {
    vec2 center = (uCrop.xy + uCrop.zw) * 0.5;
    vec2 d = (mix(uCrop.xy, uCrop.zw, uv) - center) * uUpSize;
    float cs = cos(uRot), sn = sin(uRot);
    d = vec2(cs * d.x - sn * d.y, sn * d.x + cs * d.y);
    return length((center - 0.5) * uUpSize + d) / uCorner;
}
"""
    }
}
