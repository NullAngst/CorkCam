package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import kotlin.math.ln
import kotlin.math.max

/**
 * Step 12: halation, the red-orange glow film gets around bright highlights
 * when light bounces off the base. Runs on linear light before tone mapping,
 * so the glow scales with real highlight brightness. A thresholded copy is
 * blurred through its mip chain and added back, tinted.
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
uniform sampler2D uBright;
uniform float uLod;
uniform float uStrength;
void main() {
    vec3 c = texture(uIn, vUv).rgb;
    vec3 g = vec3(0.0);
    float wSum = 0.0;
    for (int i = -2; i <= 2; i++) {
        float lod = max(uLod + float(i), 0.0);
        float w = exp(-0.5 * float(i * i));
        g += textureLod(uBright, vUv, lod).rgb * w;
        wSum += w;
    }
    g /= wSum;
    vec3 tint = vec3(1.0, 0.32, 0.10);
    fragColor = vec4(c + uStrength * luma(g) * tint, 1.0);
}
"""
        )
    }

    /**
     * [radiusPct] is the glow radius as a percent of the frame's short side;
     * [scaleToFull] is output pixels per full-resolution pixel, so previews match exports.
     */
    fun run(input: GlTexture, strength: Float, radiusPct: Float, fullShortSide: Int): GlTexture {
        val bright = GlTexture.rgba16f(input.width, input.height)
        extract.begin(bright).texture("uIn", input).draw()
        bright.generateMipmaps()
        val outShort = minOf(input.width, input.height).toFloat()
        val fullRadiusPx = fullShortSide * radiusPct / 100f
        val outRadiusPx = max(1f, fullRadiusPx * outShort / fullShortSide)
        val lod = (ln(outRadiusPx.toDouble()) / ln(2.0)).toFloat()
        val out = GlTexture.rgba16f(input.width, input.height)
        composite.begin(out)
            .texture("uIn", input)
            .texture("uBright", bright)
            .set("uLod", lod)
            .set("uStrength", strength)
            .draw()
        bright.release()
        return out
    }
}
