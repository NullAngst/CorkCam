package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/**
 * Step 3: white balance and demosaic. Full size uses the Malvar-He-Cutler
 * gradient-corrected kernels; half size (previews) bins each 2x2 site into
 * one pixel, which is cleaner and four times cheaper when the preview is
 * smaller than half the sensor anyway.
 */
object Demosaic {

    private const val COMMON = """
uniform sampler2D uRaw;
uniform vec2 uRawSize;
uniform ivec4 uCfa;
uniform vec3 uWb;
int colorAt(ivec2 p) { return uCfa[(p.y & 1) * 2 + (p.x & 1)]; }
float px(ivec2 p) {
    p = clamp(p, ivec2(0), ivec2(uRawSize) - 1);
    return texelFetch(uRaw, p, 0).r * uWb[colorAt(p)];
}
"""

    private val full by lazy {
        GlProgram(
            "demosaic_mhc", GlslCommon.HEADER + COMMON + """
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    int c = colorAt(p);
    float C = px(p);
    float N = px(p + ivec2(0, -1)), S = px(p + ivec2(0, 1)), E = px(p + ivec2(1, 0)), W = px(p + ivec2(-1, 0));
    float N2 = px(p + ivec2(0, -2)), S2 = px(p + ivec2(0, 2)), E2 = px(p + ivec2(2, 0)), W2 = px(p + ivec2(-2, 0));
    float D = px(p + ivec2(1, 1)) + px(p + ivec2(-1, 1)) + px(p + ivec2(1, -1)) + px(p + ivec2(-1, -1));
    vec3 rgb;
    if (c == 1) {
        float horiz = (5.0 * C + 4.0 * (E + W) - D - (E2 + W2) + 0.5 * (N2 + S2)) / 8.0;
        float vert = (5.0 * C + 4.0 * (N + S) - D - (N2 + S2) + 0.5 * (E2 + W2)) / 8.0;
        if (colorAt(p + ivec2(1, 0)) == 0) rgb = vec3(horiz, C, vert); else rgb = vec3(vert, C, horiz);
    } else {
        float g = (4.0 * C + 2.0 * (N + S + E + W) - (N2 + S2 + E2 + W2)) / 8.0;
        float o = (6.0 * C + 2.0 * D - 1.5 * (N2 + S2 + E2 + W2)) / 8.0;
        rgb = c == 0 ? vec3(C, g, o) : vec3(o, g, C);
    }
    fragColor = vec4(max(rgb, vec3(0.0)), 1.0);
}
"""
        )
    }

    private val half by lazy {
        GlProgram(
            "demosaic_half", GlslCommon.HEADER + COMMON + """
void main() {
    ivec2 base = ivec2(gl_FragCoord.xy) * 2;
    vec3 sum = vec3(0.0);
    vec3 n = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        ivec2 q = base + ivec2(i & 1, i >> 1);
        int c = colorAt(q);
        sum[c] += px(q);
        n[c] += 1.0;
    }
    fragColor = vec4(sum / max(n, vec3(1.0)), 1.0);
}
"""
        )
    }

    fun run(raw: GlTexture, cfa: IntArray, wb: FloatArray, halfSize: Boolean): GlTexture {
        val w = if (halfSize) raw.width / 2 else raw.width
        val h = if (halfSize) raw.height / 2 else raw.height
        val out = GlTexture.rgba16f(w, h)
        (if (halfSize) half else full).begin(out)
            .texture("uRaw", raw)
            .seti4("uCfa", cfa)
            .set("uWb", wb[0], wb[1], wb[2])
            .draw()
        return out
    }
}
