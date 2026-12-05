package com.example.droidsample.ui.camera

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Range
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.droidsample.camera.*
import java.io.File

/**
 * Standard operating modes supported across all camera engines.
 */
enum class UnifiedCameraMode(val label: String) {
    PHOTO("PHOTO"),
    VIDEO("VIDEO"),
    PRO("PRO"),
    EXTENSIONS("OEM FX"),
    CONCURRENT("DUAL")
}

/**
 * Top control bar with flash, grid, histogram, horizon level, flip, and pro control triggers.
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        color = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Flash Mode Toggle
            IconButton(onClick = onCycleFlash) {
                Icon(
                    imageVector = when (flashMode.uppercase()) {
                        "ON" -> Icons.Default.FlashOn
                        "AUTO" -> Icons.Default.FlashAuto
                        "TORCH" -> Icons.Default.Highlight
                        else -> Icons.Default.FlashOff
                    },
                    contentDescription = "Flash: $flashMode",
                    tint = if (flashMode.uppercase() in listOf("ON", "TORCH")) Color.Yellow else Color.White
                )
            }

            // Grid Toggle
            IconButton(onClick = onToggleGrid) {
                Icon(
                    imageVector = if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                    contentDescription = "Toggle Grid",
                    tint = if (showGrid) MaterialTheme.colorScheme.primary else Color.White
                )
            }

            // Live Histogram Toggle
            IconButton(onClick = onToggleHistogram) {
                Icon(
                    imageVector = Icons.Default.Analytics,
                    contentDescription = "Toggle Histogram",
                    tint = if (showHistogram) Color.Green else Color.White
                )
            }

            // Horizon Level Toggle (Virtual Gimbal)
            IconButton(onClick = onToggleHorizonLevel) {
                Icon(
                    imageVector = Icons.Default.ScreenRotation,
                    contentDescription = "Toggle Horizon Level",
                    tint = if (showHorizonLevel) Color.Cyan else Color.White
                )
            }

            // Educational Pipeline Visualizer
            IconButton(onClick = onOpenPipelineVisualizer) {
                Icon(
                    imageVector = Icons.Default.AccountTree,
                    contentDescription = "Pipeline Visualizer",
                    tint = Color.Yellow
                )
            }

            // CTS Hardware Verification Tester
            IconButton(onClick = onOpenCtsDiagnostics) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = "CTS Diagnostics",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            // Pro Controls Toggle
            IconButton(onClick = onToggleProDrawer) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = "Pro Settings",
                    tint = if (showProDrawer) MaterialTheme.colorScheme.primary else Color.White
                )
            }

            // Flip Camera
            IconButton(onClick = onFlipCamera) {
                Icon(
                    imageVector = Icons.Default.FlipCameraAndroid,
                    contentDescription = "Flip Camera",
                    tint = Color.White
                )
            }
        }
    }
}

/**
 * Live Viewport Overlay:
 * - 3x3 Rule of Thirds Grid
 * - Tap-to-focus indicator
 * - Live 64-bin Histogram
 * - Virtual Gimbal Horizon Level Indicator
 * - Face tracking bounding boxes
 * - Focus Peaking edge highlights
 * - Video recording HUD (timer, pulsing red indicator, pause/resume)
 * - Quick zoom pill shortcuts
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
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // 1. Grid Lines (Rule of Thirds)
        if (showGrid) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stepX = size.width / 3f
                val stepY = size.height / 3f
                val gridColor = Color.White.copy(alpha = 0.35f)

                drawLine(gridColor, Offset(stepX, 0f), Offset(stepX, size.height), strokeWidth = 1.5f)
                drawLine(gridColor, Offset(stepX * 2, 0f), Offset(stepX * 2, size.height), strokeWidth = 1.5f)
                drawLine(gridColor, Offset(0f, stepY), Offset(size.width, stepY), strokeWidth = 1.5f)
                drawLine(gridColor, Offset(0f, stepY * 2), Offset(size.width, stepY * 2), strokeWidth = 1.5f)
            }
        }

        // 2. Horizon Level Indicator (Virtual Gimbal)
        if (showHorizonLevel) {
            HorizonLevelIndicator(
                rollDegrees = rollDegrees,
                pitchDegrees = pitchDegrees,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
        }

        // 3. Face Tracking Overlay
        if (detectedFaces.isNotEmpty()) {
            FaceTrackingOverlay(
                faces = detectedFaces,
                previewSize = androidx.compose.ui.geometry.Size(1080f, 1920f),
                modifier = Modifier.fillMaxSize()
            )
        }

        // 4. Focus Peaking Overlay
        if (focusPeakingEnabled && focusPeakingPoints.isNotEmpty()) {
            FocusPeakingOverlay(
                edgePoints = focusPeakingPoints,
                isEnabled = true,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 5. Animated Tap-to-Focus Reticle
        tapFocusOffset?.let { offset ->
            Box(
                modifier = Modifier
                    .offset(x = (offset.x - 36).dp, y = (offset.y - 36).dp)
                    .size(72.dp)
                    .border(2.dp, Color.Yellow.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
            )
        }

        // 6. Live Histogram Overlay (Top Left below top bar)
        if (showHistogram) {
            val histData = histogramData ?: CameraDiagnosticsMockData.sampleHistogram()
            LiveHistogramOverlay(
                histogramData = histData,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 70.dp, start = 12.dp)
            )
        }

        // 7. Recording HUD Banner (Top Center)
        if (recordingState is VideoRecordingState.Recording || recordingState is VideoRecordingState.Paused) {
            val isRecording = recordingState is VideoRecordingState.Recording
            val durationMs = when (recordingState) {
                is VideoRecordingState.Recording -> recordingState.durationMs
                is VideoRecordingState.Paused -> recordingState.durationMs
                else -> 0L
            }
            val seconds = (durationMs / 1000) % 60
            val minutes = (durationMs / (1000 * 60))

            val infiniteTransition = rememberInfiniteTransition(label = "RecPulse")
            val alpha by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = 0.2f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "RedAlpha"
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 70.dp),
                color = Color.Black.copy(alpha = 0.75f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) Color.Red.copy(alpha = alpha) else Color.Yellow)
                    )

                    Text(
                        text = String.format("%02d:%02d", minutes, seconds),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )

                    if (onPauseResumeRecording != null) {
                        IconButton(
                            onClick = onPauseResumeRecording,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isRecording) "Pause" else "Resume",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // 8. Zoom Pills Selector (Bottom Center above controls)
        if (onZoomChange != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                color = Color.Black.copy(alpha = 0.60f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0.6f, 1.0f, 2.0f, 5.0f).forEach { preset ->
                        val isSelected = kotlin.math.abs(zoomRatio - preset) < 0.25f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { onZoomChange(preset) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${preset}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Camera Mode Selector row (PHOTO, VIDEO, PRO, OEM FX).
 */
@Composable
fun UnifiedCameraModeSelector(
    selectedMode: UnifiedCameraMode,
    onSelectMode: (UnifiedCameraMode) -> Unit,
    availableModes: List<UnifiedCameraMode> = UnifiedCameraMode.values().toList(),
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        availableModes.forEach { mode ->
            val isSelected = mode == selectedMode
            Box(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectMode(mode) }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) Color.Yellow else Color.White.copy(alpha = 0.7f),
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

/**
 * Unified Bottom Action Bar with gallery preview thumbnail, shutter/record button, and flip camera.
 */
@Composable
fun UnifiedCameraBottomBar(
    currentMode: UnifiedCameraMode,
    isRecording: Boolean,
    onShutterClick: () -> Unit,
    onFlipCamera: () -> Unit,
    lastThumbnailUri: Uri? = null,
    onThumbnailClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Gallery / Last Capture Preview
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f))
                .border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                .clickable { onThumbnailClick?.invoke() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = "Gallery",
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        // 2. Shutter / Record Button
        Box(
            modifier = Modifier
                .size(76.dp)
                .border(4.dp, Color.White, CircleShape)
                .padding(6.dp)
                .clip(if (isRecording) RoundedCornerShape(12.dp) else CircleShape)
                .background(
                    when {
                        isRecording -> Color.Red
                        currentMode == UnifiedCameraMode.VIDEO -> Color.Red
                        else -> Color.White
                    }
                )
                .clickable { onShutterClick() },
            contentAlignment = Alignment.Center
        ) {
            if (isRecording) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color.White, RoundedCornerShape(4.dp))
                )
            }
        }

        // 3. Quick Flip Camera
        IconButton(
            onClick = onFlipCamera,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f))
        ) {
            Icon(
                imageVector = Icons.Default.FlipCameraAndroid,
                contentDescription = "Switch Camera",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * Professional Manual Controls Bottom Drawer:
 * ISO, Shutter Speed, Exposure Compensation, Manual Focus, White Balance, Scene Modes,
 * Color Effects, EIS Stabilization, Torch Strength slider, Audio toggle, and EXIF Inspector.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Manual Camera Controls (Pro)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onInspectExif != null) {
                        TextButton(onClick = onInspectExif) {
                            Text("EXIF Details")
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close Pro Controls")
                    }
                }
            }

            HorizontalDivider()

            // 1. ISO Sensitivity Slider
            isoRange?.let { range ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ISO Sensitivity: ${iso ?: "Auto"}", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onIsoChange(null) }) {
                            Text("Auto")
                        }
                    }
                    Slider(
                        value = (iso ?: range.lower).toFloat(),
                        onValueChange = { onIsoChange(it.toInt()) },
                        valueRange = range.lower.toFloat()..range.upper.toFloat()
                    )
                }
            }

            // 2. Exposure Time / Shutter Speed
            exposureTimeRangeNs?.let { range ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val expText = exposureTimeNs?.let { "${it / 1_000_000L} ms" } ?: "Auto"
                        Text("Exposure Time: $expText", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onExposureTimeChange(null) }) {
                            Text("Auto")
                        }
                    }
                    Slider(
                        value = ((exposureTimeNs ?: range.lower) / 1_000_000L).toFloat(),
                        onValueChange = { onExposureTimeChange(it.toLong() * 1_000_000L) },
                        valueRange = (range.lower / 1_000_000L).toFloat()..(range.upper / 1_000_000L).toFloat().coerceAtMost(500f)
                    )
                }
            }

            // 3. Exposure Compensation (EV)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Exposure Compensation (EV): ${if (exposureComp > 0) "+$exposureComp" else "$exposureComp"}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = exposureComp.toFloat(),
                    onValueChange = { onExposureCompChange(it.toInt()) },
                    valueRange = exposureCompRange.first.toFloat()..exposureCompRange.last.toFloat(),
                    steps = (exposureCompRange.last - exposureCompRange.first) - 1
                )
            }

            // 4. Focus Distance (Diopters)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Focus: ${focusDistance?.let { String.format("%.1f dpt", it) } ?: "Auto"}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { onFocusDistanceChange(null) }) {
                        Text("Auto AF")
                    }
                }
                Slider(
                    value = focusDistance ?: 0f,
                    onValueChange = { onFocusDistanceChange(it) },
                    valueRange = 0f..10f
                )
            }

            // 5. White Balance Selection
            if (supportedWbModes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("White Balance Mode", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        supportedWbModes.forEach { mode ->
                            FilterChip(
                                selected = selectedWbMode.equals(mode, ignoreCase = true),
                                onClick = { onWbModeChange(mode) },
                                label = { Text(mode.replace("CONTROL_AWB_MODE_", "")) }
                            )
                        }
                    }
                }
            }

            // 6. Color Effects Selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Color Effect (ISP)", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("NONE", "MONO", "NEGATIVE", "SEPIA", "AQUA", "SOLARIZE", "POSTERIZE").forEach { effect ->
                        FilterChip(
                            selected = selectedColorEffect.equals(effect, ignoreCase = true),
                            onClick = { onColorEffectChange(effect) },
                            label = { Text(effect) }
                        )
                    }
                }
            }

            // 7. Video Stabilization (EIS) & RAW Capture Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("EIS Video Stabilization", style = MaterialTheme.typography.bodyMedium)
                    Text("Reduces camera shake", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = isEisStabilizationEnabled,
                    onCheckedChange = onToggleEisStabilization
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("RAW / DNG Sensor Capture", style = MaterialTheme.typography.bodyMedium)
                    Text("Saves uncompressed DNG file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = isRawCaptureEnabled,
                    onCheckedChange = onToggleRawCapture
                )
            }

            // 8. Flashlight Torch Strength (Android 13+ variable brightness)
            if (maxTorchStrength > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Torch Brightness: Level $torchStrength / $maxTorchStrength", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = torchStrength.toFloat(),
                        onValueChange = { onTorchStrengthChange(it.toInt()) },
                        valueRange = 1f..maxTorchStrength.toFloat(),
                        steps = maxTorchStrength - 2
                    )
                }
            }

            // 9. Video Audio Recording Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Record Audio with Video", style = MaterialTheme.typography.bodyMedium)
                    Text("Uses microphone stream", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = recordAudio,
                    onCheckedChange = onRecordAudioChange
                )
            }
        }
    }
}

/**
 * EXIF Inspector Dialog displaying photographic metadata of captured images.
 */
@Composable
fun ExifInspectorDialog(
    metadata: ExifMetadata,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("EXIF Metadata", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                HorizontalDivider()

                Text("Camera: ${metadata.make ?: "Unknown"} ${metadata.model ?: ""}", style = MaterialTheme.typography.bodyMedium)
                Text("Aperture: ${metadata.fNumber?.let { "f/$it" } ?: "N/A"}", style = MaterialTheme.typography.bodyMedium)
                Text("Exposure: ${metadata.exposureTimeSec?.let { "1/${(1.0 / it).toInt()}s" } ?: "N/A"}", style = MaterialTheme.typography.bodyMedium)
                Text("ISO: ${metadata.iso ?: "N/A"}", style = MaterialTheme.typography.bodyMedium)
                Text("Focal Length: ${metadata.focalLengthMm?.let { "${it}mm" } ?: "N/A"}", style = MaterialTheme.typography.bodyMedium)
                Text("Flash: ${if (metadata.flashFired == true) "Fired" else "Did not fire"}", style = MaterialTheme.typography.bodyMedium)
                Text("White Balance: ${metadata.whiteBalance ?: "Auto"}", style = MaterialTheme.typography.bodyMedium)
                if (metadata.latitude != null && metadata.longitude != null) {
                    Text("GPS: ${metadata.latitude}, ${metadata.longitude}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/**
 * Complete, Unified Camera Screen Scaffold providing a consistent camera UI for all engines:
 * CameraX, Camera2, Camera1, and NDK.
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
    previewContent: @Composable () -> Unit
) {
    var showGrid by remember { mutableStateOf(false) }
    var showHistogram by remember { mutableStateOf(false) }
    var showHorizonLevel by remember { mutableStateOf(false) }
    var showPipelineDialog by remember { mutableStateOf(false) }
    var showCtsDialog by remember { mutableStateOf(false) }

    val isRecording = recordingState is VideoRecordingState.Recording

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onTapToFocus?.invoke(offset)
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    onZoomChange?.invoke(zoomRatio * zoom)
                }
            }
    ) {
        // 1. Live Preview Viewport
        previewContent()

        // 2. Viewport Overlays (Grid, Focus reticle, recording HUD, zoom pills, histogram, gimbal, faces)
        UnifiedCameraViewportOverlay(
            showGrid = showGrid,
            tapFocusOffset = tapFocusOffset,
            zoomRatio = zoomRatio,
            onZoomChange = onZoomChange,
            recordingState = recordingState,
            onPauseResumeRecording = onPauseResumeRecording,
            showHistogram = showHistogram,
            histogramData = histogramData,
            showHorizonLevel = showHorizonLevel,
            rollDegrees = rollDegrees,
            pitchDegrees = pitchDegrees,
            detectedFaces = detectedFaces,
            focusPeakingEnabled = focusPeakingEnabled,
            focusPeakingPoints = focusPeakingPoints,
            modifier = Modifier.fillMaxSize()
        )

        // 3. Extra Engine Specific Overlay (e.g. ImageAnalysis Stats, Extensions Chips)
        extraOverlayContent?.invoke()

        // 4. Top Controls Bar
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
            onOpenPipelineVisualizer = {
                if (onOpenPipelineVisualizer != null) onOpenPipelineVisualizer() else showPipelineDialog = true
            },
            onOpenCtsDiagnostics = {
                if (onOpenCtsDiagnostics != null) onOpenCtsDiagnostics() else showCtsDialog = true
            },
            showProDrawer = showProDrawer,
            onToggleProDrawer = onToggleProDrawer,
            onFlipCamera = onFlipCamera,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        )

        // 5. Bottom Dashboard: Mode Selector + Action Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.65f))
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            UnifiedCameraModeSelector(
                selectedMode = currentMode,
                onSelectMode = onModeChange,
                availableModes = availableModes
            )

            UnifiedCameraBottomBar(
                currentMode = currentMode,
                isRecording = isRecording,
                onShutterClick = onShutterClick,
                onFlipCamera = onFlipCamera,
                lastThumbnailUri = lastCapturedUri,
                onThumbnailClick = onThumbnailClick
            )
        }

        // 6. Pro Controls Drawer Overlay
        AnimatedVisibility(
            visible = showProDrawer && proDrawerContent != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            proDrawerContent?.invoke()
        }

        // 7. Interactive Pipeline Visualizer Dialog
        if (showPipelineDialog) {
            Dialog(onDismissRequest = { showPipelineDialog = false }) {
                InteractiveCameraPipelineVisualizer(
                    onClose = { showPipelineDialog = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 8. CTS Scorecard Dialog
        if (showCtsDialog) {
            val sampleScorecard = CameraDiagnosticsMockData.sampleCtsScorecard()
            CtsScorecardDialog(
                scorecard = sampleScorecard,
                onDismiss = { showCtsDialog = false }
            )
        }
    }
}
