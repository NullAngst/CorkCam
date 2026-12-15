package io.github.nullangst.corkcam.core.pipeline

import android.opengl.GLES30

/**
 * A full-screen fragment program. Each pipeline step owns one. The vertex
 * shader draws a single triangle covering the target; `vUv` runs 0..1 with
 * y following image rows (row 0 at v = 0).
 */
class GlProgram(name: String, fragment: String) {

    private val program: Int
    private val locations = HashMap<String, Int>()
    private var nextUnit = 0

    init {
        val vs = compile(GLES30.GL_VERTEX_SHADER, VERTEX, "$name.vert")
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragment, "$name.frag")
        program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "link failed for $name: ${GLES30.glGetProgramInfoLog(program)}" }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
    }

    private fun loc(name: String): Int = locations.getOrPut(name) { GLES30.glGetUniformLocation(program, name) }

    /** Starts a draw into [target]. Set uniforms and textures after this, then call [draw]. */
    fun begin(target: GlTexture): GlProgram {
        GLES30.glUseProgram(program)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.framebuffer())
        GLES30.glViewport(0, 0, target.width, target.height)
        nextUnit = 0
        set("uOutSize", target.width.toFloat(), target.height.toFloat())
        return this
    }

    fun texture(name: String, tex: GlTexture): GlProgram {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + nextUnit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.id)
        GLES30.glUniform1i(loc(name), nextUnit)
        nextUnit++
        set("${name}Size", tex.width.toFloat(), tex.height.toFloat())
        return this
    }

    fun texture3d(name: String, tex: GlTexture3d): GlProgram {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + nextUnit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, tex.id)
        GLES30.glUniform1i(loc(name), nextUnit)
        nextUnit++
        return this
    }

    fun set(name: String, v: Float): GlProgram { GLES30.glUniform1f(loc(name), v); return this }
    fun set(name: String, a: Float, b: Float): GlProgram { GLES30.glUniform2f(loc(name), a, b); return this }
    fun set(name: String, a: Float, b: Float, c: Float): GlProgram { GLES30.glUniform3f(loc(name), a, b, c); return this }
    fun set(name: String, a: Float, b: Float, c: Float, d: Float): GlProgram { GLES30.glUniform4f(loc(name), a, b, c, d); return this }
    fun seti(name: String, v: Int): GlProgram { GLES30.glUniform1i(loc(name), v); return this }
    fun seti4(name: String, v: IntArray): GlProgram { GLES30.glUniform4i(loc(name), v[0], v[1], v[2], v[3]); return this }
    fun setArray(name: String, v: FloatArray): GlProgram { GLES30.glUniform1fv(loc(name), v.size, v, 0); return this }

    /** Uploads a row-major 3x3 matrix; GLSL wants column-major, so it is transposed. */
    fun mat3(name: String, rowMajor: FloatArray): GlProgram {
        GLES30.glUniformMatrix3fv(loc(name), 1, true, rowMajor, 0)
        return this
    }

    fun draw() {
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GlContext.checkError("draw")
    }

    private fun compile(type: Int, src: String, label: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "compile failed for $label: ${GLES30.glGetShaderInfoLog(s)}" }
        return s
    }

    companion object {
        private const val VERTEX = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""
    }
}
