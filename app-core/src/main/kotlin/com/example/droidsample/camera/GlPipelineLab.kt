package com.example.droidsample.camera

import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.media.ImageReader
import android.media.ImageWriter
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.Locale

/**
 * Snapshot of OpenGL ES 2.0 and OES extension capabilities queried from an offscreen EGL context.
 *
 * @property vendor GL_VENDOR string.
 * @property renderer GL_RENDERER string.
 * @property version GL_VERSION string.
 * @property shadingLanguageVersion GL_SHADING_LANGUAGE_VERSION string.
 * @property maxTextureSize Maximum 2D texture dimension (`GL_MAX_TEXTURE_SIZE`).
 * @property maxRenderbufferSize Maximum renderbuffer dimension (`GL_MAX_RENDERBUFFER_SIZE`).
 * @property hasExternalOes Whether `GL_OES_EGL_image_external` is listed in `GL_EXTENSIONS`.
 * @property hasOesFbo Whether `GL_OES_framebuffer_object` is listed in `GL_EXTENSIONS`.
 * @property hasAnisotropicFilter Whether `GL_EXT_texture_filter_anisotropic` is listed.
 * @property precisionRange Shader high-float precision range and bits.
 * @property extensionCount Number of advertised GL extensions.
 */
data class GlCapabilitiesSnapshot(
    val vendor: String,
    val renderer: String,
    val version: String,
    val shadingLanguageVersion: String,
    val maxTextureSize: Int,
    val maxRenderbufferSize: Int,
    val hasExternalOes: Boolean,
    val hasOesFbo: Boolean,
    val hasAnisotropicFilter: Boolean,
    val precisionRange: String,
    val extensionCount: Int
)

/**
 * Result of executing an offscreen GLES20 FBO + VBO/IBO + mipmap + blend/stencil/depth render pass.
 *
 * @property width Offscreen render target width in pixels.
 * @property height Offscreen render target height in pixels.
 * @property fboComplete Whether `glCheckFramebufferStatus` returned `GL_FRAMEBUFFER_COMPLETE`.
 * @property programValidated Whether `glValidateProgram` succeeded.
 * @property activeAttributes Active vertex attribute names reported by `glGetActiveAttrib`.
 * @property activeUniforms Active uniform names reported by `glGetActiveUniform`.
 * @property centerPixelRgba Center pixel RGBA bytes read back via `glReadPixels`.
 * @property glError Final `glGetError` code after the pass.
 * @property oesProbeStatus Summary of `GLES11Ext` OES FBO/extension probe.
 */
data class FboOffscreenResult(
    val width: Int,
    val height: Int,
    val fboComplete: Boolean,
    val programValidated: Boolean,
    val activeAttributes: List<String>,
    val activeUniforms: List<String>,
    val centerPixelRgba: String,
    val glError: Int,
    val oesProbeStatus: String
)

/**
 * Report produced by exercising [android.graphics.Matrix] 2D, affine, and perspective transforms.
 *
 * @property isIdentity Whether the identity baseline check returned true.
 * @property isAffine Whether the composed transform remains affine.
 * @property rectStaysRect Whether axis-aligned rectangles remain axis-aligned.
 * @property invertSucceeded Whether matrix inversion succeeded.
 * @property polyToPolySucceeded Whether `setPolyToPoly` perspective warp succeeded.
 * @property mappedRadius Mapped unit radius after scale/rotate/skew.
 * @property mappedRectSummary Mapped [RectF] bounds after transformation.
 * @property valuesSummary Formatted 3x3 matrix values from `getValues`.
 * @property shortString Compact string from `Matrix.toShortString`.
 * @property dumpText Full dump output from `Matrix.dump`.
 */
data class MatrixTransformReport(
    val isIdentity: Boolean,
    val isAffine: Boolean,
    val rectStaysRect: Boolean,
    val invertSucceeded: Boolean,
    val polyToPolySucceeded: Boolean,
    val mappedRadius: Float,
    val mappedRectSummary: String,
    val valuesSummary: String,
    val shortString: String,
    val dumpText: String
)

/**
 * Probe result from attaching an [ImageWriter] to an [ImageReader] surface and queuing a frame.
 *
 * @property width Configured writer width.
 * @property height Configured writer height.
 * @property maxImages Configured max images.
 * @property format Pixel format reported by `ImageWriter.getFormat`.
 * @property hardwareBufferFormat HardwareBuffer format on API 28+, or -1.
 * @property dataSpace DataSpace reported on API 33+, or -1.
 * @property usage HardwareBuffer usage flags on API 28+, or 0L.
 * @property imageQueued Whether `dequeueInputImage` + `queueInputImage` succeeded.
 * @property imageReleasedCallbackFired Whether `OnImageReleasedListener` fired.
 */
data class ImageWriterProbeResult(
    val width: Int,
    val height: Int,
    val maxImages: Int,
    val format: Int,
    val hardwareBufferFormat: Int,
    val dataSpace: Int,
    val usage: Long,
    val imageQueued: Boolean,
    val imageReleasedCallbackFired: Boolean
)

/**
 * Summary of [SurfaceView] configuration applied by [GlPipelineLab.configureSurfaceView].
 *
 * @property zOrderMediaOverlay Whether media overlay Z-order was requested.
 * @property zOrderOnTop Whether top Z-order was requested.
 * @property isSecure Whether `setSecure` was enabled.
 * @property surfaceLifecycleMode Lifecycle mode applied on API 34+, or -1.
 * @property desiredHdrHeadroom Requested HDR headroom on API 34+.
 * @property compositionOrder Composition order on API 36+, or 0.
 * @property hasSurfaceControl Whether `getSurfaceControl` returned non-null on API 29+.
 * @property hasHostToken Whether `getHostToken` returned non-null on API 29+.
 */
data class SurfaceViewConfigReport(
    val zOrderMediaOverlay: Boolean,
    val zOrderOnTop: Boolean,
    val isSecure: Boolean,
    val surfaceLifecycleMode: Int,
    val desiredHdrHeadroom: Float,
    val compositionOrder: Int,
    val hasSurfaceControl: Boolean,
    val hasHostToken: Boolean
)

/**
 * OpenGL ES 2.0 / GLES11Ext offscreen pipeline, [Matrix] transform, [SurfaceView] configuration,
 * and [ImageWriter] diagnostic lab for the camera domain.
 */
object GlPipelineLab {

    private const val TAG = "GlPipelineLab"

    private const val VERTEX_SHADER_SRC = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        uniform mat3 uTexMatrix;
        uniform vec4 uColorTint;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vec3 tc = uTexMatrix * vec3(aTexCoord, 1.0);
            vTexCoord = tc.xy;
        }
    """

    private const val FRAGMENT_SHADER_SRC = """
        precision mediump float;
        uniform sampler2D uTexture;
        uniform vec4 uColorTint;
        uniform int uUseTint;
        uniform mat2 uColorMix;
        varying vec2 vTexCoord;
        void main() {
            vec4 texel = texture2D(uTexture, vTexCoord);
            if (uUseTint > 0) {
                vec2 mixed = uColorMix * texel.rg;
                gl_FragColor = vec4(mixed.x, mixed.y, texel.b, 1.0) * uColorTint;
            } else {
                gl_FragColor = texel;
            }
        }
    """

    /**
     * Queries OpenGL ES 2.0 and OES extension capabilities inside a temporary offscreen EGL14 context.
     */
    fun queryGlCapabilities(): GlCapabilitiesSnapshot {
        return withOffscreenEglContext(16, 16) {
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "Unknown"
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Unknown"
            val version = GLES20.glGetString(GLES20.GL_VERSION) ?: "Unknown"
            val glsl = GLES20.glGetString(GLES20.GL_SHADING_LANGUAGE_VERSION) ?: "Unknown"
            val extensions = GLES20.glGetString(GLES20.GL_EXTENSIONS) ?: ""

            val maxTex = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
            val maxRb = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_RENDERBUFFER_SIZE, maxRb, 0)

            val boolBuf = BooleanArray(1)
            GLES20.glGetBooleanv(GLES20.GL_DEPTH_WRITEMASK, boolBuf, 0)
            val floatBuf = FloatArray(2)
            GLES20.glGetFloatv(GLES20.GL_ALIASED_LINE_WIDTH_RANGE, floatBuf, 0)

            val range = IntArray(2)
            val precision = IntArray(1)
            GLES20.glGetShaderPrecisionFormat(GLES20.GL_FRAGMENT_SHADER, GLES20.GL_HIGH_FLOAT, range, 0, precision, 0)

            val extList = extensions.split(' ').filter { it.isNotBlank() }
            GlCapabilitiesSnapshot(
                vendor = vendor,
                renderer = renderer,
                version = version,
                shadingLanguageVersion = glsl,
                maxTextureSize = maxTex[0],
                maxRenderbufferSize = maxRb[0],
                hasExternalOes = extensions.contains("GL_OES_EGL_image_external"),
                hasOesFbo = extensions.contains("GL_OES_framebuffer_object"),
                hasAnisotropicFilter = extensions.contains("GL_EXT_texture_filter_anisotropic"),
                precisionRange = "[-2^${range[0]}, 2^${range[1]}] (${precision[0]} bits)",
                extensionCount = extList.size
            )
        }
    }

    /**
     * Executes an offscreen GLES20 FBO + renderbuffer + VBO/IBO + mipmap + blend/stencil/depth
     * render pass and reads back the center pixel via `glReadPixels`. Also probes `GLES11Ext`
     * constants and OES extension entry points safely.
     */
    fun runOffscreenFboPass(width: Int = 64, height: Int = 64): FboOffscreenResult {
        val w = width.coerceIn(16, 256)
        val h = height.coerceIn(16, 256)
        return withOffscreenEglContext(w, h) {
            val fbos = IntArray(1)
            val rbs = IntArray(1)
            val texs = IntArray(2)
            val buffers = IntArray(2)

            GLES20.glGenFramebuffers(1, fbos, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[0])

            GLES20.glGenTextures(2, texs, 0)
            val colorTex = texs[0]
            val srcTex = texs[1]

            // Configure destination FBO color attachment texture
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTex)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_MIRRORED_REPEAT)
            GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR.toFloat())
            GLES20.glTexParameterfv(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, floatArrayOf(GLES20.GL_LINEAR.toFloat()), 0)
            GLES20.glTexParameteriv(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, intArrayOf(GLES20.GL_CLAMP_TO_EDGE), 0)

            val texParamI = IntArray(1)
            val texParamF = FloatArray(1)
            GLES20.glGetTexParameteriv(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, texParamI, 0)
            GLES20.glGetTexParameterfv(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, texParamF, 0)

            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, colorTex, 0)

            // Depth/stencil renderbuffer
            GLES20.glGenRenderbuffers(1, rbs, 0)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rbs[0])
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, w, h)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, rbs[0])

            val rbParam = IntArray(1)
            GLES20.glGetRenderbufferParameteriv(GLES20.GL_RENDERBUFFER, GLES20.GL_RENDERBUFFER_WIDTH, rbParam, 0)
            val fboAttachParam = IntArray(1)
            GLES20.glGetFramebufferAttachmentParameteriv(
                GLES20.GL_FRAMEBUFFER,
                GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE,
                fboAttachParam,
                0
            )
            val fboStatus = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            val isFbo = GLES20.glIsFramebuffer(fbos[0])
            val isRb = GLES20.glIsRenderbuffer(rbs[0])
            val isTex = GLES20.glIsTexture(colorTex)

            // Source 4x4 texture with sub-image update & mipmaps
            val srcPixels = ByteBuffer.allocateDirect(4 * 4 * 4).order(ByteOrder.nativeOrder())
            repeat(16) {
                srcPixels.put(200.toByte()).put(120.toByte()).put(60.toByte()).put(255.toByte())
            }
            srcPixels.position(0)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 4, 4, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, srcPixels)
            srcPixels.position(0)
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 4, 4, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, srcPixels)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)

            // Compile & link program with introspection
            val vShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER_SRC)
            val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_SRC)
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vShader)
            GLES20.glAttachShader(program, fShader)
            GLES20.glBindAttribLocation(program, 0, "aPosition")
            GLES20.glBindAttribLocation(program, 1, "aTexCoord")
            GLES20.glLinkProgram(program)
            GLES20.glValidateProgram(program)
            val validBuf = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_VALIDATE_STATUS, validBuf, 0)
            val isProg = GLES20.glIsProgram(program)
            val isVShader = GLES20.glIsShader(vShader)
            val attachedCount = IntArray(1)
            val attachedShaders = IntArray(2)
            GLES20.glGetAttachedShaders(program, 2, attachedCount, 0, attachedShaders, 0)
            val shaderSrc = GLES20.glGetShaderSource(vShader) ?: ""

            // Introspect active attributes & uniforms
            val attrCount = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_ACTIVE_ATTRIBUTES, attrCount, 0)
            val activeAttrs = (0 until attrCount[0]).map { idx ->
                val size = IntArray(1)
                val type = IntArray(1)
                GLES20.glGetActiveAttrib(program, idx, size, 0, type, 0)
            }
            val uniCount = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_ACTIVE_UNIFORMS, uniCount, 0)
            val activeUnis = (0 until uniCount[0]).map { idx ->
                val size = IntArray(1)
                val type = IntArray(1)
                GLES20.glGetActiveUniform(program, idx, size, 0, type, 0)
            }

            // VBO & IBO setup
            val quadVerts = floatArrayOf(
                -1f, -1f, 0f, 0f,
                1f, -1f, 1f, 0f,
                1f, 1f, 1f, 1f,
                -1f, 1f, 0f, 1f
            )
            val quadIndices = shortArrayOf(0, 1, 2, 0, 2, 3)
            val vboBuf: FloatBuffer = ByteBuffer.allocateDirect(quadVerts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(quadVerts)
                position(0)
            }
            val iboBuf: ShortBuffer = ByteBuffer.allocateDirect(quadIndices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(quadIndices)
                position(0)
            }
            GLES20.glGenBuffers(2, buffers, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, quadVerts.size * 4, vboBuf, GLES20.GL_STATIC_DRAW)
            vboBuf.position(0)
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, quadVerts.size * 4, vboBuf)
            val bufParam = IntArray(1)
            GLES20.glGetBufferParameteriv(GLES20.GL_ARRAY_BUFFER, GLES20.GL_BUFFER_SIZE, bufParam, 0)
            val isVbo = GLES20.glIsBuffer(buffers[0])

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, quadIndices.size * 2, iboBuf, GLES20.GL_DYNAMIC_DRAW)

            // Configure blend, scissor, cull, depth, stencil, hint
            GLES20.glViewport(0, 0, w, h)
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
            GLES20.glScissor(0, 0, w, h)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendColor(0.5f, 0.5f, 0.5f, 1f)
            GLES20.glBlendEquation(GLES20.GL_FUNC_ADD)
            GLES20.glBlendEquationSeparate(GLES20.GL_FUNC_ADD, GLES20.GL_FUNC_ADD)
            GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ONE, GLES20.GL_ZERO)
            GLES20.glColorMask(true, true, true, true)
            GLES20.glCullFace(GLES20.GL_BACK)
            GLES20.glFrontFace(GLES20.GL_CCW)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            GLES20.glDepthMask(true)
            GLES20.glDepthRangef(0f, 1f)
            GLES20.glClearDepthf(1f)
            GLES20.glClearStencil(0)
            GLES20.glEnable(GLES20.GL_STENCIL_TEST)
            GLES20.glStencilFunc(GLES20.GL_ALWAYS, 1, 0xFF)
            GLES20.glStencilFuncSeparate(GLES20.GL_FRONT, GLES20.GL_ALWAYS, 1, 0xFF)
            GLES20.glStencilMask(0xFF)
            GLES20.glStencilMaskSeparate(GLES20.GL_FRONT, 0xFF)
            GLES20.glStencilOp(GLES20.GL_KEEP, GLES20.GL_KEEP, GLES20.GL_REPLACE)
            GLES20.glStencilOpSeparate(GLES20.GL_FRONT, GLES20.GL_KEEP, GLES20.GL_KEEP, GLES20.GL_REPLACE)
            GLES20.glPolygonOffset(1f, 1f)
            GLES20.glSampleCoverage(1f, false)
            GLES20.glLineWidth(1f)
            GLES20.glHint(GLES20.GL_GENERATE_MIPMAP_HINT, GLES20.GL_NICEST)
            val scissorEnabled = GLES20.glIsEnabled(GLES20.GL_SCISSOR_TEST)

            GLES20.glClearColor(0.1f, 0.2f, 0.3f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT or GLES20.GL_STENCIL_BUFFER_BIT)

            GLES20.glUseProgram(program)
            val tintLoc = GLES20.glGetUniformLocation(program, "uColorTint")
            val useTintLoc = GLES20.glGetUniformLocation(program, "uUseTint")
            val texMatLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
            val colorMixLoc = GLES20.glGetUniformLocation(program, "uColorMix")
            val texLoc = GLES20.glGetUniformLocation(program, "uTexture")

            GLES20.glUniform4f(tintLoc, 1f, 0.9f, 0.8f, 1f)
            GLES20.glUniform1i(useTintLoc, 1)
            GLES20.glUniform1i(texLoc, 0)
            GLES20.glUniformMatrix3fv(texMatLoc, 1, false, floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f), 0)
            GLES20.glUniformMatrix2fv(colorMixLoc, 1, false, floatArrayOf(1f, 0f, 0f, 1f), 0)

            val uniformReadF = FloatArray(4)
            val uniformReadI = IntArray(1)
            if (tintLoc >= 0) GLES20.glGetUniformfv(program, tintLoc, uniformReadF, 0)
            if (useTintLoc >= 0) GLES20.glGetUniformiv(program, useTintLoc, uniformReadI, 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)

            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 16, 0)
            GLES20.glEnableVertexAttribArray(1)
            GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 16, 8)
            val attrIv = IntArray(1)
            val attrFv = FloatArray(4)
            GLES20.glGetVertexAttribiv(0, GLES20.GL_VERTEX_ATTRIB_ARRAY_ENABLED, attrIv, 0)
            GLES20.glGetVertexAttribfv(0, GLES20.GL_CURRENT_VERTEX_ATTRIB, attrFv, 0)

            GLES20.glDrawElements(GLES20.GL_TRIANGLES, 6, GLES20.GL_UNSIGNED_SHORT, 0)
            GLES20.glDisableVertexAttribArray(0)
            GLES20.glDisableVertexAttribArray(1)
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glDisable(GLES20.GL_STENCIL_TEST)
            GLES20.glDisable(GLES20.GL_BLEND)

            // CopyTexSubImage2D & ReadPixels
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
            GLES20.glCopyTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 0, 0, 4, 4)

            val pixelBuf = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(w / 2, h / 2, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf)
            GLES20.glFlush()
            GLES20.glFinish()

            val r = pixelBuf.get(0).toInt() and 0xFF
            val g = pixelBuf.get(1).toInt() and 0xFF
            val b = pixelBuf.get(2).toInt() and 0xFF
            val a = pixelBuf.get(3).toInt() and 0xFF
            val err = GLES20.glGetError()

            val oesStatus = probeOesExtensions()

            // Cleanup
            GLES20.glDetachShader(program, vShader)
            GLES20.glDetachShader(program, fShader)
            GLES20.glDeleteShader(vShader)
            GLES20.glDeleteShader(fShader)
            GLES20.glDeleteProgram(program)
            GLES20.glReleaseShaderCompiler()
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
            GLES20.glDeleteBuffers(2, buffers, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
            GLES20.glDeleteRenderbuffers(1, rbs, 0)
            GLES20.glDeleteFramebuffers(1, fbos, 0)
            GLES20.glDeleteTextures(2, texs, 0)

            Log.d(
                TAG,
                "FBO pass: isFbo=$isFbo isRb=$isRb isTex=$isTex isVbo=$isVbo isProg=$isProg isShader=$isVShader scissor=$scissorEnabled srcLen=${shaderSrc.length}"
            )

            FboOffscreenResult(
                width = w,
                height = h,
                fboComplete = fboStatus == GLES20.GL_FRAMEBUFFER_COMPLETE,
                programValidated = validBuf[0] == GLES20.GL_TRUE,
                activeAttributes = activeAttrs,
                activeUniforms = activeUnis,
                centerPixelRgba = "rgba($r, $g, $b, $a)",
                glError = err,
                oesProbeStatus = oesStatus
            )
        }
    }

    /**
     * Exercises [Matrix] 2D affine, inversion, `mapPoints`, `mapVectors`, `mapRect`, `mapRadius`,
     * and `setPolyToPoly` perspective transforms, returning a [MatrixTransformReport].
     */
    fun runMatrixTransformLab(scale: Float = 1.5f, rotationDeg: Float = 30f): MatrixTransformReport {
        val identityCheck = Matrix()
        identityCheck.set(Matrix.IDENTITY_MATRIX)
        val isIdentity = identityCheck.isIdentity

        val matrix = Matrix()
        matrix.reset()
        matrix.setTranslate(12f, 24f)
        matrix.preScale(scale, scale)
        matrix.postRotate(rotationDeg, 100f, 100f)
        matrix.postSkew(0.05f, 0.0f)

        val helper = Matrix()
        helper.setSinCos(0.5f, 0.866f)
        matrix.preConcat(helper)
        matrix.postConcat(Matrix.IDENTITY_MATRIX)

        val isAffine = matrix.isAffine
        val rectStaysRect = matrix.rectStaysRect()

        val inverted = Matrix()
        val invertOk = matrix.invert(inverted)

        val pts = floatArrayOf(0f, 0f, 100f, 100f)
        matrix.mapPoints(pts)
        val vecs = floatArrayOf(1f, 0f, 0f, 1f)
        matrix.mapVectors(vecs)
        val mappedRect = RectF(0f, 0f, 100f, 100f)
        matrix.mapRect(mappedRect)
        val mappedRadius = matrix.mapRadius(10f)

        val polyMatrix = Matrix()
        val srcPoly = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)
        val dstPoly = floatArrayOf(10f, 5f, 95f, 12f, 100f, 95f, 0f, 100f)
        val polyOk = polyMatrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)

        val values = FloatArray(9)
        polyMatrix.getValues(values)
        val restored = Matrix()
        restored.setValues(values)

        val sw = StringWriter()
        polyMatrix.dump(PrintWriter(sw))

        val valuesSummary = String.format(
            Locale.US,
            "sx=%.3f kx=%.3f tx=%.1f | ky=%.3f sy=%.3f ty=%.1f | p0=%.4f p1=%.4f p2=%.3f",
            values[Matrix.MSCALE_X],
            values[Matrix.MSKEW_X],
            values[Matrix.MTRANS_X],
            values[Matrix.MSKEW_Y],
            values[Matrix.MSCALE_Y],
            values[Matrix.MTRANS_Y],
            values[Matrix.MPERSP_0],
            values[Matrix.MPERSP_1],
            values[Matrix.MPERSP_2]
        )
        val rectSummary = String.format(
            Locale.US,
            "[%.1f, %.1f, %.1f, %.1f]",
            mappedRect.left,
            mappedRect.top,
            mappedRect.right,
            mappedRect.bottom
        )

        return MatrixTransformReport(
            isIdentity = isIdentity,
            isAffine = isAffine,
            rectStaysRect = rectStaysRect,
            invertSucceeded = invertOk,
            polyToPolySucceeded = polyOk,
            mappedRadius = mappedRadius,
            mappedRectSummary = rectSummary,
            valuesSummary = valuesSummary,
            shortString = restored.toShortString(),
            dumpText = sw.toString().trim()
        )
    }

    /**
     * Probes [ImageWriter] by attaching it to an [ImageReader] target surface, dequeuing an input
     * image, queuing it back, and reading format/usage/dataspace metadata.
     */
    fun probeImageWriter(width: Int = 64, height: Int = 64, maxImages: Int = 3): ImageWriterProbeResult {
        val reader = ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, maxImages)
        var writer: ImageWriter? = null
        var callbackFired = false
        return try {
            writer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ImageWriter.newInstance(reader.surface, maxImages, ImageFormat.YUV_420_888)
            } else {
                ImageWriter.newInstance(reader.surface, maxImages)
            }
            writer.setOnImageReleasedListener(
                { callbackFired = true },
                Handler(Looper.getMainLooper())
            )
            val queued = try {
                val img = writer.dequeueInputImage()
                writer.queueInputImage(img)
                true
            } catch (e: Exception) {
                Log.w(TAG, "ImageWriter dequeue/queue skipped", e)
                false
            }
            val hwFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                writer.hardwareBufferFormat
            } else {
                -1
            }
            val dataSpace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                writer.dataSpace
            } else {
                -1
            }
            val usage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                writer.usage
            } else {
                0L
            }
            ImageWriterProbeResult(
                width = writer.width,
                height = writer.height,
                maxImages = writer.maxImages,
                format = writer.format,
                hardwareBufferFormat = hwFormat,
                dataSpace = dataSpace,
                usage = usage,
                imageQueued = queued,
                imageReleasedCallbackFired = callbackFired
            )
        } finally {
            writer?.close()
            reader.close()
        }
    }

    /**
     * Applies [SurfaceView] Z-order, security, clip bounds, HDR headroom (API 34+), lifecycle
     * (API 34+), and composition order (API 36+) settings and returns a [SurfaceViewConfigReport].
     */
    fun configureSurfaceView(
        surfaceView: SurfaceView,
        zOrderMediaOverlay: Boolean = true,
        zOrderOnTop: Boolean = false,
        isSecure: Boolean = false,
        hdrHeadroom: Float = 1.0f,
        compositionOrder: Int = 0
    ): SurfaceViewConfigReport {
        surfaceView.holder
        surfaceView.setZOrderMediaOverlay(zOrderMediaOverlay)
        surfaceView.setZOrderOnTop(zOrderOnTop)
        surfaceView.setSecure(isSecure)
        surfaceView.visibility = View.VISIBLE
        surfaceView.clipBounds = if (surfaceView.width > 0 && surfaceView.height > 0) {
            Rect(0, 0, surfaceView.width, surfaceView.height)
        } else {
            null
        }

        var lifecycleMode = -1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            lifecycleMode = SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_VISIBILITY
            surfaceView.setSurfaceLifecycle(lifecycleMode)
            surfaceView.setDesiredHdrHeadroom(hdrHeadroom.coerceAtLeast(1.0f))
        }

        var compOrder = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            surfaceView.compositionOrder = compositionOrder
            compOrder = surfaceView.compositionOrder
            surfaceView.clearChildSurfacePackage()
            surfaceView.childSurfacePackage
        }

        var hasControl = false
        var hasHostToken = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasControl = surfaceView.surfaceControl != null
            @Suppress("DEPRECATION")
            hasHostToken = surfaceView.hostToken != null
        }

        return SurfaceViewConfigReport(
            zOrderMediaOverlay = zOrderMediaOverlay,
            zOrderOnTop = zOrderOnTop,
            isSecure = isSecure,
            surfaceLifecycleMode = lifecycleMode,
            desiredHdrHeadroom = hdrHeadroom,
            compositionOrder = compOrder,
            hasSurfaceControl = hasControl,
            hasHostToken = hasHostToken
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @Suppress("unused")
    private fun querySurfaceLifecycleName(mode: Int): String {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> when (mode) {
                SurfaceView.SURFACE_LIFECYCLE_DEFAULT -> "DEFAULT"
                SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT -> "FOLLOWS_ATTACHMENT"
                SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_VISIBILITY -> "FOLLOWS_VISIBILITY"
                else -> "MODE_$mode"
            }
            else -> "UNSUPPORTED"
        }
    }

    private fun probeOesExtensions(): String {
        val ext = GLES20.glGetString(GLES20.GL_EXTENSIONS) ?: ""
        val hasOesFbo = ext.contains("GL_OES_framebuffer_object")
        val oesTarget = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        val oesBinding = GLES11Ext.GL_TEXTURE_BINDING_EXTERNAL_OES
        val oesFboConst = GLES11Ext.GL_FRAMEBUFFER_OES
        val oesRbConst = GLES11Ext.GL_RENDERBUFFER_OES
        val oesAttachConst = GLES11Ext.GL_COLOR_ATTACHMENT0_OES
        val oesCompleteConst = GLES11Ext.GL_FRAMEBUFFER_COMPLETE_OES

        return if (hasOesFbo) {
            try {
                val fbo = IntArray(1)
                val rb = IntArray(1)
                GLES11Ext.glGenFramebuffersOES(1, fbo, 0)
                GLES11Ext.glBindFramebufferOES(oesFboConst, fbo[0])
                GLES11Ext.glGenRenderbuffersOES(1, rb, 0)
                GLES11Ext.glBindRenderbufferOES(oesRbConst, rb[0])
                GLES11Ext.glRenderbufferStorageOES(oesRbConst, GLES11Ext.GL_RGBA8_OES, 16, 16)
                GLES11Ext.glFramebufferRenderbufferOES(oesFboConst, oesAttachConst, oesRbConst, rb[0])
                val status = GLES11Ext.glCheckFramebufferStatusOES(oesFboConst)
                val isFbo = GLES11Ext.glIsFramebufferOES(fbo[0])
                val isRb = GLES11Ext.glIsRenderbufferOES(rb[0])
                GLES11Ext.glBindFramebufferOES(oesFboConst, 0)
                GLES11Ext.glDeleteRenderbuffersOES(1, rb, 0)
                GLES11Ext.glDeleteFramebuffersOES(1, fbo, 0)
                "OES FBO ok=$isFbo rb=$isRb status=${status == oesCompleteConst} target=0x${oesTarget.toString(16)} bind=0x${oesBinding.toString(16)}"
            } catch (t: Throwable) {
                "OES FBO unavailable (${t.javaClass.simpleName})"
            }
        } else {
            "GL_OES_framebuffer_object not advertised (target=0x${oesTarget.toString(16)})"
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun <T> withOffscreenEglContext(width: Int, height: Int, block: () -> T): T {
        val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(display, version, 0, version, 1)

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_STENCIL_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        val config = configs[0] ?: error("No matching EGLConfig for GLES2 pbuffer")

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val context: EGLContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE)
        val surface: EGLSurface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)

        EGL14.eglMakeCurrent(display, surface, surface, context)
        return try {
            block()
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
    }
}
