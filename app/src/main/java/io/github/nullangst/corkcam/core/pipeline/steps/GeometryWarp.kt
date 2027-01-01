package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.pipeline.RawWindow
import io.github.nullangst.corkcam.core.pipeline.WarpRectilinear
import kotlin.math.ln
import kotlin.math.max

/**
 * Step 6: every geometric change in one resample, so the image is only
 * interpolated once. In order from the output pixel back to the source:
 * crop and rotation, then the emulated lens's distortion and color fringing,
 * then the phone lens correction from the DNG's WarpRectilinear opcode.
 */
object GeometryWarp {

    class Params(
        /** Crop in normalized upright coordinates: left, top, right, bottom. */
        val crop: FloatArray,
        /** EXIF orientation of the source: 1, 3, 6 or 8. */
        val orientation: Int,
        val rotationRad: Float,
        val warp: WarpRectilinear?,
        /** Emulated lens distortion at the corner of its frame, negative for barrel. */
        val lensDistortion: Float,
        /** Distance to that corner, as a share of half the source's diagonal (see NegativeMap). */
        val lensCorner: Float,
        /** Emulated lateral color: size of the red and blue images relative to green. */
        val lateralRed: Float,
        val lateralBlue: Float,
        /** Where the input texture sits in the sensor (see RawWindow); the full sensor when null. */
        val window: RawWindow? = null,
    )

    private val program by lazy {
        GlProgram(
            "geometry", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform vec2 uInSize;
uniform vec4 uCrop;
uniform float uRot;
uniform int uWarp;
uniform vec4 uKr[3];
uniform vec2 uKt[3];
uniform vec2 uWarpCenter;
uniform float uLensK;
uniform float uLensCorner;
uniform vec3 uCa;
uniform float uZoom;
uniform float uLod;
uniform int uOrient;
uniform vec2 uUpSize;
uniform vec4 uWindow;   // input texture's offset and size within the sensor, normalized

// Upright normalized coordinates to sensor normalized coordinates.
vec2 toSensor(vec2 u) {
    if (uOrient == 6) return vec2(u.y, 1.0 - u.x);
    if (uOrient == 8) return vec2(1.0 - u.y, u.x);
    if (uOrient == 3) return vec2(1.0 - u.x, 1.0 - u.y);
    return u;
}

vec2 dngWarp(vec2 q, int plane) {
    vec2 px = q * uInSize;
    vec2 c = uWarpCenter * uInSize;
    vec2 far = max(c, uInSize - c);
    float m = length(far);
    vec2 d = (px - c) / m;
    float r2 = dot(d, d);
    vec4 kr = uKr[plane];
    vec2 kt = uKt[plane];
    float f = kr.x + r2 * (kr.y + r2 * (kr.z + r2 * kr.w));
    vec2 dr = d * f;
    vec2 dt = vec2(kt.x * 2.0 * d.x * d.y + kt.y * (r2 + 2.0 * d.x * d.x),
                   kt.y * 2.0 * d.x * d.y + kt.x * (r2 + 2.0 * d.y * d.y));
    return (c + m * (dr + dt)) / uInSize;
}

void main() {
    vec2 p = mix(uCrop.xy, uCrop.zw, vUv);
    vec2 cc = (uCrop.xy + uCrop.zw) * 0.5;
    vec2 dpx = (p - cc) * uUpSize;
    float cs = cos(uRot), sn = sin(uRot);
    dpx = vec2(cs * dpx.x - sn * dpx.y, sn * dpx.x + cs * dpx.y);
    p = cc + dpx / uUpSize;

    vec2 halfSize = uUpSize * 0.5;
    vec2 rel = (p - 0.5) * uUpSize / length(halfSize);
    // The lens's numbers are for its own frame, which is a small part of the
    // source when a 50mm is cropped out of a wider phone camera.
    float r2 = dot(rel, rel) / (uLensCorner * uLensCorner);
    vec3 outc;
    for (int ch = 0; ch < 3; ch++) {
        float s = (1.0 - uLensK * r2) / (uCa[ch] * uZoom);
        vec2 q = toSensor(0.5 + rel * s * length(halfSize) / uUpSize);
        if (uWarp > 0) q = dngWarp(q, uWarp == 3 ? ch : 0);
        outc[ch] = textureLod(uIn, (q - uWindow.xy) / uWindow.zw, uLod)[ch];
    }
    fragColor = vec4(outc, 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, p: Params, outW: Int, outH: Int): GlTexture {
        val out = GlTexture.rgba16f(outW, outH)
        // Geometry works in full-sensor coordinates; the window only changes where it samples.
        val win = p.window ?: RawWindow.full(input.width, input.height)
        val swap = p.orientation == 6 || p.orientation == 8
        val upW = if (swap) win.fullHeight else win.fullWidth
        val upH = if (swap) win.fullWidth else win.fullHeight
        val cropW = (p.crop[2] - p.crop[0]) * upW
        val scale = cropW / outW
        val lod = if (scale > 1.25f) max(0f, (ln(scale.toDouble()) / ln(2.0)).toFloat() - 0.5f) else 0f
        if (lod > 0f) input.generateMipmaps()

        val kr = FloatArray(12)
        val kt = FloatArray(6)
        var planes = 0
        p.warp?.let { w ->
            planes = if (w.planes.size >= 3) 3 else 1
            for (i in 0 until planes) {
                val c = w.planes[i]
                for (k in 0 until 4) kr[i * 4 + k] = c[k].toFloat()
                kt[i * 2] = c[4].toFloat()
                kt[i * 2 + 1] = c[5].toFloat()
            }
        }
        // Barrel distortion pulls corners in; zoom just enough to keep them filled.
        val zoom = if (p.lensDistortion < 0f) 1f / (1f + p.lensDistortion) else 1f

        val prog = program.begin(out)
            .texture("uIn", input)
            .set("uCrop", p.crop[0], p.crop[1], p.crop[2], p.crop[3])
            .set("uRot", p.rotationRad)
            .seti("uWarp", planes)
            .set("uWarpCenter", (p.warp?.centerX ?: 0.5).toFloat(), (p.warp?.centerY ?: 0.5).toFloat())
            .set("uLensK", p.lensDistortion)
            .set("uLensCorner", p.lensCorner)
            .set("uCa", p.lateralRed, 1f, p.lateralBlue)
            .set("uZoom", zoom)
            .set("uLod", lod)
            .seti("uOrient", p.orientation)
            .set("uUpSize", upW.toFloat(), upH.toFloat())
            .set("uInSize", win.fullWidth.toFloat(), win.fullHeight.toFloat())
            .set("uWindow", win.normalized()[0], win.normalized()[1], win.normalized()[2], win.normalized()[3])
        for (i in 0 until 3) {
            prog.set("uKr[$i]", kr[i * 4], kr[i * 4 + 1], kr[i * 4 + 2], kr[i * 4 + 3])
            prog.set("uKt[$i]", kt[i * 2], kt[i * 2 + 1])
        }
        prog.draw()
        return out
    }
}
