package io.github.nullangst.corkcam.core.pipeline.steps

import android.graphics.Bitmap
import android.opengl.GLES30
import io.github.nullangst.corkcam.core.pipeline.GlProgram
import io.github.nullangst.corkcam.core.pipeline.GlTexture
import io.github.nullangst.corkcam.core.pipeline.GlslCommon
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class OutputSpace { SRGB, DISPLAY_P3 }

/**
 * Step 17: display-linear Rec.2020 to sRGB or Display P3 (both with the sRGB
 * transfer curve), then read back: as a Bitmap for previews, or in row strips
 * of 16-bit values for PNG and JPG export so a full frame never sits in memory as floats.
 */
object OutputEncode {

    private val program by lazy {
        GlProgram(
            "output", GlslCommon.HEADER + GlslCommon.COLOR + """
uniform sampler2D uIn;
uniform int uSpace;
void main() {
    vec3 c = texelFetch(uIn, ivec2(gl_FragCoord.xy), 0).rgb;
    vec3 lin = uSpace == 1 ? REC2020_TO_P3 * c : REC2020_TO_SRGB * c;
    fragColor = vec4(srgbEncode(clamp(lin, 0.0, 1.0)), 1.0);
}
"""
        )
    }

    fun encode(input: GlTexture, space: OutputSpace, eightBit: Boolean): GlTexture {
        val out = if (eightBit) GlTexture.rgba8(input.width, input.height) else GlTexture.rgba16f(input.width, input.height)
        program.begin(out).texture("uIn", input).seti("uSpace", if (space == OutputSpace.DISPLAY_P3) 1 else 0).draw()
        return out
    }

    /** An RGBA8 texture's bytes, row 0 first. */
    fun readRgba8(tex8: GlTexture): ByteArray = ByteArray(tex8.width * tex8.height * 4).also { read8(tex8).get(it) }

    private fun read8(tex8: GlTexture): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(tex8.width * tex8.height * 4).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, tex8.framebuffer())
        GLES30.glReadPixels(0, 0, tex8.width, tex8.height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        buf.position(0)
        return buf
    }

    /** Reads an RGBA8 texture into an ARGB_8888 bitmap, row 0 on top. */
    fun toBitmap(tex8: GlTexture): Bitmap {
        val buf = read8(tex8)
        val bmp = Bitmap.createBitmap(tex8.width, tex8.height, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(buf)
        return bmp
    }

    /**
     * Reads [rows] rows starting at [y0] from an encoded RGBA16F texture as
     * 16-bit RGB values (0..65535), three per pixel.
     */
    fun readRows16(tex: GlTexture, y0: Int, rows: Int): IntArray {
        val n = tex.width * rows
        val buf = ByteBuffer.allocateDirect(n * 16).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, tex.framebuffer())
        GLES30.glReadPixels(0, y0, tex.width, rows, GLES30.GL_RGBA, GLES30.GL_FLOAT, buf)
        buf.position(0)
        val f = buf.asFloatBuffer()
        val out = IntArray(n * 3)
        for (i in 0 until n) {
            out[i * 3] = (f.get(i * 4).coerceIn(0f, 1f) * 65535f + 0.5f).toInt()
            out[i * 3 + 1] = (f.get(i * 4 + 1).coerceIn(0f, 1f) * 65535f + 0.5f).toInt()
            out[i * 3 + 2] = (f.get(i * 4 + 2).coerceIn(0f, 1f) * 65535f + 0.5f).toInt()
        }
        return out
    }
}
