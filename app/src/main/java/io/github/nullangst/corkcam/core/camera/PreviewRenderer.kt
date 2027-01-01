package io.github.nullangst.corkcam.core.camera

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.view.Surface
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.pipeline.ViewfinderLut
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** Viewfinder overlays, set from the camera screen. */
data class ViewfinderOptions(
    val zebras: Boolean = false,
    val peaking: Boolean = true,
    val histogram: Boolean = true,
)

/**
 * Draws camera preview frames into the viewfinder, through the color table of
 * the loaded film in [look], so framing happens with close to the final
 * colors; zebras and focus peaking are drawn on top. Every few frames a small
 * copy is read back for the histogram, and [picture] reads one on request.
 */
class PreviewRenderer(
    private val onSurface: (Surface, SurfaceTexture) -> Unit,
    private val onHistogram: (IntArray) -> Unit,
    private val requestRender: () -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var options = ViewfinderOptions()
    /** The film's colors, or null to show the camera's own. */
    @Volatile var look: ViewfinderLut? = null
    private var shownLook: ViewfinderLut? = null

    private var program = 0
    private var oesTex = 0
    private var lookTex = 0
    private var surfaceTexture: SurfaceTexture? = null
    private val transform = FloatArray(16)
    private var viewW = 1
    private var viewH = 1
    private var frame = 0L
    private var histFbo = 0
    private var histTex = 0
    private val pictures = ConcurrentLinkedQueue<(PreviewPicture) -> Unit>()
    private val histBuf = ByteBuffer.allocateDirect(HIST_W * HIST_H * 4).order(ByteOrder.nativeOrder())

    /** Asks for a small still of the next frame in the camera's own colors. [onReady] runs on the GL thread. */
    fun picture(onReady: (PreviewPicture) -> Unit) {
        pictures += onReady
        requestRender()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        oesTex = ids[0]
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        program = link(VERTEX, FRAGMENT)

        // Always bound, since a sampler without a texture is undefined even when the shader skips it.
        GLES30.glGenTextures(1, ids, 0)
        lookTex = ids[0]
        shownLook = null
        upload(ViewfinderLut(1, ByteArray(4)))

        GLES30.glGenTextures(1, ids, 0)
        histTex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, histTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, HIST_W, HIST_H, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glGenFramebuffers(1, ids, 0)
        histFbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, histFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, histTex, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        val st = SurfaceTexture(oesTex)
        st.setDefaultBufferSize(PREVIEW_W, PREVIEW_H)
        st.setOnFrameAvailableListener { requestRender() }
        surfaceTexture = st
        onSurface(Surface(st), st)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width
        viewH = height
    }

    override fun onDrawFrame(gl: GL10?) {
        val st = surfaceTexture ?: return
        st.updateTexImage()
        st.getTransformMatrix(transform)
        val o = options
        look?.let { if (it !== shownLook) { upload(it); shownLook = it } }
        draw(0, viewW, viewH, o)
        frame++
        if (o.histogram && frame % 8 == 0L) {
            draw(histFbo, HIST_W, HIST_H, o.copy(zebras = false, peaking = false))
            histBuf.position(0)
            // draw() leaves the screen bound, and reading that would only measure its bottom left corner.
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, histFbo)
            GLES30.glReadPixels(0, 0, HIST_W, HIST_H, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, histBuf)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            val bins = IntArray(64)
            for (i in 0 until HIST_W * HIST_H) {
                val r = histBuf.get(i * 4).toInt() and 0xff
                val g = histBuf.get(i * 4 + 1).toInt() and 0xff
                val b = histBuf.get(i * 4 + 2).toInt() and 0xff
                bins[((r * 54 + g * 183 + b * 19) shr 8) shr 2]++
            }
            onHistogram(bins)
        }
        if (pictures.isNotEmpty()) {
            val p = readPicture()
            while (true) {
                val onReady = pictures.poll() ?: break
                onReady(p)
            }
        }
    }

    private fun readPicture(): PreviewPicture {
        val w = Constants.PREVIEW_PICTURE_WIDTH
        val h = (w * viewH / viewW).coerceAtLeast(1)
        val ids = IntArray(2)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glGenFramebuffers(1, ids, 1)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, ids[1])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, ids[0], 0)
        draw(ids[1], w, h, ViewfinderOptions(zebras = false, peaking = false), withLook = false)
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, ids[1])
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDeleteFramebuffers(1, ids, 1)
        GLES30.glDeleteTextures(1, ids, 0)
        return PreviewPicture.fromGl(w, h) { buf.get(it) }
    }

    private fun upload(l: ViewfinderLut) {
        val buf = ByteBuffer.allocateDirect(l.rgba.size).order(ByteOrder.nativeOrder()).put(l.rgba)
        buf.position(0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lookTex)
        for (p in intArrayOf(GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_TEXTURE_MAG_FILTER)) {
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_LINEAR)
        }
        for (p in intArrayOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_TEXTURE_WRAP_R)) {
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_CLAMP_TO_EDGE)
        }
        GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA8, l.size, l.size, l.size, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
    }

    private fun draw(fbo: Int, w: Int, h: Int, o: ViewfinderOptions, withLook: Boolean = true) {
        val crop = PreviewCrop(viewW.toFloat(), viewH.toFloat())
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTex"), 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uTransform"), 1, false, transform, 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uKeep"), crop.keepX, crop.keepY)
        val film = withLook && look != null && shownLook != null
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lookTex)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uLut"), 1)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uLutSize"), (shownLook?.size ?: 1).toFloat())
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uLook"), if (film) 1 else 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uZebra"), if (o.zebras) 1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uPeak"), if (o.peaking) 1 else 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uTexel"), 1f / PREVIEW_W, 1f / PREVIEW_H)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uTime"), (frame % 600) / 600f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun release() {
        surfaceTexture?.release()
        surfaceTexture = null
    }

    private fun link(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, src)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "preview shader: ${GLES30.glGetShaderInfoLog(s)}" }
            return s
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        return p
    }

    companion object {
        const val PREVIEW_W = 1920
        const val PREVIEW_H = 1440
        private const val HIST_W = 128
        private const val HIST_H = 96

        private const val VERTEX = """#version 300 es
uniform mat4 uTransform;
uniform vec2 uKeep;
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = (uTransform * vec4((p - 0.5) * uKeep + 0.5, 0.0, 1.0)).xy;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

        private const val FRAGMENT = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision mediump float;
precision mediump sampler3D;
uniform samplerExternalOES uTex;
uniform sampler3D uLut;
uniform float uLutSize;
uniform int uLook;
uniform int uZebra;
uniform int uPeak;
uniform vec2 uTexel;
uniform float uTime;
in vec2 vUv;
out vec4 fragColor;
float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
void main() {
    vec3 src = texture(uTex, vUv).rgb;
    vec3 c = src;
    if (uLook == 1) c = texture(uLut, (clamp(src, 0.0, 1.0) * (uLutSize - 1.0) + 0.5) / uLutSize).rgb;
    if (uPeak == 1) {
        float l = luma(texture(uTex, vUv + vec2(uTexel.x, 0.0)).rgb) - luma(texture(uTex, vUv - vec2(uTexel.x, 0.0)).rgb);
        float m = luma(texture(uTex, vUv + vec2(0.0, uTexel.y)).rgb) - luma(texture(uTex, vUv - vec2(0.0, uTexel.y)).rgb);
        if (abs(l) + abs(m) > 0.35) c = vec3(1.0, 0.25, 0.1);
    }
    if (uZebra == 1 && max(src.r, max(src.g, src.b)) > 0.98) {
        float s = fract((gl_FragCoord.x + gl_FragCoord.y) / 16.0 + uTime);
        if (s < 0.5) c = vec3(0.0);
    }
    fragColor = vec4(c, 1.0);
}
"""
    }
}
