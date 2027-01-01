package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.pipeline.NegativeMap
import io.github.nullangst.corkcam.core.pipeline.WideBlur
import kotlin.math.max

/**
 * Step 10: halation, the red-orange glow film gets around bright highlights
 * when light bounces off the base. It is light reaching the film a second
 * time, so it is added to the scene's light before the film's color: a black
 * and white stock turns it grey like everything else. A thresholded copy is
 * blurred twice, for the bright rim and its faint tail, and added back tinted.
 */
object Halation {

    private val extract by lazy {
        GlProgram(
            "halation_extract", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    float y = luma(c);
    float k = smoothstep(0.8, 3.0, y);
    fragColor = vec4(c * k, 1.0);
}
"""
        )
    }

    private val composite by lazy {
        GlProgram(
            "halation_composite", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform sampler2D uRim;
uniform sampler2D uTail;
uniform float uStrength;
void main() {
    vec3 c = texture(uIn, vUv).rgb;
    vec3 g = mix(texture(uRim, vUv).rgb, texture(uTail, vUv).rgb, 0.35);
    vec3 tint = vec3(1.0, 0.32, 0.10);
    fragColor = vec4(c + uStrength * luma(g) * tint, 1.0);
}
"""
        )
    }

    /** [radiusPct] is the glow radius as a percent of the negative's short side. */
    fun run(input: GlTexture, strength: Float, radiusPct: Float, map: NegativeMap): GlTexture {
        val bright = GlTexture.rgba16f(input.width, input.height)
        extract.begin(bright).texture("uIn", input).draw()
        bright.generateMipmaps()
        val radius = max(1f, map.shortSideOut * radiusPct / 100f)
        val rim = WideBlur.run(bright, radius * RIM_SIGMA)
        val tail = WideBlur.run(bright, radius * TAIL_SIGMA)
        bright.release()
        val out = GlTexture.rgba16f(input.width, input.height)
        composite.begin(out)
            .texture("uIn", input)
            .texture("uRim", rim)
            .texture("uTail", tail)
            .set("uStrength", strength)
            .draw()
        rim.release()
        tail.release()
        return out
    }

    private const val RIM_SIGMA = 0.4f
    private const val TAIL_SIGMA = 1.1f
}
