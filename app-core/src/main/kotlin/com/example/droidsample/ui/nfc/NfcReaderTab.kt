package com.example.droidsample.ui.nfc

import android.nfc.NfcAdapter
import android.os.Build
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
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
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
    onToggleObserveMode: (Boolean) -> Unit = {},
    onApplyDiscoveryTech: (pollTech: Int, listenTech: Int) -> Unit = { _, _ -> },
    onResetDiscoveryTech: () -> Unit = {},
    supportedBroadcastActions: List<String> = emptyList(),
    modifier: Modifier = Modifier,
) {
    LabScrollPage(modifier = modifier) {
        HardwareStatusCard(
            status = hardwareStatus,
            onRefresh = onRefreshStatus,
            onOpenSettings = onOpenNfcSettings,
        )
        AdvancedNfcCapabilitiesCard(
            status = hardwareStatus,
            hasActivity = hasActivity,
            onToggleObserveMode = onToggleObserveMode,
            onApplyDiscoveryTech = onApplyDiscoveryTech,
            onResetDiscoveryTech = onResetDiscoveryTech,
            supportedBroadcastActions = supportedBroadcastActions,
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
    val techOptions = listOf("NFC-A", "NFC-B", "NFC-F", "NFC-V", "Barcode")
    val selectedTechs = buildSet {
        if (config.includeNfcA) add("NFC-A")
        if (config.includeNfcB) add("NFC-B")
        if (config.includeNfcF) add("NFC-F")
        if (config.includeNfcV) add("NFC-V")
        if (config.includeNfcBarcode) add("Barcode")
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
                        "NFC-V" -> config.copy(includeNfcV = !config.includeNfcV)
                        else -> config.copy(includeNfcBarcode = !config.includeNfcBarcode)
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
                add("Scanned At" to LabFormatters.formatTimestamp(scannedTag.scannedAtMs))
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

/**
 * Collapsible card displaying API 34/35+ NFC capabilities: Antenna Info, Reader Option,
 * Observe Mode, Tag Intent Preference, NFC-F Card Emulation, Discovery Technology overrides,
 * and supported [NfcAdapter] broadcast actions.
 */
@Composable
private fun AdvancedNfcCapabilitiesCard(
    status: NfcHardwareStatus,
    hasActivity: Boolean,
    onToggleObserveMode: (Boolean) -> Unit,
    onApplyDiscoveryTech: (pollTech: Int, listenTech: Int) -> Unit,
    onResetDiscoveryTech: () -> Unit,
    supportedBroadcastActions: List<String>,
) {
    LabCollapsibleSection(
        title = "Advanced NFC & Antenna (API 34–35+)",
        subtitle = if (status.antennaInfo != null) {
            "${status.antennaInfo.antennas.size} antenna(s) • ${status.antennaInfo.deviceWidthMm}x${status.antennaInfo.deviceHeightMm} mm"
        } else {
            "Observe Mode, Discovery Tech, NFC-F"
        },
        icon = Icons.Default.Security,
        initialExpanded = false,
        badge = {
            if (status.observeModeEnabled) {
                LabStatusBadge("Observe ON", LabTone.INFO)
            } else if (status.discoveryTechActive) {
                LabStatusBadge("Tech Override", LabTone.WARNING)
            }
        },
    ) {
        LabBooleanRow("Reader Option Supported (API 34+)", status.readerOptionSupported)
        LabBooleanRow("Reader Option Enabled", status.readerOptionEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
        LabBooleanRow("Observe Mode Supported (API 35+)", status.observeModeSupported)
        LabSwitchRow(
            title = "Observe Mode Enabled",
            checked = status.observeModeEnabled,
            onCheckedChange = onToggleObserveMode,
            subtitle = "Listen to polling loops without auto-responding",
            enabled = status.observeModeSupported && status.enabled,
        )
        LabBooleanRow("Tag Intent Pref Supported (API 35+)", status.tagIntentAppPreferenceSupported)
        LabBooleanRow("Tag Intent Allowed", status.tagIntentAllowed, trueLabel = "Allowed", falseLabel = "Blocked")
        LabBooleanRow("NFC-F Card Emulation", status.nfcFCardEmulationSupported)
        LabKeyValueList(
            "NFC-F System Code" to (status.nfcFSystemCode ?: "Not registered"),
            "NFC-F NFCID2" to (status.nfcFNfcid2 ?: "Not registered"),
            monospace = true,
        )

        status.antennaInfo?.let { antenna ->
            HorizontalDivider()
            Text(
                "NFC Antenna Geometry (API 34+)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LabKeyValueList(
                "Device Size" to "${antenna.deviceWidthMm} x ${antenna.deviceHeightMm} mm",
                "Foldable" to if (antenna.isFoldable) "Yes" else "No",
                "Antenna Count" to "${antenna.antennas.size}",
                monospace = true,
            )
            antenna.antennas.forEachIndexed { idx, point ->
                LabKeyValueList(
                    "Antenna #${idx + 1}" to "X=${point.locationX} mm, Y=${point.locationY} mm",
                    monospace = true,
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            HorizontalDivider()
            LabBooleanRow("Discovery Tech Override", status.discoveryTechActive, trueLabel = "Active", falseLabel = "Default")
            LabActionRow(
                listOf(
                    LabAction(
                        label = "Listen A+B+F Only",
                        onClick = {
                            onApplyDiscoveryTech(
                                NfcAdapter.FLAG_READER_DISABLE,
                                NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_A or
                                    NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_B or
                                    NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_F,
                            )
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = hasActivity && status.enabled,
                    ),
                    LabAction(
                        label = "Keep Poll / Disable Listen",
                        onClick = {
                            onApplyDiscoveryTech(
                                NfcAdapter.FLAG_READER_KEEP,
                                NfcAdapter.FLAG_LISTEN_DISABLE,
                            )
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = hasActivity && status.enabled,
                    ),
                    LabAction(
                        label = "Keep Listen",
                        onClick = {
                            onApplyDiscoveryTech(
                                NfcAdapter.FLAG_READER_KEEP,
                                NfcAdapter.FLAG_LISTEN_KEEP,
                            )
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = hasActivity && status.enabled,
                    ),
                    LabAction(
                        label = "Reset Tech",
                        onClick = onResetDiscoveryTech,
                        style = LabActionStyle.TEXT,
                        enabled = hasActivity && status.discoveryTechActive,
                    ),
                ),
            )
        }

        if (supportedBroadcastActions.isNotEmpty()) {
            LabCodeBlock(
                text = supportedBroadcastActions.joinToString("\n"),
                title = "NfcAdapter Intent Actions (${supportedBroadcastActions.size})",
            )
        }
    }
}
