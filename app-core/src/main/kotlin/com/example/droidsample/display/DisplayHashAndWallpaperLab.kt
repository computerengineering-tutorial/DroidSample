package com.example.droidsample.display

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.app.wallpaper.WallpaperDescription
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.View
import android.view.displayhash.DisplayHash
import android.view.displayhash.DisplayHashManager
import android.view.displayhash.DisplayHashResultCallback
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Lab engine covering [DisplayHashManager] & [View.generateDisplayHash] (API 31+),
 * [WallpaperManager] telemetry, [WallpaperDescription] / [android.app.wallpaper.WallpaperInstance]
 * metadata (API 36), and [DreamService] capability inspection.
 */
class DisplayHashAndWallpaperLab(context: Context) {

    private val appContext = context.applicationContext
    private val displayHashManager: DisplayHashManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(DisplayHashManager::class.java)
        } else {
            null
        }
    private val wallpaperManager: WallpaperManager? = runCatching {
        WallpaperManager.getInstance(appContext)
    }.getOrNull()

    private var colorsListener: WallpaperManager.OnColorsChangedListener? = null

    private val _hashState = MutableStateFlow(DisplayHashState())

    /**
     * Observable state for [DisplayHashManager] algorithm discovery, generation, and verification.
     */
    val hashState: StateFlow<DisplayHashState> = _hashState.asStateFlow()

    private val _wallpaperState = MutableStateFlow(WallpaperAndDreamState())

    /**
     * Observable state for [WallpaperManager], [WallpaperDescription], and [DreamService] telemetry.
     */
    val wallpaperState: StateFlow<WallpaperAndDreamState> = _wallpaperState.asStateFlow()

    init {
        refreshDisplayHashSupport()
        refreshWallpaperAndDream()
    }

    /**
     * Queries [DisplayHashManager.getSupportedHashAlgorithms] on API 31+.
     */
    fun refreshDisplayHashSupport(): DisplayHashState {
        val mgr = displayHashManager
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || mgr == null) {
            val state = DisplayHashState(
                isSupported = false,
                lastHashSummary = "Requires Android 12+ (API 31+)",
            )
            _hashState.value = state
            return state
        }

        val algos = runCatching {
            mgr.supportedHashAlgorithms.toList().sorted()
        }.getOrDefault(emptyList())

        val selected = _hashState.value.selectedAlgorithm.takeIf { it in algos }
            ?: algos.firstOrNull().orEmpty()

        val updated = _hashState.value.copy(
            isSupported = algos.isNotEmpty(),
            supportedAlgorithms = algos,
            selectedAlgorithm = selected,
            lastError = null,
        )
        _hashState.value = updated
        return updated
    }

    /**
     * Selects the hash [algorithm] to use for subsequent [generateAndVerifyHash] calls.
     */
    fun selectHashAlgorithm(algorithm: String) {
        _hashState.value = _hashState.value.copy(selectedAlgorithm = algorithm)
    }

    /**
     * Calls [View.generateDisplayHash] on [targetView] and verifies the resulting [DisplayHash]
     * via [DisplayHashManager.verifyDisplayHash] (API 31+).
     */
    fun generateAndVerifyHash(targetView: View, bounds: Rect? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || displayHashManager == null) {
            _hashState.value = _hashState.value.copy(
                lastError = "DisplayHashManager requires Android 12+ (API 31+)",
            )
            return
        }
        val algo = _hashState.value.selectedAlgorithm.ifBlank {
            _hashState.value.supportedAlgorithms.firstOrNull().orEmpty()
        }
        if (algo.isBlank()) {
            _hashState.value = _hashState.value.copy(
                lastError = "No supported DisplayHash algorithm reported",
            )
            return
        }

        val executor = Executor { runnable -> Handler(Looper.getMainLooper()).post(runnable) }
        targetView.generateDisplayHash(
            algo,
            bounds,
            executor,
            object : DisplayHashResultCallback {
                override fun onDisplayHashResult(displayHash: DisplayHash) {
                    val verified = runCatching {
                        displayHashManager.verifyDisplayHash(displayHash)
                    }.getOrNull()

                    if (verified == null) {
                        _hashState.value = _hashState.value.copy(
                            lastHashSummary = "Generated ($algo), verification returned null",
                            lastError = "DisplayHash verification failed",
                        )
                        return
                    }

                    val hashHex = verified.imageHash.take(12).joinToString("") { "%02x".format(it) }
                    val boundsRect = verified.boundsInWindow
                    _hashState.value = _hashState.value.copy(
                        lastHashSummary = "Verified ${verified.hashAlgorithm} (${verified.imageHash.size} bytes)",
                        verifiedTimeMs = verified.timeMillis,
                        verifiedBounds = "[${boundsRect.left}, ${boundsRect.top}, ${boundsRect.right}, ${boundsRect.bottom}]",
                        verifiedAlgorithm = verified.hashAlgorithm,
                        verifiedImageHashHex = hashHex,
                        lastError = null,
                    )
                }

                override fun onDisplayHashError(errorCode: Int) {
                    _hashState.value = _hashState.value.copy(
                        lastError = "DisplayHash error: ${describeHashError(errorCode)}",
                    )
                }
            },
        )
    }

    /**
     * Refreshes [WallpaperManager], API 36 [WallpaperDescription], and [DreamService] metadata.
     */
    fun refreshWallpaperAndDream(): WallpaperAndDreamState {
        val wm = wallpaperManager
        if (wm == null) {
            val fallback = WallpaperAndDreamState(
                dreamServiceSummary = "${DreamService.SERVICE_INTERFACE} (${DreamService.DREAM_META_DATA})",
            )
            _wallpaperState.value = fallback
            return fallback
        }

        val supported = runCatching { wm.isWallpaperSupported }.getOrDefault(false)
        val allowed = runCatching { wm.isSetWallpaperAllowed }.getOrDefault(false)
        val sysId = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)
        val lockId = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_LOCK) }.getOrDefault(-1)
        val minW = runCatching { wm.desiredMinimumWidth }.getOrDefault(0)
        val minH = runCatching { wm.desiredMinimumHeight }.getOrDefault(0)

        val sysInfo = runCatching {
            wm.wallpaperInfo?.component?.flattenToShortString() ?: "Static / System Default"
        }.getOrDefault("Unavailable")

        val lockInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                wm.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component?.flattenToShortString()
                    ?: "Static / Same as System"
            }.getOrDefault("Unavailable")
        } else {
            "Requires API 34+"
        }

        val colorsSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                formatWallpaperColors(wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM))
            }.getOrDefault("Unavailable")
        } else {
            "Requires API 27+"
        }

        val descSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            buildSampleWallpaperDescriptionSummary()
        } else {
            "WallpaperDescription requires API 36+"
        }

        val dreamSummary = "Action: ${DreamService.SERVICE_INTERFACE} | Meta: ${DreamService.DREAM_META_DATA}"

        val updated = _wallpaperState.value.copy(
            isWallpaperSupported = supported,
            isSetWallpaperAllowed = allowed,
            systemWallpaperId = sysId,
            lockWallpaperId = lockId,
            desiredMinWidth = minW,
            desiredMinHeight = minH,
            systemWallpaperInfoLabel = sysInfo,
            lockWallpaperInfoLabel = lockInfo,
            systemColorsSummary = colorsSummary,
            wallpaperDescriptionSummary = descSummary,
            dreamServiceSummary = dreamSummary,
        )
        _wallpaperState.value = updated
        return updated
    }

    /**
     * Registers a [WallpaperManager.OnColorsChangedListener] on API 27+.
     */
    fun startObservingWallpaperColors() {
        val wm = wallpaperManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1 || colorsListener != null) return

        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            val current = _wallpaperState.value
            _wallpaperState.value = current.copy(
                systemColorsSummary = "which=$which: ${formatWallpaperColors(colors)}",
                colorChangeEventsCount = current.colorChangeEventsCount + 1,
            )
        }
        colorsListener = listener
        wm.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
    }

    /**
     * Unregisters the active [WallpaperManager.OnColorsChangedListener] if registered.
     */
    fun stopObservingWallpaperColors() {
        val wm = wallpaperManager ?: return
        val listener = colorsListener ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            wm.removeOnColorsChangedListener(listener)
        }
        colorsListener = null
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun buildSampleWallpaperDescriptionSummary(): String {
        val desc = WallpaperDescription.Builder()
            .setId("droidsample_lab_wp")
            .setTitle("DroidSample Lab Wallpaper")
            .setDescription(listOf("Interactive Android 16 WallpaperDescription"))
            .build()
        return "id=${desc.id}, title=${desc.title}, lines=${desc.description.size}"
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun formatWallpaperColors(colors: WallpaperColors?): String {
        if (colors == null) return "None"
        val primary = "#%06X".format(0xFFFFFF and colors.primaryColor.toArgb())
        val secondary = colors.secondaryColor?.let { "#%06X".format(0xFFFFFF and it.toArgb()) } ?: "None"
        return "Primary=$primary, Secondary=$secondary"
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun describeHashError(code: Int): String = when (code) {
        DisplayHashResultCallback.DISPLAY_HASH_ERROR_INVALID_BOUNDS -> "Invalid bounds"
        DisplayHashResultCallback.DISPLAY_HASH_ERROR_INVALID_HASH_ALGORITHM -> "Invalid hash algorithm"
        DisplayHashResultCallback.DISPLAY_HASH_ERROR_MISSING_WINDOW -> "Missing window"
        DisplayHashResultCallback.DISPLAY_HASH_ERROR_NOT_VISIBLE_ON_SCREEN -> "View not visible on screen"
        DisplayHashResultCallback.DISPLAY_HASH_ERROR_TOO_MANY_REQUESTS -> "Too many requests (throttled)"
        else -> "Unknown error ($code)"
    }
}
