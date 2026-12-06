package com.example.droidsample.ui.nfc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.nfc.NfcHardwareStatus
import com.example.droidsample.nfc.NfcReaderModeConfig
import com.example.droidsample.nfc.ParsedNdefRecord
import com.example.droidsample.nfc.ScannedNfcTagInfo
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabMultiChipSelector
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone

/**
 * Tab displaying NFC hardware capabilities, interactive ReaderMode flag controls,
 * and a live tag technology + NDEF record inspector.
 */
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
    modifier: Modifier = Modifier,
) {
    LabScrollPage(modifier = modifier) {
        HardwareStatusCard(
            status = hardwareStatus,
            onRefresh = onRefreshStatus,
            onOpenSettings = onOpenNfcSettings,
        )
        ReaderModeControlsCard(
            status = hardwareStatus,
            config = readerConfig,
            hasActivity = hasActivity,
            onConfigChange = onConfigChange,
            onEnableReader = onEnableReader,
            onDisableReader = onDisableReader,
        )
        TagInspectorCard(
            scannedTag = scannedTag,
            readerModeActive = hardwareStatus.readerModeActive,
            onClearTag = onClearTag,
        )
    }
}

/**
 * KPI summary card displaying NFC hardware support, adapter state, HCE, Secure NFC, and quick actions.
 */
@Composable
private fun HardwareStatusCard(
    status: NfcHardwareStatus,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val stateLabel = when {
        !status.supported -> "Unavailable"
        status.readerModeActive -> "ReaderMode"
        status.enabled -> "Ready"
        else -> "Disabled"
    }
    val stateTone = when {
        !status.supported -> LabTone.ERROR
        status.readerModeActive -> LabTone.PRIMARY
        status.enabled -> LabTone.SUCCESS
        else -> LabTone.WARNING
    }
    val secureText = when {
        !status.secureNfcSupported -> "N/A"
        status.secureNfcEnabled -> "Enabled"
        else -> "Disabled"
    }

    LabMetricCard(
        title = "NFC Hardware Status",
        metrics = listOf(
            LabMetric(
                "Adapter",
                stateLabel,
                if (!status.supported) Icons.Default.Error else if (status.enabled) Icons.Default.CheckCircle else Icons.Default.Warning,
                stateTone,
            ),
            LabMetric("HCE", if (status.hceSupported) "Supported" else "No", Icons.Default.Contactless, if (status.hceSupported) LabTone.INFO else LabTone.NEUTRAL),
            LabMetric("Secure NFC", secureText, Icons.Default.Security, if (status.secureNfcEnabled) LabTone.SUCCESS else LabTone.NEUTRAL),
        ),
        columns = 3,
        badge = { LabStatusBadge(stateLabel, stateTone) },
        headerAction = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh NFC Status")
            }
        },
    )

    status.lastError?.let { LabBanner(it, tone = LabTone.ERROR) }

    if (status.supported && !status.enabled) {
        LabActionRow(listOf(LabAction("Open NFC Settings", onOpenSettings, Icons.Default.Settings, LabActionStyle.OUTLINED)))
    }
}

/**
 * Card providing NFC reader-mode flag configuration and enable/disable controls.
 */
@Composable
private fun ReaderModeControlsCard(
    status: NfcHardwareStatus,
    config: NfcReaderModeConfig,
    hasActivity: Boolean,
    onConfigChange: (NfcReaderModeConfig) -> Unit,
    onEnableReader: () -> Unit,
    onDisableReader: () -> Unit,
) {
    val canToggle = status.supported && status.enabled && hasActivity
    val techOptions = listOf("NFC-A", "NFC-B", "NFC-F", "NFC-V")
    val selectedTechs = buildSet {
        if (config.includeNfcA) add("NFC-A")
        if (config.includeNfcB) add("NFC-B")
        if (config.includeNfcF) add("NFC-F")
        if (config.includeNfcV) add("NFC-V")
    }

    LabSectionCard(
        title = "ReaderMode Configuration",
        icon = Icons.Default.Tune,
        badge = { LabStatusBadge(if (status.readerModeActive) "Active" else "Idle", if (status.readerModeActive) LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        Text("Technology Polling Flags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LabMultiChipSelector(
            options = techOptions,
            selected = selectedTechs,
            onToggle = { flag ->
                onConfigChange(
                    when (flag) {
                        "NFC-A" -> config.copy(includeNfcA = !config.includeNfcA)
                        "NFC-B" -> config.copy(includeNfcB = !config.includeNfcB)
                        "NFC-F" -> config.copy(includeNfcF = !config.includeNfcF)
                        else -> config.copy(includeNfcV = !config.includeNfcV)
                    },
                )
            },
            labelProvider = { it },
        )

        HorizontalDivider()
        LabSwitchRow("Skip NDEF Check", config.skipNdefCheck, { onConfigChange(config.copy(skipNdefCheck = it)) }, subtitle = "Avoid automatic NDEF read on tag discovery")
        LabSwitchRow("No Platform Sounds", config.noPlatformSounds, { onConfigChange(config.copy(noPlatformSounds = it)) }, subtitle = "Suppress system chime on tag discovery")

        Text("Presence Check Delay", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LabChipSelector(
            options = listOf(null, 250, 500, 1500),
            selected = config.presenceCheckDelayMs,
            onSelect = { onConfigChange(config.copy(presenceCheckDelayMs = it)) },
            labelProvider = { it?.let { "$it ms" } ?: "Default" },
        )

        LabActionRow(
            listOf(
                if (status.readerModeActive) {
                    LabAction("Disable ReaderMode", onDisableReader, Icons.Default.Stop, LabActionStyle.DESTRUCTIVE)
                } else {
                    LabAction("Enable ReaderMode", onEnableReader, Icons.Default.PlayArrow, LabActionStyle.FILLED, canToggle)
                },
            ),
        )
    }
}

/**
 * Card inspecting the most recently [scannedTag] metadata, tech parameters, and parsed NDEF records.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagInspectorCard(
    scannedTag: ScannedNfcTagInfo?,
    readerModeActive: Boolean,
    onClearTag: () -> Unit,
) {
    LabSectionCard(
        title = "Tag Tech Inspector",
        icon = Icons.Default.Contactless,
        headerAction = if (scannedTag != null) {
            { IconButton(onClick = onClearTag) { Icon(Icons.Default.Clear, contentDescription = "Clear Tag") } }
        } else null,
    ) {
        if (scannedTag == null) {
            LabEmptyState(
                icon = Icons.Default.Contactless,
                title = if (readerModeActive) "Waiting for NFC Tag" else "ReaderMode Inactive",
                subtitle = if (readerModeActive) {
                    "Hold an NFC tag against the back of the device to inspect its UID, technologies, and NDEF records."
                } else {
                    "Enable ReaderMode above, then tap an NFC tag to inspect it."
                },
            )
        } else {
            val summaryRows = buildList {
                add("UID" to scannedTag.uidHex.ifBlank { "N/A" })
                add("Tag Type" to scannedTag.tagType)
                add("Writable" to if (scannedTag.isWritable) "Yes" else "No")
                scannedTag.maxSizeBytes?.let { add("Max NDEF Size" to "$it bytes") }
            }
            LabKeyValueList(items = summaryRows, monospace = true, copyable = true)

            if (scannedTag.techList.isNotEmpty()) {
                Text("Detected Technologies", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    scannedTag.techList.forEach { LabStatusBadge(it, tone = LabTone.INFO) }
                }
            }

            if (scannedTag.techDetails.isNotEmpty()) {
                LabCollapsibleSection(
                    title = "Technology Parameters (${scannedTag.techDetails.size})",
                    initialExpanded = true,
                ) {
                    scannedTag.techDetails.forEach { (tech, detail) ->
                        LabCodeBlock(text = detail, title = tech)
                    }
                }
            }

            if (scannedTag.ndefRecords.isNotEmpty()) {
                HorizontalDivider()
                Text("NDEF Records (${scannedTag.ndefRecords.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                scannedTag.ndefRecords.forEachIndexed { index, record ->
                    ParsedNdefRecordItem(index = index, record = record)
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
    record: ParsedNdefRecord,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("#${index + 1} • ${record.typeName} (TNF=${record.tnf})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            record.mimeType?.let { Text("MIME: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            record.uri?.let { Text("URI: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            record.payloadText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (record.rawHex.isNotBlank()) {
                Text("HEX: ${record.rawHex}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
