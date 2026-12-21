package io.github.ezn24.droidcar.render

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Shared OpenGL ES 2.0 shader sources and buffer helpers used by [DualDisplayComposer]. */
internal object ComposerGlSupport {
    const val ASSIST_GLOW_FRAGMENT = """
    precision mediump float;
    uniform vec4 uGlow;
    void main() {
        vec2 uv = gl_FragCoord.xy / uGlow.xy;
        vec2 edge = min(uv, 1.0 - uv) * uGlow.xy;
        float d = min(edge.x, edge.y) / min(uGlow.x, uGlow.y);
        float t = 6.2831853 * uGlow.z;
        float wave = 0.5 + 0.5 * sin(6.28 * uv.x + 4.2 * uv.y - 3.0 * t);
        float crest = 0.5 + 0.5 * cos(9.1 * uv.x - 5.4 * uv.y + 5.0 * t);
        vec3 blue = mix(vec3(0.04, 0.82, 1.0), vec3(0.23, 0.31, 1.0), wave);
        vec3 rose = mix(vec3(0.58, 0.24, 1.0), vec3(1.0, 0.29, 0.55), wave);
        vec3 rgb = mix(blue, rose, smoothstep(0.08, 0.98, crest));
        float spread = (0.025 + 0.047 * wave * crest) * (0.55 + 0.45 * uGlow.w);
        float halo = 1.0 - smoothstep(0.0, spread, d);
        float core = 1.0 - smoothstep(0.001, 0.009, d);
        float alpha = (0.55 * halo * halo + 0.45 * core) * uGlow.w;
        gl_FragColor = vec4(mix(rgb, vec3(1.0), 0.20 * core) * alpha, alpha);
    }
    """

    private val OES_FRAGMENT =
        """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        varying vec2 vTexCoord;
        uniform samplerExternalOES uTexture;
        uniform int uClipEnabled;
        uniform vec4 uClipRect;
        uniform vec4 uClipRadii;
        uniform float uAlpha;
        void main() {
            if (uClipEnabled == 1) {
                vec2 p = gl_FragCoord.xy;
                vec2 mid = (uClipRect.xy + uClipRect.zw) * 0.5;
                float r = p.y > mid.y ? (p.x < mid.x ? uClipRadii.x : uClipRadii.y)
                                      : (p.x < mid.x ? uClipRadii.z : uClipRadii.w);
                if (r > 0.0) {
                    vec2 c = clamp(p, uClipRect.xy + vec2(r), uClipRect.zw - vec2(r));
                    if (distance(p, c) > r) discard;
                }
            }
            gl_FragColor = texture2D(uTexture, vTexCoord) * uAlpha;
        }
        """.trimIndent()

    private val TEXTURE_2D_FRAGMENT =
        """
        precision mediump float;
        varying vec2 vTexCoord;
        uniform sampler2D uTexture;
        uniform float uAlpha;
        void main() {
            gl_FragColor = texture2D(uTexture, vTexCoord) * uAlpha;
        }
        """.trimIndent()

    private val SHARED_VERTEX =
        """
        attribute vec2 aPos;
        attribute vec2 aTexCoord;
        uniform mat4 uSTMatrix;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = vec4(aPos, 0.0, 1.0);
            vTexCoord = (uSTMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
        }
        """.trimIndent()

    fun buildProgram(
        tag: String,
        oes: Boolean,
        fragmentOverride: String? = null,
    ): Int {
        val fragment = fragmentOverride ?: if (oes) OES_FRAGMENT else TEXTURE_2D_FRAGMENT

        fun compile(
            type: Int,
            source: String,
        ): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                Log.e(tag, "GLSL compile failed (type=$type): ${GLES20.glGetShaderInfoLog(shader)}")
                GLES20.glDeleteShader(shader)
                throw IllegalStateException("GLSL compile type=$type")
            }
            return shader
        }

        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, SHARED_VERTEX))
        GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
        GLES20.glLinkProgram(program)
        return program
    }

    fun fillVertexBuffer(
        buffer: FloatBuffer,
        vararg values: Float,
    ): FloatBuffer {
        buffer.clear()
        buffer.put(values)
        buffer.position(0)
        return buffer
    }

    fun floatBuffer(vararg values: Float): FloatBuffer =
        ByteBuffer
            .allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(values)
                position(0)
            }

    fun checkEgl(
        tag: String,
        ok: Boolean,
        stage: String,
    ) {
        if (!ok) {
            Log.e(tag, "EGL failed: $stage")
            throw IllegalStateException("EGL $stage")
        }
    }
}
