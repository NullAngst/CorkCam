package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/**
 * Step 4: rebuild clipped channels from the color of nearby unclipped pixels,
 * in the spirit of Darktable's inpaint opposed: clipped skies go to a soft
 * white instead of magenta. Pixels with every channel clipped become neutral.
 */
object HighlightReconstruction {

    private val program by lazy {
        GlProgram(
            "highlights", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform vec2 uInSize;
uniform vec3 uClip;
uniform float uStrength;
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 c = texelFetch(uIn, p, 0).rgb;
    vec3 clipped = vec3(greaterThanEqual(c, uClip));
    if (dot(clipped, vec3(1.0)) < 0.5 || uStrength <= 0.0) { fragColor = vec4(c, 1.0); return; }

    vec3 ratioSum = vec3(0.0);
    float n = 0.0;
    for (int dy = -6; dy <= 6; dy += 2) {
        for (int dx = -6; dx <= 6; dx += 2) {
            ivec2 q = clamp(p + ivec2(dx, dy), ivec2(0), ivec2(uInSize) - 1);
            vec3 s = texelFetch(uIn, q, 0).rgb;
            float m = (s.r + s.g + s.b) / 3.0;
            if (all(lessThan(s, uClip * 0.95)) && m > 0.02) { ratioSum += s / m; n += 1.0; }
        }
    }
    vec3 ratio = n > 0.0 ? ratioSum / n : vec3(1.0);

    float level = 0.0;
    float k = 0.0;
    for (int i = 0; i < 3; i++) {
        if (clipped[i] < 0.5) { level += c[i] / max(ratio[i], 1e-4); k += 1.0; }
    }
    vec3 rec;
    if (k > 0.0) {
        rec = max(ratio * (level / k), c);
    } else {
        float m = max(c.r, max(c.g, c.b));
        rec = vec3(m);
    }
    fragColor = vec4(mix(c, rec, clipped * uStrength), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, clip: FloatArray, strength: Float): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .set("uClip", clip[0], clip[1], clip[2])
            .set("uStrength", strength)
            .draw()
        return out
    }
}
