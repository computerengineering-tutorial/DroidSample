package com.example.droidsample.ui.gnsspro

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.gnsspro.GnssStreamState
import com.example.droidsample.gnsspro.NmeaGgaData
import com.example.droidsample.gnsspro.NmeaGsaData
import com.example.droidsample.gnsspro.NmeaRmcData
import com.example.droidsample.gnsspro.NmeaSentenceType
import com.example.droidsample.gnsspro.NmeaStreamParser
import com.example.droidsample.gnsspro.ParsedNmeaSentence
import kotlinx.coroutines.flow.catch
import java.util.Locale

private const val MAX_NMEA_LOG_ENTRIES = 100

private val SAMPLE_GGA = "\$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47"
private val SAMPLE_RMC = "\$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A"
private val SAMPLE_GSA = "\$GPGSA,A,3,04,05,,09,12,,,24,,,,,2.5,1.3,2.1*39"

/**
 * Tab for streaming live NMEA sentences, filtering by type, and testing manual sentence checksums.
 */
@Composable
internal fun NmeaStreamTab(
    parser: NmeaStreamParser,
    hasFineLocationPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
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
            .catch {
                isStreaming = false
            }
            .collect { parsed ->
                sentences.add(0, parsed)
                if (sentences.size > MAX_NMEA_LOG_ENTRIES) {
                    sentences.removeAt(sentences.lastIndex)
                }
            }
    }

    val filteredSentences = remember(sentences.toList(), selectedFilter) {
        if (selectedFilter == null) sentences.toList()
        else sentences.filter { it.type == selectedFilter }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasFineLocationPermission) {
            item {
                LocationPermissionCard(
                    title = "Fine Location Permission Required",
                    description = "NMEA sentence streaming via LocationManager requires ACCESS_FINE_LOCATION.",
                    onRequestPermission = onRequestPermission
                )
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live NMEA Stream",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        GnssStreamStateBadge(state = streamState)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (!isStreaming && !hasFineLocationPermission) {
                                    onRequestPermission()
                                } else {
                                    isStreaming = !isStreaming
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isStreaming) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isStreaming) "Stop Stream" else "Start Stream")
                        }

                        IconButton(
                            onClick = { sentences.clear() },
                            enabled = sentences.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Clear NMEA log"
                            )
                        }
                    }

                    val activeSentence = (streamState as? GnssStreamState.Active)?.data
                    if (activeSentence != null) {
                        KeyValueRow(
                            label = "Latest Sentence ID",
                            value = "${activeSentence.sentenceId} (${activeSentence.type.name})"
                        )
                    }
                }
            }
        }

        item {
            ManualNmeaTesterCard(
                input = manualInput,
                onInputChange = { manualInput = it },
                checksumValid = manualChecksumValid,
                parsedSentence = manualParsed,
                onParseAndVerify = {
                    manualChecksumValid = parser.verifyChecksum(manualInput)
                    manualParsed = parser.parseSentence(manualInput)
                }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Received Sentences (${filteredSentences.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("All (${sentences.size})") }
                    )
                    NmeaSentenceType.entries.forEach { type ->
                        val count = sentences.count { it.type == type }
                        FilterChip(
                            selected = selectedFilter == type,
                            onClick = {
                                selectedFilter = if (selectedFilter == type) null else type
                            },
                            label = { Text("${type.name} ($count)") }
                        )
                    }
                }
            }
        }

        if (filteredSentences.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = if (isStreaming) {
                            "Waiting for NMEA 0183 sentences from GNSS hardware..."
                        } else {
                            "Press \"Start Stream\" to listen for live NMEA sentences or use the tester above."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(
                items = filteredSentences,
                key = { "${it.timestampMs}_${it.rawSentence.hashCode()}" }
            ) { sentence ->
                ParsedNmeaSentenceCard(sentence = sentence)
            }
        }
    }
}

/**
 * Card allowing users to input an NMEA sentence, validate its checksum, and inspect parsed fields.
 */
@Composable
private fun ManualNmeaTesterCard(
    input: String,
    onInputChange: (String) -> Unit,
    checksumValid: Boolean?,
    parsedSentence: ParsedNmeaSentence?,
    onParseAndVerify: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "NMEA Sentence & Checksum Tester",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(onClick = { onInputChange(SAMPLE_GGA) }, label = { Text("Sample GGA") })
                AssistChip(onClick = { onInputChange(SAMPLE_RMC) }, label = { Text("Sample RMC") })
                AssistChip(onClick = { onInputChange(SAMPLE_GSA) }, label = { Text("Sample GSA") })
            }

            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                label = { Text("Raw NMEA 0183 Sentence") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onParseAndVerify) {
                    Text("Verify & Parse")
                }

                checksumValid?.let { valid ->
                    ChecksumBadge(isValid = valid)
                }
            }

            parsedSentence?.let { parsed ->
                ParsedPayloadDetails(sentence = parsed)
            }
        }
    }
}

/**
 * Card displaying a parsed NMEA [sentence], its checksum validity, and sentence-specific fields.
 */
@Composable
private fun ParsedNmeaSentenceCard(sentence: ParsedNmeaSentence) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${sentence.sentenceId.ifEmpty { "UNKNOWN" }} · ${sentence.type.name}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                ChecksumBadge(isValid = sentence.isChecksumValid)
            }

            Text(
                text = sentence.rawSentence,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ParsedPayloadDetails(sentence = sentence)
        }
    }
}

/**
 * Dispatches rendering of parsed GGA, RMC, or GSA payload fields present in [sentence].
 */
@Composable
private fun ParsedPayloadDetails(sentence: ParsedNmeaSentence) {
    sentence.gga?.let { gga -> GgaDetails(gga) }
    sentence.rmc?.let { rmc -> RmcDetails(rmc) }
    sentence.gsa?.let { gsa -> GsaDetails(gsa) }
}

/**
 * Renders parsed NMEA GGA fix data such as UTC time, coordinates, fix quality, and altitude.
 */
@Composable
private fun GgaDetails(gga: NmeaGgaData) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        KeyValueRow("UTC Time", gga.utcTime ?: "--")
        KeyValueRow(
            "Coordinates",
            formatLatLon(gga.latitudeDeg, gga.longitudeDeg)
        )
        KeyValueRow("Fix Quality / Satellites", "${gga.fixQuality} / ${gga.satelliteCount ?: "--"}")
        KeyValueRow(
            "HDOP / Altitude",
            "${gga.hdop?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} / " +
                "${gga.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "--"}"
        )
        gga.geoidSeparationMeters?.let { geoid ->
            KeyValueRow("Geoid Separation", String.format(Locale.US, "%.1f m", geoid))
        }
    }
}

/**
 * Renders parsed NMEA RMC minimum specific GNSS data including status, speed, and bearing.
 */
@Composable
private fun RmcDetails(rmc: NmeaRmcData) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        KeyValueRow("Status / UTC", "${if (rmc.isActive) "Active (A)" else "Void (V)"} / ${rmc.utcTime ?: "--"}")
        KeyValueRow("Coordinates", formatLatLon(rmc.latitudeDeg, rmc.longitudeDeg))
        KeyValueRow(
            "Speed",
            rmc.speedMetersPerSecond?.let { mps ->
                String.format(Locale.US, "%.2f m/s (%.1f kn)", mps, rmc.speedKnots ?: 0.0)
            } ?: "--"
        )
        KeyValueRow(
            "Bearing / Date",
            "${rmc.bearingDegrees?.let { String.format(Locale.US, "%.1f°", it) } ?: "--"} / ${rmc.date ?: "--"}"
        )
    }
}

/**
 * Renders parsed NMEA GSA DOP and active satellite PRN details.
 */
@Composable
private fun GsaDetails(gsa: NmeaGsaData) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        KeyValueRow("Mode / Fix Type", "${gsa.mode ?: "--"} / ${gsa.fixType ?: "--"}")
        KeyValueRow(
            "Active PRNs (${gsa.activePrns.size})",
            if (gsa.activePrns.isEmpty()) "--" else gsa.activePrns.joinToString(", ")
        )
        KeyValueRow(
            "PDOP / HDOP / VDOP",
            listOf(gsa.pdop, gsa.hdop, gsa.vdop).joinToString(" / ") { value ->
                value?.let { String.format(Locale.US, "%.2f", it) } ?: "--"
            }
        )
    }
}

/**
 * Badge indicating whether an NMEA sentence checksum [isValid].
 */
@Composable
private fun ChecksumBadge(isValid: Boolean) {
    val container = if (isValid) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val content = if (isValid) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isValid) Icons.Default.CheckCircle else Icons.Default.Error,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (isValid) "Checksum OK" else "Checksum Invalid",
                style = MaterialTheme.typography.labelSmall,
                color = content
            )
        }
    }
}

/**
 * Formats [lat] and [lon] coordinates to six decimal places, or `"--"` if either is `null`.
 */
private fun formatLatLon(lat: Double?, lon: Double?): String {
    if (lat == null || lon == null) return "--"
    return String.format(Locale.US, "%.6f, %.6f", lat, lon)
}
