package com.example.droidsample.ui.camerapro

import android.graphics.ImageFormat
import android.hardware.camera2.CameraMetadata
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.camerapro.CameraProResult

/** Reusable titled card container for Camera Pro sections. */
@Composable
internal fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

/** Two-column row displaying a label and its corresponding value. */
@Composable
internal fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Compact badge pill displaying a highlighted or neutral status label. */
@Composable
internal fun StatusBadge(
    text: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** Displays an outcome banner for a [CameraProResult], with optional permission retry action. */
@Composable
internal fun <T> CameraProResultBanner(
    result: CameraProResult<T>?,
    successSummary: (T) -> String,
    onRequestPermission: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (result == null) return

    val (containerColor, contentColor, icon, title, detail) = when (result) {
        is CameraProResult.Success -> BannerStyle(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = Icons.Filled.CheckCircle,
            title = "Success",
            detail = successSummary(result.data)
        )
        is CameraProResult.Unsupported -> BannerStyle(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            icon = Icons.Filled.WarningAmber,
            title = if (result.requiredApiLevel != null) {
                "Unsupported (Requires API ${result.requiredApiLevel})"
            } else {
                "Unsupported"
            },
            detail = result.reason
        )
        is CameraProResult.PermissionDenied -> BannerStyle(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            icon = Icons.Filled.Lock,
            title = "Permission Required",
            detail = "Missing ${result.missingPermission}"
        )
        is CameraProResult.Error -> BannerStyle(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            icon = Icons.Filled.ErrorOutline,
            title = "Error",
            detail = listOfNotNull(result.message, result.cause?.message).joinToString(": ")
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor
                    )
                }
            }
            if (result is CameraProResult.PermissionDenied && onRequestPermission != null) {
                Button(onClick = onRequestPermission) {
                    Text("Grant Camera Permission")
                }
            }
        }
    }
}

/** Visual styling and text payload for [CameraProResultBanner]. */
private data class BannerStyle(
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val detail: String
)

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
