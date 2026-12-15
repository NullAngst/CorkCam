package io.github.nullangst.corkcam.core.pipeline.steps

import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon

/** Step 5: white-balanced camera RGB to linear Rec.2020. */
object CameraToWorking {

    private val program by lazy {
        GlProgram(
            "camera_to_working", GlslCommon.HEADER + """
uniform sampler2D uIn;
uniform mat3 uM;
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    fragColor = vec4(uM * c, 1.0);
}
"""
        )
    }

    fun run(input: GlTexture, rowMajor: FloatArray): GlTexture {
        val out = GlTexture.rgba16f(input.width, input.height)
        program.begin(out).texture("uIn", input).mat3("uM", rowMajor).draw()
        return out
    }
}
