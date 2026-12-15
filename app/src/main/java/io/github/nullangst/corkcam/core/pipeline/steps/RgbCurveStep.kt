package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.ModuleParams
import io.github.nullangst.corkcam.core.styles.decoders.curvePoints
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Darktable's rgb curve. The curve is baked into a 1024-entry table per
 * channel with monotone Hermite interpolation (all Darktable curve types are
 * drawn this way here). Above 1.0 the curve continues at its end slope.
 * Linked mode with color preservation applies it to luminance only.
 */
object RgbCurveStep {
    private const val N = 1024

    private val program by lazy {
        GlProgram(
            "rgbcurve", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform sampler2D uCurve;
uniform int uLinked;
uniform int uPreserve;
uniform float uOpacity;
float curve(float x, int ch) {
    float n = float($N - 1);
    if (x >= 1.0) {
        float a = texelFetch(uCurve, ivec2($N - 1, ch), 0).r;
        float b = texelFetch(uCurve, ivec2($N - 2, ch), 0).r;
        return a + (x - 1.0) * (a - b) * n;
    }
    float t = clamp(x, 0.0, 1.0) * n;
    int i = int(floor(t));
    int j = min(i + 1, $N - 1);
    return mix(texelFetch(uCurve, ivec2(i, ch), 0).r, texelFetch(uCurve, ivec2(j, ch), 0).r, t - float(i));
}
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 o;
    if (uLinked == 1 && uPreserve != 0) {
        float y = luma(c);
        o = c * (curve(y, 0) / max(y, 1e-6));
    } else if (uLinked == 1) {
        o = vec3(curve(c.r, 0), curve(c.g, 0), curve(c.b, 0));
    } else {
        o = vec3(curve(c.r, 0), curve(c.g, 1), curve(c.b, 2));
    }
    fragColor = vec4(mix(c, o, uOpacity), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, p: ModuleParams, opacity: Float): GlTexture {
        val linked = p.i("autoscale") == 1
        val table = FloatArray(N * 3)
        for (ch in 0 until 3) {
            val pts = curvePoints(p, if (linked) 0 else ch).sortedBy { it.first }
            val baked = bake(if (pts.size >= 2) pts else listOf(0f to 0f, 1f to 1f))
            System.arraycopy(baked, 0, table, ch * N, N)
        }
        val buf = ByteBuffer.allocateDirect(table.size * 4).order(ByteOrder.nativeOrder())
        buf.asFloatBuffer().put(table)
        buf.position(0)
        val curveTex = GlTexture.r32f(N, 3, buf)
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .texture("uCurve", curveTex)
            .seti("uLinked", if (linked) 1 else 0)
            .seti("uPreserve", p.i("preserve_colors"))
            .set("uOpacity", opacity)
            .draw()
        curveTex.release()
        return out
    }

    /** Monotone cubic (Fritsch-Carlson) through the points, sampled at N steps over 0..1. */
    fun bake(pts: List<Pair<Float, Float>>): FloatArray {
        val n = pts.size
        val xs = FloatArray(n) { pts[it].first }
        val ys = FloatArray(n) { pts[it].second }
        val d = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]).coerceAtLeast(1e-6f) }
        val m = FloatArray(n)
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2f
        for (i in 0 until n - 1) {
            if (d[i] == 0f) { m[i] = 0f; m[i + 1] = 0f; continue }
            val a = m[i] / d[i]
            val b = m[i + 1] / d[i]
            val s = a * a + b * b
            if (s > 9f) {
                val t = 3f / kotlin.math.sqrt(s)
                m[i] = t * a * d[i]
                m[i + 1] = t * b * d[i]
            }
        }
        return FloatArray(N) { k ->
            val x = k / (N - 1f)
            when {
                x <= xs[0] -> ys[0] + (x - xs[0]) * m[0]
                x >= xs[n - 1] -> ys[n - 1] + (x - xs[n - 1]) * m[n - 1]
                else -> {
                    var i = 0
                    while (i < n - 2 && x > xs[i + 1]) i++
                    val h = xs[i + 1] - xs[i]
                    val t = (x - xs[i]) / h
                    val t2 = t * t
                    val t3 = t2 * t
                    (2 * t3 - 3 * t2 + 1) * ys[i] + (t3 - 2 * t2 + t) * h * m[i] +
                        (-2 * t3 + 3 * t2) * ys[i + 1] + (t3 - t2) * h * m[i + 1]
                }
            }
        }
    }
}
