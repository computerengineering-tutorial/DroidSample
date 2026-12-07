package com.example.droidsample.ui.camerapro

import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraMetadata
import android.view.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabTone

/**
 * Displays a [LabBanner] representing the outcome of a [CameraProResult], with an optional
 * permission retry action when [CameraProResult.PermissionDenied] is encountered.
 */
@Composable
internal fun <T> CameraProResultBanner(
    result: CameraProResult<T>?,
    successSummary: (T) -> String,
    modifier: Modifier = Modifier,
    onRequestPermission: (() -> Unit)? = null,
) {
    if (result == null) return
    val (tone, title, message) = when (result) {
        is CameraProResult.Success -> Triple(LabTone.SUCCESS, "Success", successSummary(result.data))
        is CameraProResult.Unsupported -> Triple(
            LabTone.WARNING,
            result.requiredApiLevel?.let { "Unsupported (Requires API $it)" } ?: "Unsupported",
            result.reason,
        )
        is CameraProResult.PermissionDenied -> Triple(LabTone.ERROR, "Permission Required", "Missing ${result.missingPermission}")
        is CameraProResult.Error -> Triple(LabTone.ERROR, "Error", listOfNotNull(result.message, result.cause?.message).joinToString(": "))
    }
    val showGrant = result is CameraProResult.PermissionDenied && onRequestPermission != null
    LabBanner(
        message = message,
        modifier = modifier,
        title = title,
        tone = tone,
        icon = if (result is CameraProResult.PermissionDenied) Icons.Default.Lock else null,
        actionLabel = if (showGrant) "Grant Camera Permission" else null,
        onAction = if (showGrant) onRequestPermission else null,
    )
}

/** Resolves a nullable Camera2 metadata [mode] integer against [labels], with `"Unset"` and fallback. */
private fun modeLabel(mode: Int?, labels: Map<Int, String>): String =
    if (mode == null) "Unset" else labels[mode] ?: "MODE_$mode"

/** Returns a human-readable label for an [ImageFormat] constant. */
internal fun imageFormatLabel(format: Int): String = mapOf(
    ImageFormat.PRIVATE to "PRIVATE",
    ImageFormat.YUV_420_888 to "YUV_420_888",
    ImageFormat.JPEG to "JPEG",
    ImageFormat.RAW_SENSOR to "RAW_SENSOR",
    ImageFormat.RAW10 to "RAW10",
    ImageFormat.RAW12 to "RAW12",
    ImageFormat.DEPTH16 to "DEPTH16",
    ImageFormat.HEIC to "HEIC",
    ImageFormat.YCBCR_P010 to "YCBCR_P010",
)[format] ?: "FMT_$format"

/** Returns a human-readable label for a [CameraMetadata] tonemap mode value. */
internal fun tonemapModeLabel(mode: Int?): String = modeLabel(
    mode,
    mapOf(
        CameraMetadata.TONEMAP_MODE_CONTRAST_CURVE to "CONTRAST_CURVE",
        CameraMetadata.TONEMAP_MODE_FAST to "FAST",
        CameraMetadata.TONEMAP_MODE_HIGH_QUALITY to "HIGH_QUALITY",
        CameraMetadata.TONEMAP_MODE_GAMMA_VALUE to "GAMMA_VALUE",
        CameraMetadata.TONEMAP_MODE_PRESET_CURVE to "PRESET_CURVE",
    ),
)

/** Returns a human-readable label for a [CameraMetadata] color correction mode value. */
internal fun colorCorrectionModeLabel(mode: Int?): String = modeLabel(
    mode,
    mapOf(
        CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX to "TRANSFORM_MATRIX",
        CameraMetadata.COLOR_CORRECTION_MODE_FAST to "FAST",
        CameraMetadata.COLOR_CORRECTION_MODE_HIGH_QUALITY to "HIGH_QUALITY",
    ),
)

/** Returns a human-readable label for a [CameraMetadata] hot pixel mode value. */
internal fun hotPixelModeLabel(mode: Int?): String = modeLabel(
    mode,
    mapOf(
        CameraMetadata.HOT_PIXEL_MODE_OFF to "OFF",
        CameraMetadata.HOT_PIXEL_MODE_FAST to "FAST",
        CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY to "HIGH_QUALITY",
    ),
)

/** Returns a human-readable label for a [CameraMetadata] lens shading mode value. */
internal fun shadingModeLabel(mode: Int?): String = modeLabel(
    mode,
    mapOf(
        CameraMetadata.SHADING_MODE_OFF to "OFF",
        CameraMetadata.SHADING_MODE_FAST to "FAST",
        CameraMetadata.SHADING_MODE_HIGH_QUALITY to "HIGH_QUALITY",
    ),
)

/** Returns a human-readable label for a [CameraMetadata] face detection mode value. */
internal fun faceDetectModeLabel(mode: Int?): String = modeLabel(
    mode,
    mapOf(
        CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF to "OFF",
        CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE to "SIMPLE",
        CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL to "FULL",
    ),
)

/** Allocates a temporary 720p [Surface] backed by a [SurfaceTexture], runs [block], and releases both. */
internal inline fun withTempSurface(block: (Surface) -> Unit) {
    val texture = SurfaceTexture(0).apply { setDefaultBufferSize(1280, 720) }
    val surface = Surface(texture)
    try {
        block(surface)
    } finally {
        surface.release()
        texture.release()
    }
}
