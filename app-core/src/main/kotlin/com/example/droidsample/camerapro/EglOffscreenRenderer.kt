package com.example.droidsample.camerapro

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.Closeable

/**
 * Manages an [EGL14] + [EGLExt] offscreen PBuffer or [Surface]-backed GLES2 rendering context
 * with shader compilation, presentation timestamping, FPS tracking, and safe teardown.
 */
class EglOffscreenRenderer : Closeable {

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var glProgram: Int = 0

    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var isPBuffer: Boolean = true

    private var frameCount: Long = 0L
    private var fpsWindowStartNs: Long = 0L
    private var fpsWindowFrames: Long = 0L

    private val _contextInfo = MutableStateFlow<EglContextInfo?>(null)
    val contextInfo: StateFlow<EglContextInfo?> = _contextInfo.asStateFlow()

    private val _frameStats = MutableStateFlow(EglFrameStats())
    val frameStats: StateFlow<EglFrameStats> = _frameStats.asStateFlow()

    /**
     * Initializes an EGL14 context and surface. If [outputSurface] is null, creates an offscreen
     * PBuffer surface of [width] x [height].
     */
    fun initialize(
        width: Int = 1280,
        height: Int = 720,
        outputSurface: Surface? = null,
        vertexShaderSource: String = DEFAULT_VERTEX_SHADER,
        fragmentShaderSource: String = DEFAULT_FRAGMENT_SHADER
    ): CameraProResult<EglContextInfo> {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            release()
        }

        return try {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                return CameraProResult.Error("eglGetDisplay returned EGL_NO_DISPLAY")
            }

            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return CameraProResult.Error("eglInitialize failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            }
            eglDisplay = display

            val config = chooseEglConfig(display, isWindowSurface = outputSurface != null)
                ?: return CameraProResult.Error("No matching EGLConfig found").also { release() }

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (context == null || context == EGL14.EGL_NO_CONTEXT) {
                return CameraProResult.Error("eglCreateContext failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
                    .also { release() }
            }
            eglContext = context

            val surface = if (outputSurface != null) {
                isPBuffer = false
                val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
                EGL14.eglCreateWindowSurface(display, config, outputSurface, surfaceAttribs, 0)
            } else {
                isPBuffer = true
                val pbufferAttribs = intArrayOf(
                    EGL14.EGL_WIDTH, width,
                    EGL14.EGL_HEIGHT, height,
                    EGL14.EGL_NONE
                )
                EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            }

            if (surface == null || surface == EGL14.EGL_NO_SURFACE) {
                return CameraProResult.Error("eglCreateSurface failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
                    .also { release() }
            }
            eglSurface = surface
            surfaceWidth = width
            surfaceHeight = height

            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                return CameraProResult.Error("eglMakeCurrent failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
                    .also { release() }
            }

            glProgram = createGlProgram(vertexShaderSource, fragmentShaderSource)
            GLES20.glViewport(0, 0, width, height)

            val info = EglContextInfo(
                eglVendor = EGL14.eglQueryString(display, EGL14.EGL_VENDOR).orEmpty(),
                eglVersion = EGL14.eglQueryString(display, EGL14.EGL_VERSION).orEmpty(),
                eglExtensions = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS).orEmpty(),
                glRenderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty(),
                glVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty(),
                surfaceWidth = width,
                surfaceHeight = height,
                isPBuffer = isPBuffer,
                isActive = true
            )
            _contextInfo.value = info
            resetStats()
            CameraProResult.Success(info)
        } catch (e: Exception) {
            release()
            CameraProResult.Error("Failed to initialize EglOffscreenRenderer", e)
        }
    }

    /**
     * Renders a clear/shader pass, stamps [presentationTimeNs] via [EGLExt.eglPresentationTimeANDROID],
     * swaps buffers, and updates [frameStats].
     */
    fun renderFrame(
        presentationTimeNs: Long = System.nanoTime(),
        clearRed: Float = 0.05f,
        clearGreen: Float = 0.08f,
        clearBlue: Float = 0.12f,
        clearAlpha: Float = 1.0f
    ): CameraProResult<EglFrameStats> {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY ||
            eglSurface == EGL14.EGL_NO_SURFACE ||
            eglContext == EGL14.EGL_NO_CONTEXT
        ) {
            return CameraProResult.Error("EglOffscreenRenderer is not initialized")
        }

        return try {
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                return CameraProResult.Error("eglMakeCurrent failed during renderFrame")
            }

            GLES20.glClearColor(clearRed, clearGreen, clearBlue, clearAlpha)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            if (glProgram != 0) {
                GLES20.glUseProgram(glProgram)
            }

            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)

            val stats = updateFrameStats(presentationTimeNs)
            CameraProResult.Success(stats)
        } catch (e: Exception) {
            CameraProResult.Error("Failed to render EGL frame", e)
        }
    }

    /**
     * Compiles a GLES2 vertex or fragment shader and throws [IllegalStateException] on failure.
     */
    fun compileShader(shaderType: Int, source: String): Int {
        val shader = GLES20.glCreateShader(shaderType)
        if (shader == 0) {
            throw IllegalStateException("glCreateShader failed for type $shaderType")
        }
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Shader compilation failed: $log")
        }
        return shader
    }

    /**
     * Safely tears down GL program, EGL surface, EGL context, and EGL display.
     */
    fun release() {
        if (glProgram != 0) {
            GLES20.glDeleteProgram(glProgram)
            glProgram = 0
        }

        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }

        _contextInfo.value = _contextInfo.value?.copy(isActive = false)
    }

    override fun close() {
        release()
    }

    private fun chooseEglConfig(display: EGLDisplay, isWindowSurface: Boolean): EGLConfig? {
        val surfaceType = if (isWindowSurface) {
            EGL14.EGL_WINDOW_BIT
        } else {
            EGL14.EGL_PBUFFER_BIT
        }
        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, surfaceType,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val ok = EGL14.eglChooseConfig(display, attribList, 0, configs, 0, configs.size, numConfigs, 0)
        return if (ok && numConfigs[0] > 0) configs[0] else null
    }

    private fun createGlProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)

        val program = GLES20.glCreateProgram()
        if (program == 0) {
            GLES20.glDeleteShader(vertexShader)
            GLES20.glDeleteShader(fragmentShader)
            throw IllegalStateException("glCreateProgram failed")
        }

        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)

        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        if (linked[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw IllegalStateException("Program link failed: $log")
        }
        return program
    }

    private fun updateFrameStats(presentationTimeNs: Long): EglFrameStats {
        frameCount += 1L
        fpsWindowFrames += 1L

        if (fpsWindowStartNs == 0L) {
            fpsWindowStartNs = presentationTimeNs
        }

        val elapsedNs = (presentationTimeNs - fpsWindowStartNs).coerceAtLeast(0L)
        val currentFps = if (elapsedNs >= 500_000_000L) {
            val fps = (fpsWindowFrames * 1_000_000_000.0) / elapsedNs.toDouble()
            fpsWindowStartNs = presentationTimeNs
            fpsWindowFrames = 0L
            fps
        } else {
            _frameStats.value.estimatedFps
        }

        val stats = EglFrameStats(
            renderedFrames = frameCount,
            lastPresentationTimeNs = presentationTimeNs,
            estimatedFps = currentFps
        )
        _frameStats.value = stats
        return stats
    }

    private fun resetStats() {
        frameCount = 0L
        fpsWindowStartNs = 0L
        fpsWindowFrames = 0L
        _frameStats.value = EglFrameStats()
    }

    private companion object {
        const val DEFAULT_VERTEX_SHADER = """
            attribute vec4 aPosition;
            void main() {
                gl_Position = aPosition;
            }
        """

        const val DEFAULT_FRAGMENT_SHADER = """
            precision mediump float;
            void main() {
                gl_FragColor = vec4(0.1, 0.4, 0.7, 1.0);
            }
        """
    }
}
