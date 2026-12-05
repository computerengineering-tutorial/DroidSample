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
    val refreshRateHz: Float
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
    val isDefaultDisplay: Boolean = false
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
    val lastError: String? = null
)
