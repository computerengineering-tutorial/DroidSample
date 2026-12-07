package com.example.droidsample.ui.media

import android.Manifest
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.droidsample.media.Camera2MediaRecorder
import com.example.droidsample.media.CameraVideoRecorder
import com.example.droidsample.media.CameraVideoRecorder.RecordingStatus
import com.example.droidsample.media.CameraVideoRecorder.TargetQuality
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import java.util.Locale

/**
 * CameraX video recording studio with permission handling, quality/lens selection, audio toggle, and live preview.
 */
@Composable
fun VideoCaptureView(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val recorder = remember { CameraVideoRecorder(context) }
    val camera2Recorder = remember { Camera2MediaRecorder(context) }
    val camera2State by camera2Recorder.pipelineState.collectAsState()

    val recordingState by recorder.recordingState.collectAsState()
    val isAudioEnabled by recorder.isAudioEnabled.collectAsState()
    val selectedQuality by recorder.selectedQuality.collectAsState()
    val lensFacing by recorder.lensFacing.collectAsState()
    val camera2Id = remember(lensFacing) {
        runCatching { camera2Recorder.getCameraId(facingFront = lensFacing == CameraSelector.LENS_FACING_FRONT) }.getOrNull()
    }

    val permissionState = rememberLabPermissionState(listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    val hasCameraPermission = Manifest.permission.CAMERA !in permissionState.missingPermissions

    LaunchedEffect(Unit) {
        if (!permissionState.allGranted) permissionState.launchRequest()
    }
    DisposableEffect(Unit) { onDispose { recorder.release() } }

    if (!hasCameraPermission) {
        Box(modifier = modifier.fillMaxSize().padding(DroidSpacing.xl), contentAlignment = Alignment.Center) {
            LabEmptyState(
                icon = Icons.Default.Videocam,
                title = "Camera Permission Required",
                subtitle = "Grant camera and audio permissions to record videos with CameraX.",
                actionLabel = "Grant Permissions",
                onAction = { permissionState.launchRequest() },
            )
        }
        return
    }

    val droidColors = MaterialTheme.droidColors

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.scrim)) {
            AndroidView(
                factory = { ctx -> PreviewView(ctx).apply { recorder.bindToLifecycle(lifecycleOwner, this) } },
                update = { previewView -> recorder.bindToLifecycle(lifecycleOwner, previewView) },
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(DroidSpacing.lg).align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        FilledTonalButton(onClick = { expanded = true }, modifier = Modifier.width(150.dp)) {
                            Text(selectedQuality.name, style = MaterialTheme.typography.labelMedium)
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            TargetQuality.entries.forEach { quality ->
                                DropdownMenuItem(
                                    text = { Text(quality.label) },
                                    onClick = {
                                        recorder.setSelectedQuality(quality)
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                    Surface(color = droidColors.overlaySurface, shape = RoundedCornerShape(DroidSpacing.badgeCorner)) {
                        Text(
                            text = "Camera2 ID: ${camera2Id ?: "N/A"}",
                            color = droidColors.onOverlaySurface,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    FilledTonalIconButton(onClick = { recorder.setAudioEnabled(!isAudioEnabled) }) {
                        Icon(
                            imageVector = if (isAudioEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = if (isAudioEnabled) "Audio Enabled" else "Audio Muted",
                            tint = if (isAudioEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    FilledTonalIconButton(onClick = { recorder.toggleCameraLens() }) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Switch Camera")
                    }
                }
            }

            val isRecordingActive = recordingState is RecordingStatus.Recording
            val isPaused = recordingState is RecordingStatus.Paused
            if (isRecordingActive || isPaused) {
                val durationSec = when (val s = recordingState) {
                    is RecordingStatus.Recording -> s.durationSeconds
                    is RecordingStatus.Paused -> s.durationSeconds
                    else -> 0L
                }
                val timeString = String.format(Locale.US, "%02d:%02d", durationSec / 60, durationSec % 60)
                val scale by rememberInfiniteTransition(label = "pulse").animateFloat(
                    initialValue = 1f,
                    targetValue = 1.3f,
                    animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                    label = "scale",
                )
                Surface(
                    color = droidColors.overlaySurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = DroidSpacing.xl),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = DroidSpacing.lg, vertical = DroidSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .scale(if (isRecordingActive) scale else 1f)
                                .clip(CircleShape)
                                .background(if (isPaused) droidColors.warning else MaterialTheme.colorScheme.error),
                        )
                        Text(
                            text = if (isPaused) "PAUSED $timeString" else "REC $timeString",
                            color = droidColors.onOverlaySurface,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (val state = recordingState) {
                        RecordingStatus.Idle, is RecordingStatus.Completed, is RecordingStatus.Error -> {
                            IconButton(
                                onClick = { recorder.startRecording(saveToMediaStore = true) },
                                modifier = Modifier.size(72.dp).border(4.dp, MaterialTheme.colorScheme.primary, CircleShape).padding(6.dp),
                            ) {
                                Box(Modifier.fillMaxSize().clip(CircleShape).background(MaterialTheme.colorScheme.error))
                            }
                        }
                        is RecordingStatus.Starting -> Text("Initializing recorder (${state.targetQuality})...")
                        is RecordingStatus.Recording, is RecordingStatus.Paused -> {
                            val isPaused = state is RecordingStatus.Paused
                            FilledTonalIconButton(
                                onClick = { if (isPaused) recorder.resumeRecording() else recorder.pauseRecording() },
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (isPaused) "Resume" else "Pause",
                                )
                            }
                            IconButton(
                                onClick = { recorder.stopRecording() },
                                modifier = Modifier.size(72.dp).border(4.dp, MaterialTheme.colorScheme.error, CircleShape).padding(6.dp),
                            ) {
                                Box(Modifier.size(28.dp).clip(RoundedCornerShape(DroidSpacing.xs)).background(MaterialTheme.colorScheme.error))
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = recordingState is RecordingStatus.Completed) {
                    (recordingState as? RecordingStatus.Completed)?.let { completed ->
                        val details = buildString {
                            append("Duration: ${completed.durationSeconds}s | Size: ${LabFormatters.formatBytes(completed.bytesRecorded)}")
                            completed.filePath?.let { append("\nFile: $it") }
                            completed.outputUri?.let { append("\nURI: $it") }
                        }
                        LabBanner(
                            title = "Recording Saved Successfully",
                            message = details,
                            tone = LabTone.SUCCESS,
                            modifier = Modifier.padding(top = DroidSpacing.lg),
                        )
                    }
                }
                AnimatedVisibility(visible = recordingState is RecordingStatus.Error) {
                    (recordingState as? RecordingStatus.Error)?.let { err ->
                        LabBanner(
                            message = err.message,
                            tone = LabTone.ERROR,
                            modifier = Modifier.padding(top = DroidSpacing.lg),
                        )
                    }
                }
                val cam2Label = when (val st = camera2State) {
                    Camera2MediaRecorder.PipelineState.Idle -> "Camera2 Pipeline: Idle"
                    Camera2MediaRecorder.PipelineState.Initializing -> "Camera2 Pipeline: Initializing"
                    Camera2MediaRecorder.PipelineState.Previewing -> "Camera2 Pipeline: Previewing"
                    is Camera2MediaRecorder.PipelineState.Recording -> "Camera2 Recording: ${st.outputPath} (${st.durationSeconds}s)"
                    is Camera2MediaRecorder.PipelineState.Finished -> "Camera2 Finished: ${st.file.name} (${st.durationSeconds}s, ${st.file.length()}B)"
                    is Camera2MediaRecorder.PipelineState.Error -> "Camera2 Error: ${st.message}"
                }
                Text(
                    text = cam2Label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = DroidSpacing.sm),
                )
            }
        }
    }
}
