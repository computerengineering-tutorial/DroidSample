package com.example.droidsample.ui.media

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.media.MediaCodecInspector
import com.example.droidsample.media.MediaCodecInspector.CodecOverviewStats
import com.example.droidsample.media.MediaCodecInspector.CodecSummary
import com.example.droidsample.media.MediaFormatAndCodecHelper
import com.example.droidsample.media.MediaFormatAndCodecHelper.CodecProbeReport
import com.example.droidsample.media.MediaFormatAndCodecHelper.FormatInspectionSummary
import com.example.droidsample.media.MediaFormatAndCodecHelper.VideoFormatConfig
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabBar
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Filter categories for narrowing down device media codecs in [CodecCapabilityBrowserView].
 */
enum class CodecFilter {
    ALL, ENCODERS, DECODERS, HARDWARE, SOFTWARE, VIDEO, AUDIO
}

/**
 * Format presets available in the Format & Probe Lab of [CodecCapabilityBrowserView].
 */
enum class FormatPreset(val label: String) {
    VIDEO_SDR("Video SDR (AVC)"),
    VIDEO_HDR_HLG("Video HDR HLG"),
    AUDIO_AAC("Audio (AAC)"),
    SUBTITLE_VTT("Subtitle (WebVTT)"),
}

/**
 * Browser for inspecting device `MediaCodec` capabilities, overview statistics, search,
 * category filters, and an interactive `MediaFormat` & codec probing lab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodecCapabilityBrowserView(
    modifier: Modifier = Modifier,
) {
    val inspector = remember { MediaCodecInspector() }
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var allCodecs by remember { mutableStateOf<List<CodecSummary>>(emptyList()) }
    var stats by remember { mutableStateOf<CodecOverviewStats?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(CodecFilter.ALL) }
    var expandedCodecName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            val codecs = inspector.getSupportedCodecs()
            val computedStats = inspector.computeOverviewStats(codecs)
            allCodecs = codecs
            stats = computedStats
        }
    }

    val filteredCodecs = remember(allCodecs, searchQuery, activeFilter) {
        allCodecs.filter { codec ->
            val matchesSearch = searchQuery.isBlank() ||
                codec.name.contains(searchQuery, ignoreCase = true) ||
                codec.canonicalName.contains(searchQuery, ignoreCase = true) ||
                codec.supportedTypes.any { it.mimeType.contains(searchQuery, ignoreCase = true) }

            val matchesFilter = when (activeFilter) {
                CodecFilter.ALL -> true
                CodecFilter.ENCODERS -> codec.isEncoder
                CodecFilter.DECODERS -> !codec.isEncoder
                CodecFilter.HARDWARE -> codec.isHardwareAccelerated
                CodecFilter.SOFTWARE -> codec.isSoftwareOnly
                CodecFilter.VIDEO -> codec.supportedTypes.any { it.isVideo }
                CodecFilter.AUDIO -> codec.supportedTypes.any { it.isAudio }
            }

            matchesSearch && matchesFilter
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LabTabBar(
            tabs = listOf(
                LabTab("Codec List"),
                LabTab("Format & Probe Lab"),
            ),
            selectedTabIndex = selectedSubTab,
            onSelectTab = { selectedSubTab = it },
        )

        if (selectedSubTab == 1) {
            FormatAndProbeLabSection(inspector = inspector)
            return@Column
        }

        LabTabPage(
            contentPadding = PaddingValues(DroidSpacing.lg),
            verticalSpacing = DroidSpacing.md,
        ) {
            stats?.let { s ->
                item {
                    LabSectionCard(
                        title = "Device Codec Engine",
                        icon = Icons.Default.Memory,
                    ) {
                        LabMetricGrid(
                            columns = 3,
                            metrics = listOf(
                                LabMetric("Total", s.totalCodecs.toString(), tone = LabTone.PRIMARY),
                                LabMetric("HW Encoders", s.totalEncoders.toString(), tone = LabTone.INFO),
                                LabMetric("HW Decoders", s.totalDecoders.toString(), tone = LabTone.INFO),
                                LabMetric("HW Accel", s.hardwareAcceleratedCount.toString(), tone = LabTone.SUCCESS),
                                LabMetric("SW Only", s.softwareOnlyCount.toString(), tone = LabTone.NEUTRAL),
                            ),
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search codec or MIME (e.g., avc, hevc, vp9)...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(DroidSpacing.tileCorner),
                        singleLine = true,
                    )

                    LabChipSelector(
                        options = CodecFilter.entries,
                        selected = activeFilter,
                        onSelect = { activeFilter = it },
                        labelProvider = { it.name.lowercase().replaceFirstChar { ch -> ch.uppercase() } },
                        scrollable = true,
                    )

                    Text(
                        text = "Showing ${filteredCodecs.size} codecs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(filteredCodecs, key = { it.name }) { codec ->
                val isExpanded = expandedCodecName == codec.name

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedCodecName = if (isExpanded) null else codec.name
                        },
                    shape = RoundedCornerShape(DroidSpacing.cardCorner),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isExpanded) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                    ),
                ) {
                    Column(modifier = Modifier.padding(DroidSpacing.md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = codec.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (codec.canonicalName != codec.name) {
                                    Text(
                                        text = "Alias of: ${codec.canonicalName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LabStatusBadge(
                                    text = if (codec.isHardwareAccelerated) "HW" else "SW",
                                    tone = if (codec.isHardwareAccelerated) LabTone.PRIMARY else LabTone.INFO,
                                )
                                LabStatusBadge(
                                    text = if (codec.isEncoder) "ENC" else "DEC",
                                    tone = if (codec.isEncoder) LabTone.WARNING else LabTone.NEUTRAL,
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                    contentDescription = null,
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.padding(top = DroidSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                        ) {
                            codec.supportedTypes.forEach { type ->
                                LabStatusBadge(text = type.mimeType, tone = LabTone.NEUTRAL)
                            }
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = DroidSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                            ) {
                                HorizontalDivider()

                                codec.supportedTypes.forEach { type ->
                                    Text(
                                        text = "MIME: ${type.mimeType}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )

                                    LabKeyValueRow(
                                        label = "Max Supported Instances",
                                        value = type.maxInstances.toString(),
                                        monospace = true,
                                    )

                                    type.videoCapabilities?.let { vc ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    MaterialTheme.colorScheme.surface,
                                                    RoundedCornerShape(DroidSpacing.badgeCorner),
                                                )
                                                .padding(DroidSpacing.sm),
                                            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                                        ) {
                                            Text(
                                                text = "Video Capabilities",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            LabKeyValueRow(
                                                label = "Width Range",
                                                value = "[${vc.widthRange.lower} - ${vc.widthRange.upper}]",
                                                monospace = true,
                                            )
                                            LabKeyValueRow(
                                                label = "Height Range",
                                                value = "[${vc.heightRange.lower} - ${vc.heightRange.upper}]",
                                                monospace = true,
                                            )
                                            LabKeyValueRow(
                                                label = "Bitrate Range",
                                                value = "[${vc.bitrateRange.lower / 1000} - ${vc.bitrateRange.upper / 1000}] Kbps",
                                                monospace = true,
                                            )
                                            LabKeyValueRow(
                                                label = "Frame Rate Range",
                                                value = "[${vc.frameRateRange.lower.toInt()} - ${vc.frameRateRange.upper.toInt()}] FPS",
                                                monospace = true,
                                            )
                                            LabBooleanRow(
                                                label = "1080p Support",
                                                enabled = vc.isSizeSupported1080p,
                                                trueLabel = "YES",
                                                falseLabel = "NO",
                                            )
                                            LabBooleanRow(
                                                label = "4K Support",
                                                enabled = vc.isSizeSupported4K,
                                                trueLabel = "YES",
                                                falseLabel = "NO",
                                            )
                                        }
                                    }

                                    if (type.colorFormats.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                                            Text(
                                                text = "Supported Color Formats (${type.colorFormats.size})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                                                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                                            ) {
                                                type.colorFormats.forEach { cf ->
                                                    LabStatusBadge(text = cf.formatName, tone = LabTone.NEUTRAL)
                                                }
                                            }
                                        }
                                    }

                                    if (type.profileLevels.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                                            Text(
                                                text = "Profiles & Levels (${type.profileLevels.size})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                                                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                                            ) {
                                                type.profileLevels.take(10).forEach { pl ->
                                                    LabStatusBadge(
                                                        text = "${pl.profileName} [${pl.levelName}]",
                                                        tone = LabTone.INFO,
                                                    )
                                                }
                                                if (type.profileLevels.size > 10) {
                                                    LabStatusBadge(
                                                        text = "+${type.profileLevels.size - 10} more",
                                                        tone = LabTone.NEUTRAL,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive lab section wiring [MediaFormatAndCodecHelper] and [MediaCodecInspector]
 * format-matching and legacy codec enumeration methods.
 */
@Composable
private fun FormatAndProbeLabSection(inspector: MediaCodecInspector) {
    val scope = rememberCoroutineScope()
    var selectedPreset by remember { mutableStateOf(FormatPreset.VIDEO_SDR) }
    var enableAdaptivePlayback by remember { mutableStateOf(true) }
    var probeAsEncoder by remember { mutableStateOf(false) }
    var useSurfaceInput by remember { mutableStateOf(false) }

    var formatSummary by remember { mutableStateOf<FormatInspectionSummary?>(null) }
    var matchedCodecName by remember { mutableStateOf<String?>(null) }
    var probeReport by remember { mutableStateOf<CodecProbeReport?>(null) }
    var probeStatus by remember { mutableStateOf<String?>(null) }
    var bufferTestStatus by remember { mutableStateOf<String?>(null) }
    var indexedCodecNames by remember { mutableStateOf<List<String>>(emptyList()) }

    fun buildCurrentFormat(): MediaFormat {
        val format = when (selectedPreset) {
            FormatPreset.VIDEO_SDR -> MediaFormatAndCodecHelper.buildVideoFormat(VideoFormatConfig())
            FormatPreset.VIDEO_HDR_HLG -> MediaFormatAndCodecHelper.buildHdrHlgVideoFormat()
            FormatPreset.AUDIO_AAC -> MediaFormatAndCodecHelper.buildAudioFormat()
            FormatPreset.SUBTITLE_VTT -> MediaFormatAndCodecHelper.buildSubtitleFormat()
        }
        MediaFormatAndCodecHelper.configureFormatFeature(
            format = format,
            feature = MediaCodecInfo.CodecCapabilities.FEATURE_AdaptivePlayback,
            enabled = enableAdaptivePlayback,
            removeKeyIfPresent = if (!enableAdaptivePlayback) "unused-legacy-key" else null,
        )
        return format
    }

    LabScrollPage {
        LabSectionCard(title = "MediaFormat Builder & Codec Prober") {
            LabChipSelector(
                options = FormatPreset.entries,
                selected = selectedPreset,
                onSelect = { selectedPreset = it },
                labelProvider = { it.label },
                scrollable = true,
            )

            LabSwitchRow(
                title = "Adaptive Playback Feature",
                checked = enableAdaptivePlayback,
                onCheckedChange = { enableAdaptivePlayback = it },
            )

            LabSwitchRow(
                title = "Probe as Encoder",
                checked = probeAsEncoder,
                onCheckedChange = { probeAsEncoder = it },
            )

            if (probeAsEncoder) {
                LabSwitchRow(
                    title = "Use Surface Input",
                    checked = useSurfaceInput,
                    onCheckedChange = { useSurfaceInput = it },
                )
            }

            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Inspect & Match",
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            val fmt = buildCurrentFormat()
                            formatSummary = MediaFormatAndCodecHelper.inspectFormatSummary(fmt)
                            matchedCodecName = inspector.findCodecForFormat(fmt, isEncoder = probeAsEncoder)
                        },
                    ),
                    LabAction(
                        label = "Probe Codec",
                        onClick = {
                            val fmt = buildCurrentFormat()
                            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
                            formatSummary = MediaFormatAndCodecHelper.inspectFormatSummary(fmt)
                            matchedCodecName = inspector.findCodecForFormat(fmt, isEncoder = probeAsEncoder)
                            scope.launch(Dispatchers.Default) {
                                val res = MediaFormatAndCodecHelper.probeCodecConfiguration(
                                    mimeType = mime,
                                    format = fmt,
                                    isEncoder = probeAsEncoder,
                                    useSurfaceInput = useSurfaceInput,
                                )
                                res.onSuccess { report ->
                                    probeReport = report
                                    probeStatus = "Probe succeeded: ${report.codecName}"
                                }.onFailure { err ->
                                    probeReport = null
                                    probeStatus = "Probe failed: ${err.message}"
                                }
                            }
                        },
                    ),
                    LabAction(
                        label = "Run Audio Buffer Feed/Drain Test",
                        style = LabActionStyle.TONAL,
                        onClick = {
                            val fmt = MediaFormatAndCodecHelper.buildAudioFormat()
                            scope.launch(Dispatchers.Default) {
                                var codec: MediaCodec? = null
                                bufferTestStatus = try {
                                    val name = inspector.findCodecForFormat(fmt, isEncoder = false)
                                    codec = if (name != null) {
                                        MediaCodec.createByCodecName(name)
                                    } else {
                                        MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                                    }
                                    codec.configure(fmt, null, null, 0)
                                    codec.start()
                                    val fed = MediaFormatAndCodecHelper.feedInputBuffer(
                                        codec = codec,
                                        data = ByteArray(16),
                                        presentationTimeUs = 0L,
                                        flags = 0,
                                    )
                                    val eosFed = MediaFormatAndCodecHelper.feedInputBuffer(
                                        codec = codec,
                                        data = null,
                                        presentationTimeUs = 0L,
                                        flags = MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    val drainedFlags = MediaFormatAndCodecHelper.drainCodecBuffers(codec)
                                    "Buffer test: fed=$fed, eos=$eosFed, drained=${drainedFlags.size} buffers"
                                } catch (e: Exception) {
                                    "Buffer test error: ${e.message}"
                                } finally {
                                    runCatching { codec?.stop() }
                                    runCatching { codec?.release() }
                                }
                            }
                        },
                    ),
                ),
            )

            matchedCodecName?.let {
                LabKeyValueRow(
                    label = "findCodecForFormat",
                    value = it,
                    monospace = true,
                    tone = LabTone.PRIMARY,
                )
            }

            probeStatus?.let {
                LabBanner(
                    message = it,
                    tone = if (it.startsWith("Probe succeeded")) LabTone.SUCCESS else LabTone.ERROR,
                )
            }

            bufferTestStatus?.let {
                LabBanner(
                    message = it,
                    tone = if (it.contains("error", ignoreCase = true)) LabTone.ERROR else LabTone.INFO,
                )
            }

            formatSummary?.let { summary ->
                LabCodeBlock(
                    title = "Format Summary (${summary.mimeType ?: "unknown"}) • Keys: ${summary.keyCount} | Features: ${summary.features}",
                    text = summary.formattedString,
                )
            }

            probeReport?.let { r ->
                LabSectionCard(
                    title = "CodecProbeReport: ${r.codecName}",
                    tone = LabTone.SUCCESS,
                ) {
                    LabKeyValueRow("Canonical Name", r.canonicalName, monospace = true)
                    LabBooleanRow("Encoder", r.isEncoder, trueLabel = "YES", falseLabel = "NO")
                    LabBooleanRow("Input Surface", r.hasInputSurface, trueLabel = "YES", falseLabel = "NO")
                    LabKeyValueRow("Input MIME", r.inputMime ?: "N/A", monospace = true)
                    LabKeyValueRow("Output MIME", r.outputMime ?: "N/A", monospace = true)
                    LabKeyValueRow("Metrics Count", r.metricsCount.toString(), monospace = true)
                }
            }
        }

        LabSectionCard(
            title = "Legacy Indexed Codec Names",
            badge = { LabStatusBadge(text = "${indexedCodecNames.size}", tone = LabTone.NEUTRAL) },
            headerAction = {
                OutlinedButton(onClick = { indexedCodecNames = inspector.getIndexedCodecNames() }) {
                    Text("Load (${indexedCodecNames.size})")
                }
            },
        ) {
            if (indexedCodecNames.isNotEmpty()) {
                val preview = indexedCodecNames.take(12).joinToString(", ") +
                    if (indexedCodecNames.size > 12) " (+${indexedCodecNames.size - 12} more)" else ""
                LabCodeBlock(text = preview)
            }
        }
    }
}
