package com.example.droidsample.ui.audiopro

import android.media.AudioTrack
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.audiopro.AudioTrackExtendedLab
import com.example.droidsample.audiopro.AudioTrackLabState
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabMultiChipSelector
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/** Callback toggle options exposed in [AudioTrackExtendedTab]. */
private enum class TrackCallbackOption(val label: String) {
    POSITION("Position Listener"),
    ROUTING("Routing Listener"),
    CODEC("Codec Listener"),
    STREAM("Stream Callback"),
}

/**
 * Tab exposing all extended [AudioTrack] inspection, volume shaping, routing, offload,
 * static buffer, and callback APIs via [AudioTrackExtendedLab].
 */
@Composable
internal fun AudioTrackExtendedTab(
    lab: AudioTrackExtendedLab,
    state: AudioTrackLabState,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var staticModeSelected by remember { mutableStateOf(false) }
    var volumeGain by remember { mutableFloatStateOf(1.0f) }

    val selectedCallbacks = remember(
        state.positionListenerRegistered,
        state.routingListenerRegistered,
        state.codecListenerRegistered,
        state.streamCallbackRegistered,
    ) {
        buildSet {
            if (state.positionListenerRegistered) add(TrackCallbackOption.POSITION)
            if (state.routingListenerRegistered) add(TrackCallbackOption.ROUTING)
            if (state.codecListenerRegistered) add(TrackCallbackOption.CODEC)
            if (state.streamCallbackRegistered) add(TrackCallbackOption.STREAM)
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "AudioTrack Extended Lab",
                subtitle = "${if (state.isStaticMode) "STATIC" else "STREAM"} • PlayState: ${state.playState}",
                icon = Icons.Filled.Audiotrack,
                tone = if (state.isInitialized) LabTone.SUCCESS else LabTone.NEUTRAL,
                badge = {
                    LabStatusBadge(
                        text = if (state.isInitialized) "State ${state.trackState}" else "Uninitialized",
                        tone = if (state.isInitialized) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                if (state.lastResult.isNotBlank()) {
                    LabBanner(message = state.lastResult, tone = LabTone.INFO)
                }

                LabMetricGrid(
                    columns = 2,
                    metrics = listOf(
                        LabMetric("Sample Rate", "${state.sampleRateHz} Hz", tone = LabTone.PRIMARY),
                        LabMetric("Native Rate", "${state.nativeOutputSampleRate} Hz", tone = LabTone.INFO),
                        LabMetric("Head Pos", "${state.playbackHeadPosition}"),
                        LabMetric(
                            "Underruns",
                            "${state.underrunCount}",
                            tone = if (state.underrunCount > 0) LabTone.WARNING else LabTone.NEUTRAL,
                        ),
                    ),
                )

                LabBooleanRow(
                    label = "Initialized",
                    enabled = state.isInitialized,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabBooleanRow(
                    label = "Direct Playback Supported",
                    enabled = state.isDirectPlaybackSupported,
                )
                LabBooleanRow(
                    label = "Offloaded Playback",
                    enabled = state.isOffloadedPlayback,
                    trueLabel = "Active",
                    falseLabel = "Inactive",
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "Extended Track Telemetry",
                subtitle = "Format, buffer, offload, dual-mono, and routing properties",
            ) {
                LabKeyValueRow("Channel Config", "${state.channelCount} ch (mask ${state.channelConfiguration})")
                LabKeyValueRow("Audio Format", "${state.audioFormat}", monospace = true)
                LabKeyValueRow("Buffer (Size / Cap)", "${state.bufferSizeInFrames} / ${state.bufferCapacityInFrames} frames")
                LabKeyValueRow("PerfMode / StreamType", "${state.performanceMode} / ${state.streamType}")
                LabKeyValueRow("Volume Range", "${state.minVolume}..${state.maxVolume}")
                LabKeyValueRow("Offload Delay / Pad", "delay=${state.offloadDelay}, pad=${state.offloadPadding}")
                LabKeyValueRow(
                    "StartThresh / Marker / Period",
                    "${state.startThresholdInFrames} / ${state.notificationMarkerPosition} / ${state.positionNotificationPeriod}",
                )
                LabKeyValueRow(
                    "DualMono / AD Mix",
                    "${state.dualMonoMode} / ${state.audioDescriptionMixLeveldB} dB",
                )
                LabKeyValueRow("LogSessionId", state.logSessionId, monospace = true)
                LabKeyValueRow("AudioAttributes", state.audioAttributesSummary)
                LabKeyValueRow(
                    "Speed / Pitch / Rate",
                    "${state.playbackSpeed}x / ${state.playbackPitch}x (${state.playbackRate} Hz)",
                )
                LabKeyValueRow("Preferred Device", state.preferredDeviceName)
                LabKeyValueRow("Routed Device", state.routedDeviceName)
                LabKeyValueRow("Routed Devices", state.routedDevicesSummary)
            }
        }

        item {
            LabSectionCard(
                title = "Lifecycle & Transfer Mode",
                icon = Icons.Filled.Audiotrack,
            ) {
                LabChipSelector(
                    options = listOf(false, true),
                    selected = staticModeSelected,
                    onSelect = { staticModeSelected = it },
                    labelProvider = { if (it) "MODE_STATIC" else "MODE_STREAM" },
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Initialize",
                            style = LabActionStyle.FILLED,
                            onClick = {
                                lab.initializeTrack(staticMode = staticModeSelected)
                                    .onFailure { onActionFeedback(it.message ?: "Init failed") }
                            },
                        ),
                        LabAction("Play", style = LabActionStyle.TONAL, onClick = { lab.play() }),
                        LabAction("Pause", style = LabActionStyle.OUTLINED, onClick = { lab.pause() }),
                        LabAction("Stop", style = LabActionStyle.DESTRUCTIVE, onClick = { lab.stop() }),
                        LabAction("Reload Static", style = LabActionStyle.OUTLINED, onClick = { lab.reloadStaticData() }),
                        LabAction("Refresh", style = LabActionStyle.OUTLINED, onClick = { lab.refreshTelemetry() }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Volume, Aux Effects & VolumeShaper",
                icon = Icons.Filled.VolumeUp,
            ) {
                LabLabeledSlider(
                    label = "Gain",
                    value = volumeGain,
                    onValueChange = {
                        volumeGain = it
                        lab.setVolume(it)
                    },
                    valueText = "${(volumeGain * 100).roundToInt()}%",
                    valueRange = 0f..1f,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Left Only", style = LabActionStyle.OUTLINED, onClick = { lab.setStereoVolume(1f, 0f) }),
                        LabAction("Center", style = LabActionStyle.OUTLINED, onClick = { lab.setStereoVolume(1f, 1f) }),
                        LabAction("Right Only", style = LabActionStyle.OUTLINED, onClick = { lab.setStereoVolume(0f, 1f) }),
                        LabAction("Attach Aux(0)", style = LabActionStyle.OUTLINED, onClick = { lab.attachAuxEffect(0) }),
                        LabAction("Aux Send 0.5", style = LabActionStyle.OUTLINED, onClick = { lab.setAuxEffectSendLevel(0.5f) }),
                        LabAction("VolumeShaper", style = LabActionStyle.TONAL, onClick = { lab.createAndApplyVolumeShaper() }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Buffer, PlaybackParams & Position",
                icon = Icons.Filled.Speed,
            ) {
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Half Buffer",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                val cap = state.bufferCapacityInFrames.coerceAtLeast(1024)
                                lab.setBufferSizeInFrames(cap / 2)
                            },
                        ),
                        LabAction("StartThresh 512", style = LabActionStyle.OUTLINED, onClick = { lab.setStartThresholdInFrames(512) }),
                        LabAction("0.75x Speed", style = LabActionStyle.OUTLINED, onClick = { lab.setPlaybackParams(0.75f, 1.0f) }),
                        LabAction("1.0x Speed", style = LabActionStyle.OUTLINED, onClick = { lab.setPlaybackParams(1.0f, 1.0f) }),
                        LabAction("1.5x / 1.2p", style = LabActionStyle.OUTLINED, onClick = { lab.setPlaybackParams(1.5f, 1.2f) }),
                        LabAction("Rate 44.1k", style = LabActionStyle.OUTLINED, onClick = { lab.setPlaybackRate(44_100) }),
                        LabAction("Head -> 0", style = LabActionStyle.OUTLINED, onClick = { lab.setPlaybackHeadPosition(0) }),
                        LabAction("Loop 2x", style = LabActionStyle.OUTLINED, onClick = { lab.setLoopPoints(0, 24_000, 2) }),
                        LabAction("Marker 12k", style = LabActionStyle.OUTLINED, onClick = { lab.setNotificationMarkerPosition(12_000) }),
                        LabAction("Period 4.8k", style = LabActionStyle.OUTLINED, onClick = { lab.setPositionNotificationPeriod(4_800) }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Routing, Offload, DualMono & Session",
                icon = Icons.Filled.Router,
            ) {
                LabActionRow(
                    actions = listOf(
                        LabAction("First Output Dev", style = LabActionStyle.OUTLINED, onClick = { lab.setPreferredDevice(true) }),
                        LabAction("Default Dev", style = LabActionStyle.OUTLINED, onClick = { lab.setPreferredDevice(false) }),
                        LabAction(
                            label = "DualMono Off",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    AudioTrack.DUAL_MONO_MODE_OFF
                                } else {
                                    0
                                }
                                lab.setDualMonoMode(mode)
                            },
                        ),
                        LabAction(
                            label = "DualMono LL",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    AudioTrack.DUAL_MONO_MODE_LL
                                } else {
                                    1
                                }
                                lab.setDualMonoMode(mode)
                            },
                        ),
                        LabAction("AD Mix -6dB", style = LabActionStyle.OUTLINED, onClick = { lab.setAudioDescriptionMixLeveldB(-6f) }),
                        LabAction("Offload Pad", style = LabActionStyle.OUTLINED, onClick = { lab.setOffloadDelayPadding(64, 64) }),
                        LabAction("Offload EOS", style = LabActionStyle.OUTLINED, onClick = { lab.setOffloadEndOfStream() }),
                        LabAction("Presentation(0)", style = LabActionStyle.OUTLINED, onClick = { lab.setPresentation(0) }),
                        LabAction("LogSessionId", style = LabActionStyle.OUTLINED, onClick = { lab.setLogSessionId() }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Diagnostics & Callbacks",
                icon = Icons.Filled.BugReport,
            ) {
                val diagActions = buildList {
                    add(LabAction("Get Timestamp", style = LabActionStyle.OUTLINED, onClick = { lab.getTimestamp() }))
                    add(LabAction("Get Metrics", style = LabActionStyle.OUTLINED, onClick = { lab.getMetrics() }))
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        add(LabAction("LogSessionId", style = LabActionStyle.OUTLINED, onClick = { lab.getLogSessionId() }))
                    }
                }
                LabActionRow(actions = diagActions)

                LabKeyValueRow("Timestamp", state.timestampSummary, monospace = true)
                LabKeyValueRow("Metrics", state.metricsSummary, monospace = true)

                LabMultiChipSelector(
                    options = TrackCallbackOption.entries,
                    selected = selectedCallbacks,
                    onToggle = { option ->
                        when (option) {
                            TrackCallbackOption.POSITION ->
                                lab.togglePositionUpdateListener(!state.positionListenerRegistered)
                            TrackCallbackOption.ROUTING ->
                                lab.toggleRoutingChangedListener(!state.routingListenerRegistered)
                            TrackCallbackOption.CODEC ->
                                lab.toggleCodecFormatChangedListener(!state.codecListenerRegistered)
                            TrackCallbackOption.STREAM ->
                                lab.toggleStreamEventCallback(!state.streamCallbackRegistered)
                        }
                    },
                    labelProvider = { it.label },
                )
            }
        }

        item {
            LabLogConsole(
                title = "Callback Logs",
                logs = state.eventLogs,
                emptyMessage = "No AudioTrack callback events recorded yet.",
            )
        }
    }
}
