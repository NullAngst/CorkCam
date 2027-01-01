package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.luts.FilmLut
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlTexture3d
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/**
 * Step 13 for stocks with a film simulation: the film's color and tone in one
 * table, in place of the sigmoid tone mapper. Scene light goes in as V-Log, a
 * finished sRGB print comes out, and goes back to linear Rec.2020. The other
 * LUT step is for looks applied to a finished picture, so it can't do this.
 */
object FilmSimulationStep {

    private val program by lazy {
        GlProgram(
            "film_simulation", GlslCommon.HEADER + GlslCommon.COLOR + GlslCommon.LUT3D + """
uniform sampler2D uIn;
uniform float uInputGain;
uniform float uOutputGain;
const mat3 REC2020_TO_VGAMUT = mat3(0.929855, 0.026563, 0.007960, 0.012366, 0.872136, 0.029203, 0.057779, 0.101301, 0.962836);
float vlog1(float x) { return x < 0.01 ? 5.6 * x + 0.125 : 0.241514 * log2(x + 0.00873) * 0.30102999566 + 0.598206; }
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb * uInputGain;
    vec3 v = max(REC2020_TO_VGAMUT * c, vec3(0.0));
    vec3 print = tetra(clamp(vec3(vlog1(v.r), vlog1(v.g), vlog1(v.b)), 0.0, 1.0));
    fragColor = vec4(SRGB_TO_REC2020 * (srgbDecode(clamp(print, 0.0, 1.0)) * uOutputGain), 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, film: FilmLut, tex: GlTexture3d): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .texture3d("uLut", tex)
            .set("uN", film.lut.size.toFloat())
            .set("uInputGain", film.inputGain)
            .set("uOutputGain", film.outputGain)
            .draw()
        return out
    }
}
