package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.emulation.GrainSettings
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.pipeline.NegativeMap

/**
 * Step 16: film grain, after Darktable's grain module: layered simplex noise
 * added to lightness (CIE L*), strongest in the midtones by the midtones bias.
 * The grain's size is fixed relative to the whole negative, so the preview,
 * the 1:1 view and the export show the same grain, and cropping in enlarges
 * it like a print would. In small previews
 * where a grain is under a pixel, its amplitude is reduced the way averaging would.
 */
object Grain {

    private val program by lazy {
        GlProgram(
            "grain", GlslCommon.HEADER + GlslCommon.COLOR + GlslCommon.NOISE + """
uniform sampler2D uIn;
uniform vec4 uFrame;
uniform vec2 uFullSize;
uniform float uGrainPx;
uniform float uStrength;
uniform float uBias;
uniform float uAtten;
uniform float uSeed;
float fLab(float t) { return t > 0.008856 ? pow(t, 1.0 / 3.0) : 7.787 * t + 16.0 / 116.0; }
float fLabInv(float t) { return t > 0.206893 ? t * t * t : (t - 16.0 / 116.0) / 7.787; }
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec2 full = (uFrame.xy + vUv * uFrame.zw) * uFullSize / uGrainPx;
    float n = snoise(vec3(full, uSeed)) * 0.6
            + snoise(vec3(full * 2.03, uSeed + 7.1)) * 0.3
            + snoise(vec3(full * 4.11, uSeed + 13.7)) * 0.1;
    float y = max(luma(c), 0.0);
    float L = 116.0 * fLab(y) - 16.0;
    float mid = 1.0 - pow(abs(L / 50.0 - 1.0), 2.0);
    float weight = mix(1.0, max(mid, 0.0), uBias);
    float L2 = clamp(L + n * uStrength * weight * uAtten, 0.0, 100.0);
    float y2 = fLabInv((L2 + 16.0) / 116.0);
    vec3 o = y > 1e-5 ? c * (y2 / y) : vec3(y2);
    fragColor = vec4(o, 1.0);
}
"""
        )
    }

    /** Darktable coarseness 1000 is about 1.4 px grains on a 3000 px short side. */
    fun grainPixels(g: GrainSettings, negativeShortSide: Int): Float =
        (g.coarseness / 1000f) * 1.4f * (negativeShortSide / 3000f).coerceAtLeast(0.25f)

    fun run(input: GlTexture, g: GrainSettings, frame: FloatArray, fullW: Int, fullH: Int, map: NegativeMap, seed: Float): GlTexture {
        val grainPx = grainPixels(g, map.shortSide)
        val grainOut = grainPx * map.scale
        val atten = grainOut.coerceIn(0.35f, 1f)
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .set("uFrame", frame[0], frame[1], frame[2], frame[3])
            .set("uFullSize", fullW.toFloat(), fullH.toFloat())
            .set("uGrainPx", grainPx)
            // Strength in percent; 25% (Darktable's default) gives about +-5.5 L* at peak.
            .set("uStrength", g.strength * 0.22f)
            .set("uBias", (g.midtonesBias / 100f).coerceIn(0f, 1f))
            .set("uAtten", atten)
            .set("uSeed", seed)
            .draw()
        return out
    }
}
