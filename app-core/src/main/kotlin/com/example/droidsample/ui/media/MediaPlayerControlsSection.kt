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
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabQuickActions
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

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) playerController.addTimedTextSource(uri)
    }

    LabCollapsibleSection(
        title = "MediaPlayer Advanced Controls",
        subtitle = "Video ${videoSize.first}x${videoSize.second} • Buffer $bufferingPercent%",
        icon = Icons.Default.Tune,
        initialExpanded = false,
        modifier = modifier,
    ) {
        SectionLabel("Lifecycle, Surface & Scaling")
        LabQuickActions(
            "MediaPlayer.create" to { selectedUri?.let { playerController.createFromUri(it); Unit } },
            "Queue Next" to { playerController.setNextMediaPlayer(selectedUri) },
            style = LabActionStyle.TONAL,
            enabled = selectedUri != null,
        )
        LabQuickActions(
            "Detach Surface" to { playerController.setSurface(null) },
            "WakeMode" to { playerController.setWakeMode(PowerManager.PARTIAL_WAKE_LOCK) },
            "Stream Music" to { playerController.setAudioStreamType(AudioManager.STREAM_MUSIC) },
            "Clear Next" to { playerController.setNextMediaPlayer(null) },
            "Toggle Loop" to { playerController.setLooping(!playerController.isLooping()) },
            style = LabActionStyle.OUTLINED,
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
                onClick = { paramsStatus = "Video dimensions: ${playerController.getVideoWidth()}x${playerController.getVideoHeight()}" },
            ) { Text("Read Size") }
        }

        HorizontalDivider()
        SectionLabel("Playback, Sync & Audio Effects")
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

        val paramActions = buildList<Pair<String, () -> Unit>> {
            add("Apply Speed/Pitch" to { playerController.setPlaybackParams(playbackSpeed, playbackPitch) })
            add(
                "Get PlaybackParams" to {
                    paramsStatus = playerController.getPlaybackParams()
                        ?.let { "PlaybackParams(speed=${it.speed}, pitch=${it.pitch})" }
                        ?: "PlaybackParams unavailable"
                },
            )
            add("Set SyncParams" to { playerController.setSyncParams() })
            add(
                "Get SyncParams" to {
                    paramsStatus = playerController.getSyncParams()
                        ?.let { "SyncParams(src=${it.syncSource}, tol=${it.tolerance})" }
                        ?: "SyncParams unavailable"
                },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add("VolumeShaper Fade" to { playerController.applyVolumeShaperFade(); Unit })
                add("Get Metrics" to { paramsStatus = playerController.getMetricsSummary() })
                add("Seek Closest 2s" to { playerController.seekToClosest(2000L, closestSync = false) })
                add("Seek Sync 2s" to { playerController.seekToClosest(2000L, closestSync = true) })
            }
        }
        LabQuickActions(*paramActions.toTypedArray(), style = LabActionStyle.OUTLINED)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            OutlinedButton(onClick = { playerController.attachAuxEffect(0) }) { Text("Attach Aux 0") }
            Slider(
                value = auxSendLevel,
                onValueChange = {
                    auxSendLevel = it
                    playerController.setAuxEffectSendLevel(it)
                },
                modifier = Modifier.weight(1f),
            )
        }
        paramsStatus?.let { LabBanner(message = it, tone = LabTone.INFO) }

        HorizontalDivider()
        SectionLabel("Tracks & Timed Text")
        LabQuickActions(
            "Get TrackInfo" to { playerController.refreshTrackInfo(); Unit },
            "Selected Audio Track" to {
                val idx = playerController.getSelectedTrack(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO)
                paramsStatus = "Selected audio track: $idx"
            },
            "Add TimedText (.srt)" to { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip")) },
            style = LabActionStyle.OUTLINED,
        )
        tracks.forEach { track ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("#${track.index} ${track.typeLabel} (${track.language})", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    OutlinedButton(onClick = { playerController.selectTrack(track.index) }) { Text("Select") }
                    OutlinedButton(onClick = { playerController.deselectTrack(track.index) }) { Text("Deselect") }
                }
            }
        }

        HorizontalDivider()
        SectionLabel("Routing & Listeners")
        LabQuickActions(
            "Get RoutedDevices" to { playerController.refreshRoutedDevices(); Unit },
            "Add Routing Listener" to { playerController.addOnRoutingChangedListener() },
            "Remove Routing" to { playerController.removeOnRoutingChangedListener() },
            "Attach Listeners" to { playerController.attachDiagnosticListeners() },
            "Clear Listeners" to { playerController.clearExtendedListeners() },
            style = LabActionStyle.OUTLINED,
        )
        if (routedDevices.isNotEmpty()) {
            LabKeyValueRow("Routed Devices", routedDevices.joinToString(), monospace = true)
        }

        HorizontalDivider()
        SectionLabel("DRM Lifecycle (API 26+)")
        Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
            LabTextField(drmPropertyName, { drmPropertyName = it }, "Property", monospace = true, modifier = Modifier.weight(1f))
            LabTextField(drmPropertyValue, { drmPropertyValue = it }, "Value", monospace = true, modifier = Modifier.weight(1f))
        }
        LabQuickActions(
            "DRM Listeners" to { playerController.attachDrmListeners() },
            "Get DrmInfo" to { drmStatus = playerController.getDrmInfoSummary() },
            "Prepare DRM" to { playerController.prepareDrm() },
            "Release DRM" to { playerController.releaseDrm() },
            "Get Prop" to { drmStatus = playerController.getDrmPropertyString(drmPropertyName) },
            "Set Prop" to { playerController.setDrmPropertyString(drmPropertyName, drmPropertyValue) },
            "KeyRequest" to { drmStatus = playerController.getKeyRequest() },
            "KeyResponse" to { drmStatus = playerController.provideKeyResponse() },
            "Restore Keys" to { playerController.restoreKeys() },
            style = LabActionStyle.OUTLINED,
        )
        drmStatus?.let { LabBanner(message = it, tone = LabTone.INFO) }

        if (eventLog.isNotEmpty()) {
            LabLogConsole("MediaPlayer Event Log", eventLog, onClear = { playerController.clearEventLog() })
        }
    }
}

/** Bold compact subsection header inside [MediaPlayerControlsSection]. */
@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}
