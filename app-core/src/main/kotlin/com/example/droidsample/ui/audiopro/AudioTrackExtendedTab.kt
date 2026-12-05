package com.example.droidsample.ui.audiopro

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audiopro.AudioTrackExtendedLab
import com.example.droidsample.audiopro.AudioTrackLabState
import kotlin.math.roundToInt

/**
 * Tab exposing all extended [AudioTrack] inspection, volume shaping, routing, offload,
 * static buffer, and callback APIs via [AudioTrackExtendedLab].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioTrackExtendedTab(
    lab: AudioTrackExtendedLab,
    state: AudioTrackLabState,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var staticModeSelected by remember { mutableStateOf(false) }
    var volumeGain by remember { mutableFloatStateOf(1.0f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Status & Last Result Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "AudioTrack Extended Lab",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = state.lastResult,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Initialized: ${state.isInitialized} (${if (state.isStaticMode) "STATIC" else "STREAM"})  •  State: ${state.trackState}  •  PlayState: ${state.playState}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Rate: ${state.sampleRateHz} Hz (Native ${state.nativeOutputSampleRate} Hz)  •  Ch: ${state.channelCount} (mask ${state.channelConfiguration})  •  Fmt: ${state.audioFormat}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Buffer: ${state.bufferSizeInFrames}/${state.bufferCapacityInFrames} frames  •  Head: ${state.playbackHeadPosition}  •  Underruns: ${state.underrunCount}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "PerfMode: ${state.performanceMode}  •  StreamType: ${state.streamType}  •  VolRange: ${state.minVolume}..${state.maxVolume}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "DirectSupported: ${state.isDirectPlaybackSupported}  •  Offload: ${state.isOffloadedPlayback} (delay=${state.offloadDelay}, pad=${state.offloadPadding})",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "StartThresh: ${state.startThresholdInFrames}  •  Marker: ${state.notificationMarkerPosition}  •  Period: ${state.positionNotificationPeriod}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "DualMono: ${state.dualMonoMode}  •  AD Mix: ${state.audioDescriptionMixLeveldB} dB  •  LogSession: ${state.logSessionId}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Attrs: ${state.audioAttributesSummary}  •  Speed/Pitch: ${state.playbackSpeed}x / ${state.playbackPitch}x (rate ${state.playbackRate})",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Preferred: ${state.preferredDeviceName}  •  Routed: ${state.routedDeviceName}  •  RoutedList: ${state.routedDevicesSummary}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Lifecycle & Mode Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Lifecycle & Transfer Mode",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !staticModeSelected,
                        onClick = { staticModeSelected = false },
                        label = { Text("MODE_STREAM") },
                    )
                    FilterChip(
                        selected = staticModeSelected,
                        onClick = { staticModeSelected = true },
                        label = { Text("MODE_STATIC") },
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        onClick = {
                            lab.initializeTrack(staticMode = staticModeSelected)
                                .onFailure { onActionFeedback(it.message ?: "Init failed") }
                        },
                    ) { Text("Initialize") }
                    OutlinedButton(onClick = { lab.play() }) { Text("Play") }
                    OutlinedButton(onClick = { lab.pause() }) { Text("Pause") }
                    OutlinedButton(onClick = { lab.stop() }) { Text("Stop") }
                    OutlinedButton(onClick = { lab.reloadStaticData() }) { Text("Reload Static") }
                    OutlinedButton(onClick = { lab.refreshTelemetry() }) { Text("Refresh") }
                }
            }
        }

        // Volume, Effects & VolumeShaper
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Volume, Aux Effects & VolumeShaper",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Gain: ${(volumeGain * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = volumeGain,
                    onValueChange = {
                        volumeGain = it
                        lab.setVolume(it)
                    },
                    valueRange = 0f..1f,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = { lab.setStereoVolume(1f, 0f) }) { Text("Left Only") }
                    OutlinedButton(onClick = { lab.setStereoVolume(1f, 1f) }) { Text("Center") }
                    OutlinedButton(onClick = { lab.setStereoVolume(0f, 1f) }) { Text("Right Only") }
                    OutlinedButton(onClick = { lab.attachAuxEffect(0) }) { Text("Attach Aux(0)") }
                    OutlinedButton(onClick = { lab.setAuxEffectSendLevel(0.5f) }) { Text("Aux Send 0.5") }
                    OutlinedButton(onClick = { lab.createAndApplyVolumeShaper() }) { Text("VolumeShaper") }
                }
            }
        }

        // Buffer, PlaybackParams & Position Controls
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Buffer, PlaybackParams & Position",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val cap = state.bufferCapacityInFrames.coerceAtLeast(1024)
                            lab.setBufferSizeInFrames(cap / 2)
                        },
                    ) { Text("Half Buffer") }
                    OutlinedButton(onClick = { lab.setStartThresholdInFrames(512) }) { Text("StartThresh 512") }
                    OutlinedButton(onClick = { lab.setPlaybackParams(0.75f, 1.0f) }) { Text("0.75x Speed") }
                    OutlinedButton(onClick = { lab.setPlaybackParams(1.0f, 1.0f) }) { Text("1.0x Speed") }
                    OutlinedButton(onClick = { lab.setPlaybackParams(1.5f, 1.2f) }) { Text("1.5x / 1.2p") }
                    OutlinedButton(onClick = { lab.setPlaybackRate(44_100) }) { Text("Rate 44.1k") }
                    OutlinedButton(onClick = { lab.setPlaybackHeadPosition(0) }) { Text("Head -> 0") }
                    OutlinedButton(onClick = { lab.setLoopPoints(0, 24_000, 2) }) { Text("Loop 2x") }
                    OutlinedButton(onClick = { lab.setNotificationMarkerPosition(12_000) }) { Text("Marker 12k") }
                    OutlinedButton(onClick = { lab.setPositionNotificationPeriod(4_800) }) { Text("Period 4.8k") }
                }
            }
        }

        // Routing, Offload, DualMono, Presentation & LogSession
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Routing, Offload, DualMono & Session",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = { lab.setPreferredDevice(true) }) { Text("First Output Dev") }
                    OutlinedButton(onClick = { lab.setPreferredDevice(false) }) { Text("Default Dev") }
                    OutlinedButton(
                        onClick = {
                            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                android.media.AudioTrack.DUAL_MONO_MODE_OFF
                            } else {
                                0
                            }
                            lab.setDualMonoMode(mode)
                        },
                    ) { Text("DualMono Off") }
                    OutlinedButton(
                        onClick = {
                            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                android.media.AudioTrack.DUAL_MONO_MODE_LL
                            } else {
                                1
                            }
                            lab.setDualMonoMode(mode)
                        },
                    ) { Text("DualMono LL") }
                    OutlinedButton(onClick = { lab.setAudioDescriptionMixLeveldB(-6f) }) { Text("AD Mix -6dB") }
                    OutlinedButton(onClick = { lab.setOffloadDelayPadding(64, 64) }) { Text("Offload Pad") }
                    OutlinedButton(onClick = { lab.setOffloadEndOfStream() }) { Text("Offload EOS") }
                    OutlinedButton(onClick = { lab.setPresentation(0) }) { Text("Presentation(0)") }
                    OutlinedButton(onClick = { lab.setLogSessionId() }) { Text("LogSessionId") }
                }
            }
        }

        // Diagnostics & Callbacks
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Diagnostics & Callbacks",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { lab.getTimestamp() }) { Text("Get Timestamp") }
                    OutlinedButton(onClick = { lab.getMetrics() }) { Text("Get Metrics") }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        OutlinedButton(onClick = { lab.getLogSessionId() }) { Text("LogSessionId") }
                    }
                }
                Text(
                    text = "Timestamp: ${state.timestampSummary}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Metrics: ${state.metricsSummary}",
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = state.positionListenerRegistered,
                        onClick = { lab.togglePositionUpdateListener(!state.positionListenerRegistered) },
                        label = { Text("Position Listener") },
                    )
                    FilterChip(
                        selected = state.routingListenerRegistered,
                        onClick = { lab.toggleRoutingChangedListener(!state.routingListenerRegistered) },
                        label = { Text("Routing Listener") },
                    )
                    FilterChip(
                        selected = state.codecListenerRegistered,
                        onClick = { lab.toggleCodecFormatChangedListener(!state.codecListenerRegistered) },
                        label = { Text("Codec Listener") },
                    )
                    FilterChip(
                        selected = state.streamCallbackRegistered,
                        onClick = { lab.toggleStreamEventCallback(!state.streamCallbackRegistered) },
                        label = { Text("Stream Callback") },
                    )
                }

                if (state.eventLogs.isNotEmpty()) {
                    Text(
                        text = "Callback Logs",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    state.eventLogs.forEach { log ->
                        Text(
                            text = "• $log",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
