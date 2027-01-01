package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.emulation.LensProfile
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.pipeline.NegativeMap
import io.github.nullangst.corkcam.core.pipeline.WideBlur

/**
 * Step 9: the emulated lens's light: vignetting, corner softness and
 * wide-open glow driven by the simulated f-stop, the color of its glass, and
 * veiling flare scaled by the scene's brightness. Distortion and color
 * fringing happen in the geometry step.
 */
object LensEmulation {

    class Params(val vignetteStops: Float, val softness: Float, val glow: Float, val flare: Float, val tint: List<Float>) {
        companion object {
            fun of(lens: LensProfile, fStop: Double) = Params(
                lens.vignettingAt(fStop).toFloat(), lens.softnessAt(fStop).toFloat(), lens.glowAt(fStop).toFloat(),
                lens.flare.toFloat(), lens.tint.map { it.toFloat() },
            )
        }
    }

    /** Width of the glow as a share of the negative's short side. */
    private const val GLOW_SIGMA = 0.005f

    private val program by lazy {
        GlProgram(
            "lens_emulation", GlslCommon.HEADER + GlslCommon.COLOR + NegativeMap.GLSL + """
uniform sampler2D uIn;
uniform vec2 uInSize;
uniform float uShortOut;   // the negative's short side in output pixels
uniform float uVignette;
uniform float uSoft;
uniform float uGlow;
uniform sampler2D uHalo;
uniform float uFlare;
uniform sampler2D uScene;    // the whole negative, before exposure
uniform float uSceneLod;
uniform float uSceneGain;
uniform vec3 uTint;
void main() {
    float r = negativeRadius(vUv);

    vec3 c = texture(uIn, vUv).rgb;
    // The blur grows smoothly from zero at the center. A threshold here (blur
    // on above some radius) leaves a visible ring where it switches on.
    float radiusPx = uSoft * r * r * r * 0.004 * uShortOut;
    if (uSoft > 0.0) {
        vec3 acc = c;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * PI / 4.0;
            acc += texture(uIn, vUv + vec2(cos(a), sin(a)) * radiusPx / uInSize).rgb;
        }
        c = acc / 9.0;
    }
    // Spherical aberration: some of the light lands in a wide, soft disc around a sharp core.
    if (uGlow > 0.0) c = mix(c, texture(uHalo, vUv).rgb, uGlow * 0.3);
    c *= exp2(-uVignette * pow(r, 2.5)) * uTint;

    // Flare is light from the whole scene, so a crop or the 1:1 view gets the same amount.
    vec3 mean = textureLod(uScene, vec2(0.5), uSceneLod).rgb * uSceneGain;
    c += uFlare * 0.08 * luma(mean) * vec3(1.0, 0.98, 0.94);
    fragColor = vec4(c, 1.0);
}
"""
        )
    }

    /** [scene] is the whole frame with its mipmaps built, and [sceneGain] the exposure [input] has had since. */
    fun run(input: GlTexture, p: Params, map: NegativeMap, scene: GlTexture, sceneGain: Float): GlTexture {
        input.generateMipmaps()
        val halo = if (p.glow > 0f) WideBlur.run(input, map.shortSideOut * GLOW_SIGMA) else null
        val out = GlTexture.rgba16f(input.width, input.height)
        map.bind(program.begin(out))
            .texture("uIn", input)
            .texture("uHalo", halo ?: input)
            .set("uShortOut", map.shortSideOut)
            .set("uVignette", p.vignetteStops)
            .set("uSoft", p.softness)
            .set("uGlow", p.glow)
            .set("uFlare", p.flare)
            .set("uTint", p.tint[0], p.tint[1], p.tint[2])
            .texture("uScene", scene)
            .set("uSceneLod", (scene.mipLevels - 1).toFloat())
            .set("uSceneGain", sceneGain)
            .draw()
        halo?.release()
        return out
    }
}
