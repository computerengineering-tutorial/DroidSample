package com.example.droidsample.ui.media3lab

import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import com.example.droidsample.media3lab.Media3PlaybackEngine
import com.example.droidsample.media3lab.PlaybackStateSnapshot
import com.example.droidsample.media3lab.StreamSourceType
import java.util.Locale

/** Preset media stream entry with label, title, URI, and source type. */
private data class SampleStreamPreset(
    val label: String,
    val title: String,
    val uri: String,
    val sourceType: StreamSourceType
)

private val SAMPLE_PRESETS = listOf(
    SampleStreamPreset(
        label = "MP4 (Big Buck Bunny)",
        title = "Big Buck Bunny MP4",
        uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        sourceType = StreamSourceType.PROGRESSIVE
    ),
    SampleStreamPreset(
        label = "HLS (Bipbop)",
        title = "Apple Bipbop HLS",
        uri = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
        sourceType = StreamSourceType.HLS
    ),
    SampleStreamPreset(
        label = "DASH (Tears of Steel)",
        title = "Tears of Steel DASH",
        uri = "https://storage.googleapis.com/wvmedia/clear/h264/tears/tears.mpd",
        sourceType = StreamSourceType.DASH
    )
)

/** Maximum video resolution preset for track selection constraints. */
private data class ResolutionPreset(
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int
)

private val RESOLUTION_PRESETS = listOf(
    ResolutionPreset("Unlimited", Int.MAX_VALUE, Int.MAX_VALUE),
    ResolutionPreset("1080p", 1920, 1080),
    ResolutionPreset("720p", 1280, 720),
    ResolutionPreset("480p", 854, 480)
)

/** Tab UI for configuring and controlling ExoPlayer playback and telemetry via [Media3PlaybackEngine]. */
@Composable
internal fun ExoPlayerTab(
    engine: Media3PlaybackEngine,
    snapshot: PlaybackStateSnapshot,
    modifier: Modifier = Modifier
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

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Video Surface
        Card(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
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
                    modifier = Modifier.fillMaxSize()
                )
                if (snapshot.playbackState == Player.STATE_IDLE) {
                    Text(
                        text = "Load a stream to begin playback",
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Source & Presets
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Stream Source", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SAMPLE_PRESETS.forEach { preset ->
                        AssistChip(
                            onClick = {
                                uriInput = preset.uri
                                titleInput = preset.title
                                selectedSourceType = preset.sourceType
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = uriInput,
                    onValueChange = { uriInput = it },
                    label = { Text("Media URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Media Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamSourceType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedSourceType == type,
                            onClick = { selectedSourceType = type },
                            label = { Text(type.name) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Switch(checked = autoPlay, onCheckedChange = { autoPlay = it })
                        Text("Auto-play", style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(
                        onClick = {
                            if (uriInput.isNotBlank()) {
                                engine.loadMedia(
                                    uri = uriInput.trim(),
                                    sourceType = selectedSourceType,
                                    title = titleInput.trim().takeIf { it.isNotEmpty() },
                                    autoPlay = autoPlay
                                )
                            }
                        },
                        enabled = uriInput.isNotBlank()
                    ) {
                        Text("Load Media")
                    }
                }
            }
        }

        // Transport & Seek
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Transport & Seek", style = MaterialTheme.typography.titleMedium)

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
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDurationMs(if (isSeeking) seekSliderPositionMs.toLong() else snapshot.currentPositionMs),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "Buffered: ${snapshot.bufferedPercentage}%",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = formatDurationMs(durationMs),
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { engine.seekTo((snapshot.currentPositionMs - 10_000L).coerceAtLeast(0L)) }) {
                        Icon(Icons.Default.FastRewind, contentDescription = "Rewind 10s")
                    }
                    FilledTonalButton(onClick = {
                        if (snapshot.isPlaying) engine.pause() else engine.play()
                    }) {
                        Icon(
                            imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (snapshot.isPlaying) "Pause" else "Play"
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
        }

        // Speed & Pitch
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Playback Parameters", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = {
                        speedSlider = 1.0f
                        pitchSlider = 1.0f
                        engine.setPlaybackParameters(1.0f, 1.0f)
                    }) {
                        Text("Reset 1.0x")
                    }
                }

                Text(
                    text = String.format(Locale.US, "Speed: %.2fx", speedSlider),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = speedSlider,
                    onValueChange = { speedSlider = it },
                    onValueChangeFinished = { engine.setPlaybackParameters(speedSlider, pitchSlider) },
                    valueRange = 0.25f..4.0f
                )

                Text(
                    text = String.format(Locale.US, "Pitch: %.2fx", pitchSlider),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = pitchSlider,
                    onValueChange = { pitchSlider = it },
                    onValueChangeFinished = { engine.setPlaybackParameters(speedSlider, pitchSlider) },
                    valueRange = 0.5f..2.0f
                )
            }
        }

        // Track Selection
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Track Selection Constraints", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RESOLUTION_PRESETS.forEachIndexed { index, preset ->
                        FilterChip(
                            selected = selectedResIndex == index,
                            onClick = { selectedResIndex = index },
                            label = { Text(preset.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = preferredAudioLang,
                    onValueChange = { preferredAudioLang = it },
                    label = { Text("Preferred Audio Language (e.g. en, es)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Disable Subtitles", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = subtitlesDisabled,
                        onCheckedChange = { subtitlesDisabled = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val res = RESOLUTION_PRESETS[selectedResIndex]
                            engine.updateTrackSelection(
                                maxVideoWidth = res.maxWidth,
                                maxVideoHeight = res.maxHeight,
                                preferredAudioLanguage = preferredAudioLang.trim().takeIf { it.isNotEmpty() },
                                subtitlesDisabled = subtitlesDisabled
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Tracks")
                    }
                    OutlinedButton(
                        onClick = {
                            selectedResIndex = 0
                            preferredAudioLang = ""
                            subtitlesDisabled = false
                            engine.resetTrackSelection()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reset Tracks")
                    }
                }
            }
        }

        // Live PlaybackStateSnapshot Telemetry
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Live PlaybackStateSnapshot", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                TelemetryRow("State", playbackStateLabel(snapshot.playbackState))
                TelemetryRow("Playing / Loading", "${snapshot.isPlaying} / ${snapshot.isLoading}")
                TelemetryRow(
                    "Position / Duration",
                    "${formatDurationMs(snapshot.currentPositionMs)} / ${formatDurationMs(snapshot.durationMs)}"
                )
                TelemetryRow("Buffered", "${snapshot.bufferedPercentage}%")
                TelemetryRow(
                    "Video Size",
                    if (snapshot.videoWidth > 0 && snapshot.videoHeight > 0) {
                        "${snapshot.videoWidth} x ${snapshot.videoHeight}"
                    } else {
                        "—"
                    }
                )
                TelemetryRow(
                    "Audio Format",
                    snapshot.audioFormatSummary.ifBlank { "—" }
                )
                TelemetryRow(
                    "Speed / Pitch",
                    String.format(Locale.US, "%.2fx / %.2fx", snapshot.playbackSpeed, snapshot.playbackPitch)
                )
                TelemetryRow("Title", snapshot.mediaTitle ?: "—")
                if (!snapshot.errorMessage.isNullOrBlank()) {
                    Text(
                        text = "Error: ${snapshot.errorMessage}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/** Two-column row displaying a playback telemetry label and value. */
@Composable
internal fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall
        )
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

/** Formats a duration in milliseconds as `HH:MM:SS` or `MM:SS`. */
private fun formatDurationMs(ms: Long): String {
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
