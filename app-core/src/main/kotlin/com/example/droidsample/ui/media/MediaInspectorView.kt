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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.droidsample.media.MediaFormatAndCodecHelper
import com.example.droidsample.media.MediaFormatAndCodecHelper.MediaCasProbeReport
import com.example.droidsample.media.MediaPipelineProcessor
import com.example.droidsample.media.MediaFormatAndCodecHelper
import com.example.droidsample.media.MediaFormatAndCodecHelper.MediaCasProbeReport
import com.example.droidsample.media.MediaPipelineProcessor.MediaFileInfo
import com.example.droidsample.media.MediaFormatAndCodecHelper
import com.example.droidsample.media.MediaFormatAndCodecHelper.MediaCasProbeReport
import com.example.droidsample.media.MediaPipelineProcessor.SampleTimelineReport
import com.example.droidsample.media.MediaPlayerController
import com.example.droidsample.media.MediaPlayerController.PlayerState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** Media file inspector supporting file picking, metadata inspection, playback, thumbnail extraction, and audio demuxing. */
@Composable
fun MediaInspectorView(modifier: Modifier = Modifier) {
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

    var casSystemIdInput by remember { mutableStateOf("0x1000") }
    var casProvisionInput by remember { mutableStateOf("droidsample-provision") }
    var mediaCasReport by remember { mutableStateOf<MediaCasProbeReport?>(null) }

    val playerState by playerController.playerState.collectAsState()
    val currentPositionMs by playerController.currentPositionMs.collectAsState()
    val totalDurationMs by playerController.durationMs.collectAsState()
    val isLooping by playerController.isLooping.collectAsState()
    val volume by playerController.volume.collectAsState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri; isLoading = true; errorMessage = null; extractedThumbnail = null; demuxResultPath = null
            playerController.loadMedia(uri)
            scope.launch {
                val res = processor.inspectMediaFile(uri)
                isLoading = false
                res.onSuccess { info ->
                    mediaInfo = info
                    if (info.hasVideo && info.durationMs > 0) processor.extractThumbnailAtTime(uri, 0L).onSuccess { extractedThumbnail = it }
                }.onFailure { errorMessage = "Failed to inspect file: ${it.message}" }
            }
        }
    }

    DisposableEffect(Unit) { onDispose { playerController.release() } }

    LabScrollPage(modifier = modifier, verticalSpacing = DroidSpacing.lg) {
        LabSectionCard(
            title = "Media Inspector & Demuxer",
            subtitle = selectedUri?.lastPathSegment ?: "No file loaded",
            icon = Icons.Default.Movie,
            headerAction = {
                Button(onClick = { filePicker.launch(arrayOf("video/*", "audio/*")) }) {
                    Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(DroidSpacing.sm)); Text("Select Media")
                }
            },
        ) {}

        if (isLoading) Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        errorMessage?.let { LabBanner(message = it, tone = LabTone.ERROR) }

        if (selectedUri != null && mediaInfo?.hasVideo == true) {
            InspectorVideoPlayerCard(playerController, playerState, currentPositionMs.toLong(), totalDurationMs.toLong(), isLooping, volume)
        }

        MediaPlayerControlsSection(playerController = playerController, selectedUri = selectedUri)

        mediaInfo?.let { info ->
            ContainerMetadataSection(info)

            if (info.hasVideo && info.durationMs > 0) {
                var retrieverProbeResult by remember { mutableStateOf<String?>(null) }
                LabSectionCard(title = "Frame Extraction (MediaMetadataRetriever)") {
                    extractedThumbnail?.let { bmp ->
                        Image(bmp.asImageBitmap(), "Extracted Frame", Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(DroidSpacing.badgeCorner)))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
                                    processor.extractThumbnailAtTime(u, (thumbnailTimeMs * 1000).toLong()).onSuccess { extractedThumbnail = it }
                                    isExtractingThumbnail = false
                                }
                            }
                        },
                        valueRange = 0f..info.durationMs.toFloat(),
                    )
                    if (isExtractingThumbnail) Text("Extracting frame...", style = MaterialTheme.typography.labelSmall)
                    OutlinedButton(
                        onClick = {
                            selectedUri?.let { u ->
                                scope.launch {
                                    retrieverProbeResult = processor.inspectAdvancedRetrieverAndCas(u)
                                }
                            }
                        },
                    ) {
                        Text("Probe Scaled/Indexed Frames & CAS")
                    }
                    retrieverProbeResult?.let { LabBanner(message = it, tone = LabTone.INFO) }
                }
            }

            LabCollapsibleSection(title = "Sample Timeline Inspector", initialExpanded = true) {
                if (info.durationMs > 0) {
                    LabLabeledSlider("Seek Time", timelineSeekMs, { timelineSeekMs = it }, "${timelineSeekMs.toLong()} ms", valueRange = 0f..info.durationMs.toFloat())
                }
                val seekModes = remember { listOf(MediaExtractor.SEEK_TO_CLOSEST_SYNC to "Closest", MediaExtractor.SEEK_TO_NEXT_SYNC to "Next", MediaExtractor.SEEK_TO_PREVIOUS_SYNC to "Prev") }
                LabChipSelector(seekModes, seekModes.firstOrNull { it.first == timelineSeekMode } ?: seekModes.first(), { timelineSeekMode = it.first }, { it.second })
                LabQuickActions(
                    "Inspect Sample at Seek Position" to {
                        selectedUri?.let { u ->
                            scope.launch {
                                processor.inspectSampleTimeline(inputUri = u, seekTimeUs = (timelineSeekMs * 1000).toLong(), seekMode = timelineSeekMode)
                                    .onSuccess { timelineReport = it; timelineError = null }
                                    .onFailure { timelineReport = null; timelineError = it.message }
                            }
                        }; Unit
                    },
                    style = LabActionStyle.FILLED,
                )
                timelineError?.let { LabBanner(message = "Timeline error: $it", tone = LabTone.ERROR) }
                timelineReport?.let { r ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(DroidSpacing.tileCorner), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                            LabKeyValueList("Track Index" to "#${r.trackIndex}", "Sample Time" to "${r.sampleTimeUs} µs", "Sample Size" to "${r.sampleSizeBytes} bytes", "Encrypted / CryptoInfo" to "${r.isEncrypted} / ${r.hasCryptoInfo}", monospace = true)
                            LabBooleanList("Sync Frame" to r.isSyncFrame, "Partial Frame" to r.isPartialFrame, trueLabel = "Yes", falseLabel = "No")
                        }
                    }
                }
            }

            LabSectionCard(
                title = "Pipeline Actions (MediaExtractor + MediaMuxer)",
                subtitle = "Perform container remuxing, extract elementary streams or strip audio tracks without re-encoding.",
            ) {
                if (info.hasVideo && info.hasAudio) {
                    Text("Muxer Orientation Hint", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(listOf(0, 90, 180, 270), selectedOrientationHint, { selectedOrientationHint = it }, { "${it}°" })
                    LabSwitchRow("Embed GPS Location Metadata", includeGeoLocation, { includeGeoLocation = it })
                    if (includeGeoLocation) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                            LabTextField(geoLatInput, { geoLatInput = it }, "Latitude", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                            LabTextField(geoLonInput, { geoLonInput = it }, "Longitude", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        }
                    }
                }

                val muxActions = buildList<Pair<String, () -> Unit>> {
                    if (info.hasVideo && info.hasAudio) {
                        add("Mute (Strip Audio)" to {
                            selectedUri?.let { u ->
                                isDemuxing = true
                                val out = File(context.cacheDir, "VIDEO_MUTED_${System.currentTimeMillis()}.mp4")
                                val loc = if (includeGeoLocation) geoLatInput.toFloatOrNull()?.let { lat -> geoLonInput.toFloatOrNull()?.let { lat to it } } else null
                                scope.launch {
                                    processor.extractVideoTrackOnly(inputUri = u, outputFile = out, orientationHint = selectedOrientationHint, location = loc)
                                        .onSuccess { demuxResultPath = "Video only (${selectedOrientationHint}°${if (loc != null) ", GPS" else ""}) saved to: ${it.name} (${LabFormatters.formatBytes(it.length())})" }
                                        .onFailure { demuxResultPath = "Error: ${it.message}" }
                                    isDemuxing = false
                                }
                            }; Unit
                        })
                    }
                    if (info.hasAudio) {
                        add("Extract Audio Track" to {
                            selectedUri?.let { u ->
                                isDemuxing = true
                                val out = File(context.cacheDir, "AUDIO_EXTRACT_${System.currentTimeMillis()}.m4a")
                                scope.launch {
                                    processor.extractAudioTrackOnly(u, out)
                                        .onSuccess { demuxResultPath = "Audio saved to: ${it.name} (${LabFormatters.formatBytes(it.length())})" }
                                        .onFailure { demuxResultPath = "Error: ${it.message}" }
                                    isDemuxing = false
                                }
                            }; Unit
                        })
                    }
                }
                LabQuickActions(*muxActions.toTypedArray(), style = LabActionStyle.TONAL, enabled = !isDemuxing)
                if (isDemuxing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                        Text("Processing media tracks with MediaMuxer...", style = MaterialTheme.typography.labelSmall)
                    }
                }
                demuxResultPath?.let { LabBanner(message = it, tone = if (it.startsWith("Error:")) LabTone.ERROR else LabTone.SUCCESS) }
            }
        }

        LabSectionCard(
            title = "Conditional Access (MediaCas, API 26+)",
            subtitle = "Enumerate CAS plugins, check system ID, open session & provision",
            icon = Icons.Default.Info,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                LabTextField(
                    value = casSystemIdInput,
                    onValueChange = { casSystemIdInput = it },
                    label = "System ID (dec/0x)",
                    monospace = true,
                    modifier = Modifier.weight(1f),
                )
                LabTextField(
                    value = casProvisionInput,
                    onValueChange = { casProvisionInput = it },
                    label = "Provision String",
                    modifier = Modifier.weight(1f),
                )
            }
            LabQuickActions(
                "Inspect MediaCas" to {
                    val sysId = LabFormatters.parseFlexibleInt(casSystemIdInput) ?: 0x1000
                    mediaCasReport = MediaFormatAndCodecHelper.inspectMediaCas(sysId, casProvisionInput)
                },
                style = LabActionStyle.TONAL,
            )
            mediaCasReport?.let { cas ->
                LabBooleanList(
                    "MediaCas API 26+" to cas.isApiSupported,
                    "System ID Supported" to cas.systemIdSupported,
                    "Session Opened" to cas.sessionOpened,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Plugin Count" to cas.pluginCount.toString(),
                    "Plugins" to cas.pluginsSummary,
                    "Tested System ID" to "0x${cas.testedSystemId.toString(16)}",
                    "Provision & Session Note" to cas.provisionNote,
                    monospace = true,
                )
            }
        }
    }
}

/** Embedded `SurfaceView` video preview with transport overlay and volume slider. */
@Composable
private fun InspectorVideoPlayerCard(
    playerController: MediaPlayerController,
    playerState: PlayerState,
    currentPositionMs: Long,
    totalDurationMs: Long,
    isLooping: Boolean,
    volume: Float,
) {
    val droidColors = MaterialTheme.droidColors
    Card(Modifier.fillMaxWidth().height(240.dp), shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim)) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) = playerController.attachSurface(holder)
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                            override fun surfaceDestroyed(holder: SurfaceHolder) = playerController.attachSurface(null)
                        })
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Surface(color = droidColors.overlaySurface, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = DroidSpacing.sm, vertical = DroidSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    val isPlaying = playerState is PlayerState.Playing
                    IconButton(onClick = { if (isPlaying) playerController.pause() else playerController.play() }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = droidColors.onOverlaySurface)
                    }
                    val posSec = currentPositionMs / 1000; val durSec = totalDurationMs / 1000
                    Text(String.format(Locale.US, "%02d:%02d / %02d:%02d", posSec / 60, posSec % 60, durSec / 60, durSec % 60), color = droidColors.onOverlaySurface, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    Slider(value = if (totalDurationMs > 0) currentPositionMs.toFloat() / totalDurationMs else 0f, onValueChange = { playerController.seekTo((it * totalDurationMs).toInt()) }, modifier = Modifier.weight(1f).padding(horizontal = DroidSpacing.sm))
                    IconButton(onClick = { playerController.setLooping(!isLooping) }) {
                        Icon(Icons.Default.Loop, "Toggle Loop", tint = if (isLooping) MaterialTheme.colorScheme.primary else droidColors.onOverlaySurface.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
    val stateSummary = when (playerState) {
        PlayerState.Idle -> "Idle"
        PlayerState.Preparing -> "Preparing"
        is PlayerState.Ready -> "Ready (${playerState.durationMs} ms)"
        is PlayerState.Playing -> "Playing @ ${playerState.positionMs} ms"
        is PlayerState.Paused -> "Paused @ ${playerState.positionMs} ms"
        is PlayerState.Completed -> "Completed (${playerState.durationMs} ms)"
        is PlayerState.Error -> "Error (what=${playerState.what}, extra=${playerState.extra}): ${playerState.message}"
    }
    LabKeyValueRow("Player State", stateSummary)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
        Icon(Icons.AutoMirrored.Filled.VolumeUp, null)
        Text("Volume", style = MaterialTheme.typography.labelMedium)
        Slider(value = volume, onValueChange = { playerController.setVolume(it) }, valueRange = 0f..1f, modifier = Modifier.weight(1f))
        Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
    }
}

/** Container metadata key-value summary and elementary track cards for [info]. */
@Composable
private fun ContainerMetadataSection(info: MediaFileInfo) {
    val rows = buildList {
        add("Title" to (info.title ?: "Untitled"))
        add("MIME Type" to (info.mimeType ?: "Unknown"))
        add("Duration" to "${info.durationMs} ms (${info.durationMs / 1000}s)")
        add("Cached Duration" to "${info.cachedDurationUs} us (EOS=${info.hasCacheReachedEndOfStream})")
        if (info.hasVideo) { add("Resolution" to "${info.width} x ${info.height}"); add("Rotation" to "${info.rotation}°") }
        if (info.bitrate > 0) add("Bitrate" to "${info.bitrate / 1000} Kbps (${info.bitrate / 1_000_000f} Mbps)")
        if (info.fileSizeBytes > 0) add("File Size" to LabFormatters.formatBytes(info.fileSizeBytes))
        add("DRM Init Data" to "${info.hasDrmInitData} (PSSH=${info.psshEntryCount})")
        add("LogSessionId" to (info.logSessionId ?: "N/A"))
        add("Extractor Metrics" to "${info.extractorMetricsCount} keys")
        info.date?.let { add("Encoded Date" to it) }
        info.location?.let { add("Geo Location" to it) }
    }
    LabSectionCard(title = "Container Metadata", icon = Icons.Default.Info) {
        LabKeyValueList(items = rows, monospace = true)
        Spacer(Modifier.height(DroidSpacing.xs))
        Text("Tracks (${info.tracks.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        info.tracks.forEach { track ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                        Icon(if (track.isVideo) Icons.Default.Movie else Icons.Default.Audiotrack, null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Track #${track.trackIndex}: ${track.mimeType ?: "Unknown"}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            if (track.isVideo) Text("${track.width}x${track.height} @ ${track.frameRate} fps • ${track.rotationDegrees}°", style = MaterialTheme.typography.labelSmall)
                            if (track.isAudio) Text("${track.channelCount} channels, ${track.sampleRate} Hz • Presentations=${track.audioPresentationCount}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    LabKeyValueList(
                        items = listOf(
                            "Duration / Lang" to "${track.durationUs} us • ${track.language ?: "und"}",
                            "Codecs / Format Keys" to "${track.codecsString ?: "—"} (${track.formatKeyCount} keys)",
                            "Color" to "std=${track.colorStandard ?: "—"}, tr=${track.colorTransfer ?: "—"}, rng=${track.colorRange ?: "—"}",
                            "HDR Static / 10+" to "static=${track.hasHdrStaticInfo}, hdr10+=${track.hasHdr10PlusInfo}",
                            "Enabled Features" to (track.enabledFeatures.takeIf { it.isNotEmpty() }?.joinToString() ?: "None"),
                        ),
                        monospace = true,
                    )
                }
            }
        }
    }
}
