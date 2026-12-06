package com.example.droidsample.ui.media3lab

import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import com.example.droidsample.media3lab.Media3PlaybackEngine
import com.example.droidsample.media3lab.PlaybackStateSnapshot
import com.example.droidsample.media3lab.StreamSourceType
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/** Preset media stream entry with label, title, URI, and source type. */
private data class SampleStreamPreset(
    val label: String,
    val title: String,
    val uri: String,
    val sourceType: StreamSourceType,
)

private val SAMPLE_PRESETS = listOf(
    SampleStreamPreset(
        label = "MP4 (Big Buck Bunny)",
        title = "Big Buck Bunny MP4",
        uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        sourceType = StreamSourceType.PROGRESSIVE,
    ),
    SampleStreamPreset(
        label = "HLS (Bipbop)",
        title = "Apple Bipbop HLS",
        uri = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
        sourceType = StreamSourceType.HLS,
    ),
    SampleStreamPreset(
        label = "DASH (Tears of Steel)",
        title = "Tears of Steel DASH",
        uri = "https://storage.googleapis.com/wvmedia/clear/h264/tears/tears.mpd",
        sourceType = StreamSourceType.DASH,
    ),
)

/** Maximum video resolution preset for track selection constraints. */
private data class ResolutionPreset(
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int,
)

private val RESOLUTION_PRESETS = listOf(
    ResolutionPreset("Unlimited", Int.MAX_VALUE, Int.MAX_VALUE),
    ResolutionPreset("1080p", 1920, 1080),
    ResolutionPreset("720p", 1280, 720),
    ResolutionPreset("480p", 854, 480),
)

/** Tab UI for configuring and controlling ExoPlayer playback and telemetry via [Media3PlaybackEngine]. */
@Composable
internal fun ExoPlayerTab(
    engine: Media3PlaybackEngine,
    snapshot: PlaybackStateSnapshot,
    modifier: Modifier = Modifier,
) {
    var uriInput by rememberSaveable { mutableStateOf(SAMPLE_PRESETS.first().uri) }
    var titleInput by rememberSaveable { mutableStateOf(SAMPLE_PRESETS.first().title) }
    var selectedSourceType by rememberSaveable { mutableStateOf(StreamSourceType.AUTO) }
    var autoPlay by rememberSaveable { mutableStateOf(true) }

    var isSeeking by remember { mutableStateOf(false) }
    var seekSliderPositionMs by remember { mutableFloatStateOf(0f) }

    var speedSlider by remember(snapshot.playbackSpeed) { mutableFloatStateOf(snapshot.playbackSpeed) }
    var pitchSlider by remember(snapshot.playbackPitch) { mutableFloatStateOf(snapshot.playbackPitch) }

    var selectedResIndex by rememberSaveable { mutableStateOf(0) }
    var preferredAudioLang by rememberSaveable { mutableStateOf("") }
    var subtitlesDisabled by rememberSaveable { mutableStateOf(false) }

    val droidColors = MaterialTheme.droidColors

    LabScrollPage(modifier = modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DroidSpacing.cardCorner),
            color = droidColors.terminalSurface,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(droidColors.terminalSurface),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { textureView ->
                            engine.player.setVideoTextureView(textureView)
                        }
                    },
                    onRelease = { textureView ->
                        engine.player.clearVideoTextureView(textureView)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (snapshot.playbackState == Player.STATE_IDLE) {
                    Text(
                        text = "Load a stream to begin playback",
                        color = droidColors.onOverlaySurface.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        LabSectionCard(
            title = "Stream Source",
            icon = Icons.Default.VideoLibrary,
        ) {
            LabChipSelector<SampleStreamPreset?>(
                options = SAMPLE_PRESETS,
                selected = SAMPLE_PRESETS.firstOrNull { it.uri == uriInput },
                onSelect = { preset ->
                    preset?.let {
                        uriInput = it.uri
                        titleInput = it.title
                        selectedSourceType = it.sourceType
                    }
                },
                labelProvider = { it?.label.orEmpty() },
                scrollable = true,
            )

            LabTextField(
                value = uriInput,
                onValueChange = { uriInput = it },
                label = "Media URI",
                monospace = true,
            )

            LabTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = "Media Title (optional)",
            )

            LabChipSelector(
                options = StreamSourceType.entries,
                selected = selectedSourceType,
                onSelect = { selectedSourceType = it },
                labelProvider = { it.name },
                scrollable = true,
            )

            LabSwitchRow(
                title = "Auto-play",
                checked = autoPlay,
                onCheckedChange = { autoPlay = it },
            )

            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Load Media",
                        icon = Icons.Default.PlayArrow,
                        style = LabActionStyle.FILLED,
                        enabled = uriInput.isNotBlank(),
                        onClick = {
                            if (uriInput.isNotBlank()) {
                                engine.loadMedia(
                                    uri = uriInput.trim(),
                                    sourceType = selectedSourceType,
                                    title = titleInput.trim().takeIf { it.isNotEmpty() },
                                    autoPlay = autoPlay,
                                )
                            }
                        },
                    ),
                ),
            )
        }

        LabSectionCard(
            title = "Transport & Seek",
            badge = {
                LabStatusBadge(
                    text = playbackStateLabel(snapshot.playbackState),
                    tone = if (snapshot.isPlaying) LabTone.SUCCESS else LabTone.NEUTRAL,
                )
            },
        ) {
            val durationMs = snapshot.durationMs.coerceAtLeast(0L)
            val sliderValue = if (isSeeking) {
                seekSliderPositionMs
            } else {
                snapshot.currentPositionMs.toFloat().coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f))
            }

            Slider(
                value = sliderValue,
                onValueChange = {
                    isSeeking = true
                    seekSliderPositionMs = it
                },
                onValueChangeFinished = {
                    engine.seekTo(seekSliderPositionMs.toLong())
                    isSeeking = false
                },
                valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                enabled = durationMs > 0L,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatMediaDurationMs(if (isSeeking) seekSliderPositionMs.toLong() else snapshot.currentPositionMs),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = "Buffered: ${snapshot.bufferedPercentage}%",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = formatMediaDurationMs(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { engine.seekTo((snapshot.currentPositionMs - 10_000L).coerceAtLeast(0L)) }) {
                    Icon(Icons.Default.FastRewind, contentDescription = "Rewind 10s")
                }
                FilledTonalButton(onClick = {
                    if (snapshot.isPlaying) engine.pause() else engine.play()
                }) {
                    Icon(
                        imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                    )
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text(if (snapshot.isPlaying) "Pause" else "Play")
                }
                IconButton(onClick = { engine.stop() }) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop")
                }
                IconButton(onClick = { engine.seekTo(snapshot.currentPositionMs + 10_000L) }) {
                    Icon(Icons.Default.FastForward, contentDescription = "Forward 10s")
                }
            }
        }

        LabSectionCard(
            title = "Playback Parameters",
            icon = Icons.Default.Speed,
            headerAction = {
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Reset 1.0x",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                speedSlider = 1.0f
                                pitchSlider = 1.0f
                                engine.setPlaybackParameters(1.0f, 1.0f)
                            },
                        ),
                    ),
                )
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Speed", style = MaterialTheme.typography.bodyMedium)
                LabStatusBadge(
                    text = String.format(Locale.US, "%.2fx", speedSlider),
                    tone = LabTone.PRIMARY,
                )
            }
            Slider(
                value = speedSlider,
                onValueChange = { speedSlider = it },
                onValueChangeFinished = { engine.setPlaybackParameters(speedSlider, pitchSlider) },
                valueRange = 0.25f..4.0f,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pitch", style = MaterialTheme.typography.bodyMedium)
                LabStatusBadge(
                    text = String.format(Locale.US, "%.2fx", pitchSlider),
                    tone = LabTone.PRIMARY,
                )
            }
            Slider(
                value = pitchSlider,
                onValueChange = { pitchSlider = it },
                onValueChangeFinished = { engine.setPlaybackParameters(speedSlider, pitchSlider) },
                valueRange = 0.5f..2.0f,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        LabSectionCard(
            title = "Track Selection Constraints",
            icon = Icons.Default.Settings,
        ) {
            LabChipSelector(
                options = RESOLUTION_PRESETS,
                selected = RESOLUTION_PRESETS[selectedResIndex],
                onSelect = { selectedResIndex = RESOLUTION_PRESETS.indexOf(it) },
                labelProvider = { it.label },
                scrollable = true,
            )

            LabTextField(
                value = preferredAudioLang,
                onValueChange = { preferredAudioLang = it },
                label = "Preferred Audio Language (e.g. en, es)",
            )

            LabSwitchRow(
                title = "Disable Subtitles",
                checked = subtitlesDisabled,
                onCheckedChange = { subtitlesDisabled = it },
            )

            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Apply Tracks",
                        style = LabActionStyle.FILLED,
                        onClick = {
                            val res = RESOLUTION_PRESETS[selectedResIndex]
                            engine.updateTrackSelection(
                                maxVideoWidth = res.maxWidth,
                                maxVideoHeight = res.maxHeight,
                                preferredAudioLanguage = preferredAudioLang.trim().takeIf { it.isNotEmpty() },
                                subtitlesDisabled = subtitlesDisabled,
                            )
                        },
                    ),
                    LabAction(
                        label = "Reset Tracks",
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            selectedResIndex = 0
                            preferredAudioLang = ""
                            subtitlesDisabled = false
                            engine.resetTrackSelection()
                        },
                    ),
                ),
            )
        }

        LabSectionCard(
            title = "Live PlaybackStateSnapshot",
            icon = Icons.Default.GraphicEq,
        ) {
            LabMetricGrid(
                columns = 2,
                metrics = listOf(
                    LabMetric("State", playbackStateLabel(snapshot.playbackState), tone = LabTone.PRIMARY),
                    LabMetric("Buffered", "${snapshot.bufferedPercentage}%", tone = LabTone.INFO),
                    LabMetric(
                        "Video Size",
                        if (snapshot.videoWidth > 0 && snapshot.videoHeight > 0) {
                            "${snapshot.videoWidth}x${snapshot.videoHeight}"
                        } else {
                            "—"
                        },
                    ),
                    LabMetric(
                        "Speed / Pitch",
                        String.format(Locale.US, "%.2fx / %.2fx", snapshot.playbackSpeed, snapshot.playbackPitch),
                    ),
                ),
            )

            LabKeyValueRow("Playing / Loading", "${snapshot.isPlaying} / ${snapshot.isLoading}")
            LabKeyValueRow(
                "Position / Duration",
                "${formatMediaDurationMs(snapshot.currentPositionMs)} / ${formatMediaDurationMs(snapshot.durationMs)}",
                monospace = true,
            )
            LabKeyValueRow(
                "Audio Format",
                snapshot.audioFormatSummary.ifBlank { "—" },
            )
            LabKeyValueRow("Title", snapshot.mediaTitle ?: "—")

            if (!snapshot.errorMessage.isNullOrBlank()) {
                LabBanner(
                    title = "Playback Error",
                    message = snapshot.errorMessage.orEmpty(),
                    tone = LabTone.ERROR,
                )
            }
        }
    }
}

/** Returns a human-readable label for a Media3 [Player] playback state integer. */
private fun playbackStateLabel(state: Int): String = when (state) {
    Player.STATE_IDLE -> "IDLE"
    Player.STATE_BUFFERING -> "BUFFERING"
    Player.STATE_READY -> "READY"
    Player.STATE_ENDED -> "ENDED"
    else -> "UNKNOWN($state)"
}

/** Formats a media scrubber duration in milliseconds as `HH:MM:SS` or `MM:SS`. */
private fun formatMediaDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
