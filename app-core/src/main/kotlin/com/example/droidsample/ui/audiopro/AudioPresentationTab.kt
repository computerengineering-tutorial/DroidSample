package com.example.droidsample.ui.audiopro

import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.audiopro.AudioPresentationLab
import com.example.droidsample.audiopro.AudioPresentationLabState
import com.example.droidsample.audiopro.PresentationMastering
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab hosting [AudioPresentation.Builder] (API 28+), [AudioAttributes] spatialization/haptic/capture
 * builder, extended [AudioDeviceInfo] inspection, and [MediaMetricsManager] session probing.
 */
@Composable
internal fun AudioPresentationTab(
    lab: AudioPresentationLab,
    state: AudioPresentationLabState,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var presentationIdText by remember { mutableStateOf("1") }
    var programIdText by remember { mutableStateOf("100") }
    var localeTag by remember { mutableStateOf("en-US") }
    var labelText by remember { mutableStateOf("Main English Mix") }
    var mastering by remember { mutableStateOf(PresentationMastering.THREE_D) }
    var hasAudioDesc by remember { mutableStateOf(false) }
    var hasSpokenSubs by remember { mutableStateOf(false) }
    var hasDialogueEnh by remember { mutableStateOf(true) }

    var useSonification by remember { mutableStateOf(false) }
    var lowLatency by remember { mutableStateOf(true) }
    var muteHaptics by remember { mutableStateOf(false) }
    var spatializeContent by remember { mutableStateOf(true) }
    var autoSpatialization by remember { mutableStateOf(true) }
    var allowCapture by remember { mutableStateOf(true) }

    LabTabPage(modifier = modifier) {
        item {
            LabBanner(
                title = "Presentation, Attributes & Metrics Lab",
                message = state.lastMessage,
                tone = LabTone.INFO,
            )
        }

        item {
            LabSectionCard(
                title = "AudioPresentation Builder (API 28+)",
                subtitle = "AC-4 / object-based audio presentation metadata",
                icon = Icons.Filled.RecordVoiceOver,
                badge = {
                    LabStatusBadge(
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) "API 28+" else "Unsupported",
                        tone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
            ) {
                LabTextField(presentationIdText, { presentationIdText = it }, "Presentation ID", monospace = true)
                LabTextField(programIdText, { programIdText = it }, "Program ID", monospace = true)
                LabTextField(localeTag, { localeTag = it }, "ULocale Tag (e.g. en-US)")
                LabTextField(labelText, { labelText = it }, "Presentation Label")
                LabChipSelector(
                    options = PresentationMastering.entries,
                    selected = mastering,
                    onSelect = { mastering = it },
                    labelProvider = { it.label },
                )
                LabSwitchRow("Audio Description", hasAudioDesc, { hasAudioDesc = it })
                LabSwitchRow("Spoken Subtitles", hasSpokenSubs, { hasSpokenSubs = it })
                LabSwitchRow("Dialogue Enhancement", hasDialogueEnh, { hasDialogueEnh = it })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Build & Inspect Presentation",
                            style = LabActionStyle.FILLED,
                            onClick = {
                                val pid = presentationIdText.toIntOrNull() ?: 1
                                val pgm = programIdText.toIntOrNull() ?: 100
                                lab.buildPresentation(
                                    presentationId = pid,
                                    programId = pgm,
                                    localeTag = localeTag,
                                    labelText = labelText,
                                    mastering = mastering,
                                    hasAudioDescription = hasAudioDesc,
                                    hasSpokenSubtitles = hasSpokenSubs,
                                    hasDialogueEnhancement = hasDialogueEnh,
                                ).onFailure { onActionFeedback(it.message ?: "Build failed") }
                            },
                        ),
                    ),
                )
                state.presentation?.let { snap ->
                    LabKeyValueList(
                        "Presentation / Program ID" to "${snap.presentationId} / ${snap.programId}",
                        "Locale" to snap.localeTag,
                        "Labels" to snap.labelsSummary,
                        "Mastering Indication" to snap.masteringLabel,
                        "Content Classifiers" to snap.contentClassifierSummary,
                    )
                    LabBooleanList(
                        "Audio Description" to snap.hasAudioDescription,
                        "Spoken Subtitles" to snap.hasSpokenSubtitles,
                        "Dialogue Enhancement" to snap.hasDialogueEnhancement,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "AudioAttributes Builder",
                subtitle = "Spatialization, haptics, flags & capture policy",
                icon = Icons.Filled.Tune,
            ) {
                LabSwitchRow("Content Type Sonification", useSonification, { useSonification = it })
                LabSwitchRow("FLAG_LOW_LATENCY", lowLatency, { lowLatency = it })
                LabSwitchRow("Mute Haptic Channels (API 29+)", muteHaptics, { muteHaptics = it })
                LabSwitchRow("Content Spatialized (API 32+)", spatializeContent, { spatializeContent = it })
                LabSwitchRow("Spatialization Auto (vs Never)", autoSpatialization, { autoSpatialization = it })
                LabSwitchRow("Allow System Capture", allowCapture, { allowCapture = it })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Build & Inspect Attributes",
                            style = LabActionStyle.TONAL,
                            onClick = {
                                lab.buildAndInspectAttributes(
                                    useSonification = useSonification,
                                    lowLatency = lowLatency,
                                    muteHaptics = muteHaptics,
                                    spatializeContent = spatializeContent,
                                    autoSpatialization = autoSpatialization,
                                    allowSystemCapture = allowCapture,
                                )
                                Unit
                            },
                        ),
                    ),
                )
                state.attributes?.let { attr ->
                    LabKeyValueList(
                        "Flags" to attr.flagsSummary,
                        "Volume Control Stream" to attr.volumeControlStream.toString(),
                        "Spatialization Behavior" to attr.spatializationBehaviorLabel,
                        "Allowed Capture Policy" to attr.allowedCapturePolicyLabel,
                    )
                    LabBooleanList(
                        "Haptic Channels Muted" to attr.hapticChannelsMuted,
                        "Content Spatialized" to attr.isContentSpatialized,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "AudioDeviceInfo Extended Inspector",
                subtitle = "Profiles, descriptors, encapsulation & speaker layout",
                icon = Icons.Filled.Speaker,
                badge = { LabStatusBadge("${state.outputDevices.size}", LabTone.NEUTRAL) },
            ) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Inspect Output Devices",
                            style = LabActionStyle.OUTLINED,
                            onClick = { lab.inspectOutputDevices(); Unit },
                        ),
                    ),
                )
                state.outputDevices.take(6).forEach { dev ->
                    LabCollapsibleSection(
                        title = "${dev.productName} (#${dev.id})",
                        subtitle = "${dev.typeLabel} • addr=${dev.address}",
                        initialExpanded = false,
                    ) {
                        LabKeyValueList(
                            "Channel Masks" to dev.channelMasksSummary,
                            "Channel Index Masks" to dev.channelIndexMasksSummary,
                            "Encapsulation Modes" to dev.encapsulationModesSummary,
                            "Encapsulation Metadata" to dev.encapsulationMetadataSummary,
                            "Audio Profiles" to dev.profilesSummary,
                            "Audio Descriptors" to "${dev.descriptorsCount} descriptor(s)",
                            "Speaker Layout Mask" to dev.speakerLayoutMask,
                            monospace = true,
                        )
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "MediaMetricsManager Sessions (API 31+ / 35+)",
                subtitle = "Bundle, Playback, Recording, Transcoding & Editing sessions",
                icon = Icons.Filled.Analytics,
            ) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Create & Release Metrics Sessions",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                lab.probeMediaMetricsSessions()
                                    .onFailure { onActionFeedback(it.message ?: "Metrics probe failed") }
                            },
                        ),
                    ),
                )
                state.metricsSessions?.let { m ->
                    LabKeyValueList(
                        "Bundle Session" to m.bundleSessionId,
                        "Playback Session" to m.playbackSessionId,
                        "Recording Session" to m.recordingSessionId,
                        "Transcoding Session" to m.transcodingSessionId,
                        "Editing Session (API 35+)" to m.editingSessionId,
                        "Status" to m.releasedStatus,
                        monospace = true,
                    )
                }
            }
        }
    }
}
