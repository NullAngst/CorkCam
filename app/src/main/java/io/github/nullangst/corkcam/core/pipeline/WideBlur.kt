package io.github.nullangst.corkcam.core.pipeline

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln

/**
 * A wide Gaussian blur that costs the same at any size: the picture is shrunk
 * until the blur is a few pixels across, blurred there across and then down,
 * and read back with linear filtering. Reading the mip chain directly instead
 * is cheaper still, but draws square halos around small bright lights.
 */
object WideBlur {

    /** The blur is done at the size where its sigma is between this and twice this, in pixels. */
    private const val WORKING_SIGMA = 2.5f

    private val shrink by lazy {
        GlProgram(
            "blur_shrink", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform float uLod;
void main() { fragColor = vec4(textureLod(uIn, vUv, uLod).rgb, 1.0); }
"""
        )
    }

    private val pass by lazy {
        GlProgram(
            "blur_pass", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform vec2 uStep;
uniform float uSigma;
uniform int uRadius;
void main() {
    vec3 acc = vec3(0.0);
    float wSum = 0.0;
    for (int i = -uRadius; i <= uRadius; i++) {
        float w = exp(-0.5 * float(i * i) / (uSigma * uSigma));
        acc += textureLod(uIn, vUv + uStep * float(i), 0.0).rgb * w;
        wSum += w;
    }
    fragColor = vec4(acc / wSum, 1.0);
}
"""
        )
    }

    /** [input] needs its mipmaps built. [sigmaPx] is in its pixels. The result is smaller, to be read with `texture()`. */
    fun run(input: GlTexture, sigmaPx: Float): GlTexture {
        val lod = floor(ln((sigmaPx / WORKING_SIGMA).toDouble()) / ln(2.0)).toInt().coerceIn(0, input.mipLevels - 1)
        val w = (input.width shr lod).coerceAtLeast(1)
        val h = (input.height shr lod).coerceAtLeast(1)
        val sigma = (sigmaPx * w / input.width).coerceAtLeast(0.3f)
        val radius = ceil(sigma * 3f).toInt()
        val small = GlTexture.rgba16f(w, h)
        shrink.begin(small).texture("uIn", input).set("uLod", lod.toFloat()).draw()
        val across = GlTexture.rgba16f(w, h)
        pass.begin(across).texture("uIn", small).set("uStep", 1f / w, 0f).set("uSigma", sigma).seti("uRadius", radius).draw()
        pass.begin(small).texture("uIn", across).set("uStep", 0f, 1f / h).set("uSigma", sigma).seti("uRadius", radius).draw()
        across.release()
        return small
    }
}
