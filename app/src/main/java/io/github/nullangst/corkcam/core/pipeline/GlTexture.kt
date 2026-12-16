package io.github.nullangst.corkcam.core.pipeline

import android.opengl.GLES30
import java.nio.Buffer

/** A 2D texture with its own framebuffer, so any step can render into it. */
class GlTexture private constructor(
    val id: Int,
    val width: Int,
    val height: Int,
    val internalFormat: Int,
) {
    private var fbo = 0

    fun framebuffer(): Int {
        if (fbo == 0) {
            val ids = IntArray(1)
            GLES30.glGenFramebuffers(1, ids, 0)
            fbo = ids[0]
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, id, 0)
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            check(status == GLES30.GL_FRAMEBUFFER_COMPLETE) { "framebuffer incomplete: 0x${Integer.toHexString(status)}" }
        }
        return fbo
    }

    /** Builds the mip chain, used for cheap wide blurs and image means. */
    fun generateMipmaps() {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    }

    val mipLevels: Int get() = 32 - Integer.numberOfLeadingZeros(maxOf(width, height))

    fun release() {
        if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        GLES30.glDeleteTextures(1, intArrayOf(id), 0)
        fbo = 0
    }

    companion object {
        /** Linear-filtered RGBA16F, the format every intermediate step uses. */
        fun rgba16f(width: Int, height: Int): GlTexture =
            create(width, height, GLES30.GL_RGBA16F, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null, linear = true, mips = true)

        /** RGBA16F without mipmaps or filtering, for scratch passes read with texelFetch. */
        fun rgba16fPlain(width: Int, height: Int): GlTexture =
            create(width, height, GLES30.GL_RGBA16F, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null, linear = false)

        /** Two-channel half float scratch texture, half the memory of RGBA16F. */
        fun rg16f(width: Int, height: Int): GlTexture =
            create(width, height, GLES30.GL_RG16F, GLES30.GL_RG, GLES30.GL_HALF_FLOAT, null, linear = false)

        fun rgba8(width: Int, height: Int): GlTexture =
            create(width, height, GLES30.GL_RGBA8, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null, linear = true)

        fun r32f(width: Int, height: Int, data: Buffer?): GlTexture =
            create(width, height, GLES30.GL_R32F, GLES30.GL_RED, GLES30.GL_FLOAT, data, linear = false)

        fun rgba32fData(width: Int, height: Int, data: Buffer): GlTexture =
            create(width, height, GLES30.GL_RGBA32F, GLES30.GL_RGBA, GLES30.GL_FLOAT, data, linear = false)

        fun create(
            width: Int, height: Int, internalFormat: Int, format: Int, type: Int,
            data: Buffer?, linear: Boolean, mips: Boolean = false,
        ): GlTexture {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            if (mips && data == null) {
                val levels = 32 - Integer.numberOfLeadingZeros(maxOf(width, height))
                GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, levels, internalFormat, width, height)
            } else {
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, format, type, data)
            }
            val filter = if (linear) GLES30.GL_LINEAR else GLES30.GL_NEAREST
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, filter)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, filter)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GlContext.checkError("texture ${width}x$height")
            return GlTexture(ids[0], width, height, internalFormat)
        }
    }
}

/** A 3D texture holding a LUT. */
class GlTexture3d(val id: Int, val size: Int) {
    fun release() = GLES30.glDeleteTextures(1, intArrayOf(id), 0)

    companion object {
        fun fromLut(lut: io.github.nullangst.corkcam.core.luts.Lut3d): GlTexture3d {
            val n = lut.size
            val rgba = FloatArray(n * n * n * 4)
            for (i in 0 until n * n * n) {
                rgba[i * 4] = lut.data[i * 3]
                rgba[i * 4 + 1] = lut.data[i * 3 + 1]
                rgba[i * 4 + 2] = lut.data[i * 3 + 2]
                rgba[i * 4 + 3] = 1f
            }
            val buf = java.nio.ByteBuffer.allocateDirect(rgba.size * 4).order(java.nio.ByteOrder.nativeOrder())
            buf.asFloatBuffer().put(rgba)
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, ids[0])
            GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA16F, n, n, n, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, buf)
            for (p in intArrayOf(GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_TEXTURE_MAG_FILTER)) {
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_LINEAR)
            }
            for (p in intArrayOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_TEXTURE_WRAP_R)) {
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_CLAMP_TO_EDGE)
            }
            GlContext.checkError("lut texture")
            return GlTexture3d(ids[0], n)
        }
    }
}
