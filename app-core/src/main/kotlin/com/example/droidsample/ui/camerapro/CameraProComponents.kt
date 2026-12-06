package com.example.droidsample.ui.camerapro

import android.graphics.ImageFormat
import android.hardware.camera2.CameraMetadata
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
        is CameraProResult.Success -> Triple(
            LabTone.SUCCESS,
            "Success",
            successSummary(result.data),
        )
        is CameraProResult.Unsupported -> Triple(
            LabTone.WARNING,
            result.requiredApiLevel?.let { "Unsupported (Requires API $it)" } ?: "Unsupported",
            result.reason,
        )
        is CameraProResult.PermissionDenied -> Triple(
            LabTone.ERROR,
            "Permission Required",
            "Missing ${result.missingPermission}",
        )
        is CameraProResult.Error -> Triple(
            LabTone.ERROR,
            "Error",
            listOfNotNull(result.message, result.cause?.message).joinToString(": "),
        )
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

/** Returns a human-readable label for an [ImageFormat] constant. */
internal fun imageFormatLabel(format: Int): String = when (format) {
    ImageFormat.PRIVATE -> "PRIVATE"
    ImageFormat.YUV_420_888 -> "YUV_420_888"
    ImageFormat.JPEG -> "JPEG"
    ImageFormat.RAW_SENSOR -> "RAW_SENSOR"
    ImageFormat.RAW10 -> "RAW10"
    ImageFormat.RAW12 -> "RAW12"
    ImageFormat.DEPTH16 -> "DEPTH16"
    ImageFormat.HEIC -> "HEIC"
    ImageFormat.YCBCR_P010 -> "YCBCR_P010"
    else -> "FMT_$format"
}

/** Returns a human-readable label for a [CameraMetadata] tonemap mode value. */
internal fun tonemapModeLabel(mode: Int?): String = when (mode) {
    null -> "Unset"
    CameraMetadata.TONEMAP_MODE_CONTRAST_CURVE -> "CONTRAST_CURVE"
    CameraMetadata.TONEMAP_MODE_FAST -> "FAST"
    CameraMetadata.TONEMAP_MODE_HIGH_QUALITY -> "HIGH_QUALITY"
    CameraMetadata.TONEMAP_MODE_GAMMA_VALUE -> "GAMMA_VALUE"
    CameraMetadata.TONEMAP_MODE_PRESET_CURVE -> "PRESET_CURVE"
    else -> "MODE_$mode"
}

/** Returns a human-readable label for a [CameraMetadata] color correction mode value. */
internal fun colorCorrectionModeLabel(mode: Int?): String = when (mode) {
    null -> "Unset"
    CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX -> "TRANSFORM_MATRIX"
    CameraMetadata.COLOR_CORRECTION_MODE_FAST -> "FAST"
    CameraMetadata.COLOR_CORRECTION_MODE_HIGH_QUALITY -> "HIGH_QUALITY"
    else -> "MODE_$mode"
}

/** Returns a human-readable label for a [CameraMetadata] hot pixel mode value. */
internal fun hotPixelModeLabel(mode: Int?): String = when (mode) {
    null -> "Unset"
    CameraMetadata.HOT_PIXEL_MODE_OFF -> "OFF"
    CameraMetadata.HOT_PIXEL_MODE_FAST -> "FAST"
    CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY -> "HIGH_QUALITY"
    else -> "MODE_$mode"
}

/** Returns a human-readable label for a [CameraMetadata] lens shading mode value. */
internal fun shadingModeLabel(mode: Int?): String = when (mode) {
    null -> "Unset"
    CameraMetadata.SHADING_MODE_OFF -> "OFF"
    CameraMetadata.SHADING_MODE_FAST -> "FAST"
    CameraMetadata.SHADING_MODE_HIGH_QUALITY -> "HIGH_QUALITY"
    else -> "MODE_$mode"
}

/** Returns a human-readable label for a [CameraMetadata] face detection mode value. */
internal fun faceDetectModeLabel(mode: Int?): String = when (mode) {
    null -> "Unset"
    CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF -> "OFF"
    CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE -> "SIMPLE"
    CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL -> "FULL"
    else -> "MODE_$mode"
}
