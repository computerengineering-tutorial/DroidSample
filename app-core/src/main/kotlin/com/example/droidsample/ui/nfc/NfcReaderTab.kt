package com.example.droidsample.ui.nfc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.nfc.NfcHardwareStatus
import com.example.droidsample.nfc.NfcReaderModeConfig
import com.example.droidsample.nfc.ParsedNdefRecord
import com.example.droidsample.nfc.ScannedNfcTagInfo

/**
 * Tab displaying NFC hardware capabilities, interactive ReaderMode flag controls,
 * and a live tag technology + NDEF record inspector.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NfcReaderTab(
    hardwareStatus: NfcHardwareStatus,
    readerConfig: NfcReaderModeConfig,
    onConfigChange: (NfcReaderModeConfig) -> Unit,
    hasActivity: Boolean,
    onRefreshStatus: () -> Unit,
    onEnableReader: () -> Unit,
    onDisableReader: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    scannedTag: ScannedNfcTagInfo?,
    onClearTag: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HardwareStatusCard(
            status = hardwareStatus,
            onRefresh = onRefreshStatus,
            onOpenSettings = onOpenNfcSettings
        )

        ReaderModeControlsCard(
            status = hardwareStatus,
            config = readerConfig,
            hasActivity = hasActivity,
            onConfigChange = onConfigChange,
            onEnableReader = onEnableReader,
            onDisableReader = onDisableReader
        )

        TagInspectorCard(
            scannedTag = scannedTag,
            readerModeActive = hardwareStatus.readerModeActive,
            onClearTag = onClearTag
        )
    }
}

/**
 * Card displaying NFC hardware support, adapter enablement, and reader-mode state with quick actions.
 */
@Composable
private fun HardwareStatusCard(
    status: NfcHardwareStatus,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val containerColor = when {
        !status.supported -> MaterialTheme.colorScheme.errorContainer
        status.readerModeActive -> MaterialTheme.colorScheme.primaryContainer
        status.enabled -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when {
        !status.supported -> MaterialTheme.colorScheme.onErrorContainer
        status.readerModeActive -> MaterialTheme.colorScheme.onPrimaryContainer
        status.enabled -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            !status.supported -> Icons.Default.Error
                            status.enabled -> Icons.Default.CheckCircle
                            else -> Icons.Default.Warning
                        },
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when {
                                !status.supported -> "NFC Hardware Unavailable"
                                status.readerModeActive -> "ReaderMode Active"
                                status.enabled -> "NFC Ready"
                                else -> "NFC Disabled"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = contentColor
                        )
                        Text(
                            text = "HCE: ${if (status.hceSupported) "Supported" else "Not Supported"} • " +
                                "Secure NFC: ${
                                    when {
                                        !status.secureNfcSupported -> "N/A"
                                        status.secureNfcEnabled -> "Enabled"
                                        else -> "Disabled"
                                    }
                                }",
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.85f)
                        )
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh NFC Status",
                        tint = contentColor
                    )
                }
            }

            if (status.lastError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = status.lastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (status.supported && !status.enabled) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open NFC Settings")
                }
            }
        }
    }
}

/**
 * Card providing NFC reader-mode flag configuration and enable/disable controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderModeControlsCard(
    status: NfcHardwareStatus,
    config: NfcReaderModeConfig,
    hasActivity: Boolean,
    onConfigChange: (NfcReaderModeConfig) -> Unit,
    onEnableReader: () -> Unit,
    onDisableReader: () -> Unit
) {
    val canToggle = status.supported && status.enabled && hasActivity

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "ReaderMode Configuration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Technology Polling Flags",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = config.includeNfcA,
                    onClick = { onConfigChange(config.copy(includeNfcA = !config.includeNfcA)) },
                    label = { Text("NFC-A") }
                )
                FilterChip(
                    selected = config.includeNfcB,
                    onClick = { onConfigChange(config.copy(includeNfcB = !config.includeNfcB)) },
                    label = { Text("NFC-B") }
                )
                FilterChip(
                    selected = config.includeNfcF,
                    onClick = { onConfigChange(config.copy(includeNfcF = !config.includeNfcF)) },
                    label = { Text("NFC-F") }
                )
                FilterChip(
                    selected = config.includeNfcV,
                    onClick = { onConfigChange(config.copy(includeNfcV = !config.includeNfcV)) },
                    label = { Text("NFC-V") }
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Skip NDEF Check", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Avoid automatic NDEF read on tag discovery",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.skipNdefCheck,
                    onCheckedChange = { onConfigChange(config.copy(skipNdefCheck = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("No Platform Sounds", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Suppress system chime on tag discovery",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.noPlatformSounds,
                    onCheckedChange = { onConfigChange(config.copy(noPlatformSounds = it)) }
                )
            }

            Text(
                text = "Presence Check Delay",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val delayOptions = listOf(null to "Default", 250 to "250 ms", 500 to "500 ms", 1500 to "1500 ms")
                delayOptions.forEach { (delayMs, label) ->
                    FilterChip(
                        selected = config.presenceCheckDelayMs == delayMs,
                        onClick = { onConfigChange(config.copy(presenceCheckDelayMs = delayMs)) },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (status.readerModeActive) {
                    Button(
                        onClick = onDisableReader,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Disable ReaderMode")
                    }
                } else {
                    Button(
                        onClick = onEnableReader,
                        enabled = canToggle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Enable ReaderMode")
                    }
                }
            }
        }
    }
}

/**
 * Card inspecting the most recently [scannedTag] metadata and parsed NDEF records.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagInspectorCard(
    scannedTag: ScannedNfcTagInfo?,
    readerModeActive: Boolean,
    onClearTag: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tag Tech Inspector",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (scannedTag != null) {
                    IconButton(onClick = onClearTag) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear Tag")
                    }
                }
            }

            if (scannedTag == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Contactless,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (readerModeActive) {
                            "Hold an NFC tag against the back of the device to inspect its UID, technologies, and NDEF records."
                        } else {
                            "Enable ReaderMode above, then tap an NFC tag to inspect it."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                InspectorRow("UID", scannedTag.uidHex.ifBlank { "N/A" }, monospace = true)
                InspectorRow("Tag Type", scannedTag.tagType)
                InspectorRow("Writable", if (scannedTag.isWritable) "Yes" else "No")
                scannedTag.maxSizeBytes?.let { max ->
                    InspectorRow("Max NDEF Size", "$max bytes")
                }

                if (scannedTag.techList.isNotEmpty()) {
                    Text(
                        text = "Detected Technologies",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scannedTag.techList.forEach { tech ->
                            AssistChip(onClick = {}, label = { Text(tech) })
                        }
                    }
                }

                if (scannedTag.techDetails.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Technology Parameters",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    scannedTag.techDetails.forEach { (tech, detail) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = tech,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (scannedTag.ndefRecords.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "NDEF Records (${scannedTag.ndefRecords.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    scannedTag.ndefRecords.forEachIndexed { index, record ->
                        ParsedNdefRecordItem(index = index, record = record)
                    }
                }
            }
        }
    }
}

/**
 * Card displaying details for a single parsed NDEF [record] at [index].
 */
@Composable
internal fun ParsedNdefRecordItem(
    index: Int,
    record: ParsedNdefRecord
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "#${index + 1} • ${record.typeName} (TNF=${record.tnf})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            record.mimeType?.let { mime ->
                Text(
                    text = "MIME: $mime",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            record.uri?.let { uri ->
                Text(
                    text = "URI: $uri",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            record.payloadText?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (record.rawHex.isNotBlank()) {
                Text(
                    text = "HEX: ${record.rawHex}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Two-column inspector row displaying a [label] and [value], optionally in monospace font.
 */
@Composable
private fun InspectorRow(
    label: String,
    value: String,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
        )
    }
}
