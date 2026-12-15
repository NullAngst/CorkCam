package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/** Step 7: exposure in EV plus the style's black level correction, as Darktable's exposure module. */
object Exposure {

    private val program by lazy {
        GlProgram(
            "exposure", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform float uScale;
uniform float uBlack;
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    fragColor = vec4((c - uBlack) * uScale, 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, ev: Float, black: Float): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out)
            .texture("uIn", input)
            .set("uScale", Math.pow(2.0, ev.toDouble()).toFloat())
            .set("uBlack", black)
            .draw()
        return out
    }
}
