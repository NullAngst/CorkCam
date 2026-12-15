package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.ModuleParams
import io.github.nullangst.corkcam.core.styles.decoders.COLOR_EQUAL_NODES

/**
 * Darktable's color equalizer: saturation, hue and brightness per hue node.
 * Darktable works in its own UCS and smooths the settings with a guided
 * filter; CorkCam works per pixel in OkLCh with node hues placed where those
 * colors sit in OkLCh. Direction and rough strength match, not exact values.
 */
object ColorEqualStep {

    /** OkLCh hue of each node, in degrees, in COLOR_EQUAL_NODES order. */
    private val NODE_HUES = floatArrayOf(25f, 55f, 100f, 145f, 195f, 255f, 290f, 330f)

    private val program by lazy {
        GlProgram(
            "colorequal", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform float uNodeHue[8];
uniform float uSat[8];
uniform float uHue[8];
uniform float uBright[8];
uniform float uSigma;
uniform float uGate;
uniform float uOpacity;
float angDiff(float a, float b) { float d = mod(a - b + PI, 2.0 * PI) - PI; return d; }
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 lch = toOklch(c);
    float wSum = 0.0, sat = 0.0, hue = 0.0, bright = 0.0;
    for (int i = 0; i < 8; i++) {
        float d = angDiff(lch.z, uNodeHue[i]) / uSigma;
        float w = exp(-0.5 * d * d);
        wSum += w;
        sat += w * uSat[i];
        hue += w * uHue[i];
        bright += w * uBright[i];
    }
    sat /= wSum; hue /= wSum; bright /= wSum;
    float g = smoothstep(0.0, uGate, lch.y);
    vec3 o = vec3(lch.x * mix(1.0, bright, g), lch.y * mix(1.0, sat, g), lch.z + hue * g);
    fragColor = vec4(mix(c, fromOklch(o), uOpacity), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, p: ModuleParams, opacity: Float): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        val shift = p.f("hue_shift")
        val toRad = (Math.PI / 180.0).toFloat()
        val nodeHues = FloatArray(8) { (NODE_HUES[it] + shift) * toRad }
        val sat = FloatArray(8) { p.f("sat_${COLOR_EQUAL_NODES[it]}") }
        val hue = FloatArray(8) { p.f("hue_${COLOR_EQUAL_NODES[it]}") * toRad }
        val bright = FloatArray(8) { p.f("bright_${COLOR_EQUAL_NODES[it]}") }
        // Node spacing is about 45 degrees; the hue curve setting widens or narrows each node.
        val sigma = 45f * toRad * 0.55f * p.f("smoothing_hue").coerceIn(0.05f, 2f)
        program.begin(out)
            .texture("uIn", input)
            .setArray("uNodeHue", nodeHues)
            .setArray("uSat", sat)
            .setArray("uHue", hue)
            .setArray("uBright", bright)
            .set("uSigma", sigma)
            .set("uGate", (p.f("threshold") * 0.6f).coerceAtLeast(0.01f))
            .set("uOpacity", opacity)
            .draw()
        return out
    }
}
