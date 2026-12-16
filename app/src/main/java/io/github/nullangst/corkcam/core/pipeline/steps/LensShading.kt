package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GainMap
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.pipeline.RawWindow
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Step 2: apply the DNG GainMap opcodes (the Pixel's lens shading map) to the
 * raw data. One gain map per CFA site, packed into the four channels of a
 * small grid texture, interpolated bilinearly.
 */
object LensShading {

    private val program by lazy {
        GlProgram(
            "lens_shading", GlslCommon.HEADER + """
uniform sampler2D uRaw;
uniform sampler2D uGain;
uniform vec2 uGainSize;
uniform vec4 uGrid;      // originH, originV, spacingH, spacingV
uniform ivec4 uSiteMap;  // gain channel for CFA sites 0..3
uniform vec2 uOffset;    // window offset in sensor pixels
uniform vec2 uFullSize;  // full sensor size in pixels
float gainAt(vec2 g, int ch) {
    vec2 c = clamp(g, vec2(0.0), uGainSize - 1.0);
    ivec2 i0 = ivec2(floor(c));
    ivec2 i1 = min(i0 + 1, ivec2(uGainSize) - 1);
    vec2 f = c - vec2(i0);
    float a = texelFetch(uGain, i0, 0)[ch];
    float b = texelFetch(uGain, ivec2(i1.x, i0.y), 0)[ch];
    float d = texelFetch(uGain, ivec2(i0.x, i1.y), 0)[ch];
    float e = texelFetch(uGain, i1, 0)[ch];
    return mix(mix(a, b, f.x), mix(d, e, f.x), f.y);
}
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    float v = texelFetch(uRaw, p, 0).r;
    vec2 rel = (vec2(p) + uOffset + 0.5) / uFullSize;
    vec2 g = (rel - uGrid.xy) / uGrid.zw;
    int site = (p.y & 1) * 2 + (p.x & 1);
    fragColor = vec4(v * gainAt(g, uSiteMap[site]), 0.0, 0.0, 1.0);
}
"""
        )
    }

    /** [window] says where [raw] sits in the sensor; the gain maps cover the whole sensor. */
    fun run(raw: GlTexture, maps: List<GainMap>, window: RawWindow = RawWindow.full(raw.width, raw.height)): GlTexture {
        val first = maps.first()
        val w = first.pointsH
        val h = first.pointsV
        val data = FloatArray(w * h * 4) { 1f }
        val siteMap = intArrayOf(0, 1, 2, 3)
        maps.take(4).forEachIndexed { ch, m ->
            val site = (m.top and 1) * 2 + (m.left and 1)
            siteMap[site] = ch
            for (i in 0 until minOf(w * h, m.gains.size)) data[i * 4 + ch] = m.gains[i]
        }
        // A single map covering every site (pitch 1) applies to all of them.
        if (maps.size == 1 && first.rowPitch == 1 && first.colPitch == 1) siteMap.fill(0)
        val buf = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        buf.asFloatBuffer().put(data)
        buf.position(0)
        val gain = GlTexture.rgba32fData(w, h, buf)
        val out = GlTexture.r32f(raw.width, raw.height, null)
        program.begin(out)
            .texture("uRaw", raw)
            .texture("uGain", gain)
            .set("uGrid", first.originH.toFloat(), first.originV.toFloat(), first.spacingH.toFloat(), first.spacingV.toFloat())
            .seti4("uSiteMap", siteMap)
            .set("uOffset", window.x.toFloat(), window.y.toFloat())
            .set("uFullSize", window.fullWidth.toFloat(), window.fullHeight.toFloat())
            .draw()
        gain.release()
        return out
    }
}
