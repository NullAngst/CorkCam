package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.ModuleParams

/**
 * Darktable's color balance rgb: hue shift and chroma, the four ways (offset,
 * lift, power, gain) with luminance masks, contrast around the grey fulcrum,
 * then saturation, vibrance and brilliance. It follows the module's structure
 * and slider meanings; the perceptual parts run in OkLCh instead of
 * Darktable's UCS, so values match in direction and rough strength, not to
 * the decimal.
 */
object ColorBalanceRgbStep {

    private val program by lazy {
        GlProgram(
            "colorbalancergb", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform vec3 uWayY;        // shadows, midtones, highlights luminance
uniform vec3 uWayC;
uniform vec3 uWayH;        // radians
uniform vec3 uGlobal;      // Y, C, H(radians)
uniform vec4 uChroma;      // global, shadows, midtones, highlights
uniform vec4 uSat;         // global, shadows, midtones, highlights
uniform vec4 uBril;        // global, shadows, midtones, highlights
uniform float uHueShift;   // radians
uniform float uVibrance;
uniform float uContrast;
uniform float uGrey;
uniform float uMaskGrey;
uniform vec2 uWeights;     // shadows, highlights fall-off
uniform float uWhite;
uniform float uOpacity;

vec3 masks(float Y) {
    float s = log2(max(Y, 1e-6) / uMaskGrey);
    float mid = exp(-0.5 * s * s / 2.25);
    float sh = (1.0 - mid) * (1.0 - smoothstep(-0.25, 0.25, s * uWeights.x));
    float hl = (1.0 - mid) * smoothstep(-0.25, 0.25, s * uWeights.y);
    return vec3(sh, mid, hl);
}

vec3 tintOf(float C, float h) {
    if (C <= 0.0) return vec3(0.0);
    vec3 t = fromOklch(vec3(0.6, C * 0.4, h));
    return t / max(luma(t), 1e-6) - 1.0;
}

void main() {
    vec3 src = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 c = src;
    vec3 m = masks(luma(c));

    vec3 lch = toOklch(c);
    lch.z += uHueShift;
    lch.y *= max(1.0 + uChroma.x + dot(m, uChroma.yzw), 0.0);
    c = fromOklch(lch);

    c += (uGlobal.x + tintOf(uGlobal.y, uGlobal.z)) * uGrey;
    c += m.x * (uWayY.x + tintOf(uWayC.x, uWayH.x)) * uGrey;
    c *= 1.0 + m.z * (uWayY.z + tintOf(uWayC.z, uWayH.z));
    vec3 e = 1.0 / max(vec3(1.0) + uWayY.y + tintOf(uWayC.y, uWayH.y), vec3(0.1));
    c = sign(c) * uWhite * pow(abs(c) / uWhite, e);

    float Y = luma(c);
    float Yc = uGrey * pow(max(Y, 1e-9) / uGrey, 1.0 + uContrast);
    c *= Yc / max(Y, 1e-9);

    m = masks(luma(c));
    lch = toOklch(c);
    float sat = 1.0 + uSat.x + dot(m, uSat.yzw);
    float vib = uVibrance * (1.0 - smoothstep(0.0, 0.2, lch.y));
    lch.y *= max(sat + vib, 0.0);
    lch.x *= max(1.0 + uBril.x + dot(m, uBril.yzw), 0.0);
    c = fromOklch(lch);

    fragColor = vec4(mix(src, c, uOpacity), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, p: ModuleParams, opacity: Float): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        val r = (Math.PI / 180.0).toFloat()
        program.begin(out)
            .texture("uIn", input)
            .set("uWayY", p.f("shadows_Y"), p.f("midtones_Y"), p.f("highlights_Y"))
            .set("uWayC", p.f("shadows_C"), p.f("midtones_C"), p.f("highlights_C"))
            .set("uWayH", p.f("shadows_H") * r, p.f("midtones_H") * r, p.f("highlights_H") * r)
            .set("uGlobal", p.f("global_Y"), p.f("global_C"), p.f("global_H") * r)
            .set("uChroma", p.f("chroma_global"), p.f("chroma_shadows"), p.f("chroma_midtones"), p.f("chroma_highlights"))
            .set("uSat", p.f("saturation_global"), p.f("saturation_shadows"), p.f("saturation_midtones"), p.f("saturation_highlights"))
            .set("uBril", p.f("brilliance_global"), p.f("brilliance_shadows"), p.f("brilliance_midtones"), p.f("brilliance_highlights"))
            .set("uHueShift", p.f("hue_angle") * r)
            .set("uVibrance", p.f("vibrance"))
            .set("uContrast", p.f("contrast"))
            .set("uGrey", p.f("grey_fulcrum").takeIf { it > 0f } ?: 0.1845f)
            .set("uMaskGrey", p.f("mask_grey_fulcrum").takeIf { it > 0f } ?: 0.1845f)
            .set("uWeights", p.f("shadows_weight").coerceAtLeast(0.05f), p.f("highlights_weight").coerceAtLeast(0.05f))
            .set("uWhite", Math.pow(2.0, p.f("white_fulcrum").toDouble()).toFloat())
            .set("uOpacity", opacity)
            .draw()
        return out
    }
}
