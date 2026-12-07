package com.example.droidsample.ui.audiopro

import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabMultiChipSelector
import com.example.droidsample.ui.common.LabQuickActions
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

/** Tab exposing extended [AudioTrack] inspection, volume shaping, routing, offload, static buffer, and callback APIs. */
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
        state.positionListenerRegistered, state.routingListenerRegistered,
        state.codecListenerRegistered, state.streamCallbackRegistered,
    ) {
        setOfNotNull(
            TrackCallbackOption.POSITION.takeIf { state.positionListenerRegistered },
            TrackCallbackOption.ROUTING.takeIf { state.routingListenerRegistered },
            TrackCallbackOption.CODEC.takeIf { state.codecListenerRegistered },
            TrackCallbackOption.STREAM.takeIf { state.streamCallbackRegistered },
        )
    }

    val dualMonoOff = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) AudioTrack.DUAL_MONO_MODE_OFF else 0
    val dualMonoLl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) AudioTrack.DUAL_MONO_MODE_LL else 1

    LabTabPage(modifier = modifier) {
        item {
            val tone = if (state.isInitialized) LabTone.SUCCESS else LabTone.NEUTRAL
            LabSectionCard(
                title = "AudioTrack Extended Lab",
                subtitle = "${if (state.isStaticMode) "STATIC" else "STREAM"} • PlayState: ${state.playState}",
                icon = Icons.Filled.Audiotrack,
                tone = tone,
                badge = { LabStatusBadge(if (state.isInitialized) "State ${state.trackState}" else "Uninitialized", tone) },
            ) {
                if (state.lastResult.isNotBlank()) LabBanner(message = state.lastResult, tone = LabTone.INFO)
                LabMetricGrid(
                    columns = 2,
                    metrics = listOf(
                        LabMetric("Sample Rate", "${state.sampleRateHz} Hz", tone = LabTone.PRIMARY),
                        LabMetric("Native Rate", "${state.nativeOutputSampleRate} Hz", tone = LabTone.INFO),
                        LabMetric("Head Pos", "${state.playbackHeadPosition}"),
                        LabMetric("Underruns", "${state.underrunCount}", tone = if (state.underrunCount > 0) LabTone.WARNING else LabTone.NEUTRAL),
                    ),
                )
                LabBooleanList("Initialized" to state.isInitialized, "Direct Playback Supported" to state.isDirectPlaybackSupported, "Offloaded Playback" to state.isOffloadedPlayback, trueLabel = "Yes", falseLabel = "No")
            }
        }

        item {
            LabCollapsibleSection(
                title = "Extended Track Telemetry",
                subtitle = "Format, buffer, offload, dual-mono, and routing properties",
            ) {
                LabKeyValueList(
                    "Channel Config" to "${state.channelCount} ch (mask ${state.channelConfiguration})",
                    "Buffer (Size / Cap)" to "${state.bufferSizeInFrames} / ${state.bufferCapacityInFrames} frames",
                    "PerfMode / StreamType" to "${state.performanceMode} / ${state.streamType}",
                    "Volume Range" to "${state.minVolume}..${state.maxVolume}",
                    "Offload Delay / Pad" to "delay=${state.offloadDelay}, pad=${state.offloadPadding}",
                    "StartThresh / Marker / Period" to "${state.startThresholdInFrames} / ${state.notificationMarkerPosition} / ${state.positionNotificationPeriod}",
                    "DualMono / AD Mix" to "${state.dualMonoMode} / ${state.audioDescriptionMixLeveldB} dB",
                    "AudioAttributes" to state.audioAttributesSummary,
                    "Speed / Pitch / Rate" to "${state.playbackSpeed}x / ${state.playbackPitch}x (${state.playbackRate} Hz)",
                    "Preferred Device" to state.preferredDeviceName,
                    "Routed Device" to state.routedDeviceName,
                    "Routed Devices" to state.routedDevicesSummary,
                )
                LabKeyValueList("Audio Format" to "${state.audioFormat}", "LogSessionId" to state.logSessionId, monospace = true)
            }
        }

        item {
            LabSectionCard("Lifecycle & Transfer Mode", icon = Icons.Filled.Audiotrack) {
                LabChipSelector(listOf(false, true), staticModeSelected, { staticModeSelected = it }, { if (it) "MODE_STATIC" else "MODE_STREAM" })
                LabActionRow(
                    listOf(
                        LabAction("Initialize", { lab.initializeTrack(staticMode = staticModeSelected).onFailure { onActionFeedback(it.message ?: "Init failed") } }, style = LabActionStyle.FILLED),
                        LabAction("Play", { lab.play(); Unit }, style = LabActionStyle.TONAL),
                        LabAction("Pause", { lab.pause(); Unit }, style = LabActionStyle.OUTLINED),
                        LabAction("Stop", { lab.stop(); Unit }, style = LabActionStyle.DESTRUCTIVE),
                        LabAction("Reload Static", { lab.reloadStaticData(); Unit }, style = LabActionStyle.OUTLINED),
                        LabAction("Refresh", { lab.refreshTelemetry(); Unit }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard("Volume, Aux Effects & VolumeShaper", icon = Icons.AutoMirrored.Filled.VolumeUp) {
                LabLabeledSlider(
                    label = "Gain",
                    value = volumeGain,
                    onValueChange = { volumeGain = it; lab.setVolume(it) },
                    valueText = "${(volumeGain * 100).roundToInt()}%",
                    valueRange = 0f..1f,
                )
                LabQuickActions(
                    "Left Only" to { lab.setStereoVolume(1f, 0f); Unit },
                    "Center" to { lab.setStereoVolume(1f, 1f); Unit },
                    "Right Only" to { lab.setStereoVolume(0f, 1f); Unit },
                    "Attach Aux(0)" to { lab.attachAuxEffect(0); Unit },
                    "Aux Send 0.5" to { lab.setAuxEffectSendLevel(0.5f); Unit },
                    "VolumeShaper" to { lab.createAndApplyVolumeShaper(); Unit },
                    "Replace Cubic" to { lab.replaceVolumeShaperCurve(presetIndex = 1); Unit },
                    "Replace S-Curve" to { lab.replaceVolumeShaperCurve(presetIndex = 2, invert = true); Unit },
                    "Replace Sine" to { lab.replaceVolumeShaperCurve(presetIndex = 3, reflect = true); Unit },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard("Buffer, PlaybackParams & Position", icon = Icons.Filled.Speed) {
                LabQuickActions(
                    "Half Buffer" to { lab.setBufferSizeInFrames(state.bufferCapacityInFrames.coerceAtLeast(1024) / 2); Unit },
                    "StartThresh 512" to { lab.setStartThresholdInFrames(512); Unit },
                    "0.75x Speed" to { lab.setPlaybackParams(0.75f, 1.0f, PlaybackParams.AUDIO_FALLBACK_MODE_DEFAULT); Unit },
                    "1.0x Speed" to { lab.setPlaybackParams(1.0f, 1.0f, PlaybackParams.AUDIO_FALLBACK_MODE_MUTE); Unit },
                    "1.5x / 1.2p" to { lab.setPlaybackParams(1.5f, 1.2f, PlaybackParams.AUDIO_FALLBACK_MODE_FAIL); Unit },
                    "Track Format" to { lab.getTrackFormatInfo(); Unit },
                    "Rate 44.1k" to { lab.setPlaybackRate(44_100); Unit },
                    "Head -> 0" to { lab.setPlaybackHeadPosition(0); Unit },
                    "Loop 2x" to { lab.setLoopPoints(0, 24_000, 2); Unit },
                    "Marker 12k" to { lab.setNotificationMarkerPosition(12_000); Unit },
                    "Period 4.8k" to { lab.setPositionNotificationPeriod(4_800); Unit },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard("Routing, Offload, DualMono & Session", icon = Icons.Filled.Router) {
                LabQuickActions(
                    "First Output Dev" to { lab.setPreferredDevice(true); Unit },
                    "Default Dev" to { lab.setPreferredDevice(false); Unit },
                    "DualMono Off" to { lab.setDualMonoMode(dualMonoOff); Unit },
                    "DualMono LL" to { lab.setDualMonoMode(dualMonoLl); Unit },
                    "AD Mix -6dB" to { lab.setAudioDescriptionMixLeveldB(-6f); Unit },
                    "Offload Pad" to { lab.setOffloadDelayPadding(64, 64); Unit },
                    "Offload EOS" to { lab.setOffloadEndOfStream(); Unit },
                    "Presentation(0)" to { lab.setPresentation(0); Unit },
                    "LogSessionId" to { lab.setLogSessionId(); Unit },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard("Diagnostics & Callbacks", icon = Icons.Filled.BugReport) {
                val diagActions = buildList<Pair<String, () -> Unit>> {
                    add("Get Timestamp" to { lab.getTimestamp(); Unit })
                    add("Get Metrics" to { lab.getMetrics(); Unit })
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        add("LogSessionId" to { lab.getLogSessionId(); Unit })
                    }
                }
                LabQuickActions(*diagActions.toTypedArray(), style = LabActionStyle.OUTLINED)
                LabKeyValueList("Timestamp" to state.timestampSummary, "Metrics" to state.metricsSummary, monospace = true)
                LabMultiChipSelector(
                    options = TrackCallbackOption.entries,
                    selected = selectedCallbacks,
                    onToggle = { option ->
                        when (option) {
                            TrackCallbackOption.POSITION -> lab.togglePositionUpdateListener(!state.positionListenerRegistered)
                            TrackCallbackOption.ROUTING -> lab.toggleRoutingChangedListener(!state.routingListenerRegistered)
                            TrackCallbackOption.CODEC -> lab.toggleCodecFormatChangedListener(!state.codecListenerRegistered)
                            TrackCallbackOption.STREAM -> lab.toggleStreamEventCallback(!state.streamCallbackRegistered)
                        }
                    },
                    labelProvider = { it.label },
                )
            }
        }

        item {
            LabLogConsole("Callback Logs", state.eventLogs, emptyMessage = "No AudioTrack callback events recorded yet.")
        }
    }
}
