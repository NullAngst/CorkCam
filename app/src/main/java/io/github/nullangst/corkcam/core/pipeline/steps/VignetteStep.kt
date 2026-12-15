package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.ModuleParams

/**
 * Step 15: Darktable's vignetting module, from a style: an ellipse of [scale]
 * percent with a falloff band, darkening or brightening and desaturating
 * toward the edges. Distinct from the lens layer's optical vignetting.
 */
object VignetteStep {

    private val program by lazy {
        GlProgram(
            "vignette", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform vec4 uFrame;
uniform vec2 uFullSize;
uniform vec2 uCenter;
uniform float uScale;
uniform float uFalloff;
uniform float uBrightness;
uniform float uSaturation;
uniform float uRatio;
uniform float uShape;
uniform float uOpacity;
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec2 f = uFrame.xy + vUv * uFrame.zw;
    vec2 d = (f - 0.5 - uCenter * 0.5) * 2.0;
    d.x *= uRatio;
    float r = pow(pow(abs(d.x), 2.0 / uShape) + pow(abs(d.y), 2.0 / uShape), uShape / 2.0);
    float inner = uScale / 100.0;
    float width = max(uFalloff / 100.0, 1e-3);
    float w = smoothstep(inner, inner + width, r);
    vec3 o = c;
    if (uBrightness < 0.0) o *= 1.0 + uBrightness * w;
    else o = mix(o, vec3(1.0), uBrightness * w);
    float y = luma(o);
    o = vec3(y) + (o - vec3(y)) * (1.0 + uSaturation * w);
    fragColor = vec4(mix(c, o, uOpacity), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, p: ModuleParams, opacity: Float, frame: FloatArray, fullW: Int, fullH: Int): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        val ratio = if (p.b("autoratio")) 1f else (fullW.toFloat() / fullH) / p.f("whratio").coerceAtLeast(0.05f)
        program.begin(out)
            .texture("uIn", input)
            .set("uFrame", frame[0], frame[1], frame[2], frame[3])
            .set("uFullSize", fullW.toFloat(), fullH.toFloat())
            .set("uCenter", p.f("center_x"), p.f("center_y"))
            .set("uScale", p.f("scale"))
            .set("uFalloff", p.f("falloff_scale"))
            .set("uBrightness", p.f("brightness"))
            .set("uSaturation", p.f("saturation"))
            .set("uRatio", ratio)
            .set("uShape", p.f("shape").coerceIn(0.1f, 5f))
            .set("uOpacity", opacity)
            .draw()
        return out
    }
}
