package com.example.droidsample.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Inspects connected displays, refresh-rate modes, HDR capabilities, [DisplayMetrics],
 * and [WindowManager] window bounds via [DisplayManager].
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
     * Re-queries all displays and current window bounds, updating [state].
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
        val updated = DisplayCapabilitiesState(
            displays = snapshots,
            currentWindowBounds = getCurrentWindowBounds(),
            lastUpdatedTimestampMs = System.currentTimeMillis(),
            errorMessage = null
        )
        _state.value = updated
        return updated
    }

    /**
     * Observes display additions, removals, and configuration changes via [DisplayManager.DisplayListener].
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

        val handler = Handler(Looper.getMainLooper())
        manager.registerDisplayListener(listener, handler)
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

    private fun buildDisplaySnapshot(display: Display): DisplayInfoSnapshot {
        val metrics = resolveDisplayMetrics(display)
        val activeMode = display.mode
        val supportedModes = display.supportedModes.map { mode ->
            DisplayModeSnapshot(
                modeId = mode.modeId,
                physicalWidthPx = mode.physicalWidth,
                physicalHeightPx = mode.physicalHeight,
                refreshRateHz = mode.refreshRate
            )
        }
        val supportedRefreshRates = supportedModes
            .map { it.refreshRateHz }
            .distinct()
            .sortedDescending()

        val widthPx = if (activeMode.physicalWidth > 0) activeMode.physicalWidth else metrics.widthPixels
        val heightPx = if (activeMode.physicalHeight > 0) activeMode.physicalHeight else metrics.heightPixels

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
            isDefaultDisplay = display.displayId == Display.DEFAULT_DISPLAY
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
