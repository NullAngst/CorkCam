package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.ModuleParams
import kotlin.math.ln

/**
 * Darktable's rgb levels: black, grey and white points. The grey point sets a
 * gamma that maps it to the middle. Linked mode uses channel 0 for all three,
 * and with color preservation works on luminance.
 */
object RgbLevelsStep {

    private val program by lazy {
        GlProgram(
            "rgblevels", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform vec3 uBlack;
uniform vec3 uWhite;
uniform vec3 uGamma;
uniform int uPreserve;
vec3 levels(vec3 x) {
    vec3 t = max((x - uBlack) / max(uWhite - uBlack, vec3(1e-4)), vec3(0.0));
    return pow(t, uGamma);
}
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 o;
    if (uPreserve != 0) {
        float y = luma(c);
        o = c * (levels(vec3(y)).x / max(y, 1e-6));
    } else {
        o = levels(c);
    }
    fragColor = vec4(o, 1.0);
}
"""
        )
    }

    fun isIdentity(p: ModuleParams): Boolean =
        (0 until 3).all { c ->
            val ch = if (p.i("autoscale") == 1) c else 0
            p.f("levels_${ch}_0") == 0f && p.f("levels_${ch}_1") == 0.5f && p.f("levels_${ch}_2") == 1f
        }

    fun run(input: GlTexture, p: ModuleParams): GlTexture {
        val independent = p.i("autoscale") == 1
        val black = FloatArray(3)
        val white = FloatArray(3)
        val gamma = FloatArray(3)
        for (c in 0 until 3) {
            val ch = if (independent) c else 0
            val b = p.f("levels_${ch}_0")
            val g = p.f("levels_${ch}_1")
            val w = p.f("levels_${ch}_2").coerceAtLeast(b + 1e-3f)
            val mid = ((g - b) / (w - b)).coerceIn(1e-3f, 0.999f)
            black[c] = b
            white[c] = w
            gamma[c] = (ln(0.5) / ln(mid.toDouble())).toFloat()
        }
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .set("uBlack", black[0], black[1], black[2])
            .set("uWhite", white[0], white[1], white[2])
            .set("uGamma", gamma[0], gamma[1], gamma[2])
            .seti("uPreserve", if (!independent && p.i("preserve_colors") != 0) 1 else 0)
            .draw()
        return out
    }
}
