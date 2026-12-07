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
import com.example.droidsample.media.MediaFormatAndCodecHelper.AppMediaCapabilitiesReport
import com.example.droidsample.media.MediaFormatAndCodecHelper.BlockModelProbeReport
import com.example.droidsample.media.MediaFormatAndCodecHelper.CodecProbeReport
import com.example.droidsample.media.MediaFormatAndCodecHelper.FormatInspectionSummary
import com.example.droidsample.media.MediaFormatAndCodecHelper.VideoFormatConfig
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabBar
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Filter categories for narrowing down device media codecs in [CodecCapabilityBrowserView]. */
enum class CodecFilter { ALL, ENCODERS, DECODERS, HARDWARE, SOFTWARE, VIDEO, AUDIO }

/** Format presets available in the Format & Probe Lab of [CodecCapabilityBrowserView]. */
enum class FormatPreset(val label: String) {
    VIDEO_SDR("Video SDR (AVC)"),
    VIDEO_HDR_HLG("Video HDR HLG"),
    AUDIO_AAC("Audio (AAC)"),
    SUBTITLE_VTT("Subtitle (WebVTT)"),
}

/** Browser for inspecting device `MediaCodec` capabilities, filters, and an interactive `MediaFormat` probing lab. */
@Composable
fun CodecCapabilityBrowserView(modifier: Modifier = Modifier) {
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
            allCodecs = codecs
            stats = inspector.computeOverviewStats(codecs)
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
        LabTabBar(listOf(LabTab("Codec List"), LabTab("Format & Probe Lab")), selectedSubTab, { selectedSubTab = it })
        if (selectedSubTab == 1) {
            FormatAndProbeLabSection(inspector)
            return@Column
        }

        LabTabPage(contentPadding = PaddingValues(DroidSpacing.lg), verticalSpacing = DroidSpacing.md) {
            stats?.let { s ->
                item {
                    LabMetricCard(
                        title = "Device Codec Engine",
                        icon = Icons.Default.Memory,
                        columns = 3,
                        metrics = listOf(
                            LabMetric("Total", s.totalCodecs.toString(), tone = LabTone.PRIMARY),
                            LabMetric("HW Encoders", s.totalEncoders.toString(), tone = LabTone.INFO),
                            LabMetric("HW Decoders", s.totalDecoders.toString(), tone = LabTone.INFO),
                            LabMetric("HW Accel", s.hardwareAcceleratedCount.toString(), tone = LabTone.SUCCESS),
                            LabMetric("SW Only", s.softwareOnlyCount.toString(), tone = LabTone.NEUTRAL),
                            LabMetric("Video", s.videoCodecsCount.toString(), tone = LabTone.PRIMARY),
                            LabMetric("Audio", s.audioCodecsCount.toString(), tone = LabTone.PRIMARY),
                        ),
                    )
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
                    Text("Showing ${filteredCodecs.size} codecs", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(filteredCodecs, key = { it.name }) { codec ->
                CodecListItemCard(codec, expandedCodecName == codec.name) {
                    expandedCodecName = if (expandedCodecName == codec.name) null else codec.name
                }
            }
        }
    }
}

/** Expandable card displaying summary badges and MIME capability details for a single [CodecSummary]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodecListItemCard(codec: CodecSummary, isExpanded: Boolean, onToggle: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle),
        shape = RoundedCornerShape(DroidSpacing.cardCorner),
        colors = CardDefaults.cardColors(containerColor = if (isExpanded) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(DroidSpacing.md)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(codec.name, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    if (codec.canonicalName != codec.name) {
                        Text("Alias of: ${codec.canonicalName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    LabStatusBadge(if (codec.isHardwareAccelerated) "HW" else "SW", if (codec.isHardwareAccelerated) LabTone.PRIMARY else LabTone.INFO)
                    LabStatusBadge(if (codec.isEncoder) "ENC" else "DEC", if (codec.isEncoder) LabTone.WARNING else LabTone.NEUTRAL)
                    Icon(if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight, null)
                }
            }
            FlowRow(Modifier.padding(top = DroidSpacing.xs), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                codec.supportedTypes.forEach { LabStatusBadge(it.mimeType, LabTone.NEUTRAL) }
            }
            AnimatedVisibility(visible = isExpanded) {
                Column(Modifier.fillMaxWidth().padding(top = DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    HorizontalDivider()
                    codec.supportedTypes.forEach { type ->
                        Text("MIME: ${type.mimeType}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        LabKeyValueRow("Max Supported Instances", type.maxInstances.toString(), monospace = true)
                        type.videoCapabilities?.let { vc: MediaCodecInspector.VideoCapabilitiesInfo ->
                            Column(
                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(DroidSpacing.badgeCorner)).padding(DroidSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                            ) {
                                Text("Video Capabilities", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                LabKeyValueList(
                                    "Width Range" to "[${vc.widthRange.lower} - ${vc.widthRange.upper}]",
                                    "Height Range" to "[${vc.heightRange.lower} - ${vc.heightRange.upper}]",
                                    "Bitrate Range" to "[${vc.bitrateRange.lower / 1000} - ${vc.bitrateRange.upper / 1000}] Kbps",
                                    "Frame Rate Range" to "[${vc.frameRateRange.lower.toInt()} - ${vc.frameRateRange.upper.toInt()}] FPS",
                                    monospace = true,
                                )
                                LabBooleanList("1080p Support" to vc.isSizeSupported1080p, "4K Support" to vc.isSizeSupported4K, trueLabel = "YES", falseLabel = "NO")
                            }
                        }
                        type.audioCapabilities?.let { ac: MediaCodecInspector.AudioCapabilitiesInfo ->
                            Column(
                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(DroidSpacing.badgeCorner)).padding(DroidSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                            ) {
                                Text("Audio Capabilities", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                LabKeyValueList(
                                    "Bitrate Range" to "[${ac.bitrateRange.lower / 1000} - ${ac.bitrateRange.upper / 1000}] Kbps",
                                    "Max Channels" to ac.maxInputChannelCount.toString(),
                                    "Sample Rates" to ac.sampleRateRanges.joinToString(),
                                    monospace = true,
                                )
                            }
                        }
                        if (type.colorFormats.isNotEmpty()) {
                            BadgeFlowSection(
                                "Supported Color Formats (${type.colorFormats.size})",
                                type.colorFormats.map { cf: MediaCodecInspector.ColorFormatInfo -> "${cf.formatName} (#${cf.formatId})" },
                                LabTone.NEUTRAL,
                            )
                        }
                        if (type.profileLevels.isNotEmpty()) {
                            val labels = type.profileLevels.take(10).map { pl: MediaCodecInspector.ProfileLevelInfo -> "${pl.profileName} [${pl.levelName}]" } +
                                if (type.profileLevels.size > 10) listOf("+${type.profileLevels.size - 10} more") else emptyList()
                            BadgeFlowSection("Profiles & Levels (${type.profileLevels.size})", labels, LabTone.INFO)
                        }
                    }
                }
            }
        }
    }
}

/** Titled wrapping strip of [LabStatusBadge] pills for color formats or profile levels. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgeFlowSection(title: String, labels: List<String>, tone: LabTone) {
    Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
        Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
            labels.forEach { LabStatusBadge(it, if (it.startsWith("+")) LabTone.NEUTRAL else tone) }
        }
    }
}

/** Interactive lab section wiring [MediaFormatAndCodecHelper] and [MediaCodecInspector] format-matching and probing methods. */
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
    var advancedCapsStatus by remember { mutableStateOf<String?>(null) }
    var advancedCodecApiStatus by remember { mutableStateOf<String?>(null) }
    var indexedCodecNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var blockModelReport by remember { mutableStateOf<BlockModelProbeReport?>(null) }
    var includeHdr10Plus by remember { mutableStateOf(true) }
    var includeDolbyVision by remember { mutableStateOf(false) }
    var appMediaCapsReport by remember { mutableStateOf<AppMediaCapabilitiesReport?>(null) }

    fun buildCurrentFormat(): MediaFormat = when (selectedPreset) {
        FormatPreset.VIDEO_SDR -> MediaFormatAndCodecHelper.buildVideoFormat(VideoFormatConfig())
        FormatPreset.VIDEO_HDR_HLG -> MediaFormatAndCodecHelper.buildHdrHlgVideoFormat()
        FormatPreset.AUDIO_AAC -> MediaFormatAndCodecHelper.buildAudioFormat()
        FormatPreset.SUBTITLE_VTT -> MediaFormatAndCodecHelper.buildSubtitleFormat()
    }.also { fmt ->
        MediaFormatAndCodecHelper.configureFormatFeature(
            format = fmt,
            feature = MediaCodecInfo.CodecCapabilities.FEATURE_AdaptivePlayback,
            enabled = enableAdaptivePlayback,
            removeKeyIfPresent = if (!enableAdaptivePlayback) "unused-legacy-key" else null,
        )
    }

    LabScrollPage {
        LabSectionCard(title = "MediaFormat Builder & Codec Prober") {
            LabChipSelector(FormatPreset.entries, selectedPreset, { selectedPreset = it }, { it.label }, scrollable = true)
            val switchItems = buildList {
                add(Triple("Adaptive Playback Feature", enableAdaptivePlayback) { v: Boolean -> enableAdaptivePlayback = v })
                add(Triple("Probe as Encoder", probeAsEncoder) { v: Boolean -> probeAsEncoder = v })
                if (probeAsEncoder) add(Triple("Use Surface Input", useSurfaceInput) { v: Boolean -> useSurfaceInput = v })
            }
            LabSwitchList(*switchItems.toTypedArray())

            LabQuickActions(
                "Inspect & Match" to {
                    val fmt = buildCurrentFormat()
                    formatSummary = MediaFormatAndCodecHelper.inspectFormatSummary(fmt)
                    matchedCodecName = inspector.findCodecForFormat(fmt, isEncoder = probeAsEncoder)
                },
                "Probe Codec" to {
                    val fmt = buildCurrentFormat()
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
                    formatSummary = MediaFormatAndCodecHelper.inspectFormatSummary(fmt)
                    matchedCodecName = inspector.findCodecForFormat(fmt, isEncoder = probeAsEncoder)
                    scope.launch(Dispatchers.Default) {
                        MediaFormatAndCodecHelper.probeCodecConfiguration(mime, fmt, isEncoder = probeAsEncoder, useSurfaceInput = useSurfaceInput)
                            .onSuccess { probeReport = it; probeStatus = "Probe succeeded: ${it.codecName}" }
                            .onFailure { probeReport = null; probeStatus = "Probe failed: ${it.message}" }
                    }; Unit
                },
                "Run Audio Buffer Feed/Drain Test" to {
                    val fmt = MediaFormatAndCodecHelper.buildAudioFormat()
                    scope.launch(Dispatchers.Default) {
                        var codec: MediaCodec? = null
                        bufferTestStatus = try {
                            val name = inspector.findCodecForFormat(fmt, isEncoder = false)
                            codec = if (name != null) MediaCodec.createByCodecName(name) else MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                            codec.configure(fmt, null, null, 0); codec.start()
                            val fed = MediaFormatAndCodecHelper.feedInputBuffer(codec, ByteArray(16), 0L, 0)
                            val eosFed = MediaFormatAndCodecHelper.feedInputBuffer(codec, null, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            "Buffer test: fed=$fed, eos=$eosFed, drained=${MediaFormatAndCodecHelper.drainCodecBuffers(codec).size} buffers"
                        } catch (e: Exception) { "Buffer test error: ${e.message}" } finally {
                            runCatching { codec?.stop() }; runCatching { codec?.release() }
                        }
                    }; Unit
                },
                "Probe CodecCaps" to {
                    advancedCapsStatus = inspector.inspectAdvancedCodecCapabilities()
                },
                "Probe MediaCodec APIs" to {
                    scope.launch(Dispatchers.Default) {
                        advancedCodecApiStatus = MediaFormatAndCodecHelper.probeAdvancedMediaCodecAndFormatApis()
                    }; Unit
                },
                style = LabActionStyle.TONAL,
            )

            matchedCodecName?.let { LabKeyValueRow("findCodecForFormat", it, monospace = true, tone = LabTone.PRIMARY) }
            probeStatus?.let { LabBanner(message = it, tone = if (it.startsWith("Probe succeeded")) LabTone.SUCCESS else LabTone.ERROR) }
            bufferTestStatus?.let { LabBanner(message = it, tone = if (it.contains("error", ignoreCase = true)) LabTone.ERROR else LabTone.INFO) }
            advancedCapsStatus?.let { LabBanner(message = it, tone = LabTone.INFO) }
            advancedCodecApiStatus?.let { LabBanner(message = it, tone = LabTone.INFO) }
            formatSummary?.let { s ->
                LabCodeBlock(
                    title = "Format Summary (${s.mimeType ?: "unknown"}) • Keys: ${s.keyCount} | Types: ${s.keyValueTypes.entries.take(4).joinToString { "${it.key}:${it.value}" }} | Features: ${s.features}",
                    text = s.formattedString,
                )
            }
            probeReport?.let { r ->
                LabSectionCard(title = "CodecProbeReport: ${r.codecName}", tone = LabTone.SUCCESS) {
                    LabKeyValueList("Canonical Name" to r.canonicalName, "Input MIME" to (r.inputMime ?: "N/A"), "Output MIME" to (r.outputMime ?: "N/A"), "Metrics Count" to r.metricsCount.toString(), monospace = true)
                    LabBooleanList("Encoder" to r.isEncoder, "Input Surface" to r.hasInputSurface, trueLabel = "YES", falseLabel = "NO")
                }
            }
        }

        LabCollapsibleSection("Legacy Indexed Codec Names", badge = { LabStatusBadge("${indexedCodecNames.size}", LabTone.NEUTRAL) }, initialExpanded = true) {
            OutlinedButton(onClick = { indexedCodecNames = inspector.getIndexedCodecNames() }) { Text("Load (${indexedCodecNames.size})") }
            if (indexedCodecNames.isNotEmpty()) {
                LabCodeBlock(indexedCodecNames.take(12).joinToString(", ") + if (indexedCodecNames.size > 12) " (+${indexedCodecNames.size - 12} more)" else "")
            }
        }

        LabSectionCard(
            title = "Block-Model Queueing & AppMediaCapabilities",
            subtitle = "MediaCodec LinearBlock/QueueRequest (API 30+) & ApplicationMediaCapabilities (API 31+)",
            icon = Icons.Default.Memory,
        ) {
            LabSwitchList(
                Triple("Include HDR10+ in AppMediaCapabilities", includeHdr10Plus) { v: Boolean -> includeHdr10Plus = v },
                Triple("Include Dolby Vision in AppMediaCapabilities", includeDolbyVision) { v: Boolean -> includeDolbyVision = v },
            )
            LabQuickActions(
                "Probe Block-Model" to {
                    scope.launch(Dispatchers.Default) {
                        blockModelReport = MediaFormatAndCodecHelper.probeBlockModelQueueing()
                    }; Unit
                },
                "Inspect AppMediaCaps" to {
                    appMediaCapsReport = MediaFormatAndCodecHelper.buildAndInspectAppMediaCapabilities(
                        includeHdr10Plus = includeHdr10Plus,
                        includeDolbyVision = includeDolbyVision,
                    )
                },
                style = LabActionStyle.TONAL,
            )
            blockModelReport?.let { r ->
                LabBooleanList(
                    "Block-Model API 30+" to r.isApiSupported,
                    "Copy-Free Compatible" to r.copyFreeCompatible,
                    "LinearBlock Obtained" to r.linearBlockObtained,
                    "LinearBlock Mappable" to r.linearBlockMappable,
                    "Block-Model Configured" to r.blockModelConfigured,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Probed Codec" to r.codecName,
                    "Block-Model Summary" to r.summary,
                    monospace = true,
                )
            }
            appMediaCapsReport?.let { c ->
                LabBooleanList(
                    "AppMediaCaps API 31+" to c.isApiSupported,
                    "HEVC Supported" to c.hevcSupported,
                    "HDR10 Supported" to c.hdr10Supported,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Supported Video MIMEs" to c.supportedVideoMimes.joinToString().ifEmpty { "None" },
                    "Supported HDR Types" to c.supportedHdrTypes.joinToString().ifEmpty { "None" },
                    "Unsupported Video MIMEs" to c.unsupportedVideoMimes.joinToString().ifEmpty { "None" },
                    monospace = true,
                )
                LabCodeBlock(title = "ApplicationMediaCapabilities.toString()", text = c.rawSummary)
            }
        }
    }
}
