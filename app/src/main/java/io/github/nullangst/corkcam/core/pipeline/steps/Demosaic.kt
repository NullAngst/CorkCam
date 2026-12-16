package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/**
 * Step 3: white balance and demosaic. Full size uses RCD (Ratio Corrected
 * Demosaicing, Luis Sanz Rodriguez), Darktable's default for Bayer sensors,
 * in four passes following Darktable's rcd_demosaic:
 *
 *  1. high-pass filters along the vertical, horizontal and both diagonals
 *  2. green at red and blue sites, from ratio-corrected cardinal estimates
 *     weighted by local gradients and the vertical/horizontal discrimination
 *  3. red at blue and blue at red, along the diagonals
 *  4. red and blue at green sites
 *
 * Half size (previews) bins each 2x2 site into one pixel, which is cleaner
 * and much cheaper when the preview is smaller than half the sensor anyway.
 */
object Demosaic {

    private const val COMMON = """
uniform ivec4 uCfa;
int colorAt(ivec2 p) { return uCfa[(p.y & 1) * 2 + (p.x & 1)]; }
const float EPS = 1e-5;
const float EPSSQ = 1e-10;
float sq(float v) { return v * v; }
"""

    /** Raw samples with white balance, read from uRaw. */
    private const val RAW = """
uniform sampler2D uRaw;
uniform vec3 uWb;
float cfa(ivec2 p) {
    p = clamp(p, ivec2(0), textureSize(uRaw, 0) - 1);
    return max(texelFetch(uRaw, p, 0).r * uWb[colorAt(p)], 0.0);
}
"""

    /** The high-pass texture from pass 1 and the discriminations built from it. */
    private const val HPF = """
uniform sampler2D uHpf;
vec4 hpf(ivec2 p) { return texelFetch(uHpf, clamp(p, ivec2(0), textureSize(uHpf, 0) - 1), 0); }
// Share of vertical high-frequency energy: near 1 means interpolate horizontally.
float vhDir(ivec2 p) {
    float v = max(EPSSQ, sq(hpf(p + ivec2(0, -1)).r) + sq(hpf(p).r) + sq(hpf(p + ivec2(0, 1)).r));
    float h = max(EPSSQ, sq(hpf(p + ivec2(-1, 0)).g) + sq(hpf(p).g) + sq(hpf(p + ivec2(1, 0)).g));
    return v / (v + h);
}
float pqDir(ivec2 p) {
    float a = max(EPSSQ, sq(hpf(p + ivec2(-1, -1)).b) + sq(hpf(p).b) + sq(hpf(p + ivec2(1, 1)).b));
    float b = max(EPSSQ, sq(hpf(p + ivec2(1, -1)).a) + sq(hpf(p).a) + sq(hpf(p + ivec2(-1, 1)).a));
    return a / (a + b);
}
// The center value unless the diagonal neighbours agree more strongly on a direction.
float refined(float center, float hood) { return abs(0.5 - center) < abs(0.5 - hood) ? hood : center; }
float vhDisc(ivec2 p) {
    float hood = 0.25 * (vhDir(p + ivec2(-1, -1)) + vhDir(p + ivec2(1, -1)) + vhDir(p + ivec2(-1, 1)) + vhDir(p + ivec2(1, 1)));
    return refined(vhDir(p), hood);
}
float pqDisc(ivec2 p) {
    float hood = 0.25 * (pqDir(p + ivec2(-1, -1)) + pqDir(p + ivec2(1, -1)) + pqDir(p + ivec2(-1, 1)) + pqDir(p + ivec2(1, 1)));
    return refined(pqDir(p), hood);
}
"""

    private val hpfPass by lazy {
        GlProgram(
            "rcd_hpf", GlslCommon.HEADER + COMMON + RAW + """
float line(ivec2 p, ivec2 d) {
    return (cfa(p - 3 * d) - cfa(p - d) - cfa(p + d) + cfa(p + 3 * d)) - 3.0 * (cfa(p - 2 * d) + cfa(p + 2 * d)) + 6.0 * cfa(p);
}
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    fragColor = vec4(line(p, ivec2(0, 1)), line(p, ivec2(1, 0)), line(p, ivec2(1, 1)), line(p, ivec2(-1, 1)));
}
"""
        )
    }

    private val greenPass by lazy {
        GlProgram(
            "rcd_green", GlslCommon.HEADER + COMMON + RAW + HPF + """
float lpf(ivec2 p) {
    return 0.25 * cfa(p)
        + 0.125 * (cfa(p + ivec2(0, -1)) + cfa(p + ivec2(0, 1)) + cfa(p + ivec2(-1, 0)) + cfa(p + ivec2(1, 0)))
        + 0.0625 * (cfa(p + ivec2(-1, -1)) + cfa(p + ivec2(1, -1)) + cfa(p + ivec2(-1, 1)) + cfa(p + ivec2(1, 1)));
}
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    float c0 = cfa(p);
    if (colorAt(p) == 1) { fragColor = vec4(c0, c0, 0.0, 1.0); return; }
    ivec2 X = ivec2(1, 0), Y = ivec2(0, 1);
    float nGrad = EPS + abs(cfa(p - Y) - cfa(p + Y)) + abs(c0 - cfa(p - 2 * Y)) + abs(cfa(p - Y) - cfa(p - 3 * Y)) + abs(cfa(p - 2 * Y) - cfa(p - 4 * Y));
    float sGrad = EPS + abs(cfa(p - Y) - cfa(p + Y)) + abs(c0 - cfa(p + 2 * Y)) + abs(cfa(p + Y) - cfa(p + 3 * Y)) + abs(cfa(p + 2 * Y) - cfa(p + 4 * Y));
    float wGrad = EPS + abs(cfa(p - X) - cfa(p + X)) + abs(c0 - cfa(p - 2 * X)) + abs(cfa(p - X) - cfa(p - 3 * X)) + abs(cfa(p - 2 * X) - cfa(p - 4 * X));
    float eGrad = EPS + abs(cfa(p - X) - cfa(p + X)) + abs(c0 - cfa(p + 2 * X)) + abs(cfa(p + X) - cfa(p + 3 * X)) + abs(cfa(p + 2 * X) - cfa(p + 4 * X));
    float l0 = lpf(p);
    float lN = lpf(p - 2 * Y), lS = lpf(p + 2 * Y), lW = lpf(p - 2 * X), lE = lpf(p + 2 * X);
    float nEst = cfa(p - Y) * (1.0 + (l0 - lN) / (EPS + l0 + lN));
    float sEst = cfa(p + Y) * (1.0 + (l0 - lS) / (EPS + l0 + lS));
    float wEst = cfa(p - X) * (1.0 + (l0 - lW) / (EPS + l0 + lW));
    float eEst = cfa(p + X) * (1.0 + (l0 - lE) / (EPS + l0 + lE));
    float vEst = (sGrad * nEst + nGrad * sEst) / (nGrad + sGrad);
    float hEst = (wGrad * eEst + eGrad * wEst) / (eGrad + wGrad);
    float g = mix(vEst, hEst, vhDisc(p));
    fragColor = vec4(c0, max(g, 0.0), 0.0, 1.0);
}
"""
        )
    }

    /** Pass 2's output: raw sample in r, green in g. */
    private const val GREEN = """
uniform sampler2D uGreen;
vec2 cg(ivec2 p) { return texelFetch(uGreen, clamp(p, ivec2(0), textureSize(uGreen, 0) - 1), 0).rg; }
"""

    private val redBluePass by lazy {
        GlProgram(
            "rcd_redblue", GlslCommon.HEADER + COMMON + HPF + GREEN + """
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec2 here = cg(p);
    int k = colorAt(p);
    if (k == 1) { fragColor = vec4(0.0, here.y, 0.0, 1.0); return; }
    // Diagonal neighbours at odd offsets are all the other chroma color.
    ivec2 NW = ivec2(-1, -1), NE = ivec2(1, -1), SW = ivec2(-1, 1), SE = ivec2(1, 1);
    float G = here.y;
    float nwGrad = EPS + abs(cg(p + NW).x - cg(p + SE).x) + abs(cg(p + NW).x - cg(p + 3 * NW).x) + abs(G - cg(p + 2 * NW).y);
    float neGrad = EPS + abs(cg(p + NE).x - cg(p + SW).x) + abs(cg(p + NE).x - cg(p + 3 * NE).x) + abs(G - cg(p + 2 * NE).y);
    float swGrad = EPS + abs(cg(p + NE).x - cg(p + SW).x) + abs(cg(p + SW).x - cg(p + 3 * SW).x) + abs(G - cg(p + 2 * SW).y);
    float seGrad = EPS + abs(cg(p + NW).x - cg(p + SE).x) + abs(cg(p + SE).x - cg(p + 3 * SE).x) + abs(G - cg(p + 2 * SE).y);
    float nwEst = cg(p + NW).x - cg(p + NW).y;
    float neEst = cg(p + NE).x - cg(p + NE).y;
    float swEst = cg(p + SW).x - cg(p + SW).y;
    float seEst = cg(p + SE).x - cg(p + SE).y;
    float pEst = (nwGrad * seEst + seGrad * nwEst) / (nwGrad + seGrad);
    float qEst = (neGrad * swEst + swGrad * neEst) / (neGrad + swGrad);
    float other = max(G + mix(pEst, qEst, pqDisc(p)), 0.0);
    vec3 rgb = k == 0 ? vec3(here.x, G, other) : vec3(other, G, here.x);
    fragColor = vec4(rgb, 1.0);
}
"""
        )
    }

    private val finalPass by lazy {
        GlProgram(
            "rcd_final", GlslCommon.HEADER + COMMON + HPF + """
uniform sampler2D uRb;
vec3 rb(ivec2 p) { return texelFetch(uRb, clamp(p, ivec2(0), textureSize(uRb, 0) - 1), 0).rgb; }
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 here = rb(p);
    if (colorAt(p) != 1) { fragColor = vec4(here, 1.0); return; }
    ivec2 X = ivec2(1, 0), Y = ivec2(0, 1);
    float disc = vhDisc(p);
    float g1 = here.g;
    float n1 = rb(p - Y).g, s1 = rb(p + Y).g, w1 = rb(p - X).g, e1 = rb(p + X).g;
    vec3 outc = vec3(0.0, g1, 0.0);
    for (int c = 0; c < 3; c += 2) {
        float cN = rb(p - Y)[c], cS = rb(p + Y)[c], cW = rb(p - X)[c], cE = rb(p + X)[c];
        float snAbs = abs(cN - cS);
        float ewAbs = abs(cW - cE);
        float nGrad = EPS + abs(g1 - rb(p - 2 * Y).g) + abs(cN - rb(p - 3 * Y)[c]) + snAbs;
        float sGrad = EPS + abs(g1 - rb(p + 2 * Y).g) + abs(cS - rb(p + 3 * Y)[c]) + snAbs;
        float wGrad = EPS + abs(g1 - rb(p - 2 * X).g) + abs(cW - rb(p - 3 * X)[c]) + ewAbs;
        float eGrad = EPS + abs(g1 - rb(p + 2 * X).g) + abs(cE - rb(p + 3 * X)[c]) + ewAbs;
        float vEst = (nGrad * (cS - s1) + sGrad * (cN - n1)) / (nGrad + sGrad);
        float hEst = (eGrad * (cW - w1) + wGrad * (cE - e1)) / (eGrad + wGrad);
        outc[c] = max(g1 + mix(vEst, hEst, disc), 0.0);
    }
    fragColor = vec4(outc, 1.0);
}
"""
        )
    }

    private val half by lazy {
        GlProgram(
            "demosaic_half", GlslCommon.HEADER + COMMON + RAW + """
void main() {
    ivec2 base = ivec2(gl_FragCoord.xy) * 2;
    vec3 sum = vec3(0.0);
    vec3 n = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        ivec2 q = base + ivec2(i & 1, i >> 1);
        int c = colorAt(q);
        sum[c] += cfa(q);
        n[c] += 1.0;
    }
    fragColor = vec4(sum / max(n, vec3(1.0)), 1.0);
}
"""
        )
    }

    fun run(raw: GlTexture, cfa: IntArray, wb: FloatArray, halfSize: Boolean): GlTexture {
        if (halfSize) {
            val out = GlTexture.rgba16f(raw.width / 2, raw.height / 2)
            half.begin(out).texture("uRaw", raw).seti4("uCfa", cfa).set("uWb", wb[0], wb[1], wb[2]).draw()
            return out
        }
        val w = raw.width
        val h = raw.height
        // Intermediates are released as soon as the next pass no longer needs them.
        val hpf = GlTexture.rgba16fPlain(w, h)
        hpfPass.begin(hpf).texture("uRaw", raw).seti4("uCfa", cfa).set("uWb", wb[0], wb[1], wb[2]).draw()
        val green = GlTexture.rg16f(w, h)
        greenPass.begin(green).texture("uRaw", raw).texture("uHpf", hpf).seti4("uCfa", cfa).set("uWb", wb[0], wb[1], wb[2]).draw()
        val redBlue = GlTexture.rgba16fPlain(w, h)
        redBluePass.begin(redBlue).texture("uHpf", hpf).texture("uGreen", green).seti4("uCfa", cfa).draw()
        green.release()
        val out = GlTexture.rgba16f(w, h)
        finalPass.begin(out).texture("uHpf", hpf).texture("uRb", redBlue).seti4("uCfa", cfa).draw()
        hpf.release()
        redBlue.release()
        return out
    }
}
