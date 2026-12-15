package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/**
 * Step 8 (optional): an edge-aware bilateral on luminance and a wider blur on
 * chroma, done in Oklab. Off by default in film modes since grain covers it.
 */
object NoiseReduction {

    private val program by lazy {
        GlProgram(
            "noise_reduction", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform vec2 uInSize;
uniform float uLuma;
uniform float uChroma;
uniform float uRadius;
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 center = toOklab(texelFetch(uIn, p, 0).rgb);
    float sigmaL = 0.002 + 0.03 * uLuma;
    float lSum = 0.0, lW = 0.0;
    vec2 abSum = vec2(0.0);
    float abW = 0.0;
    int r = int(uRadius);
    for (int dy = -r; dy <= r; dy++) {
        for (int dx = -r; dx <= r; dx++) {
            ivec2 q = clamp(p + ivec2(dx, dy), ivec2(0), ivec2(uInSize) - 1);
            vec3 s = toOklab(texelFetch(uIn, q, 0).rgb);
            float d2 = float(dx * dx + dy * dy);
            float ws = exp(-d2 / (2.0 * uRadius * uRadius));
            float dl = s.x - center.x;
            float wl = ws * exp(-(dl * dl) / (2.0 * sigmaL * sigmaL));
            lSum += s.x * wl; lW += wl;
            abSum += s.yz * ws; abW += ws;
        }
    }
    float L = mix(center.x, lSum / lW, clamp(uLuma, 0.0, 1.0));
    vec2 ab = mix(center.yz, abSum / abW, clamp(uChroma, 0.0, 1.0));
    fragColor = vec4(fromOklab(vec3(L, ab)), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, luma: Float, chroma: Float): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        // Radius scales with resolution so previews and exports match.
        val radius = (input.width / 1000f).coerceIn(1f, 4f)
        program.begin(out)
            .texture("uIn", input)
            .set("uLuma", luma)
            .set("uChroma", chroma)
            .set("uRadius", radius)
            .draw()
        return out
    }
}
