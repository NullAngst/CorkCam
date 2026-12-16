package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/**
 * Step 9: the emulated lens's light: vignetting and corner softness driven by
 * the simulated f-stop, and veiling flare scaled by the scene's brightness.
 * Distortion and color fringing happen in the geometry step.
 */
object LensEmulation {

    class Params(val vignetteStops: Float, val softness: Float, val flare: Float)

    private val program by lazy {
        GlProgram(
            "lens_emulation", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform vec2 uInSize;
uniform vec4 uFrame;
uniform vec2 uFullSize;
uniform float uVignette;
uniform float uSoft;
uniform float uFlare;
uniform float uMaxLod;
void main() {
    vec2 f = uFrame.xy + vUv * uFrame.zw;
    vec2 aspect = vec2(uFullSize.x / uFullSize.y, 1.0);
    float r = length((f - 0.5) * aspect) / length(0.5 * aspect);

    vec3 c = texture(uIn, vUv).rgb;
    // The blur grows smoothly from zero at the center. A threshold here (blur
    // on above some radius) leaves a visible ring where it switches on.
    float radiusPx = uSoft * r * r * r * 0.004 * min(uOutSize.x, uOutSize.y) / min(uFrame.z, uFrame.w);
    if (uSoft > 0.0) {
        vec3 acc = c;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * PI / 4.0;
            acc += texture(uIn, vUv + vec2(cos(a), sin(a)) * radiusPx / uInSize).rgb;
        }
        c = acc / 9.0;
    }
    c *= exp2(-uVignette * pow(r, 2.5));

    vec3 mean = textureLod(uIn, vec2(0.5), uMaxLod).rgb;
    c += uFlare * 0.08 * luma(mean) * vec3(1.0, 0.98, 0.94);
    fragColor = vec4(c, 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, p: Params, frame: FloatArray, fullW: Int, fullH: Int): GlTexture {
        input.generateMipmaps()
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .set("uFrame", frame[0], frame[1], frame[2], frame[3])
            .set("uFullSize", fullW.toFloat(), fullH.toFloat())
            .set("uVignette", p.vignetteStops)
            .set("uSoft", p.softness)
            .set("uFlare", p.flare)
            .set("uMaxLod", (input.mipLevels - 1).toFloat())
            .draw()
        return out
    }
}
