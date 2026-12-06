package com.example.droidsample.ui.media

import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.media.MediaPlayerController
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Interactive control panel exposing all advanced [MediaPlayer] APIs from [MediaPlayerController]:
 * playback/sync parameters, VolumeShaper, aux effects, audio routing, track selection,
 * timed text sources, diagnostic listeners, and DRM lifecycle operations.
 */
@Composable
fun MediaPlayerControlsSection(
    playerController: MediaPlayerController,
    selectedUri: Uri?,
    modifier: Modifier = Modifier,
) {
    val eventLog by playerController.eventLog.collectAsState()
    val bufferingPercent by playerController.bufferingPercent.collectAsState()
    val videoSize by playerController.videoSize.collectAsState()
    val routedDevices by playerController.routedDevices.collectAsState()
    val tracks by playerController.trackList.collectAsState()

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
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            playerController.addTimedTextSource(uri)
        }
    }

    LabCollapsibleSection(
        title = "MediaPlayer Advanced Controls",
        subtitle = "Video ${videoSize.first}x${videoSize.second} • Buffer $bufferingPercent%",
        icon = Icons.Default.Tune,
        initialExpanded = false,
        modifier = modifier,
    ) {
        // Lifecycle, Surface & Power
        Text("Lifecycle, Surface & Scaling", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "MediaPlayer.create",
                    style = LabActionStyle.TONAL,
                    enabled = selectedUri != null,
                    onClick = { selectedUri?.let { playerController.createFromUri(it) } },
                ),
                LabAction(
                    label = "Detach Surface",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.setSurface(null) },
                ),
                LabAction(
                    label = "WakeMode",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.setWakeMode(PowerManager.PARTIAL_WAKE_LOCK) },
                ),
                LabAction(
                    label = "Stream Music",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.setAudioStreamType(AudioManager.STREAM_MUSIC) },
                ),
                LabAction(
                    label = "Queue Next",
                    style = LabActionStyle.OUTLINED,
                    enabled = selectedUri != null,
                    onClick = { playerController.setNextMediaPlayer(selectedUri) },
                ),
                LabAction(
                    label = "Clear Next",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.setNextMediaPlayer(null) },
                ),
                LabAction(
                    label = "Toggle Loop",
                    style = LabActionStyle.OUTLINED,
                    onClick = {
                        val looping = playerController.isLooping()
                        playerController.setLooping(!looping)
                    },
                ),
            ),
        )

        LabSwitchRow(
            title = "Screen On While Playing",
            checked = screenOnWhilePlaying,
            onCheckedChange = {
                screenOnWhilePlaying = it
                playerController.setScreenOnWhilePlaying(it)
            },
        )

        val scalingOptions = remember {
            listOf(
                MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT to "Scale Fit",
                MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING to "Scale Crop",
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            LabChipSelector(
                options = scalingOptions,
                selected = scalingOptions.firstOrNull { it.first == scalingMode } ?: scalingOptions.first(),
                onSelect = { (mode, _) ->
                    scalingMode = mode
                    playerController.setVideoScalingMode(mode)
                },
                labelProvider = { it.second },
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    val w = playerController.getVideoWidth()
                    val h = playerController.getVideoHeight()
                    paramsStatus = "Video dimensions: ${w}x${h}"
                },
            ) {
                Text("Read Size")
            }
        }

        HorizontalDivider()

        // PlaybackParams, SyncParams, VolumeShaper & Aux Effects
        Text("Playback, Sync & Audio Effects", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LabLabeledSlider(
            label = "Playback Speed",
            value = playbackSpeed,
            onValueChange = { playbackSpeed = it },
            valueText = String.format(Locale.US, "%.2fx", playbackSpeed),
            valueRange = 0.5f..2.0f,
        )
        LabLabeledSlider(
            label = "Playback Pitch",
            value = playbackPitch,
            onValueChange = { playbackPitch = it },
            valueText = String.format(Locale.US, "%.2fx", playbackPitch),
            valueRange = 0.5f..2.0f,
        )

        LabActionRow(
            actions = buildList {
                add(
                    LabAction(
                        label = "Apply Speed/Pitch",
                        onClick = { playerController.setPlaybackParams(playbackSpeed, playbackPitch) },
                    ),
                )
                add(
                    LabAction(
                        label = "Get PlaybackParams",
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            val p = playerController.getPlaybackParams()
                            paramsStatus = p?.let { "PlaybackParams(speed=${it.speed}, pitch=${it.pitch})" }
                                ?: "PlaybackParams unavailable"
                        },
                    ),
                )
                add(
                    LabAction(
                        label = "Set SyncParams",
                        style = LabActionStyle.OUTLINED,
                        onClick = { playerController.setSyncParams() },
                    ),
                )
                add(
                    LabAction(
                        label = "Get SyncParams",
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            val s = playerController.getSyncParams()
                            paramsStatus = s?.let { "SyncParams(src=${it.syncSource}, tol=${it.tolerance})" }
                                ?: "SyncParams unavailable"
                        },
                    ),
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    add(
                        LabAction(
                            label = "VolumeShaper Fade",
                            style = LabActionStyle.TONAL,
                            onClick = { playerController.applyVolumeShaperFade() },
                        ),
                    )
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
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
                modifier = Modifier.weight(1f),
            )
        }

        paramsStatus?.let { status ->
            LabBanner(message = status, tone = LabTone.INFO)
        }

        HorizontalDivider()

        // Tracks & Timed Text
        Text("Tracks & Timed Text", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Get TrackInfo",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.refreshTrackInfo() },
                ),
                LabAction(
                    label = "Selected Audio Track",
                    style = LabActionStyle.OUTLINED,
                    onClick = {
                        val idx = playerController.getSelectedTrack(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO)
                        paramsStatus = "Selected audio track: $idx"
                    },
                ),
                LabAction(
                    label = "Add TimedText (.srt)",
                    style = LabActionStyle.OUTLINED,
                    onClick = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip")) },
                ),
            ),
        )

        tracks.forEach { track ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "#${track.index} ${track.typeLabel} (${track.language})",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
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
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Get RoutedDevices",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.refreshRoutedDevices() },
                ),
                LabAction(
                    label = "Add Routing Listener",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.addOnRoutingChangedListener() },
                ),
                LabAction(
                    label = "Remove Routing",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.removeOnRoutingChangedListener() },
                ),
                LabAction(
                    label = "Attach Listeners",
                    style = LabActionStyle.TONAL,
                    onClick = { playerController.attachDiagnosticListeners() },
                ),
                LabAction(
                    label = "Clear Listeners",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.clearExtendedListeners() },
                ),
            ),
        )
        if (routedDevices.isNotEmpty()) {
            LabKeyValueRow(
                label = "Routed Devices",
                value = routedDevices.joinToString(),
                monospace = true,
            )
        }

        HorizontalDivider()

        // DRM Diagnostics (API 26+)
        Text("DRM Lifecycle (API 26+)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
            LabTextField(
                value = drmPropertyName,
                onValueChange = { drmPropertyName = it },
                label = "Property",
                monospace = true,
                modifier = Modifier.weight(1f),
            )
            LabTextField(
                value = drmPropertyValue,
                onValueChange = { drmPropertyValue = it },
                label = "Value",
                monospace = true,
                modifier = Modifier.weight(1f),
            )
        }
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "DRM Listeners",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.attachDrmListeners() },
                ),
                LabAction(
                    label = "Get DrmInfo",
                    style = LabActionStyle.OUTLINED,
                    onClick = { drmStatus = playerController.getDrmInfoSummary() },
                ),
                LabAction(
                    label = "Prepare DRM",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.prepareDrm() },
                ),
                LabAction(
                    label = "Release DRM",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.releaseDrm() },
                ),
                LabAction(
                    label = "Get Prop",
                    style = LabActionStyle.OUTLINED,
                    onClick = { drmStatus = playerController.getDrmPropertyString(drmPropertyName) },
                ),
                LabAction(
                    label = "Set Prop",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.setDrmPropertyString(drmPropertyName, drmPropertyValue) },
                ),
                LabAction(
                    label = "KeyRequest",
                    style = LabActionStyle.OUTLINED,
                    onClick = { drmStatus = playerController.getKeyRequest() },
                ),
                LabAction(
                    label = "KeyResponse",
                    style = LabActionStyle.OUTLINED,
                    onClick = { drmStatus = playerController.provideKeyResponse() },
                ),
                LabAction(
                    label = "Restore Keys",
                    style = LabActionStyle.OUTLINED,
                    onClick = { playerController.restoreKeys() },
                ),
            ),
        )
        drmStatus?.let { status ->
            LabBanner(message = status, tone = LabTone.INFO)
        }

        if (eventLog.isNotEmpty()) {
            LabLogConsole(
                title = "MediaPlayer Event Log",
                logs = eventLog,
                onClear = { playerController.clearEventLog() },
            )
        }
    }
}
