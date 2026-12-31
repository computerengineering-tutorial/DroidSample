package com.example.droidsample.camerapro

import android.opengl.EGL14
import android.opengl.EGL15
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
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
     * PBuffer surface of [width] x [height]. When [preferEs3] is true, requests an OpenGL ES 3.0
     * context via [EGLExt] attributes, falling back to ES 2.0 if unavailable.
     */
    fun initialize(
        width: Int = 1280,
        height: Int = 720,
        outputSurface: Surface? = null,
        vertexShaderSource: String = DEFAULT_VERTEX_SHADER,
        fragmentShaderSource: String = DEFAULT_FRAGMENT_SHADER,
        preferEs3: Boolean = false
    ): CameraProResult<EglContextInfo> {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            release()
        }

        return try {
            EGL14.eglBindAPI(EGL14.EGL_OPENGL_ES_API)
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                return CameraProResult.Error("eglGetDisplay returned EGL_NO_DISPLAY")
            }

            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return CameraProResult.Error("eglInitialize failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            }
            eglDisplay = display

            val config = chooseEglConfig(display, isWindowSurface = outputSurface != null, preferEs3 = preferEs3)
                ?: return CameraProResult.Error("No matching EGLConfig found").also { release() }

            val contextAttribs = if (preferEs3) {
                intArrayOf(
                    EGLExt.EGL_CONTEXT_MAJOR_VERSION_KHR, 3,
                    EGLExt.EGL_CONTEXT_MINOR_VERSION_KHR, 0,
                    EGLExt.EGL_CONTEXT_FLAGS_KHR, 0,
                    EGL14.EGL_NONE
                )
            } else {
                intArrayOf(
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
                )
            }
            var context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if ((context == null || context == EGL14.EGL_NO_CONTEXT) && preferEs3) {
                val fallbackAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, fallbackAttribs, 0)
            }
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
     * Queries live [EGL14] and [EGLExt] state: bound API, current context/display/surface,
     * enumerated EGL configs, context/surface attributes, swap interval, GL/client barriers,
     * and native sync fence FD (API 33+).
     */
    fun inspectEglDiagnostics(): CameraProResult<EglDiagnosticsReport> {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY ||
            eglSurface == EGL14.EGL_NO_SURFACE ||
            eglContext == EGL14.EGL_NO_CONTEXT
        ) {
            return CameraProResult.Error("EglOffscreenRenderer is not initialized")
        }

        return try {
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
            val boundApi = EGL14.eglQueryAPI()
            val hasCurrentContext = EGL14.eglGetCurrentContext() != EGL14.EGL_NO_CONTEXT
            val hasCurrentDisplay = EGL14.eglGetCurrentDisplay() != EGL14.EGL_NO_DISPLAY
            val hasCurrentDrawSurface = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW) != EGL14.EGL_NO_SURFACE

            val valBuf = IntArray(1)
            EGL14.eglQueryContext(eglDisplay, eglContext, EGL14.EGL_CONTEXT_CLIENT_VERSION, valBuf, 0)
            val clientVersion = valBuf[0]
            EGL14.eglQueryContext(eglDisplay, eglContext, EGL14.EGL_CONTEXT_CLIENT_TYPE, valBuf, 0)
            val clientType = valBuf[0]

            EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_WIDTH, valBuf, 0)
            val queriedW = valBuf[0]
            EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_HEIGHT, valBuf, 0)
            val queriedH = valBuf[0]
            EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_RENDER_BUFFER, valBuf, 0)
            val renderBuffer = valBuf[0]
            EGL14.eglSurfaceAttrib(eglDisplay, eglSurface, EGL14.EGL_SWAP_BEHAVIOR, EGL14.EGL_BUFFER_PRESERVED)
            EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_SWAP_BEHAVIOR, valBuf, 0)
            val swapBehavior = valBuf[0]

            EGL14.eglSwapInterval(eglDisplay, 1)
            EGL14.eglWaitGL()
            EGL14.eglWaitClient()
            EGL14.eglWaitNative(EGL14.EGL_CORE_NATIVE_ENGINE)

            val totalCountBuf = IntArray(1)
            EGL14.eglGetConfigs(eglDisplay, null, 0, 0, totalCountBuf, 0)
            val totalConfigs = totalCountBuf[0].coerceAtLeast(0)
            val fetchCount = totalConfigs.coerceAtMost(6)
            val configs = arrayOfNulls<EGLConfig>(fetchCount)
            val fetchedBuf = IntArray(1)
            if (fetchCount > 0) {
                EGL14.eglGetConfigs(eglDisplay, configs, 0, fetchCount, fetchedBuf, 0)
            }
            val summaries = configs.take(fetchedBuf[0]).filterNotNull().map { cfg ->
                EglConfigSummary(
                    configId = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_CONFIG_ID),
                    redBits = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_RED_SIZE),
                    greenBits = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_GREEN_SIZE),
                    blueBits = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_BLUE_SIZE),
                    alphaBits = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_ALPHA_SIZE),
                    depthBits = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_DEPTH_SIZE),
                    stencilBits = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_STENCIL_SIZE),
                    surfaceTypeFlags = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_SURFACE_TYPE),
                    renderableTypeFlags = queryConfigAttrib(eglDisplay, cfg, EGL14.EGL_RENDERABLE_TYPE),
                )
            }

            val fenceStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                probeNativeFenceApi33(eglDisplay)
            } else {
                "SyncFence requires API 33+"
            }

            CameraProResult.Success(
                EglDiagnosticsReport(
                    boundApi = boundApi,
                    contextClientVersion = clientVersion,
                    contextClientType = clientType,
                    surfaceWidth = queriedW,
                    surfaceHeight = queriedH,
                    renderBuffer = renderBuffer,
                    swapBehavior = swapBehavior,
                    hasCurrentContext = hasCurrentContext,
                    hasCurrentDisplay = hasCurrentDisplay,
                    hasCurrentDrawSurface = hasCurrentDrawSurface,
                    totalConfigCount = totalConfigs,
                    sampleConfigs = summaries,
                    nativeFenceFdStatus = fenceStatus,
                )
            )
        } catch (e: Exception) {
            CameraProResult.Error("Failed to inspect EGL14 diagnostics", e)
        }
    }

    /**
     * Probes optional/legacy [EGL14] surface and texture-binding entry points safely without
     * mutating the active rendering surface.
     */
    fun probeAdvancedEglSurfaceOps(): CameraProResult<String> {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) {
            return CameraProResult.Error("EglOffscreenRenderer is not initialized")
        }
        return try {
            val cfg = chooseEglConfig(eglDisplay, isWindowSurface = false, preferEs3 = false)
            val emptyAttribs = intArrayOf(EGL14.EGL_NONE)
            val clientBuf = if (cfg != null) {
                runCatching {
                    EGL14.eglCreatePbufferFromClientBuffer(
                        eglDisplay,
                        EGL14.EGL_OPENVG_IMAGE,
                        0,
                        cfg,
                        emptyAttribs,
                        0
                    )
                }.getOrNull()
            } else null
            val pixmapSurf = if (cfg != null) {
                runCatching {
                    @Suppress("DEPRECATION")
                    EGL14.eglCreatePixmapSurface(eglDisplay, cfg, 0, emptyAttribs, 0)
                }.getOrNull()
            } else null

            val bindTexOk = EGL14.eglBindTexImage(eglDisplay, eglSurface, EGL14.EGL_BACK_BUFFER)
            val releaseTexOk = EGL14.eglReleaseTexImage(eglDisplay, eglSurface, EGL14.EGL_BACK_BUFFER)
            val copyOk = EGL14.eglCopyBuffers(eglDisplay, eglSurface, 0)
            val err = EGL14.eglGetError()

            if (clientBuf != null && clientBuf != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, clientBuf)
            }
            if (pixmapSurf != null && pixmapSurf != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, pixmapSurf)
            }

            CameraProResult.Success(
                "clientBuf=${clientBuf != null && clientBuf != EGL14.EGL_NO_SURFACE}, " +
                    "pixmap=${pixmapSurf != null && pixmapSurf != EGL14.EGL_NO_SURFACE}, " +
                    "bindTex=$bindTexOk, releaseTex=$releaseTexOk, copyBuf=$copyOk, lastErr=0x${Integer.toHexString(err)}"
            )
        } catch (e: Exception) {
            CameraProResult.Error("Failed probing advanced EGL14 surface ops", e)
        }
    }

    /**
     * Probes [EGL15] platform display, fence sync (`eglCreateSync`, `eglGetSyncAttrib`,
     * `eglWaitSync`, `eglClientWaitSync`, `eglDestroySync`), and `EGLImage` creation/destruction.
     */
    fun probeEgl15Ops(): CameraProResult<Egl15ProbeReport> {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY ||
            eglSurface == EGL14.EGL_NO_SURFACE ||
            eglContext == EGL14.EGL_NO_CONTEXT
        ) {
            return CameraProResult.Error("EglOffscreenRenderer is not initialized")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return CameraProResult.Unsupported("EGL15 probe requires API 26+")
        }
        return try {
            CameraProResult.Success(probeEgl15OpsApi26())
        } catch (t: Throwable) {
            CameraProResult.Error("EGL15 probe failed: ${t.message}", t)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun probeEgl15OpsApi26(): Egl15ProbeReport {
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        val platformDisplay = runCatching {
            EGL15.eglGetPlatformDisplay(
                EGL15.EGL_PLATFORM_ANDROID_KHR,
                EGL14.EGL_DEFAULT_DISPLAY.toLong(),
                longArrayOf(EGL14.EGL_NONE.toLong()),
                0
            )
        }.getOrNull()
        val platformDisplayValid = platformDisplay != null && platformDisplay != EGL15.EGL_NO_DISPLAY

        val sync = EGL15.eglCreateSync(
            eglDisplay,
            EGL15.EGL_SYNC_FENCE,
            longArrayOf(EGL14.EGL_NONE.toLong()),
            0
        )
        val syncCreated = sync != null && sync != EGL15.EGL_NO_SYNC
        var syncType = -1
        var syncStatus = -1
        var syncCondition = -1
        var waitSyncOk = false
        var clientWaitStr = "N/A"
        var syncDestroyed = false

        if (syncCreated) {
            val out = LongArray(1)
            if (EGL15.eglGetSyncAttrib(eglDisplay, sync, EGL15.EGL_SYNC_TYPE, out, 0)) {
                syncType = out[0].toInt()
            }
            if (EGL15.eglGetSyncAttrib(eglDisplay, sync, EGL15.EGL_SYNC_STATUS, out, 0)) {
                syncStatus = out[0].toInt()
            }
            if (EGL15.eglGetSyncAttrib(eglDisplay, sync, EGL15.EGL_SYNC_CONDITION, out, 0)) {
                syncCondition = out[0].toInt()
            }
            waitSyncOk = EGL15.eglWaitSync(eglDisplay, sync, 0)
            val waitRes = EGL15.eglClientWaitSync(
                eglDisplay,
                sync,
                EGL15.EGL_SYNC_FLUSH_COMMANDS_BIT,
                1_000_000L
            )
            clientWaitStr = when (waitRes) {
                EGL15.EGL_CONDITION_SATISFIED -> "EGL_CONDITION_SATISFIED"
                EGL15.EGL_TIMEOUT_EXPIRED -> "EGL_TIMEOUT_EXPIRED"
                else -> "0x${Integer.toHexString(waitRes)}"
            }
            syncDestroyed = EGL15.eglDestroySync(eglDisplay, sync)
        }

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        var eglImageStatus = "Texture gen failed"
        if (texId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                4,
                4,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                null
            )
            val image = EGL15.eglCreateImage(
                eglDisplay,
                eglContext,
                EGL15.EGL_GL_TEXTURE_2D,
                texId.toLong(),
                longArrayOf(
                    EGL15.EGL_GL_TEXTURE_LEVEL.toLong(), 0L,
                    EGL15.EGL_IMAGE_PRESERVED.toLong(), EGL14.EGL_TRUE.toLong(),
                    EGL14.EGL_NONE.toLong()
                ),
                0
            )
            eglImageStatus = if (image != null && image != EGL15.EGL_NO_IMAGE) {
                val destroyed = EGL15.eglDestroyImage(eglDisplay, image)
                "Created & destroyed=$destroyed"
            } else {
                "EGL_NO_IMAGE (err=0x${Integer.toHexString(EGL14.eglGetError())})"
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            GLES20.glDeleteTextures(1, texIds, 0)
        }

        return Egl15ProbeReport(
            platformDisplayValid = platformDisplayValid,
            syncCreated = syncCreated,
            syncType = syncType,
            syncStatus = syncStatus,
            syncCondition = syncCondition,
            clientWaitResult = clientWaitStr,
            waitSyncOk = waitSyncOk,
            syncDestroyed = syncDestroyed,
            eglImageStatus = eglImageStatus
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun probeNativeFenceApi33(display: EGLDisplay): String {
        return try {
            val sync = EGL15.eglCreateSync(
                display,
                EGLExt.EGL_SYNC_NATIVE_FENCE_ANDROID,
                longArrayOf(EGL14.EGL_NONE.toLong()),
                0
            )
            if (sync == null || sync == EGL15.EGL_NO_SYNC) {
                "EGL_SYNC_NATIVE_FENCE_ANDROID unsupported (err=0x${Integer.toHexString(EGL14.eglGetError())})"
            } else {
                val fence = EGLExt.eglDupNativeFenceFDANDROID(display, sync)
                val valid = fence.isValid
                fence.close()
                EGL15.eglDestroySync(display, sync)
                "SyncFence duplicated (isValid=$valid)"
            }
        } catch (t: Throwable) {
            "Native fence probe unavailable: ${t.message}"
        }
    }

    private fun queryConfigAttrib(display: EGLDisplay, config: EGLConfig, attrib: Int): Int {
        val out = IntArray(1)
        return if (EGL14.eglGetConfigAttrib(display, config, attrib, out, 0)) out[0] else -1
    }

    /**
     * Safely tears down GL program, EGL surface, EGL context, EGL display, and thread state.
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
            EGL14.eglReleaseThread()
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }

        _contextInfo.value = _contextInfo.value?.copy(isActive = false)
    }

    override fun close() {
        release()
    }

    private fun chooseEglConfig(
        display: EGLDisplay,
        isWindowSurface: Boolean,
        preferEs3: Boolean
    ): EGLConfig? {
        val surfaceType = if (isWindowSurface) {
            EGL14.EGL_WINDOW_BIT
        } else {
            EGL14.EGL_PBUFFER_BIT
        }
        val renderable = if (preferEs3) {
            EGLExt.EGL_OPENGL_ES3_BIT_KHR
        } else {
            EGL14.EGL_OPENGL_ES2_BIT
        }
        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, renderable,
            EGL14.EGL_SURFACE_TYPE, surfaceType,
            EGLExt.EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val ok = EGL14.eglChooseConfig(display, attribList, 0, configs, 0, configs.size, numConfigs, 0)
        if (ok && numConfigs[0] > 0) return configs[0]

        val fallbackAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, surfaceType,
            EGL14.EGL_NONE
        )
        val fallbackOk = EGL14.eglChooseConfig(display, fallbackAttribs, 0, configs, 0, configs.size, numConfigs, 0)
        return if (fallbackOk && numConfigs[0] > 0) configs[0] else null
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
