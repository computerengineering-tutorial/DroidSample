package com.example.droidsample.ui.camera

import android.net.Uri
import android.util.Range
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.droidsample.camera.ExifMetadata
import com.example.droidsample.camera.VideoRecordingState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
import java.util.Locale
import kotlin.math.abs

/**
 * Standard operating modes supported across all camera engines.
 *
 * @property label Short uppercase mode label shown in the mode selector.
 */
enum class UnifiedCameraMode(val label: String) {
    /** Still image capture mode. */
    PHOTO("PHOTO"),

    /** Continuous video recording mode. */
    VIDEO("VIDEO"),

    /** Manual sensor / vision analysis pro mode. */
    PRO("PRO"),

    /** Vendor OEM CameraX extensions mode (HDR, Night, Bokeh, Retouch). */
    EXTENSIONS("OEM FX"),

    /** Dual front + back concurrent streaming mode. */
    CONCURRENT("DUAL"),
}

/** Descriptor for a HUD action button inside [UnifiedCameraTopBar]. */
private data class TopBarAction(
    val icon: ImageVector,
    val description: String,
    val tint: Color,
    val onClick: () -> Unit,
)

/**
 * Top control bar with flash, grid, histogram, horizon level, pipeline, CTS, flip, and pro control triggers.
 */
@Composable
fun UnifiedCameraTopBar(
    title: String,
    flashMode: String,
    onCycleFlash: () -> Unit,
    showGrid: Boolean,
    onToggleGrid: () -> Unit,
    showHistogram: Boolean,
    onToggleHistogram: () -> Unit,
    showHorizonLevel: Boolean,
    onToggleHorizonLevel: () -> Unit,
    onOpenPipelineVisualizer: () -> Unit,
    onOpenCtsDiagnostics: () -> Unit,
    showProDrawer: Boolean,
    onToggleProDrawer: () -> Unit,
    onFlipCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val droid = MaterialTheme.droidColors
    val onHud = droid.onOverlaySurface
    val primary = MaterialTheme.colorScheme.primary
    val flashIcon = when (flashMode.uppercase()) {
        "ON" -> Icons.Default.FlashOn
        "AUTO" -> Icons.Default.FlashAuto
        "TORCH" -> Icons.Default.Highlight
        else -> Icons.Default.FlashOff
    }
    val actions = listOf(
        TopBarAction(flashIcon, "Flash: $flashMode", if (flashMode.uppercase() in listOf("ON", "TORCH")) droid.warning else onHud, onCycleFlash),
        TopBarAction(if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff, "Toggle Grid", if (showGrid) primary else onHud, onToggleGrid),
        TopBarAction(Icons.Default.Analytics, "Toggle Histogram", if (showHistogram) droid.success else onHud, onToggleHistogram),
        TopBarAction(Icons.Default.ScreenRotation, "Toggle Horizon Level", if (showHorizonLevel) droid.info else onHud, onToggleHorizonLevel),
        TopBarAction(Icons.Default.AccountTree, "Pipeline Visualizer", droid.warning, onOpenPipelineVisualizer),
        TopBarAction(Icons.Default.Verified, "CTS Diagnostics", primary, onOpenCtsDiagnostics),
        TopBarAction(Icons.Default.Tune, "Pro Settings", if (showProDrawer) primary else onHud, onToggleProDrawer),
        TopBarAction(Icons.Default.FlipCameraAndroid, "Flip Camera", onHud, onFlipCamera),
    )

    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = DroidSpacing.sm, vertical = 6.dp),
        color = droid.overlaySurface,
        shape = RoundedCornerShape(24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DroidSpacing.sm, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { action ->
                IconButton(onClick = action.onClick) { Icon(action.icon, action.description, tint = action.tint) }
            }
        }
    }
}

/**
 * Live Viewport Overlay rendering rule-of-thirds grid, horizon gimbal, face boxes, focus peaking,
 * tap-to-focus reticle, live histogram, recording HUD, and quick zoom presets.
 */
@Composable
fun UnifiedCameraViewportOverlay(
    showGrid: Boolean,
    tapFocusOffset: Offset?,
    zoomRatio: Float,
    onZoomChange: ((Float) -> Unit)?,
    recordingState: VideoRecordingState,
    onPauseResumeRecording: (() -> Unit)?,
    showHistogram: Boolean = false,
    histogramData: FloatArray? = null,
    showHorizonLevel: Boolean = false,
    rollDegrees: Float = 0f,
    pitchDegrees: Float = 0f,
    detectedFaces: List<UiFaceBox> = emptyList(),
    focusPeakingEnabled: Boolean = false,
    focusPeakingPoints: List<Offset> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val droid = MaterialTheme.droidColors

    Box(modifier = modifier.fillMaxSize()) {
        if (showGrid) {
            val gridColor = droid.onOverlaySurface.copy(alpha = 0.35f)
            Canvas(Modifier.fillMaxSize()) {
                val stepX = size.width / 3f
                val stepY = size.height / 3f
                listOf(1, 2).forEach { i ->
                    drawLine(gridColor, Offset(stepX * i, 0f), Offset(stepX * i, size.height), strokeWidth = 1.5f)
                    drawLine(gridColor, Offset(0f, stepY * i), Offset(size.width, stepY * i), strokeWidth = 1.5f)
                }
            }
        }

        if (showHorizonLevel) {
            HorizonLevelIndicator(rollDegrees, pitchDegrees, Modifier.fillMaxSize().align(Alignment.Center))
        }
        if (detectedFaces.isNotEmpty()) {
            FaceTrackingOverlay(detectedFaces, androidx.compose.ui.geometry.Size(1080f, 1920f), Modifier.fillMaxSize())
        }
        if (focusPeakingEnabled && focusPeakingPoints.isNotEmpty()) {
            FocusPeakingOverlay(focusPeakingPoints, isEnabled = true, modifier = Modifier.fillMaxSize())
        }
        tapFocusOffset?.let { offset ->
            Box(
                Modifier
                    .offset(x = (offset.x - 36).dp, y = (offset.y - 36).dp)
                    .size(72.dp)
                    .border(2.dp, droid.warning.copy(alpha = 0.9f), RoundedCornerShape(DroidSpacing.badgeCorner)),
            )
        }
        if (showHistogram) {
            LiveHistogramOverlay(
                histogramData = histogramData ?: CameraDiagnosticsMockData.sampleHistogram(),
                modifier = Modifier.align(Alignment.TopStart).padding(top = 70.dp, start = DroidSpacing.md),
            )
        }

        if (recordingState is VideoRecordingState.Recording || recordingState is VideoRecordingState.Paused) {
            val isRecording = recordingState is VideoRecordingState.Recording
            val durationMs = if (recordingState is VideoRecordingState.Recording) recordingState.durationMs else (recordingState as VideoRecordingState.Paused).durationMs
            val alpha by rememberInfiniteTransition(label = "RecPulse").animateFloat(
                initialValue = 1f,
                targetValue = 0.2f,
                animationSpec = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Reverse),
                label = "RedAlpha",
            )
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 70.dp),
                color = droid.overlaySurface,
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) MaterialTheme.colorScheme.error.copy(alpha = alpha) else droid.warning),
                    )
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", durationMs / 60_000, (durationMs / 1000) % 60),
                        color = droid.onOverlaySurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    onPauseResumeRecording?.let { onToggle ->
                        IconButton(onClick = onToggle, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = if (isRecording) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isRecording) "Pause" else "Resume",
                                tint = droid.onOverlaySurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        if (onZoomChange != null) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = DroidSpacing.md),
                color = droid.overlaySurface,
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = DroidSpacing.sm, vertical = DroidSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(0.6f, 1.0f, 2.0f, 5.0f).forEach { preset ->
                        val isSelected = abs(zoomRatio - preset) < 0.25f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { onZoomChange(preset) }
                                .padding(horizontal = 10.dp, vertical = DroidSpacing.xs),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${preset}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else droid.onOverlaySurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Camera mode selector row (PHOTO, VIDEO, PRO, OEM FX, DUAL).
 */
@Composable
fun UnifiedCameraModeSelector(
    selectedMode: UnifiedCameraMode,
    onSelectMode: (UnifiedCameraMode) -> Unit,
    availableModes: List<UnifiedCameraMode> = UnifiedCameraMode.entries,
    modifier: Modifier = Modifier,
) {
    val droid = MaterialTheme.droidColors
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = DroidSpacing.xs),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        availableModes.forEach { mode ->
            val isSelected = mode == selectedMode
            Box(
                modifier = Modifier
                    .padding(horizontal = DroidSpacing.md, vertical = 6.dp)
                    .clip(RoundedCornerShape(DroidSpacing.tileCorner))
                    .clickable { onSelectMode(mode) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) droid.warning else droid.onOverlaySurface.copy(alpha = 0.7f),
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}

/**
 * Unified bottom action bar with gallery preview button, shutter/record button, and flip camera.
 */
@Composable
fun UnifiedCameraBottomBar(
    currentMode: UnifiedCameraMode,
    isRecording: Boolean,
    onShutterClick: () -> Unit,
    onFlipCamera: () -> Unit,
    lastThumbnailUri: Uri? = null,
    onThumbnailClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val onHud = MaterialTheme.droidColors.onOverlaySurface
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = DroidSpacing.xl, vertical = DroidSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(onHud.copy(alpha = 0.2f))
                .border(2.dp, onHud.copy(alpha = 0.5f), CircleShape)
                .clickable { onThumbnailClick?.invoke() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.PhotoLibrary, "Gallery", tint = onHud, modifier = Modifier.size(26.dp))
        }

        Box(
            modifier = Modifier
                .size(76.dp)
                .border(4.dp, onHud, CircleShape)
                .padding(6.dp)
                .clip(if (isRecording) RoundedCornerShape(DroidSpacing.tileCorner) else CircleShape)
                .background(if (isRecording || currentMode == UnifiedCameraMode.VIDEO) MaterialTheme.colorScheme.error else onHud)
                .clickable { onShutterClick() },
            contentAlignment = Alignment.Center,
        ) {
            if (isRecording) Box(Modifier.size(24.dp).background(onHud, RoundedCornerShape(DroidSpacing.xs)))
        }

        IconButton(
            onClick = onFlipCamera,
            modifier = Modifier.size(52.dp).clip(CircleShape).background(onHud.copy(alpha = 0.2f)),
        ) {
            Icon(Icons.Default.FlipCameraAndroid, "Switch Camera", tint = onHud, modifier = Modifier.size(28.dp))
        }
    }
}

/**
 * Professional manual controls bottom drawer exposing ISO, shutter speed, EV, manual focus,
 * white balance, color effects, EIS, RAW capture, variable torch strength, audio toggle, and EXIF inspection.
 */
@Composable
fun UnifiedCameraProDrawer(
    iso: Int?,
    isoRange: Range<Int>?,
    onIsoChange: (Int?) -> Unit,
    exposureTimeNs: Long?,
    exposureTimeRangeNs: Range<Long>?,
    onExposureTimeChange: (Long?) -> Unit,
    exposureComp: Int,
    exposureCompRange: IntRange = -4..4,
    onExposureCompChange: (Int) -> Unit,
    zoomRatio: Float,
    maxZoomRatio: Float = 8.0f,
    onZoomRatioChange: (Float) -> Unit,
    focusDistance: Float?,
    onFocusDistanceChange: (Float?) -> Unit,
    selectedWbMode: String?,
    supportedWbModes: List<String> = emptyList(),
    onWbModeChange: (String) -> Unit = {},
    selectedSceneMode: String?,
    supportedSceneModes: List<String> = emptyList(),
    onSceneModeChange: (String) -> Unit = {},
    selectedColorEffect: String? = "NONE",
    onColorEffectChange: (String) -> Unit = {},
    isEisStabilizationEnabled: Boolean = false,
    onToggleEisStabilization: (Boolean) -> Unit = {},
    torchStrength: Int = 1,
    maxTorchStrength: Int = 1,
    onTorchStrengthChange: (Int) -> Unit = {},
    isRawCaptureEnabled: Boolean = false,
    onToggleRawCapture: (Boolean) -> Unit = {},
    recordAudio: Boolean = true,
    onRecordAudioChange: (Boolean) -> Unit = {},
    onInspectExif: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(max = 480.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(topStart = DroidSpacing.xl, topEnd = DroidSpacing.xl),
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DroidSpacing.lg).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.md),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Manual Camera Controls (Pro)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onInspectExif != null) TextButton(onClick = onInspectExif) { Text("EXIF Details") }
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close Pro Controls") }
                }
            }

            HorizontalDivider()

            isoRange?.let { r ->
                ProAutoSliderRow("ISO Sensitivity", "${iso ?: "Auto"}", (iso ?: r.lower).toFloat(), { onIsoChange(it.toInt()) }, r.lower.toFloat()..r.upper.toFloat(), "Auto") { onIsoChange(null) }
            }
            exposureTimeRangeNs?.let { r ->
                val minMs = (r.lower / 1_000_000L).toFloat()
                val maxMs = (r.upper / 1_000_000L).toFloat().coerceAtMost(500f).coerceAtLeast(minMs + 1f)
                ProAutoSliderRow("Exposure Time", exposureTimeNs?.let { "${it / 1_000_000L} ms" } ?: "Auto", ((exposureTimeNs ?: r.lower) / 1_000_000L).toFloat(), { onExposureTimeChange(it.toLong() * 1_000_000L) }, minMs..maxMs, "Auto") { onExposureTimeChange(null) }
            }

            LabLabeledSlider("Exposure Compensation (EV)", exposureComp.toFloat(), { onExposureCompChange(it.toInt()) }, if (exposureComp > 0) "+$exposureComp" else "$exposureComp", valueRange = exposureCompRange.first.toFloat()..exposureCompRange.last.toFloat(), steps = (exposureCompRange.last - exposureCompRange.first - 1).coerceAtLeast(0))

            ProAutoSliderRow("Focus Distance", focusDistance?.let { String.format(Locale.US, "%.1f dpt", it) } ?: "Auto", focusDistance ?: 0f, { onFocusDistanceChange(it) }, 0f..10f, "Auto AF") { onFocusDistanceChange(null) }

            if (supportedWbModes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("White Balance Mode", style = MaterialTheme.typography.bodySmall)
                    LabChipSelector(supportedWbModes, supportedWbModes.firstOrNull { it.equals(selectedWbMode, true) } ?: supportedWbModes.first(), onWbModeChange, { it.replace("CONTROL_AWB_MODE_", "") }, scrollable = true)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Color Effect (ISP)", style = MaterialTheme.typography.bodySmall)
                val effects = listOf("NONE", "MONO", "NEGATIVE", "SEPIA", "AQUA", "SOLARIZE", "POSTERIZE")
                LabChipSelector(effects, effects.firstOrNull { it.equals(selectedColorEffect, true) } ?: "NONE", onColorEffectChange, { it }, scrollable = true)
            }

            LabSwitchRow("EIS Video Stabilization", isEisStabilizationEnabled, onToggleEisStabilization, subtitle = "Reduces camera shake")
            LabSwitchRow("RAW / DNG Sensor Capture", isRawCaptureEnabled, onToggleRawCapture, subtitle = "Saves uncompressed DNG file")

            if (maxTorchStrength > 1) {
                LabLabeledSlider("Torch Brightness", torchStrength.toFloat(), { onTorchStrengthChange(it.toInt()) }, "Level $torchStrength / $maxTorchStrength", valueRange = 1f..maxTorchStrength.toFloat(), steps = (maxTorchStrength - 2).coerceAtLeast(0))
            }

            LabSwitchRow("Record Audio with Video", recordAudio, onRecordAudioChange, subtitle = "Uses microphone stream")
        }
    }
}

/**
 * Slider control with an inline badge and an "Auto" reset button for manual sensor parameters.
 */
@Composable
private fun ProAutoSliderRow(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    autoLabel: String,
    onResetAuto: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            LabStatusBadge(valueText, tone = LabTone.PRIMARY)
            TextButton(onClick = onResetAuto) { Text(autoLabel) }
        }
        Slider(value.coerceIn(valueRange.start, valueRange.endInclusive), onValueChange, Modifier.fillMaxWidth(), valueRange = valueRange)
    }
}

/**
 * EXIF Inspector dialog displaying photographic metadata of captured images.
 */
@Composable
fun ExifInspectorDialog(metadata: ExifMetadata, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        LabSectionCard(
            title = "EXIF Metadata",
            modifier = Modifier.padding(DroidSpacing.sm),
            headerAction = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") } },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                LabKeyValueList(
                    "Camera" to "${metadata.make ?: "Unknown"} ${metadata.model ?: ""}".trim(),
                    "Aperture" to (metadata.fNumber?.let { "f/$it" } ?: "N/A"),
                    "Exposure" to (metadata.exposureTimeSec?.let { "1/${(1.0 / it).toInt()}s" } ?: "N/A"),
                    "ISO" to "${metadata.iso ?: "N/A"}",
                    "Focal Length" to (metadata.focalLengthMm?.let { "${it}mm" } ?: "N/A"),
                    "Flash" to if (metadata.flashFired == true) "Fired" else "Did not fire",
                    "White Balance" to (metadata.whiteBalance ?: "Auto"),
                    monospace = true,
                )
                if (metadata.latitude != null && metadata.longitude != null) {
                    LabKeyValueRow("GPS", "${metadata.latitude}, ${metadata.longitude}", monospace = true, tone = LabTone.PRIMARY, copyable = true)
                }
            }
        }
    }
}

/**
 * Complete, unified camera screen scaffold providing a consistent viewfinder UI for CameraX,
 * Camera2, Camera1, and NDK engines.
 */
@Composable
fun UnifiedCameraScaffold(
    engineTitle: String,
    currentMode: UnifiedCameraMode,
    onModeChange: (UnifiedCameraMode) -> Unit,
    availableModes: List<UnifiedCameraMode> = listOf(UnifiedCameraMode.PHOTO, UnifiedCameraMode.VIDEO, UnifiedCameraMode.PRO),
    flashMode: String,
    onCycleFlash: () -> Unit,
    onFlipCamera: () -> Unit,
    recordingState: VideoRecordingState = VideoRecordingState.Idle,
    onPauseResumeRecording: (() -> Unit)? = null,
    zoomRatio: Float = 1.0f,
    onZoomChange: ((Float) -> Unit)? = null,
    tapFocusOffset: Offset? = null,
    onTapToFocus: ((Offset) -> Unit)? = null,
    lastCapturedUri: Uri? = null,
    onThumbnailClick: (() -> Unit)? = null,
    onShutterClick: () -> Unit,
    showProDrawer: Boolean,
    onToggleProDrawer: () -> Unit,
    histogramData: FloatArray? = null,
    rollDegrees: Float = 0f,
    pitchDegrees: Float = 0f,
    detectedFaces: List<UiFaceBox> = emptyList(),
    focusPeakingEnabled: Boolean = false,
    focusPeakingPoints: List<Offset> = emptyList(),
    onOpenPipelineVisualizer: (() -> Unit)? = null,
    onOpenCtsDiagnostics: (() -> Unit)? = null,
    proDrawerContent: (@Composable () -> Unit)? = null,
    extraOverlayContent: (@Composable () -> Unit)? = null,
    previewContent: @Composable () -> Unit,
) {
    var showGrid by remember { mutableStateOf(false) }
    var showHistogram by remember { mutableStateOf(false) }
    var showHorizonLevel by remember { mutableStateOf(false) }
    var showPipelineDialog by remember { mutableStateOf(false) }
    var showCtsDialog by remember { mutableStateOf(false) }

    val droid = MaterialTheme.droidColors
    val isRecording = recordingState is VideoRecordingState.Recording

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim)
            .pointerInput(Unit) { detectTapGestures { onTapToFocus?.invoke(it) } }
            .pointerInput(Unit) { detectTransformGestures { _, _, zoom, _ -> onZoomChange?.invoke(zoomRatio * zoom) } },
    ) {
        previewContent()

        UnifiedCameraViewportOverlay(showGrid, tapFocusOffset, zoomRatio, onZoomChange, recordingState, onPauseResumeRecording, showHistogram, histogramData, showHorizonLevel, rollDegrees, pitchDegrees, detectedFaces, focusPeakingEnabled, focusPeakingPoints, Modifier.fillMaxSize())

        extraOverlayContent?.invoke()

        UnifiedCameraTopBar(
            title = engineTitle,
            flashMode = flashMode,
            onCycleFlash = onCycleFlash,
            showGrid = showGrid,
            onToggleGrid = { showGrid = !showGrid },
            showHistogram = showHistogram,
            onToggleHistogram = { showHistogram = !showHistogram },
            showHorizonLevel = showHorizonLevel,
            onToggleHorizonLevel = { showHorizonLevel = !showHorizonLevel },
            onOpenPipelineVisualizer = { if (onOpenPipelineVisualizer != null) onOpenPipelineVisualizer() else showPipelineDialog = true },
            onOpenCtsDiagnostics = { if (onOpenCtsDiagnostics != null) onOpenCtsDiagnostics() else showCtsDialog = true },
            showProDrawer = showProDrawer,
            onToggleProDrawer = onToggleProDrawer,
            onFlipCamera = onFlipCamera,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
        )

        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(droid.overlaySurface).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            UnifiedCameraModeSelector(currentMode, onModeChange, availableModes)
            UnifiedCameraBottomBar(currentMode, isRecording, onShutterClick, onFlipCamera, lastCapturedUri, onThumbnailClick)
        }

        AnimatedVisibility(
            visible = showProDrawer && proDrawerContent != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { proDrawerContent?.invoke() }

        if (showPipelineDialog) {
            Dialog(onDismissRequest = { showPipelineDialog = false }) {
                InteractiveCameraPipelineVisualizer(onClose = { showPipelineDialog = false }, modifier = Modifier.fillMaxSize())
            }
        }
        if (showCtsDialog) {
            CtsScorecardDialog(CameraDiagnosticsMockData.sampleCtsScorecard()) { showCtsDialog = false }
        }
    }
}
