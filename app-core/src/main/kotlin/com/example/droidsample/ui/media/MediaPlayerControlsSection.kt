package com.example.droidsample.ui.media

import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.media.MediaPlayerController
import java.util.Locale

/**
 * Interactive control panel exposing all advanced [MediaPlayer] APIs from [MediaPlayerController]:
 * playback/sync parameters, VolumeShaper, aux effects, audio routing, track selection,
 * timed text sources, diagnostic listeners, and DRM lifecycle operations.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPlayerControlsSection(
    playerController: MediaPlayerController,
    selectedUri: Uri?,
    modifier: Modifier = Modifier
) {
    val eventLog by playerController.eventLog.collectAsState()
    val bufferingPercent by playerController.bufferingPercent.collectAsState()
    val videoSize by playerController.videoSize.collectAsState()
    val routedDevices by playerController.routedDevices.collectAsState()
    val tracks by playerController.trackList.collectAsState()

    var expanded by remember { mutableStateOf(false) }
    var screenOnWhilePlaying by remember { mutableStateOf(false) }
    var scalingMode by remember { mutableIntStateOf(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playbackPitch by remember { mutableFloatStateOf(1.0f) }
    var auxSendLevel by remember { mutableFloatStateOf(0.5f) }
    var paramsStatus by remember { mutableStateOf<String?>(null) }
    var drmPropertyName by remember { mutableStateOf("vendor") }
    var drmPropertyValue by remember { mutableStateOf("widevine") }
    var drmStatus by remember { mutableStateOf<String?>(null) }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            playerController.addTimedTextSource(uri)
        }
    }

    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MediaPlayer Advanced Controls",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Video ${videoSize.first}x${videoSize.second} • Buffer $bufferingPercent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Hide" else "Expand")
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider()

                    // Lifecycle, Surface & Power
                    Text("Lifecycle, Surface & Scaling", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { selectedUri?.let { playerController.createFromUri(it) } },
                            enabled = selectedUri != null
                        ) { Text("MediaPlayer.create") }
                        OutlinedButton(onClick = { playerController.setSurface(null) }) {
                            Text("Detach Surface")
                        }
                        OutlinedButton(onClick = { playerController.setWakeMode(PowerManager.PARTIAL_WAKE_LOCK) }) {
                            Text("WakeMode")
                        }
                        OutlinedButton(onClick = { playerController.setAudioStreamType(AudioManager.STREAM_MUSIC) }) {
                            Text("Stream Music")
                        }
                        OutlinedButton(
                            onClick = { playerController.setNextMediaPlayer(selectedUri) },
                            enabled = selectedUri != null
                        ) { Text("Queue Next") }
                        OutlinedButton(onClick = { playerController.setNextMediaPlayer(null) }) {
                            Text("Clear Next")
                        }
                        OutlinedButton(onClick = {
                            val looping = playerController.isLooping()
                            playerController.setLooping(!looping)
                        }) {
                            Text("Toggle Loop")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Screen On While Playing", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = screenOnWhilePlaying,
                            onCheckedChange = {
                                screenOnWhilePlaying = it
                                playerController.setScreenOnWhilePlaying(it)
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT to "Scale Fit",
                            MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING to "Scale Crop"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = scalingMode == mode,
                                onClick = {
                                    scalingMode = mode
                                    playerController.setVideoScalingMode(mode)
                                },
                                label = { Text(label) }
                            )
                        }
                        OutlinedButton(onClick = {
                            val w = playerController.getVideoWidth()
                            val h = playerController.getVideoHeight()
                            paramsStatus = "Video dimensions: ${w}x${h}"
                        }) {
                            Text("Read Size")
                        }
                    }

                    HorizontalDivider()

                    // PlaybackParams, SyncParams, VolumeShaper & Aux Effects
                    Text("Playback, Sync & Audio Effects", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = String.format(Locale.US, "Speed: %.2fx  |  Pitch: %.2fx", playbackSpeed, playbackPitch),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = playbackSpeed,
                        onValueChange = { playbackSpeed = it },
                        valueRange = 0.5f..2.0f
                    )
                    Slider(
                        value = playbackPitch,
                        onValueChange = { playbackPitch = it },
                        valueRange = 0.5f..2.0f
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(onClick = { playerController.setPlaybackParams(playbackSpeed, playbackPitch) }) {
                            Text("Apply Speed/Pitch")
                        }
                        OutlinedButton(onClick = {
                            val p = playerController.getPlaybackParams()
                            paramsStatus = p?.let { "PlaybackParams(speed=${it.speed}, pitch=${it.pitch})" } ?: "PlaybackParams unavailable"
                        }) { Text("Get PlaybackParams") }
                        OutlinedButton(onClick = { playerController.setSyncParams() }) {
                            Text("Set SyncParams")
                        }
                        OutlinedButton(onClick = {
                            val s = playerController.getSyncParams()
                            paramsStatus = s?.let { "SyncParams(src=${it.syncSource}, tol=${it.tolerance})" } ?: "SyncParams unavailable"
                        }) { Text("Get SyncParams") }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            FilledTonalButton(onClick = { playerController.applyVolumeShaperFade() }) {
                                Text("VolumeShaper Fade")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { playerController.attachAuxEffect(0) }) {
                            Text("Attach Aux 0")
                        }
                        Slider(
                            value = auxSendLevel,
                            onValueChange = {
                                auxSendLevel = it
                                playerController.setAuxEffectSendLevel(it)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    paramsStatus?.let { status ->
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    HorizontalDivider()

                    // Tracks & Timed Text
                    Text("Tracks & Timed Text", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { playerController.refreshTrackInfo() }) {
                            Text("Get TrackInfo")
                        }
                        OutlinedButton(onClick = {
                            val idx = playerController.getSelectedTrack(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO)
                            paramsStatus = "Selected audio track: $idx"
                        }) { Text("Selected Audio Track") }
                        OutlinedButton(onClick = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip")) }) {
                            Text("Add TimedText (.srt)")
                        }
                    }

                    tracks.forEach { track ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${track.index} ${track.typeLabel} (${track.language})",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = { playerController.selectTrack(track.index) }) {
                                    Text("Select")
                                }
                                OutlinedButton(onClick = { playerController.deselectTrack(track.index) }) {
                                    Text("Deselect")
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Audio Routing & Diagnostic Listeners
                    Text("Routing & Listeners", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { playerController.refreshRoutedDevices() }) {
                            Text("Get RoutedDevices")
                        }
                        OutlinedButton(onClick = { playerController.addOnRoutingChangedListener() }) {
                            Text("Add Routing Listener")
                        }
                        OutlinedButton(onClick = { playerController.removeOnRoutingChangedListener() }) {
                            Text("Remove Routing")
                        }
                        FilledTonalButton(onClick = { playerController.attachDiagnosticListeners() }) {
                            Text("Attach Listeners")
                        }
                        OutlinedButton(onClick = { playerController.clearExtendedListeners() }) {
                            Text("Clear Listeners")
                        }
                    }
                    if (routedDevices.isNotEmpty()) {
                        Text(
                            text = "Routed: ${routedDevices.joinToString()}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    HorizontalDivider()

                    // DRM Diagnostics (API 26+)
                    Text("DRM Lifecycle (API 26+)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = drmPropertyName,
                            onValueChange = { drmPropertyName = it },
                            label = { Text("Property") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = drmPropertyValue,
                            onValueChange = { drmPropertyValue = it },
                            label = { Text("Value") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { playerController.attachDrmListeners() }) { Text("DRM Listeners") }
                        OutlinedButton(onClick = { drmStatus = playerController.getDrmInfoSummary() }) { Text("Get DrmInfo") }
                        OutlinedButton(onClick = { playerController.prepareDrm() }) { Text("Prepare DRM") }
                        OutlinedButton(onClick = { playerController.releaseDrm() }) { Text("Release DRM") }
                        OutlinedButton(onClick = { drmStatus = playerController.getDrmPropertyString(drmPropertyName) }) { Text("Get Prop") }
                        OutlinedButton(onClick = { playerController.setDrmPropertyString(drmPropertyName, drmPropertyValue) }) { Text("Set Prop") }
                        OutlinedButton(onClick = { drmStatus = playerController.getKeyRequest() }) { Text("KeyRequest") }
                        OutlinedButton(onClick = { drmStatus = playerController.provideKeyResponse() }) { Text("KeyResponse") }
                        OutlinedButton(onClick = { playerController.restoreKeys() }) { Text("Restore Keys") }
                    }
                    drmStatus?.let { status ->
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }

                    // Event Log
                    if (eventLog.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Event Log (${eventLog.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { playerController.clearEventLog() }) {
                                Text("Clear")
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                eventLog.takeLast(8).forEach { entry ->
                                    Text(
                                        text = "• $entry",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
