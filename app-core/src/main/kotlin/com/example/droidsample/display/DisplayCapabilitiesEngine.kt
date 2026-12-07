package com.example.droidsample.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.HdrConversionMode
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.RoundedCorner
import android.view.Surface
import android.view.WindowManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale
import java.util.concurrent.Executor

/**
 * Inspects connected displays, refresh-rate modes, HDR capabilities, ARR / frame-rate
 * suggestions (API 36), overlay support (API 35+), [DisplayMetrics], and [WindowManager]
 * window bounds via [DisplayManager].
 */
class DisplayCapabilitiesEngine(context: Context) {

    private val appContext = context.applicationContext
    private val displayManager =
        appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private val _state = MutableStateFlow(DisplayCapabilitiesState())

    /**
     * Latest snapshot of connected displays and current window bounds.
     */
    val state: StateFlow<DisplayCapabilitiesState> = _state.asStateFlow()

    init {
        refresh()
    }

    /**
     * Re-queries all displays, presentation displays, HDR conversion mode,
     * frame-rate preference, and current window bounds, updating [state].
     */
    fun refresh(): DisplayCapabilitiesState {
        val manager = displayManager
        if (manager == null) {
            val errorState = DisplayCapabilitiesState(
                displays = emptyList(),
                currentWindowBounds = getCurrentWindowBounds(),
                lastUpdatedTimestampMs = System.currentTimeMillis(),
                errorMessage = "DisplayManager service is unavailable"
            )
            _state.value = errorState
            return errorState
        }

        val snapshots = manager.displays.map { display -> buildDisplaySnapshot(display) }
        val presentationCount = runCatching {
            manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).size
        }.getOrDefault(0)
        val hdrConversionLabel = resolveHdrConversionMode(manager)
        val matchFrameRateLabel = resolveMatchContentFrameRate(manager)

        val updated = DisplayCapabilitiesState(
            displays = snapshots,
            currentWindowBounds = getCurrentWindowBounds(),
            presentationDisplayCount = presentationCount,
            hdrConversionModeLabel = hdrConversionLabel,
            matchContentFrameRateLabel = matchFrameRateLabel,
            lastUpdatedTimestampMs = System.currentTimeMillis(),
            errorMessage = null
        )
        _state.value = updated
        return updated
    }

    /**
     * Queries a single display by [displayId] via [DisplayManager.getDisplay].
     */
    fun queryDisplayById(displayId: Int): DisplayInfoSnapshot? {
        val display = displayManager?.getDisplay(displayId) ?: return null
        return buildDisplaySnapshot(display)
    }

    /**
     * Observes display additions, removals, and configuration changes via [DisplayManager.DisplayListener]
     * (using event-filtered [DisplayManager.registerDisplayListener] on API 35+).
     */
    fun observeDisplays(): Flow<DisplayCapabilitiesState> = callbackFlow {
        val manager = displayManager
        if (manager == null) {
            trySend(
                DisplayCapabilitiesState(
                    errorMessage = "DisplayManager service is unavailable",
                    lastUpdatedTimestampMs = System.currentTimeMillis()
                )
            )
            close()
            return@callbackFlow
        }

        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                trySend(refresh())
            }

            override fun onDisplayRemoved(displayId: Int) {
                trySend(refresh())
            }

            override fun onDisplayChanged(displayId: Int) {
                trySend(refresh())
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val eventMask = DisplayManager.EVENT_TYPE_DISPLAY_ADDED or
                DisplayManager.EVENT_TYPE_DISPLAY_REMOVED or
                DisplayManager.EVENT_TYPE_DISPLAY_CHANGED or
                DisplayManager.EVENT_TYPE_DISPLAY_REFRESH_RATE or
                DisplayManager.EVENT_TYPE_DISPLAY_STATE
            val executor = Executor { runnable -> Handler(Looper.getMainLooper()).post(runnable) }
            manager.registerDisplayListener(executor, eventMask, listener)
        } else {
            manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        }
        trySend(refresh())

        awaitClose {
            manager.unregisterDisplayListener(listener)
        }
    }

    /**
     * Returns current window bounds using [WindowManager.getCurrentWindowMetrics] on API 30+,
     * falling back to [DisplayMetrics] on API 24-29.
     */
    fun getCurrentWindowBounds(): HingeBounds? {
        val wm = windowManager ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getCurrentWindowBoundsApi30(wm)
        } else {
            getCurrentWindowBoundsLegacy(wm)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun getCurrentWindowBoundsApi30(wm: WindowManager): HingeBounds {
        val bounds = wm.currentWindowMetrics.bounds
        return HingeBounds(
            left = bounds.left,
            top = bounds.top,
            right = bounds.right,
            bottom = bounds.bottom
        )
    }

    @Suppress("DEPRECATION")
    private fun getCurrentWindowBoundsLegacy(wm: WindowManager): HingeBounds {
        val metrics = DisplayMetrics()
        val display = wm.defaultDisplay ?: return HingeBounds(0, 0, 0, 0)
        display.getMetrics(metrics)
        return HingeBounds(
            left = 0,
            top = 0,
            right = metrics.widthPixels,
            bottom = metrics.heightPixels
        )
    }

    private fun resolveHdrConversionMode(manager: DisplayManager): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return "Requires API 34+"
        }
        return runCatching {
            val mode = manager.hdrConversionMode
            when (mode.conversionMode) {
                HdrConversionMode.HDR_CONVERSION_PASSTHROUGH -> "Passthrough"
                HdrConversionMode.HDR_CONVERSION_SYSTEM -> "System"
                HdrConversionMode.HDR_CONVERSION_FORCE -> "Force (type=${mode.preferredHdrOutputType})"
                HdrConversionMode.HDR_CONVERSION_UNSUPPORTED -> "Unsupported"
                else -> "Mode ${mode.conversionMode}"
            }
        }.getOrDefault("Unavailable")
    }

    private fun resolveMatchContentFrameRate(manager: DisplayManager): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "Requires API 31+"
        }
        return when (manager.matchContentFrameRateUserPreference) {
            DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS -> "Always"
            DisplayManager.MATCH_CONTENT_FRAMERATE_SEAMLESSS_ONLY -> "Seamless Only"
            DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER -> "Never"
            else -> "Unknown"
        }
    }

    private fun buildDisplaySnapshot(display: Display): DisplayInfoSnapshot {
        val metrics = resolveDisplayMetrics(display)
        val activeMode = display.mode
        val supportedModes = display.supportedModes.map { mode ->
            val altRates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mode.alternativeRefreshRates.toList()
            } else {
                emptyList()
            }
            val hdrTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                mode.supportedHdrTypes.map { mapHdrType(it) }.distinct()
            } else {
                emptyList()
            }
            DisplayModeSnapshot(
                modeId = mode.modeId,
                physicalWidthPx = mode.physicalWidth,
                physicalHeightPx = mode.physicalHeight,
                refreshRateHz = mode.refreshRate,
                alternativeRefreshRates = altRates,
                supportedHdrTypes = hdrTypes,
            )
        }
        val supportedRefreshRates = supportedModes
            .map { it.refreshRateHz }
            .distinct()
            .sortedDescending()

        val widthPx = if (activeMode.physicalWidth > 0) activeMode.physicalWidth else metrics.widthPixels
        val heightPx = if (activeMode.physicalHeight > 0) activeMode.physicalHeight else metrics.heightPixels

        val minimalPostProcessing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { display.isMinimalPostProcessingSupported }.getOrDefault(false)
        } else {
            false
        }

        val hasArr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            runCatching { display.hasArrSupport() }.getOrDefault(false)
        } else {
            false
        }

        val suggestedNormal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            runCatching { display.getSuggestedFrameRate(Display.FRAME_RATE_CATEGORY_NORMAL) }.getOrDefault(0f)
        } else {
            0f
        }

        val suggestedHigh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            runCatching { display.getSuggestedFrameRate(Display.FRAME_RATE_CATEGORY_HIGH) }.getOrDefault(0f)
        } else {
            0f
        }

        val hdrSdrAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { display.isHdrSdrRatioAvailable }.getOrDefault(false)
        } else {
            false
        }

        val hdrSdrRatio = if (hdrSdrAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { display.hdrSdrRatio }.getOrDefault(1f)
        } else {
            1f
        }

        val highestHdrSdrRatio = if (hdrSdrAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { display.highestHdrSdrRatio }.getOrDefault(1f)
        } else {
            1f
        }

        val cutoutSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val cutout = display.cutout
                if (cutout == null) "None"
                else "L=${cutout.safeInsetLeft} T=${cutout.safeInsetTop} R=${cutout.safeInsetRight} B=${cutout.safeInsetBottom}"
            }.getOrDefault("Unavailable")
        } else {
            "Requires API 29+"
        }

        val roundedCornerSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val tl = display.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
                val tr = display.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
                val br = display.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
                val bl = display.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
                "TL=$tl TR=$tr BR=$br BL=$bl px"
            }.getOrDefault("Unavailable")
        } else {
            "Requires API 31+"
        }

        val shapeSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { display.shape?.toString()?.take(48) ?: "Default" }.getOrDefault("Unavailable")
        } else {
            "Requires API 34+"
        }

        val productSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val info = display.deviceProductInfo
                if (info == null) "None"
                else "${info.name ?: "Unnamed"} (${info.manufacturerPnpId})"
            }.getOrDefault("Unavailable")
        } else {
            "Requires API 31+"
        }

        val overlaySummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val props = display.overlaySupport
                if (props == null) "None"
                else "MixedColor=${props.isMixedColorSpacesSupported}, LUTs=${props.lutProperties.size}"
            }.getOrDefault("Unavailable")
        } else {
            "Requires API 35+"
        }

        val wideGamutSpace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { display.preferredWideGamutColorSpace?.name ?: "None" }.getOrDefault("Unavailable")
        } else {
            "Requires API 29+"
        }

        return DisplayInfoSnapshot(
            displayId = display.displayId,
            name = display.name ?: "Display ${display.displayId}",
            state = mapDisplayState(display.state),
            widthPx = widthPx,
            heightPx = heightPx,
            densityDpi = metrics.densityDpi,
            refreshRateHz = activeMode.refreshRate,
            supportedRefreshRates = supportedRefreshRates,
            hdrCapabilities = extractHdrCapabilities(display),
            isWideColorGamut = isDisplayWideColorGamut(display),
            rotationDegrees = mapRotationDegrees(display.rotation),
            density = metrics.density,
            supportedModes = supportedModes,
            isDefaultDisplay = display.displayId == Display.DEFAULT_DISPLAY,
            isValid = display.isValid,
            flags = display.flags,
            appVsyncOffsetNanos = display.appVsyncOffsetNanos,
            presentationDeadlineNanos = display.presentationDeadlineNanos,
            minimalPostProcessingSupported = minimalPostProcessing,
            hasArrSupport = hasArr,
            suggestedFrameRateNormal = suggestedNormal,
            suggestedFrameRateHigh = suggestedHigh,
            isHdrSdrRatioAvailable = hdrSdrAvailable,
            hdrSdrRatio = hdrSdrRatio,
            highestHdrSdrRatio = highestHdrSdrRatio,
            cutoutSafeInsetsSummary = cutoutSummary,
            roundedCornerSummary = roundedCornerSummary,
            displayShapeSummary = shapeSummary,
            deviceProductSummary = productSummary,
            overlaySupportSummary = overlaySummary,
            preferredWideGamutSpace = wideGamutSpace,
        )
    }

    @Suppress("DEPRECATION")
    private fun resolveDisplayMetrics(display: Display): DisplayMetrics {
        val metrics = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val displayContext = appContext.createDisplayContext(display)
            metrics.setTo(displayContext.resources.displayMetrics)
        } else {
            display.getRealMetrics(metrics)
        }
        return metrics
    }

    private fun isDisplayWideColorGamut(display: Display): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            display.isWideColorGamut
        } else {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun extractHdrCapabilities(display: Display): HdrCapabilitiesInfo {
        val caps = display.hdrCapabilities ?: return HdrCapabilitiesInfo()
        val formats = caps.supportedHdrTypes.map { type -> mapHdrType(type) }.distinct()
        return HdrCapabilitiesInfo(
            supportedFormats = formats,
            maxLuminanceNits = caps.desiredMaxLuminance,
            maxAverageLuminanceNits = caps.desiredMaxAverageLuminance,
            minLuminanceNits = caps.desiredMinLuminance
        )
    }

    private fun mapHdrType(type: Int): HdrFormat {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            type == Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS
        ) {
            return HdrFormat.HDR10_PLUS
        }
        return when (type) {
            Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> HdrFormat.DOLBY_VISION
            Display.HdrCapabilities.HDR_TYPE_HDR10 -> HdrFormat.HDR10
            Display.HdrCapabilities.HDR_TYPE_HLG -> HdrFormat.HLG
            else -> HdrFormat.UNKNOWN
        }
    }

    private fun mapDisplayState(state: Int): DisplayState {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && state == Display.STATE_ON_SUSPEND) {
            return DisplayState.ON_SUSPEND
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && state == Display.STATE_VR) {
            return DisplayState.VR
        }
        return when (state) {
            Display.STATE_ON -> DisplayState.ON
            Display.STATE_OFF -> DisplayState.OFF
            Display.STATE_DOZE -> DisplayState.DOZE
            Display.STATE_DOZE_SUSPEND -> DisplayState.DOZE_SUSPEND
            else -> DisplayState.UNKNOWN
        }
    }

    private fun mapRotationDegrees(rotation: Int): Int {
        return when (rotation) {
            Surface.ROTATION_0 -> 0
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }
}
