package com.example.droidsample.display

/**
 * Operational power/visibility state of a physical or virtual Android display.
 */
enum class DisplayState(val label: String) {
    ON("On"),
    OFF("Off"),
    DOZE("Doze"),
    DOZE_SUSPEND("Doze Suspend"),
    ON_SUSPEND("On Suspend"),
    VR("VR"),
    UNKNOWN("Unknown")
}

/**
 * Supported High Dynamic Range (HDR) formats reported by a display.
 */
enum class HdrFormat(val label: String) {
    DOLBY_VISION("Dolby Vision"),
    HDR10("HDR10"),
    HLG("HLG"),
    HDR10_PLUS("HDR10+"),
    UNKNOWN("Unknown")
}

/**
 * Immutable snapshot of a display's HDR capabilities and luminance range in nits.
 */
data class HdrCapabilitiesInfo(
    val supportedFormats: List<HdrFormat> = emptyList(),
    val maxLuminanceNits: Float = 0f,
    val maxAverageLuminanceNits: Float = 0f,
    val minLuminanceNits: Float = 0f
) {
    val isHdrSupported: Boolean
        get() = supportedFormats.isNotEmpty()
}

/**
 * Immutable snapshot of a single supported [android.view.Display.Mode].
 */
data class DisplayModeSnapshot(
    val modeId: Int,
    val physicalWidthPx: Int,
    val physicalHeightPx: Int,
    val refreshRateHz: Float,
    val alternativeRefreshRates: List<Float> = emptyList(),
    val supportedHdrTypes: List<HdrFormat> = emptyList(),
)

/**
 * Immutable snapshot of a connected display's metrics, capabilities, and orientation.
 */
data class DisplayInfoSnapshot(
    val displayId: Int,
    val name: String,
    val state: DisplayState,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val refreshRateHz: Float,
    val supportedRefreshRates: List<Float>,
    val hdrCapabilities: HdrCapabilitiesInfo,
    val isWideColorGamut: Boolean,
    val rotationDegrees: Int,
    val density: Float = 1f,
    val supportedModes: List<DisplayModeSnapshot> = emptyList(),
    val isDefaultDisplay: Boolean = false,
    val isValid: Boolean = true,
    val flags: Int = 0,
    val appVsyncOffsetNanos: Long = 0L,
    val presentationDeadlineNanos: Long = 0L,
    val minimalPostProcessingSupported: Boolean = false,
    val hasArrSupport: Boolean = false,
    val suggestedFrameRateNormal: Float = 0f,
    val suggestedFrameRateHigh: Float = 0f,
    val isHdrSdrRatioAvailable: Boolean = false,
    val hdrSdrRatio: Float = 1f,
    val highestHdrSdrRatio: Float = 1f,
    val cutoutSafeInsetsSummary: String = "None",
    val roundedCornerSummary: String = "None",
    val displayShapeSummary: String = "Default",
    val deviceProductSummary: String = "Unknown",
    val overlaySupportSummary: String = "Unavailable",
    val preferredWideGamutSpace: String = "Default",
)

/**
 * Immutable bounds rectangle in pixels, used for hinge/fold geometry and window bounds.
 */
data class HingeBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val widthPx: Int
        get() = (right - left).coerceAtLeast(0)

    val heightPx: Int
        get() = (bottom - top).coerceAtLeast(0)
}

/**
 * Classified foldable device posture derived from Jetpack WindowManager's [androidx.window.layout.FoldingFeature].
 */
enum class FoldablePosture(val label: String) {
    FLAT("FLAT"),
    BOOK("BOOK"),
    TABLETOP("TABLETOP"),
    HALF_OPENED("HALF_OPENED"),
    NOT_FOLDABLE("NOT_FOLDABLE")
}

/**
 * Immutable window metrics snapshot computed via [androidx.window.layout.WindowMetricsCalculator].
 */
data class WindowMetricsSnapshot(
    val currentWidthPx: Int,
    val currentHeightPx: Int,
    val maxWidthPx: Int,
    val maxHeightPx: Int,
    val density: Float
) {
    val currentWidthDp: Float
        get() = if (density > 0f) currentWidthPx / density else 0f

    val currentHeightDp: Float
        get() = if (density > 0f) currentHeightPx / density else 0f
}

/**
 * Immutable snapshot of the device's foldable posture and hinge/fold feature state.
 */
data class FoldablePostureState(
    val isFoldable: Boolean = false,
    val postureName: String = FoldablePosture.NOT_FOLDABLE.label,
    val orientation: String = "NONE",
    val occlusionType: String = "NONE",
    val isSeparating: Boolean = false,
    val hingeBounds: HingeBounds? = null,
    val posture: FoldablePosture = FoldablePosture.NOT_FOLDABLE,
    val windowMetrics: WindowMetricsSnapshot? = null
)

/**
 * Immutable snapshot of all discovered displays and current window bounds.
 */
data class DisplayCapabilitiesState(
    val displays: List<DisplayInfoSnapshot> = emptyList(),
    val currentWindowBounds: HingeBounds? = null,
    val presentationDisplayCount: Int = 0,
    val hdrConversionModeLabel: String = "Unavailable",
    val matchContentFrameRateLabel: String = "Unavailable",
    val lastUpdatedTimestampMs: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Immutable state representing Picture-in-Picture and Multi-Window configuration and status.
 */
data class PipConfigState(
    val isPipSupported: Boolean = false,
    val isInPipMode: Boolean = false,
    val isInMultiWindowMode: Boolean = false,
    val aspectRatioNumerator: Int = 16,
    val aspectRatioDenominator: Int = 9,
    val autoEnterEnabled: Boolean = true,
    val seamlessResizeEnabled: Boolean = true,
    val actionsCount: Int = 0,
    val title: String = "DroidSample PiP",
    val subtitle: String = "Video Lab",
    val expandedAspectRatioLabel: String = "None",
    val hasCloseAction: Boolean = false,
    val hasSourceRectHint: Boolean = false,
    val rationalSummary: String = "16/9 (1.78)",
    val lastError: String? = null
)

/**
 * Immutable state for [android.view.displayhash.DisplayHashManager] generation and verification.
 */
data class DisplayHashState(
    val isSupported: Boolean = false,
    val supportedAlgorithms: List<String> = emptyList(),
    val selectedAlgorithm: String = "",
    val lastHashSummary: String = "No hash generated",
    val verifiedTimeMs: Long = 0L,
    val verifiedBounds: String = "N/A",
    val verifiedAlgorithm: String = "N/A",
    val verifiedImageHashHex: String = "N/A",
    val lastError: String? = null,
)

/**
 * Immutable state for [android.app.WallpaperManager], [android.app.wallpaper.WallpaperDescription] (API 36),
 * [android.service.wallpaper.WallpaperService], and [android.service.dreams.DreamService] telemetry.
 *
 * @property isWallpaperSupported Whether wallpapers are supported on this device.
 * @property isSetWallpaperAllowed Whether the current user/profile is allowed to set wallpapers.
 * @property systemWallpaperId Active system wallpaper ID.
 * @property lockWallpaperId Active lock screen wallpaper ID.
 * @property desiredMinWidth Desired minimum wallpaper width in pixels.
 * @property desiredMinHeight Desired minimum wallpaper height in pixels.
 * @property systemWallpaperInfoLabel Active system live wallpaper component or static label.
 * @property lockWallpaperInfoLabel Active lock screen live wallpaper component or static label.
 * @property systemColorsSummary Summary of extracted [android.app.WallpaperColors] (API 27+).
 * @property builtInDrawableSize Intrinsic dimensions of [android.app.WallpaperManager.getBuiltInDrawable].
 * @property wallpaperFileStatus Status of [android.app.WallpaperManager.getWallpaperFile] descriptor probe.
 * @property wallpaperDescriptionSummary Summary of API 36 [android.app.wallpaper.WallpaperDescription].
 * @property wallpaperServiceSummary Metadata summary for [android.service.wallpaper.WallpaperService].
 * @property dreamServiceSummary Metadata summary for [android.service.dreams.DreamService].
 * @property colorChangeEventsCount Count of observed [android.app.WallpaperManager.OnColorsChangedListener] events.
 */
data class WallpaperAndDreamState(
    val isWallpaperSupported: Boolean = false,
    val isSetWallpaperAllowed: Boolean = false,
    val systemWallpaperId: Int = -1,
    val lockWallpaperId: Int = -1,
    val desiredMinWidth: Int = 0,
    val desiredMinHeight: Int = 0,
    val systemWallpaperInfoLabel: String = "Static / None",
    val lockWallpaperInfoLabel: String = "Static / None",
    val systemColorsSummary: String = "Unavailable",
    val builtInDrawableSize: String = "Unavailable",
    val wallpaperFileStatus: String = "Unavailable",
    val wallpaperDescriptionSummary: String = "Requires API 36+",
    val wallpaperServiceSummary: String = "WallpaperService (API 7+)",
    val dreamServiceSummary: String = "DreamService (API 17+)",
    val colorChangeEventsCount: Int = 0,
)

/**
 * Immutable state for [android.view.AttachedSurfaceControl] (API 31+/35+),
 * [android.view.WindowManager] metrics/blur/proposed-rotation (API 30+/31+/34+),
 * and [android.hardware.DisplayLuts] / [android.hardware.LutProperties] (API 36) probes.
 *
 * @property isAttachedSurfaceSupported Whether `View.rootSurfaceControl` is available (API 31+).
 * @property bufferTransformHint Current [android.view.AttachedSurfaceControl.getBufferTransformHint].
 * @property inputTransferTokenSummary Summary of [android.view.AttachedSurfaceControl.getInputTransferToken] (API 35+).
 * @property touchableRegionStatus Status of [android.view.AttachedSurfaceControl.setTouchableRegion].
 * @property reparentTransactionStatus Status of [android.view.AttachedSurfaceControl.buildReparentTransaction].
 * @property currentWindowBounds Current bounds from [android.view.WindowManager.getCurrentWindowMetrics].
 * @property maxWindowBounds Maximum bounds from [android.view.WindowManager.getMaximumWindowMetrics].
 * @property isCrossWindowBlurEnabled Whether [android.view.WindowManager.isCrossWindowBlurEnabled] is active (API 31+).
 * @property proposedRotationSummary Latest proposed rotation from [android.view.WindowManager.addProposedRotationListener] (API 34+).
 * @property displayLutsSummary Summary of API 36 [android.hardware.DisplayLuts] & [android.hardware.LutProperties].
 * @property lutPropertiesCount Number of [android.hardware.LutProperties] reported by the default display.
 */
data class SurfaceAndDisplayLutsState(
    val isAttachedSurfaceSupported: Boolean = false,
    val bufferTransformHint: Int = -1,
    val inputTransferTokenSummary: String = "Requires API 35+",
    val touchableRegionStatus: String = "Not applied",
    val reparentTransactionStatus: String = "Not built",
    val currentWindowBounds: String = "N/A",
    val maxWindowBounds: String = "N/A",
    val isCrossWindowBlurEnabled: Boolean = false,
    val proposedRotationSummary: String = "Not listening",
    val displayLutsSummary: String = "Requires API 36+",
    val lutPropertiesCount: Int = 0,
)
