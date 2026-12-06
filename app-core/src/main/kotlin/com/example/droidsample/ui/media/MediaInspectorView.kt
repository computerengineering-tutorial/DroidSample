package com.example.droidsample.ui.media

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.media.MediaPipelineProcessor
import com.example.droidsample.media.MediaPipelineProcessor.MediaFileInfo
import com.example.droidsample.media.MediaPipelineProcessor.SampleTimelineReport
import com.example.droidsample.media.MediaPlayerController
import com.example.droidsample.media.MediaPlayerController.PlayerState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Media file inspector supporting file picking, metadata inspection, playback, thumbnail extraction, and audio demuxing.
 */
@Composable
fun MediaInspectorView(
    modifier: Modifier = Modifier,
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
        ActivityResultContracts.OpenDocument(),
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

    val droidColors = MaterialTheme.droidColors

    LabScrollPage(
        modifier = modifier,
        verticalSpacing = DroidSpacing.lg,
    ) {
        // Picker / Action Card
        LabSectionCard(
            title = "Media Inspector & Demuxer",
            subtitle = selectedUri?.lastPathSegment ?: "No file loaded",
            icon = Icons.Default.Movie,
            headerAction = {
                Button(onClick = { filePicker.launch(arrayOf("video/*", "audio/*")) }) {
                    Icon(Icons.Default.FileOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(DroidSpacing.sm))
                    Text("Select Media")
                }
            },
        ) {}

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        errorMessage?.let { err ->
            LabBanner(message = err, tone = LabTone.ERROR)
        }

        // Integrated Player & Video Preview
        if (selectedUri != null && mediaInfo?.hasVideo == true) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                shape = RoundedCornerShape(DroidSpacing.tileCorner),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(
                                    object : SurfaceHolder.Callback {
                                        override fun surfaceCreated(holder: SurfaceHolder) {
                                            playerController.attachSurface(holder)
                                        }
                                        override fun surfaceChanged(
                                            holder: SurfaceHolder,
                                            format: Int,
                                            width: Int,
                                            height: Int,
                                        ) {}
                                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                                            playerController.attachSurface(null)
                                        }
                                    },
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Play / Pause Overlay Controls
                    Surface(
                        color = droidColors.overlaySurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DroidSpacing.sm, vertical = DroidSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val isPlaying = playerState is PlayerState.Playing
                            IconButton(
                                onClick = {
                                    if (isPlaying) playerController.pause() else playerController.play()
                                },
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = droidColors.onOverlaySurface,
                                )
                            }

                            val posSec = currentPositionMs / 1000
                            val durSec = totalDurationMs / 1000
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%02d:%02d / %02d:%02d",
                                    posSec / 60,
                                    posSec % 60,
                                    durSec / 60,
                                    durSec % 60,
                                ),
                                color = droidColors.onOverlaySurface,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                            )

                            Slider(
                                value = if (totalDurationMs > 0) currentPositionMs.toFloat() / totalDurationMs else 0f,
                                onValueChange = { fraction ->
                                    playerController.seekTo((fraction * totalDurationMs).toInt())
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = DroidSpacing.sm),
                            )

                            IconButton(onClick = { playerController.setLooping(!isLooping) }) {
                                Icon(
                                    imageVector = Icons.Default.Loop,
                                    contentDescription = "Toggle Loop",
                                    tint = if (isLooping) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        droidColors.onOverlaySurface.copy(alpha = 0.6f)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                Text("Volume", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = volume,
                    onValueChange = { playerController.setVolume(it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(volume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        // Advanced MediaPlayer Controls (all MediaPlayer APIs)
        MediaPlayerControlsSection(
            playerController = playerController,
            selectedUri = selectedUri,
        )

        // Detailed Metadata Table
        mediaInfo?.let { info ->
            LabSectionCard(
                title = "Container Metadata",
                icon = Icons.Default.Info,
            ) {
                LabKeyValueRow("MIME Type", info.mimeType ?: "Unknown", monospace = true)
                LabKeyValueRow("Duration", "${info.durationMs} ms (${info.durationMs / 1000}s)", monospace = true)
                if (info.hasVideo) {
                    LabKeyValueRow("Resolution", "${info.width} x ${info.height}", monospace = true)
                    LabKeyValueRow("Rotation", "${info.rotation}°", monospace = true)
                }
                if (info.bitrate > 0) {
                    LabKeyValueRow(
                        "Bitrate",
                        "${info.bitrate / 1000} Kbps (${info.bitrate / 1_000_000f} Mbps)",
                        monospace = true,
                    )
                }
                if (info.fileSizeBytes > 0) {
                    LabKeyValueRow(
                        "File Size",
                        LabFormatters.formatBytes(info.fileSizeBytes),
                        monospace = true,
                    )
                }
                info.date?.let { LabKeyValueRow("Encoded Date", it, monospace = true) }
                info.location?.let { LabKeyValueRow("Geo Location", it, monospace = true) }

                Spacer(modifier = Modifier.height(DroidSpacing.xs))
                Text(
                    text = "Tracks (${info.tracks.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )

                info.tracks.forEach { track ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                        ) {
                            Icon(
                                imageVector = if (track.isVideo) Icons.Default.Movie else Icons.Default.Audiotrack,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(
                                    text = "Track #${track.trackIndex}: ${track.mimeType ?: "Unknown"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (track.isVideo) {
                                    Text(
                                        text = "${track.width}x${track.height} @ ${track.frameRate} fps",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                if (track.isAudio) {
                                    Text(
                                        text = "${track.channelCount} channels, ${track.sampleRate} Hz",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Frame Thumbnail Scrubber (MediaMetadataRetriever)
            if (info.hasVideo && info.durationMs > 0) {
                LabSectionCard(title = "Frame Extraction (MediaMetadataRetriever)") {
                    extractedThumbnail?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Extracted Frame",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(DroidSpacing.badgeCorner)),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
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
                        valueRange = 0f..info.durationMs.toFloat(),
                    )

                    if (isExtractingThumbnail) {
                        Text("Extracting frame...", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Sample Timeline Inspector (MediaExtractor.seekTo)
            LabSectionCard(title = "Sample Timeline Inspector") {
                if (info.durationMs > 0) {
                    LabLabeledSlider(
                        label = "Seek Time",
                        value = timelineSeekMs,
                        onValueChange = { timelineSeekMs = it },
                        valueText = "${timelineSeekMs.toLong()} ms",
                        valueRange = 0f..info.durationMs.toFloat(),
                    )
                }

                val seekModes = remember {
                    listOf(
                        MediaExtractor.SEEK_TO_CLOSEST_SYNC to "Closest",
                        MediaExtractor.SEEK_TO_NEXT_SYNC to "Next",
                        MediaExtractor.SEEK_TO_PREVIOUS_SYNC to "Prev",
                    )
                }
                val selectedSeekPair = seekModes.firstOrNull { it.first == timelineSeekMode }
                    ?: seekModes.first()
                LabChipSelector(
                    options = seekModes,
                    selected = selectedSeekPair,
                    onSelect = { timelineSeekMode = it.first },
                    labelProvider = { it.second },
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Inspect Sample at Seek Position",
                            onClick = {
                                selectedUri?.let { u ->
                                    scope.launch {
                                        processor.inspectSampleTimeline(
                                            inputUri = u,
                                            seekTimeUs = (timelineSeekMs * 1000).toLong(),
                                            seekMode = timelineSeekMode,
                                        ).onSuccess {
                                            timelineReport = it
                                            timelineError = null
                                        }.onFailure {
                                            timelineReport = null
                                            timelineError = it.message
                                        }
                                    }
                                }
                            },
                        ),
                    ),
                )

                timelineError?.let { err ->
                    LabBanner(message = "Timeline error: $err", tone = LabTone.ERROR)
                }

                timelineReport?.let { report ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(DroidSpacing.tileCorner),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                        ) {
                            LabKeyValueRow("Track Index", "#${report.trackIndex}", monospace = true)
                            LabKeyValueRow("Sample Time", "${report.sampleTimeUs} µs", monospace = true)
                            LabKeyValueRow("Sample Size", "${report.sampleSizeBytes} bytes", monospace = true)
                            LabBooleanRow("Sync Frame", report.isSyncFrame, trueLabel = "Yes", falseLabel = "No")
                            LabKeyValueRow(
                                "Encrypted / CryptoInfo",
                                "${report.isEncrypted} / ${report.hasCryptoInfo}",
                                monospace = true,
                            )
                            LabBooleanRow("Partial Frame", report.isPartialFrame, trueLabel = "Yes", falseLabel = "No")
                        }
                    }
                }
            }

            // MediaMuxer Actions: Strip Audio / Demux Tracks
            LabSectionCard(
                title = "Pipeline Actions (MediaExtractor + MediaMuxer)",
                subtitle = "Perform container remuxing, extract elementary streams or strip audio tracks without re-encoding.",
            ) {
                if (info.hasVideo && info.hasAudio) {
                    Text("Muxer Orientation Hint", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(
                        options = listOf(0, 90, 180, 270),
                        selected = selectedOrientationHint,
                        onSelect = { selectedOrientationHint = it },
                        labelProvider = { "${it}°" },
                    )

                    LabSwitchRow(
                        title = "Embed GPS Location Metadata",
                        checked = includeGeoLocation,
                        onCheckedChange = { includeGeoLocation = it },
                    )

                    if (includeGeoLocation) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                            LabTextField(
                                value = geoLatInput,
                                onValueChange = { geoLatInput = it },
                                label = "Latitude",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f),
                            )
                            LabTextField(
                                value = geoLonInput,
                                onValueChange = { geoLonInput = it },
                                label = "Longitude",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                val muxActions = buildList {
                    if (info.hasVideo && info.hasAudio) {
                        add(
                            LabAction(
                                label = "Mute (Strip Audio)",
                                icon = Icons.Default.Transform,
                                style = LabActionStyle.TONAL,
                                enabled = !isDemuxing,
                                onClick = {
                                    selectedUri?.let { u ->
                                        isDemuxing = true
                                        val out = File(context.cacheDir, "VIDEO_MUTED_${System.currentTimeMillis()}.mp4")
                                        val loc = if (includeGeoLocation) {
                                            val lat = geoLatInput.toFloatOrNull()
                                            val lon = geoLonInput.toFloatOrNull()
                                            if (lat != null && lon != null) Pair(lat, lon) else null
                                        } else {
                                            null
                                        }
                                        scope.launch {
                                            processor.extractVideoTrackOnly(
                                                inputUri = u,
                                                outputFile = out,
                                                orientationHint = selectedOrientationHint,
                                                location = loc,
                                            ).onSuccess { f ->
                                                demuxResultPath = "Video only (${selectedOrientationHint}°${if (loc != null) ", GPS" else ""}) saved to: ${f.name} (${LabFormatters.formatBytes(f.length())})"
                                            }.onFailure { err ->
                                                demuxResultPath = "Error: ${err.message}"
                                            }
                                            isDemuxing = false
                                        }
                                    }
                                },
                            ),
                        )
                    }
                    if (info.hasAudio) {
                        add(
                            LabAction(
                                label = "Extract Audio Track",
                                icon = Icons.Default.Audiotrack,
                                style = LabActionStyle.TONAL,
                                enabled = !isDemuxing,
                                onClick = {
                                    selectedUri?.let { u ->
                                        isDemuxing = true
                                        val out = File(context.cacheDir, "AUDIO_EXTRACT_${System.currentTimeMillis()}.m4a")
                                        scope.launch {
                                            processor.extractAudioTrackOnly(u, out).onSuccess { f ->
                                                demuxResultPath = "Audio saved to: ${f.name} (${LabFormatters.formatBytes(f.length())})"
                                            }.onFailure { err ->
                                                demuxResultPath = "Error: ${err.message}"
                                            }
                                            isDemuxing = false
                                        }
                                    }
                                },
                            ),
                        )
                    }
                }
                LabActionRow(actions = muxActions)

                if (isDemuxing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(
                            text = "Processing media tracks with MediaMuxer...",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                demuxResultPath?.let { res ->
                    LabBanner(
                        message = res,
                        tone = if (res.startsWith("Error:")) LabTone.ERROR else LabTone.SUCCESS,
                    )
                }
            }
        }
    }
}
