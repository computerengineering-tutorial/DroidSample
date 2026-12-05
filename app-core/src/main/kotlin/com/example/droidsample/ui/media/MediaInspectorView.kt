package com.example.droidsample.ui.media

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.media.MediaPipelineProcessor
import com.example.droidsample.media.MediaPipelineProcessor.MediaFileInfo
import com.example.droidsample.media.MediaPipelineProcessor.SampleTimelineReport
import com.example.droidsample.media.MediaPlayerController
import com.example.droidsample.media.MediaPlayerController.PlayerState
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Media file inspector supporting file picking, metadata inspection, playback, thumbnail extraction, and audio demuxing.
 */
@Composable
fun MediaInspectorView(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val processor = remember { MediaPipelineProcessor(context) }
    val playerController = remember { MediaPlayerController(context) }

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var mediaInfo by remember { mutableStateOf<MediaFileInfo?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var extractedThumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var thumbnailTimeMs by remember { mutableFloatStateOf(0f) }
    var isExtractingThumbnail by remember { mutableStateOf(false) }

    var demuxResultPath by remember { mutableStateOf<String?>(null) }
    var isDemuxing by remember { mutableStateOf(false) }

    var selectedOrientationHint by remember { mutableIntStateOf(0) }
    var includeGeoLocation by remember { mutableStateOf(false) }
    var geoLatInput by remember { mutableStateOf("37.7749") }
    var geoLonInput by remember { mutableStateOf("-122.4194") }

    var timelineSeekMs by remember { mutableFloatStateOf(0f) }
    var timelineSeekMode by remember { mutableIntStateOf(MediaExtractor.SEEK_TO_CLOSEST_SYNC) }
    var timelineReport by remember { mutableStateOf<SampleTimelineReport?>(null) }
    var timelineError by remember { mutableStateOf<String?>(null) }

    val playerState by playerController.playerState.collectAsState()
    val currentPositionMs by playerController.currentPositionMs.collectAsState()
    val totalDurationMs by playerController.durationMs.collectAsState()
    val isLooping by playerController.isLooping.collectAsState()
    val volume by playerController.volume.collectAsState()

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            isLoading = true
            errorMessage = null
            extractedThumbnail = null
            demuxResultPath = null

            playerController.loadMedia(uri)

            scope.launch {
                val res = processor.inspectMediaFile(uri)
                isLoading = false
                res.onSuccess { info ->
                    mediaInfo = info
                    // Extract initial thumbnail
                    if (info.hasVideo && info.durationMs > 0) {
                        processor.extractThumbnailAtTime(uri, 0L).onSuccess {
                            extractedThumbnail = it
                        }
                    }
                }.onFailure { err ->
                    errorMessage = "Failed to inspect file: ${err.message}"
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            playerController.release()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Picker / Action Card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Media Inspector & Demuxer",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = selectedUri?.lastPathSegment ?: "No file loaded",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1
                    )
                }
                Button(onClick = { filePicker.launch(arrayOf("video/*", "audio/*")) }) {
                    Icon(Icons.Default.FileOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Select Media")
                }
            }
        }

        // Loading or Error feedback
        if (isLoading) {
            Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        errorMessage?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Integrated Player & Video Preview
        if (selectedUri != null && mediaInfo?.hasVideo == true) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(holder: SurfaceHolder) {
                                        playerController.attachSurface(holder)
                                    }
                                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                                        playerController.attachSurface(null)
                                    }
                                })
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Play / Pause Overlay Controls
                    Surface(
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isPlaying = playerState is PlayerState.Playing
                            IconButton(onClick = {
                                if (isPlaying) playerController.pause() else playerController.play()
                            }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }

                            val posSec = currentPositionMs / 1000
                            val durSec = totalDurationMs / 1000
                            Text(
                                text = String.format(Locale.US, "%02d:%02d / %02d:%02d", posSec / 60, posSec % 60, durSec / 60, durSec % 60),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )

                            Slider(
                                value = if (totalDurationMs > 0) currentPositionMs.toFloat() / totalDurationMs else 0f,
                                onValueChange = { fraction ->
                                    playerController.seekTo((fraction * totalDurationMs).toInt())
                                },
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )

                            IconButton(onClick = { playerController.setLooping(!isLooping) }) {
                                Icon(
                                    imageVector = Icons.Default.Loop,
                                    contentDescription = "Toggle Loop",
                                    tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }

            // Player Volume & Loop Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                Text("Volume", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = volume,
                    onValueChange = { playerController.setVolume(it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f)
                )
                Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
            }
        }

        // Advanced MediaPlayer Controls (all MediaPlayer APIs)
        MediaPlayerControlsSection(
            playerController = playerController,
            selectedUri = selectedUri
        )

        // Detailed Metadata Table
        mediaInfo?.let { info ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Container Metadata",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    HorizontalDivider()

                    MetadataRow("MIME Type", info.mimeType ?: "Unknown")
                    MetadataRow("Duration", "${info.durationMs} ms (${info.durationMs / 1000}s)")
                    if (info.hasVideo) {
                        MetadataRow("Resolution", "${info.width} x ${info.height}")
                        MetadataRow("Rotation", "${info.rotation}°")
                    }
                    if (info.bitrate > 0) {
                        MetadataRow("Bitrate", "${info.bitrate / 1000} Kbps (${info.bitrate / 1_000_000f} Mbps)")
                    }
                    if (info.fileSizeBytes > 0) {
                        MetadataRow("File Size", "${info.fileSizeBytes / 1024} KB (${info.fileSizeBytes / (1024 * 1024)} MB)")
                    }
                    info.date?.let { MetadataRow("Encoded Date", it) }
                    info.location?.let { MetadataRow("Geo Location", it) }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tracks (${info.tracks.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    info.tracks.forEach { track ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (track.isVideo) Icons.Default.Movie else Icons.Default.Audiotrack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Track #${track.trackIndex}: ${track.mimeType ?: "Unknown"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (track.isVideo) {
                                        Text(
                                            text = "${track.width}x${track.height} @ ${track.frameRate} fps",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    if (track.isAudio) {
                                        Text(
                                            text = "${track.channelCount} channels, ${track.sampleRate} Hz",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Frame Thumbnail Scrubber (MediaMetadataRetriever)
            if (info.hasVideo && info.durationMs > 0) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Frame Extraction (MediaMetadataRetriever)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        extractedThumbnail?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Extracted Frame",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Timestamp", style = MaterialTheme.typography.labelMedium)
                            Text("${thumbnailTimeMs.toLong()} ms", fontWeight = FontWeight.Bold)
                        }

                        Slider(
                            value = thumbnailTimeMs,
                            onValueChange = { thumbnailTimeMs = it },
                            onValueChangeFinished = {
                                selectedUri?.let { u ->
                                    isExtractingThumbnail = true
                                    scope.launch {
                                        processor.extractThumbnailAtTime(u, (thumbnailTimeMs * 1000).toLong())
                                            .onSuccess { extractedThumbnail = it }
                                        isExtractingThumbnail = false
                                    }
                                }
                            },
                            valueRange = 0f..info.durationMs.toFloat()
                        )

                        if (isExtractingThumbnail) {
                            Text("Extracting frame...", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Sample Timeline Inspector (MediaExtractor.seekTo)
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Sample Timeline Inspector",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    if (info.durationMs > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Seek Time", style = MaterialTheme.typography.labelMedium)
                            Text("${timelineSeekMs.toLong()} ms", fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = timelineSeekMs,
                            onValueChange = { timelineSeekMs = it },
                            valueRange = 0f..info.durationMs.toFloat()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            MediaExtractor.SEEK_TO_CLOSEST_SYNC to "Closest",
                            MediaExtractor.SEEK_TO_NEXT_SYNC to "Next",
                            MediaExtractor.SEEK_TO_PREVIOUS_SYNC to "Prev"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = timelineSeekMode == mode,
                                onClick = { timelineSeekMode = mode },
                                label = { Text(label) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            selectedUri?.let { u ->
                                scope.launch {
                                    processor.inspectSampleTimeline(
                                        inputUri = u,
                                        seekTimeUs = (timelineSeekMs * 1000).toLong(),
                                        seekMode = timelineSeekMode
                                    ).onSuccess {
                                        timelineReport = it
                                        timelineError = null
                                    }.onFailure {
                                        timelineReport = null
                                        timelineError = it.message
                                    }
                                }
                            }
                        }
                    ) {
                        Text("Inspect Sample at Seek Position")
                    }

                    timelineError?.let { err ->
                        Text(text = "Timeline error: $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    timelineReport?.let { report ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                MetadataRow("Track Index", "#${report.trackIndex}")
                                MetadataRow("Sample Time", "${report.sampleTimeUs} µs")
                                MetadataRow("Sample Size", "${report.sampleSizeBytes} bytes")
                                MetadataRow("Sync Frame", report.isSyncFrame.toString())
                                MetadataRow("Encrypted / CryptoInfo", "${report.isEncrypted} / ${report.hasCryptoInfo}")
                                MetadataRow("Partial Frame", report.isPartialFrame.toString())
                            }
                        }
                    }
                }
            }

            // MediaMuxer Actions: Strip Audio / Demux Tracks
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Pipeline Actions (MediaExtractor + MediaMuxer)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Perform container remuxing, extract elementary streams or strip audio tracks without re-encoding.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (info.hasVideo && info.hasAudio) {
                        Text("Muxer Orientation Hint", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 90, 180, 270).forEach { deg ->
                                FilterChip(
                                    selected = selectedOrientationHint == deg,
                                    onClick = { selectedOrientationHint = deg },
                                    label = { Text("${deg}°") }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Embed GPS Location Metadata", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = includeGeoLocation, onCheckedChange = { includeGeoLocation = it })
                        }

                        if (includeGeoLocation) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = geoLatInput,
                                    onValueChange = { geoLatInput = it },
                                    label = { Text("Latitude") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = geoLonInput,
                                    onValueChange = { geoLonInput = it },
                                    label = { Text("Longitude") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (info.hasVideo && info.hasAudio) {
                            FilledTonalButton(
                                onClick = {
                                    selectedUri?.let { u ->
                                        isDemuxing = true
                                        val out = File(context.cacheDir, "VIDEO_MUTED_${System.currentTimeMillis()}.mp4")
                                        val loc = if (includeGeoLocation) {
                                            val lat = geoLatInput.toFloatOrNull()
                                            val lon = geoLonInput.toFloatOrNull()
                                            if (lat != null && lon != null) Pair(lat, lon) else null
                                        } else null
                                        scope.launch {
                                            processor.extractVideoTrackOnly(
                                                inputUri = u,
                                                outputFile = out,
                                                orientationHint = selectedOrientationHint,
                                                location = loc
                                            ).onSuccess { f ->
                                                demuxResultPath = "Video only (${selectedOrientationHint}°${if (loc != null) ", GPS" else ""}) saved to: ${f.name} (${f.length() / 1024} KB)"
                                            }.onFailure { err ->
                                                demuxResultPath = "Error: ${err.message}"
                                            }
                                            isDemuxing = false
                                        }
                                    }
                                },
                                enabled = !isDemuxing
                            ) {
                                Icon(Icons.Default.Transform, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mute (Strip Audio)")
                            }
                        }

                        if (info.hasAudio) {
                            FilledTonalButton(
                                onClick = {
                                    selectedUri?.let { u ->
                                        isDemuxing = true
                                        val out = File(context.cacheDir, "AUDIO_EXTRACT_${System.currentTimeMillis()}.m4a")
                                        scope.launch {
                                            processor.extractAudioTrackOnly(u, out).onSuccess { f ->
                                                demuxResultPath = "Audio saved to: ${f.name} (${f.length() / 1024} KB)"
                                            }.onFailure { err ->
                                                demuxResultPath = "Error: ${err.message}"
                                            }
                                            isDemuxing = false
                                        }
                                    }
                                },
                                enabled = !isDemuxing
                            ) {
                                Icon(Icons.Default.Audiotrack, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Extract Audio Track")
                            }
                        }
                    }

                    if (isDemuxing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Text("Processing media tracks with MediaMuxer...", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    demuxResultPath?.let { res ->
                        Text(
                            text = res,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Two-column row displaying a metadata label and its corresponding value.
 */
@Composable
private fun MetadataRow(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = key, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
