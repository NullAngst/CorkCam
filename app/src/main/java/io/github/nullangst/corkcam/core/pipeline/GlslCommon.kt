package io.github.nullangst.corkcam.core.pipeline

/** GLSL shared by the pipeline steps: header, color conversions, noise. */
object GlslCommon {

    const val HEADER = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp sampler3D;
in vec2 vUv;
out vec4 fragColor;
uniform vec2 uOutSize;
"""

    /** Working space is linear Rec.2020 (D65). Matrices are generated, columns first. */
    const val COLOR = """
const vec3 LUMA2020 = vec3(0.2627002, 0.6779981, 0.0593017);
const mat3 REC2020_TO_LMS = mat3(0.616688398, 0.265140183, 0.100150640, 0.360159077, 0.635856511, 0.204004335, 0.023043302, 0.099030221, 0.696324701);
const mat3 LMS_TO_REC2020 = mat3(2.140140565, -0.884832439, -0.048579051, -1.246355992, 2.163172612, -0.454490901, 0.106431673, -0.278361516, 1.502356235);
const mat3 LMSP_TO_OKLAB = mat3(0.210454255, 1.977998495, 0.025904037, 0.793617785, -2.428592205, 0.782771766, -0.004072047, 0.450593710, -0.808675766);
const mat3 OKLAB_TO_LMSP = mat3(0.999999998, 1.000000009, 1.000000055, 0.396337792, -0.105561342, -0.089484182, 0.215803758, -0.063854175, -1.291485538);
const mat3 REC2020_TO_SRGB = mat3(1.660226635, -0.124553320, -0.018155136, -0.587547664, 1.132926103, -0.100603031, -0.072838168, -0.008349685, 1.118998215);
const mat3 SRGB_TO_REC2020 = mat3(0.627503797, 0.069108273, 0.016394055, 0.329275463, 0.919519125, 0.088011268, 0.043302637, 0.011359638, 0.895380320);
const mat3 REC2020_TO_P3 = mat3(1.343578140, -0.065297443, 0.002821764, -0.282179699, 1.075787992, -0.019598502, -0.061398539, -0.010490499, 1.016776719);
const float PI = 3.14159265359;

float luma(vec3 c) { return dot(c, LUMA2020); }
vec3 cbrt3(vec3 v) { return sign(v) * pow(abs(v), vec3(1.0 / 3.0)); }

vec3 toOklab(vec3 rgb) { return LMSP_TO_OKLAB * cbrt3(REC2020_TO_LMS * rgb); }
vec3 fromOklab(vec3 lab) { vec3 l = OKLAB_TO_LMSP * lab; return LMS_TO_REC2020 * (l * l * l); }

/** L, C, h with h in radians. */
vec3 toOklch(vec3 rgb) { vec3 lab = toOklab(rgb); return vec3(lab.x, length(lab.yz), atan(lab.z, lab.y)); }
vec3 fromOklch(vec3 lch) { return fromOklab(vec3(lch.x, lch.y * cos(lch.z), lch.y * sin(lch.z))); }

float srgbEncode1(float x) { return x <= 0.0031308 ? 12.92 * x : 1.055 * pow(x, 1.0 / 2.4) - 0.055; }
float srgbDecode1(float x) { return x <= 0.04045 ? x / 12.92 : pow((x + 0.055) / 1.055, 2.4); }
vec3 srgbEncode(vec3 c) { return vec3(srgbEncode1(c.r), srgbEncode1(c.g), srgbEncode1(c.b)); }
vec3 srgbDecode(vec3 c) { return vec3(srgbDecode1(c.r), srgbDecode1(c.g), srgbDecode1(c.b)); }
float rec709Encode1(float x) { return x < 0.018 ? 4.5 * x : 1.099 * pow(x, 0.45) - 0.099; }
float rec709Decode1(float x) { return x < 0.081 ? x / 4.5 : pow((x + 0.099) / 1.099, 1.0 / 0.45); }
vec3 rec709Encode(vec3 c) { return vec3(rec709Encode1(c.r), rec709Encode1(c.g), rec709Encode1(c.b)); }
vec3 rec709Decode(vec3 c) { return vec3(rec709Decode1(c.r), rec709Decode1(c.g), rec709Decode1(c.b)); }
"""

    /** Tetrahedral lookup in a 3D LUT bound as uLut, uN points a side. */
    const val LUT3D = """
uniform sampler3D uLut;
uniform float uN;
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

"""

    /** 3D simplex noise (Ashima Arts / Stefan Gustavson, MIT licensed). */
    const val NOISE = """
vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 mod289(vec4 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }
float snoise(vec3 v) {
    const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
    const vec4 D = vec4(0.0, 0.5, 1.0, 2.0);
    vec3 i = floor(v + dot(v, C.yyy));
    vec3 x0 = v - i + dot(i, C.xxx);
    vec3 g = step(x0.yzx, x0.xyz);
    vec3 l = 1.0 - g;
    vec3 i1 = min(g.xyz, l.zxy);
    vec3 i2 = max(g.xyz, l.zxy);
    vec3 x1 = x0 - i1 + C.xxx;
    vec3 x2 = x0 - i2 + C.yyy;
    vec3 x3 = x0 - D.yyy;
    i = mod289(i);
    vec4 p = permute(permute(permute(i.z + vec4(0.0, i1.z, i2.z, 1.0)) + i.y + vec4(0.0, i1.y, i2.y, 1.0)) + i.x + vec4(0.0, i1.x, i2.x, 1.0));
    float n_ = 0.142857142857;
    vec3 ns = n_ * D.wyz - D.xzx;
    vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
    vec4 x_ = floor(j * ns.z);
    vec4 y_ = floor(j - 7.0 * x_);
    vec4 x = x_ * ns.x + ns.yyyy;
    vec4 y = y_ * ns.x + ns.yyyy;
    vec4 h = 1.0 - abs(x) - abs(y);
    vec4 b0 = vec4(x.xy, y.xy);
    vec4 b1 = vec4(x.zw, y.zw);
    vec4 s0 = floor(b0) * 2.0 + 1.0;
    vec4 s1 = floor(b1) * 2.0 + 1.0;
    vec4 sh = -step(h, vec4(0.0));
    vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
    vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
    vec3 p0 = vec3(a0.xy, h.x);
    vec3 p1 = vec3(a0.zw, h.y);
    vec3 p2 = vec3(a1.xy, h.z);
    vec3 p3 = vec3(a1.zw, h.w);
    vec4 norm = taylorInvSqrt(vec4(dot(p0, p0), dot(p1, p1), dot(p2, p2), dot(p3, p3)));
    p0 *= norm.x; p1 *= norm.y; p2 *= norm.z; p3 *= norm.w;
    vec4 m = max(0.6 - vec4(dot(x0, x0), dot(x1, x1), dot(x2, x2), dot(x3, x3)), 0.0);
    m = m * m;
    return 42.0 * dot(m * m, vec4(dot(p0, x0), dot(p1, x1), dot(p2, x2), dot(p3, x3)));
}
"""
}
