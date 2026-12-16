package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.luts.Lut3d
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlTexture3d
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.decoders.LutColorSpace
import io.github.nullangst.corkcam.core.styles.decoders.LutInterpolation

/**
 * Step 14: apply a 3D LUT after the tone mapper, as Darktable places its LUT
 * module. The image goes into the LUT's color space, through the LUT
 * (tetrahedral by default, or trilinear), back to linear Rec.2020, and is
 * mixed by the strength slider. Values outside 0..1 are clipped, as Darktable does.
 */
object Lut3dApply {

    private val program by lazy {
        GlProgram(
            "lut3d", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform sampler3D uLut;
uniform float uN;
uniform int uSpace;
uniform int uInterp;
uniform vec3 uDomainMin;
uniform vec3 uDomainMax;
uniform float uStrength;

vec3 fetch(ivec3 i) { return texelFetch(uLut, i, 0).rgb; }

vec3 tetra(vec3 t) {
    vec3 p = t * (uN - 1.0);
    ivec3 i0 = ivec3(min(floor(p), vec3(uN - 2.0)));
    vec3 f = p - vec3(i0);
    ivec3 i1 = i0 + 1;
    vec3 c000 = fetch(i0);
    vec3 c111 = fetch(i1);
    vec3 r;
    if (f.r > f.g) {
        if (f.g > f.b) {
            r = c000 + f.r * (fetch(ivec3(i1.x, i0.y, i0.z)) - c000) + f.g * (fetch(ivec3(i1.x, i1.y, i0.z)) - fetch(ivec3(i1.x, i0.y, i0.z))) + f.b * (c111 - fetch(ivec3(i1.x, i1.y, i0.z)));
        } else if (f.r > f.b) {
            r = c000 + f.r * (fetch(ivec3(i1.x, i0.y, i0.z)) - c000) + f.b * (fetch(ivec3(i1.x, i0.y, i1.z)) - fetch(ivec3(i1.x, i0.y, i0.z))) + f.g * (c111 - fetch(ivec3(i1.x, i0.y, i1.z)));
        } else {
            r = c000 + f.b * (fetch(ivec3(i0.x, i0.y, i1.z)) - c000) + f.r * (fetch(ivec3(i1.x, i0.y, i1.z)) - fetch(ivec3(i0.x, i0.y, i1.z))) + f.g * (c111 - fetch(ivec3(i1.x, i0.y, i1.z)));
        }
    } else {
        if (f.b > f.g) {
            r = c000 + f.b * (fetch(ivec3(i0.x, i0.y, i1.z)) - c000) + f.g * (fetch(ivec3(i0.x, i1.y, i1.z)) - fetch(ivec3(i0.x, i0.y, i1.z))) + f.r * (c111 - fetch(ivec3(i0.x, i1.y, i1.z)));
        } else if (f.b > f.r) {
            r = c000 + f.g * (fetch(ivec3(i0.x, i1.y, i0.z)) - c000) + f.b * (fetch(ivec3(i0.x, i1.y, i1.z)) - fetch(ivec3(i0.x, i1.y, i0.z))) + f.r * (c111 - fetch(ivec3(i0.x, i1.y, i1.z)));
        } else {
            r = c000 + f.g * (fetch(ivec3(i0.x, i1.y, i0.z)) - c000) + f.r * (fetch(ivec3(i1.x, i1.y, i0.z)) - fetch(ivec3(i0.x, i1.y, i0.z))) + f.b * (c111 - fetch(ivec3(i1.x, i1.y, i0.z)));
        }
    }
    return r;
}

void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 v;
    if (uSpace == 4) v = c;
    else {
        vec3 lin = clamp(REC2020_TO_SRGB * c, 0.0, 1.0);
        if (uSpace == 2) v = rec709Encode(lin);
        else if (uSpace == 3) v = lin;
        else v = srgbEncode(lin);
    }
    vec3 t = clamp((v - uDomainMin) / (uDomainMax - uDomainMin), 0.0, 1.0);
    vec3 o = uInterp == 0 ? tetra(t) : texture(uLut, (t * (uN - 1.0) + 0.5) / uN).rgb;
    vec3 back;
    if (uSpace == 4) back = o;
    else {
        vec3 lin;
        if (uSpace == 2) lin = rec709Decode(clamp(o, 0.0, 1.0));
        else if (uSpace == 3) lin = o;
        else lin = srgbDecode(clamp(o, 0.0, 1.0));
        back = SRGB_TO_REC2020 * lin;
    }
    fragColor = vec4(mix(c, back, uStrength), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, lut: Lut3d, tex: GlTexture3d, space: LutColorSpace, interp: LutInterpolation, strength: Float): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .texture3d("uLut", tex)
            .set("uN", lut.size.toFloat())
            .seti("uSpace", space.dt)
            .seti("uInterp", if (interp == LutInterpolation.TETRAHEDRAL) 0 else 1)
            .set("uDomainMin", lut.domainMin[0], lut.domainMin[1], lut.domainMin[2])
            .set("uDomainMax", lut.domainMax[0], lut.domainMax[1], lut.domainMax[2])
            .set("uStrength", strength)
            .draw()
        return out
    }
}
