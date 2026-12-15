package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import io.github.nullangst.corkcam.core.styles.ModuleParams
import kotlin.math.pow

/**
 * Step 13: Darktable's sigmoid tone mapper, a generalized log-logistic curve:
 * f(x) = white * (x' ^ c / (e + x' ^ c)) ^ p with x' = x + fog. c is the
 * contrast, p = 5^-skew, and e and fog are solved so middle grey stays put and
 * black lands on the target. Per-channel mode restores the original hue by
 * the hue preservation amount; RGB ratio mode maps the max channel.
 */
object Sigmoid {

    class Curve(val white: Float, val exposure: Float, val fog: Float, val power: Float, val paper: Float)

    private val program by lazy {
        GlProgram(
            "sigmoid", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform float uWhite;
uniform float uExp;
uniform float uFog;
uniform float uPower;
uniform float uPaper;
uniform int uMode;
uniform float uHue;
float tone(float x) {
    float f = pow(max(x, 0.0) + uFog, uPower);
    return uWhite * pow(f / (uExp + f), uPaper);
}
void main() {
    vec3 c = max(texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb, vec3(0.0));
    vec3 o;
    if (uMode == 1) {
        float n = max(c.r, max(c.g, c.b));
        o = n > 1e-6 ? c * (tone(n) / n) : vec3(tone(0.0));
    } else {
        o = vec3(tone(c.r), tone(c.g), tone(c.b));
        float mx = max(c.r, max(c.g, c.b));
        float mn = min(c.r, min(c.g, c.b));
        if (uHue > 0.0 && mx - mn > 1e-6) {
            float omx = max(o.r, max(o.g, o.b));
            float omn = min(o.r, min(o.g, o.b));
            vec3 h = omn + (omx - omn) * (c - mn) / (mx - mn);
            o = mix(o, h, uHue);
        }
    }
    fragColor = vec4(o, 1.0);
}
"""
        )
    }

    fun solve(p: ModuleParams): Curve {
        val grey = Constants.MIDDLE_GREY.toDouble()
        val white = (p.f("display_white_target") / 100f).toDouble().coerceAtLeast(0.2)
        val black = (p.f("display_black_target") / 100f).toDouble().coerceIn(0.0, 0.5)
        val power = p.f("middle_grey_contrast").toDouble().coerceIn(0.1, 10.0)
        val paper = 5.0.pow(-p.f("contrast_skewness").toDouble())
        var fog = 0.0
        var e = 1.0
        // Two passes: solve the paper exposure for grey, then the fog for black, then grey again.
        repeat(3) {
            val gp = (grey + fog).pow(power)
            val q = (grey / white).pow(1.0 / paper)
            e = gp * (1.0 / q - 1.0)
            if (black > 0.0) {
                val b = (black / white).pow(1.0 / paper)
                fog = (e * b / (1.0 - b)).pow(1.0 / power)
            }
        }
        return Curve(white.toFloat(), e.toFloat(), fog.toFloat(), power.toFloat(), paper.toFloat())
    }

    fun run(input: GlTexture, p: ModuleParams): GlTexture {
        val c = solve(p)
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .set("uWhite", c.white)
            .set("uExp", c.exposure)
            .set("uFog", c.fog)
            .set("uPower", c.power)
            .set("uPaper", c.paper)
            .seti("uMode", p.i("color_processing"))
            .set("uHue", (p.f("hue_preservation") / 100f).coerceIn(0f, 1f))
            .draw()
        return out
    }
}
