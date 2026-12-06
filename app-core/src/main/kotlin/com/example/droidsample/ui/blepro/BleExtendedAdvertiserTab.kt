package com.example.droidsample.ui.blepro

import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BroadcastOnHome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.blepro.BleAdvertiseMode
import com.example.droidsample.blepro.BleAdvertisingCapabilities
import com.example.droidsample.blepro.BleAdvertisingConfig
import com.example.droidsample.blepro.BleAdvertisingState
import com.example.droidsample.blepro.BleExtendedAdvertiser
import com.example.droidsample.blepro.BlePhy
import com.example.droidsample.blepro.BleProUuids
import com.example.droidsample.blepro.BleTxPowerLevel
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/**
 * Interactive BLE 5.0 Extended & Legacy Advertiser tab wired to [BleExtendedAdvertiser].
 */
@Composable
fun BleExtendedAdvertiserTab(
    advertiser: BleExtendedAdvertiser,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val advertisingState by advertiser.advertisingState.collectAsStateWithLifecycle()
    val capabilities by advertiser.capabilities.collectAsStateWithLifecycle()
    val logs by advertiser.logs.collectAsStateWithLifecycle()
    val lastAdvertiseDataSummary by advertiser.lastAdvertiseDataSummary.collectAsStateWithLifecycle()
    val lastParametersSummary by advertiser.lastParametersSummary.collectAsStateWithLifecycle()

    var useExtendedAdvertising by rememberSaveable {
        mutableStateOf(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && capabilities.isExtendedAdvertisingSupported)
    }
    var isLegacyMode by rememberSaveable { mutableStateOf(false) }
    var isAnonymous by rememberSaveable { mutableStateOf(false) }
    var isDiscoverable by rememberSaveable { mutableStateOf(true) }
    var isConnectable by rememberSaveable { mutableStateOf(true) }
    var includeDeviceName by rememberSaveable { mutableStateOf(true) }
    var includeTxPowerLevel by rememberSaveable { mutableStateOf(true) }
    var serviceUuidText by rememberSaveable { mutableStateOf(BleProUuids.TELEMETRY_SERVICE_UUID.toString()) }
    var serviceDataText by rememberSaveable { mutableStateOf("DS-PRO") }
    var manufacturerIdText by rememberSaveable { mutableStateOf("FFFF") }
    var manufacturerDataText by rememberSaveable { mutableStateOf("") }
    var payloadIsHex by rememberSaveable { mutableStateOf(false) }

    var advertiseMode by rememberSaveable { mutableStateOf(BleAdvertiseMode.BALANCED) }
    var txPowerLevel by rememberSaveable { mutableStateOf(BleTxPowerLevel.MEDIUM) }
    var primaryPhy by rememberSaveable { mutableStateOf(BlePhy.LE_1M) }
    var secondaryPhy by rememberSaveable { mutableStateOf(BlePhy.LE_2M) }
    var intervalSlider by rememberSaveable { mutableFloatStateOf(400f) }
    var periodicEnabled by rememberSaveable { mutableStateOf(false) }
    var periodicIntervalSlider by rememberSaveable { mutableFloatStateOf(160f) }
    var timeoutSecondsSlider by rememberSaveable { mutableFloatStateOf(0f) }
    var solicitationUuidText by rememberSaveable { mutableStateOf("") }
    var includeTransportDiscovery by rememberSaveable { mutableStateOf(false) }
    var transportDataHex by rememberSaveable { mutableStateOf("0102") }

    fun buildConfig(): Result<BleAdvertisingConfig> {
        val mfgId = manufacturerIdText.trim().removePrefix("0x").removePrefix("0X").ifEmpty { "FFFF" }
            .toIntOrNull(16)
            ?: return Result.failure(IllegalArgumentException("Manufacturer ID must be valid hex (e.g. FFFF)"))
        val svcData = parsePayloadInput(serviceDataText, payloadIsHex).getOrElse { return Result.failure(it) }
        val mfgData = parsePayloadInput(manufacturerDataText, payloadIsHex).getOrElse { return Result.failure(it) }
        return Result.success(
            BleAdvertisingConfig(
                includeDeviceName = includeDeviceName,
                includeTxPowerLevel = includeTxPowerLevel,
                manufacturerId = mfgId,
                manufacturerData = mfgData,
                serviceUuid = serviceUuidText.trim().ifEmpty { null },
                serviceData = svcData,
                advertiseMode = advertiseMode,
                txPowerLevel = txPowerLevel,
                isConnectable = isConnectable,
                timeoutMillis = timeoutSecondsSlider.roundToInt() * 1000,
                useExtendedAdvertising = useExtendedAdvertising,
                isLegacyMode = isLegacyMode,
                primaryPhy = primaryPhy,
                secondaryPhy = secondaryPhy,
                interval = intervalSlider.roundToInt(),
                periodicAdvertisingEnabled = periodicEnabled,
                periodicInterval = periodicIntervalSlider.roundToInt(),
                serviceSolicitationUuid = solicitationUuidText.trim().ifEmpty { null },
                includeTransportDiscoveryData = includeTransportDiscovery,
                transportDataHex = transportDataHex,
                isAnonymous = isAnonymous,
                isDiscoverable = isDiscoverable,
            ),
        )
    }

    fun runWithConfig(action: (BleAdvertisingConfig) -> Unit) {
        buildConfig().onSuccess(action).onFailure { onFeedback(it.message ?: "Invalid configuration") }
    }

    val isActive = advertisingState is BleAdvertisingState.Active
    val isExtendedActive = (advertisingState as? BleAdvertisingState.Active)?.isExtended == true
    val (statusLabel, statusTone) = advertiserStateStatus(advertisingState)

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "BLE 5.0 Advertiser",
                icon = Icons.Filled.SettingsInputAntenna,
                badge = { LabStatusBadge(statusLabel, statusTone) },
                metrics = listOf(
                    LabMetric("Max Payload", "${capabilities.maxAdvertisingDataLength}B", tone = LabTone.INFO),
                    LabMetric(
                        "Extended Adv",
                        if (capabilities.isExtendedAdvertisingSupported) "Supported" else "Legacy Only",
                        tone = if (capabilities.isExtendedAdvertisingSupported) LabTone.SUCCESS else LabTone.WARNING,
                    ),
                ),
            )
        }

        item {
            LabSectionCard(title = "Advertiser Controls") {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isActive) "Restart" else "Start",
                            icon = Icons.Filled.BroadcastOnHome,
                            enabled = advertisingState !is BleAdvertisingState.Starting,
                            onClick = {
                                runWithConfig { cfg ->
                                    advertiser.startAdvertising(cfg)
                                        .onSuccess { onFeedback("Starting BLE advertising...") }
                                        .onFailure { onFeedback(it.message ?: "Failed to start advertising") }
                                }
                            },
                        ),
                        LabAction(
                            label = "Stop",
                            icon = Icons.Filled.Stop,
                            style = LabActionStyle.OUTLINED,
                            enabled = isActive || advertisingState is BleAdvertisingState.Starting,
                            onClick = {
                                advertiser.stopAdvertising()
                                    .onSuccess { onFeedback("Advertising stopped") }
                                    .onFailure { onFeedback(it.message ?: "Failed to stop advertising") }
                            },
                        ),
                    ),
                )
                OutlinedButton(
                    onClick = {
                        runWithConfig { cfg ->
                            advertiser.inspectAdvertiseData(cfg)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) advertiser.buildAdvertisingSetParameters(cfg)
                            onFeedback("Inspected AdvertiseData & AdvertisingSetParameters")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Inspect AdvertiseData & TransportBlock") }

                lastAdvertiseDataSummary?.let { LabCodeBlock(it, title = "AdvertiseData") }
                lastParametersSummary?.let { LabCodeBlock(it, title = "AdvertisingSetParameters") }
                if (advertisingState is BleAdvertisingState.Error) {
                    (advertisingState as BleAdvertisingState.Error).errorCode?.let { code ->
                        LabBanner("BluetoothStatusCodes: ${advertiser.decodeBluetoothStatusCode(code)}", tone = LabTone.ERROR)
                    }
                }
                if (isExtendedActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    LabQuickActions(
                        "Update Payload" to {
                            runWithConfig { cfg ->
                                advertiser.updateAdvertisingData(cfg)
                                    .onSuccess { onFeedback("Updated extended advertising payload") }
                                    .onFailure { onFeedback(it.message ?: "Failed to update payload") }
                            }
                        },
                        "Update Scan Rsp" to {
                            runWithConfig { cfg ->
                                advertiser.updateScanResponseData(cfg)
                                    .onSuccess { onFeedback("Updated extended scan response data") }
                                    .onFailure { onFeedback(it.message ?: "Failed to update scan response") }
                            }
                        },
                        "Update Params" to {
                            runWithConfig { cfg ->
                                advertiser.updateAdvertisingParameters(cfg)
                                    .onSuccess { onFeedback("Updated AdvertisingSet parameters") }
                                    .onFailure { onFeedback(it.message ?: "Failed to update parameters") }
                            }
                        },
                        "Update Periodic" to {
                            runWithConfig { cfg ->
                                advertiser.updatePeriodicAdvertisingParameters(cfg)
                                    .onSuccess { onFeedback("Updated periodic advertising parameters") }
                                    .onFailure { onFeedback(it.message ?: "Failed to update periodic parameters") }
                            }
                        },
                        "Pause Set" to {
                            advertiser.setAdvertisingEnabled(false)
                                .onSuccess { onFeedback("AdvertisingSet enableAdvertising(false)") }
                                .onFailure { onFeedback(it.message ?: "enableAdvertising failed") }
                        },
                        "Resume Set" to {
                            advertiser.setAdvertisingEnabled(true)
                                .onSuccess { onFeedback("AdvertisingSet enableAdvertising(true)") }
                                .onFailure { onFeedback(it.message ?: "enableAdvertising failed") }
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                }
            }
        }

        item {
            CapabilitiesSection(
                capabilities = capabilities,
                onRefresh = {
                    val refreshed = advertiser.refreshCapabilities()
                    onFeedback(
                        "Capabilities refreshed (Extended=${refreshed.isExtendedAdvertisingSupported}, " +
                            "MaxBytes=${refreshed.maxAdvertisingDataLength})",
                    )
                },
            )
        }

        item {
            LabSectionCard(title = "Advertising Parameters") {
                LabSwitchRow(
                    title = "Use BLE 5.0 Extended Advertiser",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        "Uses AdvertisingSetParameters (API 26+)"
                    } else {
                        "Requires Android 8.0 (API 26+)"
                    },
                    checked = useExtendedAdvertising,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
                    onCheckedChange = { useExtendedAdvertising = it },
                )
                if (useExtendedAdvertising && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    LabSwitchRow(
                        title = "Legacy Mode (PDU Compatibility)",
                        subtitle = "Restricts AdvertisingSet to legacy 31-byte PDUs",
                        checked = isLegacyMode,
                        onCheckedChange = { isLegacyMode = it; if (it) periodicEnabled = false },
                    )
                    LabSwitchRow("Anonymous (Omit Address)", isAnonymous, { isAnonymous = it })
                    LabSwitchRow(
                        title = "Discoverable (API 34+)",
                        checked = isDiscoverable,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                        onCheckedChange = { isDiscoverable = it },
                    )
                }
                LabSwitchRow("Connectable", isConnectable, { isConnectable = it; if (it) periodicEnabled = false })
                LabSwitchRow("Include Device Name", includeDeviceName, { includeDeviceName = it })
                LabSwitchRow("Include TX Power Level", includeTxPowerLevel, { includeTxPowerLevel = it })

                if (!useExtendedAdvertising) {
                    Text("Legacy Advertise Mode", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(BleAdvertiseMode.entries, advertiseMode, { advertiseMode = it }, { it.name })
                }
                Text("TX Power Level", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(BleTxPowerLevel.entries, txPowerLevel, { txPowerLevel = it }, { it.name })

                if (useExtendedAdvertising && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Text("Primary Advertising PHY", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(listOf(BlePhy.LE_1M, BlePhy.LE_CODED), primaryPhy, { primaryPhy = it }, { it.label })
                    Text("Secondary Advertising PHY", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(BlePhy.entries, secondaryPhy, { secondaryPhy = it }, { it.label })

                    LabLabeledSlider(
                        label = "Extended Interval (0.625ms units)",
                        value = intervalSlider,
                        onValueChange = { intervalSlider = it },
                        valueText = "${intervalSlider.roundToInt()}",
                        valueRange = 160f..1600f,
                    )
                    val intervalPresets = remember { advertiser.getExtendedIntervalPresets() }
                    if (intervalPresets.isNotEmpty()) {
                        LabChipSelector<Pair<String, Int>?>(
                            options = intervalPresets,
                            selected = intervalPresets.find { it.second == intervalSlider.roundToInt() },
                            onSelect = { it?.let { (_, presetValue) -> intervalSlider = presetValue.toFloat() } },
                            labelProvider = { it?.first.orEmpty() },
                        )
                    }
                    val periodicAllowed = !isLegacyMode && !isConnectable
                    LabSwitchRow(
                        title = "Periodic Advertising",
                        subtitle = if (periodicAllowed) "Broadcasts periodic sync train" else "Requires non-legacy & non-connectable mode",
                        checked = periodicEnabled && periodicAllowed,
                        enabled = periodicAllowed,
                        onCheckedChange = { periodicEnabled = it },
                    )
                    if (periodicEnabled && periodicAllowed) {
                        LabLabeledSlider(
                            label = "Periodic Interval (1.25ms units)",
                            value = periodicIntervalSlider,
                            onValueChange = { periodicIntervalSlider = it },
                            valueText = "${periodicIntervalSlider.roundToInt()}",
                            valueRange = 80f..1600f,
                        )
                    }
                }
                LabLabeledSlider(
                    label = "Timeout",
                    value = timeoutSecondsSlider,
                    onValueChange = { timeoutSecondsSlider = it },
                    valueText = if (timeoutSecondsSlider.roundToInt() == 0) "Continuous (0s)" else "${timeoutSecondsSlider.roundToInt()}s",
                    valueRange = 0f..180f,
                )
            }
        }

        item {
            LabCollapsibleSection(title = "Advertising Payload", initialExpanded = true) {
                LabChipSelector(listOf(false, true), payloadIsHex, { payloadIsHex = it }, { if (it) "Hex Data" else "UTF-8 Data" })
                LabTextField(serviceUuidText, { serviceUuidText = it }, "Service UUID (optional)", monospace = true)
                LabTextField(serviceDataText, { serviceDataText = it }, if (payloadIsHex) "Service Data (Hex)" else "Service Data (UTF-8)", monospace = payloadIsHex)
                LabTextField(solicitationUuidText, { solicitationUuidText = it }, "Service Solicitation UUID (API 31+, optional)", monospace = true)
                LabSwitchRow(
                    title = "TransportDiscoveryData (API 33+)",
                    subtitle = "Adds TransportBlock payload to AdvertiseData",
                    checked = includeTransportDiscovery,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                    onCheckedChange = { includeTransportDiscovery = it },
                )
                if (includeTransportDiscovery) {
                    LabTextField(transportDataHex, { transportDataHex = it }, "TransportBlock Hex", monospace = true)
                }
                LabTextField(manufacturerIdText, { manufacturerIdText = it }, "Manufacturer ID (Hex, e.g. FFFF)", monospace = true)
                LabTextField(manufacturerDataText, { manufacturerDataText = it }, if (payloadIsHex) "Manufacturer Data (Hex)" else "Manufacturer Data (UTF-8)", monospace = payloadIsHex)
            }
        }

        item { BleLogSection(title = "Advertiser Log", logs = logs) }
    }
}

/**
 * Collapsible card showing BLE hardware advertising capabilities and a refresh action.
 */
@Composable
private fun CapabilitiesSection(
    capabilities: BleAdvertisingCapabilities,
    onRefresh: () -> Unit,
) {
    LabCollapsibleSection(
        title = "Hardware Capabilities",
        initialExpanded = false,
        badge = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh capabilities")
            }
        },
    ) {
        LabBooleanList(
            "BT Available" to capabilities.isBluetoothAvailable,
            "BT Enabled" to capabilities.isBluetoothEnabled,
            "Multi-Adv" to capabilities.isMultipleAdvertisementSupported,
            "Extended Adv" to capabilities.isExtendedAdvertisingSupported,
            "LE 2M PHY" to capabilities.isLe2MPhySupported,
            "LE Coded PHY" to capabilities.isLeCodedPhySupported,
            "Periodic Adv" to capabilities.isPeriodicAdvertisingSupported,
            trueLabel = "Yes",
            falseLabel = "No",
        )
        LabKeyValueRow("Max Payload", "${capabilities.maxAdvertisingDataLength}B", monospace = true)
        if (capabilities.adapterModernSummary.isNotBlank()) {
            Text(
                text = capabilities.adapterModernSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Maps [BleAdvertisingState] to a human-readable badge label and semantic [LabTone].
 */
private fun advertiserStateStatus(state: BleAdvertisingState): Pair<String, LabTone> = when (state) {
    BleAdvertisingState.Idle -> "Idle" to LabTone.NEUTRAL
    BleAdvertisingState.Starting -> "Starting..." to LabTone.WARNING
    is BleAdvertisingState.Active -> {
        val mode = if (state.isExtended) "Extended" else "Legacy"
        val periodic = if (state.periodicActive) " + Periodic" else ""
        val power = state.txPowerDbm?.let { " (${it} dBm)" } ?: ""
        "Active: $mode$periodic$power" to LabTone.SUCCESS
    }
    is BleAdvertisingState.Error -> "Error: ${state.message}" to LabTone.ERROR
    is BleAdvertisingState.Unsupported -> "Unsupported: ${state.reason}" to LabTone.ERROR
}
