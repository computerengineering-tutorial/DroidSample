package com.example.droidsample.ui.gnsspro

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.gnsspro.GnssStreamState
import com.example.droidsample.gnsspro.NmeaSentenceType
import com.example.droidsample.gnsspro.NmeaStreamParser
import com.example.droidsample.gnsspro.ParsedNmeaSentence
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabCommandCard
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.catch
import java.util.Locale

private const val MAX_NMEA_LOG_ENTRIES = 100
private const val SAMPLE_GGA = "\$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47"
private const val SAMPLE_RMC = "\$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A"
private const val SAMPLE_GSA = "\$GPGSA,A,3,04,05,,09,12,,,24,,,,,2.5,1.3,2.1*39"

/**
 * Tab for streaming live NMEA sentences, filtering by type, and testing manual sentence checksums.
 */
@Composable
internal fun NmeaStreamTab(
    parser: NmeaStreamParser,
    hasFineLocationPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val streamState by parser.streamState.collectAsStateWithLifecycle()
    var isStreaming by rememberSaveable { mutableStateOf(false) }
    var selectedFilter by rememberSaveable { mutableStateOf<NmeaSentenceType?>(null) }
    val sentences = remember { mutableStateListOf<ParsedNmeaSentence>() }

    var manualInput by rememberSaveable { mutableStateOf(SAMPLE_GGA) }
    var manualChecksumValid by remember { mutableStateOf<Boolean?>(null) }
    var manualParsed by remember { mutableStateOf<ParsedNmeaSentence?>(null) }

    LaunchedEffect(isStreaming, hasFineLocationPermission) {
        if (!isStreaming) return@LaunchedEffect
        if (!hasFineLocationPermission) {
            isStreaming = false
            return@LaunchedEffect
        }
        parser.observeNmeaSentences()
            .catch { isStreaming = false }
            .collect { parsed ->
                sentences.add(0, parsed)
                if (sentences.size > MAX_NMEA_LOG_ENTRIES) sentences.removeAt(sentences.lastIndex)
            }
    }

    val filteredSentences = remember(sentences.toList(), selectedFilter) {
        if (selectedFilter == null) sentences.toList() else sentences.filter { it.type == selectedFilter }
    }
    val activeSentence = (streamState as? GnssStreamState.Active)?.data

    LabTabPage(modifier = modifier) {
        if (!hasFineLocationPermission) {
            item {
                LabBanner(
                    title = "Fine Location Permission Required",
                    message = "NMEA sentence streaming via LocationManager requires ACCESS_FINE_LOCATION.",
                    tone = LabTone.WARNING,
                    actionLabel = "Grant",
                    onAction = onRequestPermission,
                )
            }
        }

        item {
            LabMetricCard(
                title = "Live NMEA Stream",
                icon = Icons.Default.Sensors,
                badge = { GnssStreamStateBadge(state = streamState) },
                metrics = listOf(
                    LabMetric("Status", if (isStreaming) "Streaming" else "Stopped", Icons.Default.Sensors, if (isStreaming) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Total", "${sentences.size}", Icons.Default.GraphicEq, LabTone.INFO),
                    LabMetric("Filtered", "${filteredSentences.size}", Icons.Default.Terminal, LabTone.PRIMARY),
                    LabMetric("Latest ID", activeSentence?.sentenceId?.ifEmpty { "--" } ?: "--", Icons.Default.GraphicEq, LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(title = "Stream Controls", icon = Icons.Default.PlayArrow) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isStreaming) "Stop Stream" else "Start Stream",
                            onClick = { if (!isStreaming && !hasFineLocationPermission) onRequestPermission() else isStreaming = !isStreaming },
                            icon = if (isStreaming) Icons.Default.Stop else Icons.Default.PlayArrow,
                            style = if (isStreaming) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                        ),
                        LabAction("Clear Log", { sentences.clear() }, Icons.Default.DeleteOutline, LabActionStyle.OUTLINED, enabled = sentences.isNotEmpty()),
                    ),
                )
                activeSentence?.let { LabKeyValueRow("Latest Sentence ID", "${it.sentenceId} (${it.type.name})", monospace = true) }
            }
        }

        item {
            LabCommandCard(
                title = "NMEA Sentence & Checksum Tester",
                value = manualInput,
                onValueChange = { manualInput = it },
                fieldLabel = "Raw NMEA 0183 Sentence",
                buttonLabel = "Verify & Parse",
                onExecute = {
                    manualChecksumValid = parser.verifyChecksum(manualInput)
                    manualParsed = parser.parseSentence(rawSentence = manualInput)
                },
                monospace = true,
                icon = Icons.Default.Terminal,
                extraContent = {
                    LabQuickActions("Sample GGA" to { manualInput = SAMPLE_GGA }, "Sample RMC" to { manualInput = SAMPLE_RMC }, "Sample GSA" to { manualInput = SAMPLE_GSA }, style = LabActionStyle.OUTLINED)
                    manualChecksumValid?.let { valid -> LabStatusBadge(if (valid) "Checksum OK" else "Checksum Invalid", if (valid) LabTone.SUCCESS else LabTone.ERROR) }
                    manualParsed?.let { ParsedPayloadDetails(sentence = it) }
                },
            )
        }

        item {
            LabCollapsibleSection("Raw NMEA Terminal Log (${filteredSentences.size})", icon = Icons.Default.Terminal) {
                LabLogConsole("NMEA 0183 Stream", filteredSentences.map { it.rawSentence }, onClear = { sentences.clear() }, emptyMessage = "No NMEA sentences captured yet.")
            }
        }

        item {
            LabSectionCard(title = "Received Sentences (${filteredSentences.size})", icon = Icons.Default.GraphicEq) {
                LabChipSelector(
                    options = listOf<NmeaSentenceType?>(null) + NmeaSentenceType.entries,
                    selected = selectedFilter,
                    onSelect = { selectedFilter = if (selectedFilter == it && it != null) null else it },
                    labelProvider = { t -> if (t == null) "All (${sentences.size})" else "${t.name} (${sentences.count { it.type == t }})" },
                    scrollable = true,
                )
            }
        }

        if (filteredSentences.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Sensors,
                    title = "No Sentences Yet",
                    subtitle = if (isStreaming) "Waiting for NMEA 0183 sentences from GNSS hardware..." else "Press \"Start Stream\" to listen for live NMEA sentences or use the tester above.",
                )
            }
        } else {
            items(items = filteredSentences, key = { "${it.timestampMs}_${it.rawSentence.hashCode()}" }) { sentence ->
                LabSectionCard(
                    title = "${sentence.sentenceId.ifEmpty { "UNKNOWN" }} · ${sentence.type.name}",
                    badge = { LabStatusBadge(if (sentence.isChecksumValid) "Checksum OK" else "Checksum Invalid", if (sentence.isChecksumValid) LabTone.SUCCESS else LabTone.ERROR) },
                ) {
                    LabCodeBlock(text = sentence.rawSentence, copyable = true, maxHeight = 80.dp)
                    ParsedPayloadDetails(sentence = sentence)
                }
            }
        }
    }
}

/**
 * Renders parsed GGA, RMC, or GSA payload fields present in [sentence].
 */
@Composable
private fun ParsedPayloadDetails(sentence: ParsedNmeaSentence) {
    sentence.gga?.let { gga ->
        val rows = buildList {
            add("UTC Time" to (gga.utcTime ?: "--"))
            add("Coordinates" to formatLatLon(gga.latitudeDeg, gga.longitudeDeg))
            add("Fix Quality / Satellites" to "${gga.fixQuality} / ${gga.satelliteCount ?: "--"}")
            add("HDOP / Altitude" to "${gga.hdop?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} / ${gga.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "--"}")
            gga.geoidSeparationMeters?.let { add("Geoid Separation" to String.format(Locale.US, "%.1f m", it)) }
        }
        LabKeyValueList(items = rows, monospace = true)
    }
    sentence.rmc?.let { rmc ->
        LabKeyValueList(
            "Status / UTC" to "${if (rmc.isActive) "Active (A)" else "Void (V)"} / ${rmc.utcTime ?: "--"}",
            "Coordinates" to formatLatLon(rmc.latitudeDeg, rmc.longitudeDeg),
            "Speed" to (rmc.speedMetersPerSecond?.let { String.format(Locale.US, "%.2f m/s (%.1f kn)", it, rmc.speedKnots ?: 0.0) } ?: "--"),
            "Bearing / Date" to "${rmc.bearingDegrees?.let { String.format(Locale.US, "%.1f°", it) } ?: "--"} / ${rmc.date ?: "--"}",
            monospace = true,
        )
    }
    sentence.gsa?.let { gsa ->
        LabKeyValueList(
            "Mode / Fix Type" to "${gsa.mode ?: "--"} / ${gsa.fixType ?: "--"}",
            "Active PRNs (${gsa.activePrns.size})" to if (gsa.activePrns.isEmpty()) "--" else gsa.activePrns.joinToString(", "),
            "PDOP / HDOP / VDOP" to listOf(gsa.pdop, gsa.hdop, gsa.vdop).joinToString(" / ") { v -> v?.let { String.format(Locale.US, "%.2f", it) } ?: "--" },
            monospace = true,
        )
    }
}

/**
 * Formats [lat] and [lon] coordinates to six decimal places, or `"--"` if either is `null`.
 */
private fun formatLatLon(lat: Double?, lon: Double?): String =
    if (lat == null || lon == null) "--" else String.format(Locale.US, "%.6f, %.6f", lat, lon)
