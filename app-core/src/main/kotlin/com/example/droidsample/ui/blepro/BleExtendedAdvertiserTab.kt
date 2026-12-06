package com.example.droidsample.ui.blepro

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BroadcastOnHome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.droidsample.blepro.BleAdvertiseMode
import com.example.droidsample.blepro.BleAdvertisingCapabilities
import com.example.droidsample.blepro.BleAdvertisingConfig
import com.example.droidsample.blepro.BleAdvertisingState
import com.example.droidsample.blepro.BleExtendedAdvertiser
import com.example.droidsample.blepro.BlePhy
import com.example.droidsample.blepro.BleProUuids
import com.example.droidsample.blepro.BleTxPowerLevel
import kotlin.math.roundToInt

/**
 * Interactive BLE 5.0 Extended & Legacy Advertiser tab wired to [BleExtendedAdvertiser].
 */
@OptIn(ExperimentalLayoutApi::class)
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
        val mfgId = manufacturerIdText.trim().removePrefix("0x").removePrefix("0X")
            .ifEmpty { "FFFF" }
            .toIntOrNull(16)
            ?: return Result.failure(IllegalArgumentException("Manufacturer ID must be valid hex (e.g. FFFF)"))

        val svcData = parsePayloadInput(serviceDataText, payloadIsHex)
            .getOrElse { return Result.failure(it) }
        val mfgData = parsePayloadInput(manufacturerDataText, payloadIsHex)
            .getOrElse { return Result.failure(it) }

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

    val isActive = advertisingState is BleAdvertisingState.Active
    val isExtendedActive = (advertisingState as? BleAdvertisingState.Active)?.isExtended == true

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            CapabilitiesCard(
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
            AdvertiserControlCard(
                advertisingState = advertisingState,
                isActive = isActive,
                isExtendedActive = isExtendedActive,
                onStart = {
                    buildConfig()
                        .onSuccess { cfg ->
                            advertiser.startAdvertising(cfg)
                                .onSuccess { onFeedback("Starting BLE advertising...") }
                                .onFailure { onFeedback(it.message ?: "Failed to start advertising") }
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid configuration") }
                },
                onUpdateData = {
                    buildConfig()
                        .onSuccess { cfg ->
                            advertiser.updateAdvertisingData(cfg)
                                .onSuccess { onFeedback("Updated extended advertising payload") }
                                .onFailure { onFeedback(it.message ?: "Failed to update payload") }
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid configuration") }
                },
                onUpdateScanResponse = {
                    buildConfig()
                        .onSuccess { cfg ->
                            advertiser.updateScanResponseData(cfg)
                                .onSuccess { onFeedback("Updated extended scan response data") }
                                .onFailure { onFeedback(it.message ?: "Failed to update scan response") }
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid configuration") }
                },
                onStop = {
                    advertiser.stopAdvertising()
                        .onSuccess { onFeedback("Advertising stopped") }
                        .onFailure { onFeedback(it.message ?: "Failed to stop advertising") }
                },
                onUpdateParameters = {
                    buildConfig()
                        .onSuccess { cfg ->
                            advertiser.updateAdvertisingParameters(cfg)
                                .onSuccess { onFeedback("Updated AdvertisingSet parameters") }
                                .onFailure { onFeedback(it.message ?: "Failed to update parameters") }
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid configuration") }
                },
                onUpdatePeriodicParameters = {
                    buildConfig()
                        .onSuccess { cfg ->
                            advertiser.updatePeriodicAdvertisingParameters(cfg)
                                .onSuccess { onFeedback("Updated periodic advertising parameters") }
                                .onFailure { onFeedback(it.message ?: "Failed to update periodic parameters") }
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid configuration") }
                },
                onToggleSetEnabled = { enable ->
                    advertiser.setAdvertisingEnabled(enable)
                        .onSuccess { onFeedback("AdvertisingSet enableAdvertising($enable)") }
                        .onFailure { onFeedback(it.message ?: "enableAdvertising failed") }
                },
                decodeStatus = advertiser::decodeBluetoothStatusCode,
                lastAdvertiseDataSummary = lastAdvertiseDataSummary,
                lastParametersSummary = lastParametersSummary,
                onInspectPayload = {
                    buildConfig()
                        .onSuccess { cfg ->
                            advertiser.inspectAdvertiseData(cfg)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                advertiser.buildAdvertisingSetParameters(cfg)
                            }
                            onFeedback("Inspected AdvertiseData & AdvertisingSetParameters")
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid configuration") }
                },
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Advertising Parameters",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use BLE 5.0 Extended Advertiser", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    "Uses AdvertisingSetParameters (API 26+)"
                                } else {
                                    "Requires Android 8.0 (API 26+)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = useExtendedAdvertising,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
                            onCheckedChange = { useExtendedAdvertising = it },
                        )
                    }

                    if (useExtendedAdvertising && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Legacy Mode (PDU Compatibility)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "Restricts AdvertisingSet to legacy 31-byte PDUs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = isLegacyMode,
                                onCheckedChange = {
                                    isLegacyMode = it
                                    if (it) periodicEnabled = false
                                },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Anonymous (Omit Address)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = isAnonymous,
                                onCheckedChange = { isAnonymous = it },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Discoverable (API 34+)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = isDiscoverable,
                                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                                onCheckedChange = { isDiscoverable = it },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Connectable", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = isConnectable,
                            onCheckedChange = {
                                isConnectable = it
                                if (it) periodicEnabled = false
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Include Device Name", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = includeDeviceName, onCheckedChange = { includeDeviceName = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Include TX Power Level", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = includeTxPowerLevel, onCheckedChange = { includeTxPowerLevel = it })
                    }

                    HorizontalDivider()

                    if (!useExtendedAdvertising) {
                        Text("Legacy Advertise Mode", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BleAdvertiseMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = advertiseMode == mode,
                                    onClick = { advertiseMode = mode },
                                    label = { Text(mode.name) },
                                )
                            }
                        }
                    }

                    Text("TX Power Level", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BleTxPowerLevel.entries.forEach { level ->
                            FilterChip(
                                selected = txPowerLevel == level,
                                onClick = { txPowerLevel = level },
                                label = { Text(level.name) },
                            )
                        }
                    }

                    if (useExtendedAdvertising && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Text("Primary Advertising PHY", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(BlePhy.LE_1M, BlePhy.LE_CODED).forEach { phy ->
                                FilterChip(
                                    selected = primaryPhy == phy,
                                    onClick = { primaryPhy = phy },
                                    label = { Text(phy.label) },
                                )
                            }
                        }

                        Text("Secondary Advertising PHY", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BlePhy.entries.forEach { phy ->
                                FilterChip(
                                    selected = secondaryPhy == phy,
                                    onClick = { secondaryPhy = phy },
                                    label = { Text(phy.label) },
                                )
                            }
                        }

                        Text(
                            text = "Extended Interval: ${intervalSlider.roundToInt()} (0.625ms units)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Slider(
                            value = intervalSlider,
                            onValueChange = { intervalSlider = it },
                            valueRange = 160f..1600f,
                        )
                        val intervalPresets = remember { advertiser.getExtendedIntervalPresets() }
                        if (intervalPresets.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                intervalPresets.forEach { (label, presetValue) ->
                                    FilterChip(
                                        selected = intervalSlider.roundToInt() == presetValue,
                                        onClick = { intervalSlider = presetValue.toFloat() },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }

                        val periodicAllowed = !isLegacyMode && !isConnectable
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Periodic Advertising", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (periodicAllowed) {
                                        "Broadcasts periodic sync train"
                                    } else {
                                        "Requires non-legacy & non-connectable mode"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = periodicEnabled && periodicAllowed,
                                enabled = periodicAllowed,
                                onCheckedChange = { periodicEnabled = it },
                            )
                        }

                        if (periodicEnabled && periodicAllowed) {
                            Text(
                                text = "Periodic Interval: ${periodicIntervalSlider.roundToInt()} (1.25ms units)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Slider(
                                value = periodicIntervalSlider,
                                onValueChange = { periodicIntervalSlider = it },
                                valueRange = 80f..1600f,
                            )
                        }
                    }

                    Text(
                        text = if (timeoutSecondsSlider.roundToInt() == 0) {
                            "Timeout: Continuous (0s)"
                        } else {
                            "Timeout: ${timeoutSecondsSlider.roundToInt()}s"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Slider(
                        value = timeoutSecondsSlider,
                        onValueChange = { timeoutSecondsSlider = it },
                        valueRange = 0f..180f,
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Advertising Payload",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !payloadIsHex,
                            onClick = { payloadIsHex = false },
                            label = { Text("UTF-8 Data") },
                        )
                        FilterChip(
                            selected = payloadIsHex,
                            onClick = { payloadIsHex = true },
                            label = { Text("Hex Data") },
                        )
                    }

                    OutlinedTextField(
                        value = serviceUuidText,
                        onValueChange = { serviceUuidText = it },
                        label = { Text("Service UUID (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = serviceDataText,
                        onValueChange = { serviceDataText = it },
                        label = { Text(if (payloadIsHex) "Service Data (Hex)" else "Service Data (UTF-8)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = solicitationUuidText,
                        onValueChange = { solicitationUuidText = it },
                        label = { Text("Service Solicitation UUID (API 31+, optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("TransportDiscoveryData (API 33+)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Adds TransportBlock payload to AdvertiseData",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = includeTransportDiscovery,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                            onCheckedChange = { includeTransportDiscovery = it },
                        )
                    }

                    if (includeTransportDiscovery) {
                        OutlinedTextField(
                            value = transportDataHex,
                            onValueChange = { transportDataHex = it },
                            label = { Text("TransportBlock Hex") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = manufacturerIdText,
                        onValueChange = { manufacturerIdText = it },
                        label = { Text("Manufacturer ID (Hex, e.g. FFFF)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = manufacturerDataText,
                        onValueChange = { manufacturerDataText = it },
                        label = { Text(if (payloadIsHex) "Manufacturer Data (Hex)" else "Manufacturer Data (UTF-8)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            BleLogSection(title = "Advertiser Log", logs = logs)
        }
    }
}

/**
 * Displays BLE 5.0 advertising hardware capabilities with a refresh action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapabilitiesCard(
    capabilities: BleAdvertisingCapabilities,
    onRefresh: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Hardware Capabilities",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh capabilities")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CapabilityChip("BT Available", capabilities.isBluetoothAvailable)
                CapabilityChip("BT Enabled", capabilities.isBluetoothEnabled)
                CapabilityChip("Multi-Adv", capabilities.isMultipleAdvertisementSupported)
                CapabilityChip("Extended Adv", capabilities.isExtendedAdvertisingSupported)
                CapabilityChip("LE 2M PHY", capabilities.isLe2MPhySupported)
                CapabilityChip("LE Coded PHY", capabilities.isLeCodedPhySupported)
                CapabilityChip("Periodic Adv", capabilities.isPeriodicAdvertisingSupported)
                AssistChip(
                    onClick = {},
                    label = { Text("Max Payload: ${capabilities.maxAdvertisingDataLength}B") },
                )
            }
            if (capabilities.adapterModernSummary.isNotBlank()) {
                Text(
                    text = capabilities.adapterModernSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Renders an assist chip indicating whether a BLE advertising capability is supported.
 */
@Composable
private fun CapabilityChip(label: String, supported: Boolean) {
    AssistChip(
        onClick = {},
        label = { Text("$label: ${if (supported) "Yes" else "No"}") },
    )
}

/**
 * Displays the current advertising state and controls to start, update, or stop BLE advertising.
 */
@Composable
private fun AdvertiserControlCard(
    advertisingState: BleAdvertisingState,
    isActive: Boolean,
    isExtendedActive: Boolean,
    onStart: () -> Unit,
    onUpdateData: () -> Unit,
    onUpdateScanResponse: () -> Unit,
    onStop: () -> Unit,
    onUpdateParameters: () -> Unit,
    onUpdatePeriodicParameters: () -> Unit,
    onToggleSetEnabled: (Boolean) -> Unit,
    decodeStatus: (Int) -> String,
    lastAdvertiseDataSummary: String?,
    lastParametersSummary: String?,
    onInspectPayload: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Advertiser Status",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                AdvertiserStateBadge(advertisingState)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onStart,
                    enabled = advertisingState !is BleAdvertisingState.Starting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.BroadcastOnHome, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isActive) "Restart" else "Start")
                }

                OutlinedButton(
                    onClick = onStop,
                    enabled = isActive || advertisingState is BleAdvertisingState.Starting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Stop")
                }
            }

            OutlinedButton(
                onClick = onInspectPayload,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Inspect AdvertiseData & TransportBlock")
            }

            lastAdvertiseDataSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            lastParametersSummary?.let { paramsSummary ->
                Text(
                    text = "AdvertisingSetParameters: $paramsSummary",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }

            if (advertisingState is BleAdvertisingState.Error && advertisingState.errorCode != null) {
                Text(
                    text = "BluetoothStatusCodes: ${decodeStatus(advertisingState.errorCode)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (isExtendedActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                OutlinedButton(
                    onClick = onUpdateData,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Update Extended Payload Live")
                }
                OutlinedButton(
                    onClick = onUpdateScanResponse,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Update Scan Response Live")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onUpdateParameters,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Update Params")
                    }
                    OutlinedButton(
                        onClick = onUpdatePeriodicParameters,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Update Periodic")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onToggleSetEnabled(false) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Pause Set")
                    }
                    OutlinedButton(
                        onClick = { onToggleSetEnabled(true) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Resume Set")
                    }
                }
            }
        }
    }
}

/**
 * Renders a status badge reflecting the current [BleAdvertisingState].
 */
@Composable
private fun AdvertiserStateBadge(state: BleAdvertisingState) {
    val (label, containerColor, contentColor) = when (state) {
        BleAdvertisingState.Idle -> Triple(
            "Idle",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )

        BleAdvertisingState.Starting -> Triple(
            "Starting...",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )

        is BleAdvertisingState.Active -> {
            val mode = if (state.isExtended) "Extended" else "Legacy"
            val periodic = if (state.periodicActive) " + Periodic" else ""
            val power = state.txPowerDbm?.let { " (${it} dBm)" } ?: ""
            Triple(
                "Active: $mode$periodic$power",
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }

        is BleAdvertisingState.Error -> Triple(
            "Error: ${state.message}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )

        is BleAdvertisingState.Unsupported -> Triple(
            "Unsupported: ${state.reason}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }

    Surface(color = containerColor, shape = MaterialTheme.shapes.small) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
