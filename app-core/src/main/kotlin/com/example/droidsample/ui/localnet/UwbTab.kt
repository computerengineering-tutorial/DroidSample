package com.example.droidsample.ui.localnet

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.uwb.RangingParameters
import androidx.core.uwb.UwbAddress
import androidx.core.uwb.UwbClientSessionScope
import androidx.core.uwb.UwbComplexChannel
import androidx.core.uwb.UwbControllerSessionScope
import androidx.core.uwb.UwbDevice
import com.example.droidsample.localnet.UwbRangingManager
import com.example.droidsample.localnet.UwbRangingResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Ultra-Wideband (UWB) ranging role options selectable in [UwbTab]. */
private enum class UwbRole(val label: String) {
    CONTROLLER("Controller"),
    CONTROLEE("Controlee")
}

/** Ultra-Wideband (UWB) tab for checking capabilities and running controller/controlee ranging. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UwbTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { UwbRangingManager(context) }

    val isSupported by manager.isSupported.collectAsState()
    val capabilities by manager.capabilities.collectAsState()
    val rangingResult by manager.rangingResult.collectAsState()

    var hasPermission by remember { mutableStateOf(manager.hasRequiredPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || manager.hasRequiredPermission()
    }

    var selectedRole by remember { mutableStateOf(UwbRole.CONTROLLER) }
    var activeScope by remember { mutableStateOf<UwbClientSessionScope?>(null) }
    var rangingJob by remember { mutableStateOf<Job?>(null) }

    var sessionIdInput by remember { mutableStateOf("12345") }
    var peerAddressInput by remember { mutableStateOf("01:02") }
    var channelInput by remember { mutableStateOf("9") }
    var preambleInput by remember { mutableStateOf("11") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            rangingJob?.cancel()
            rangingJob = null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val (title, subtitle, badge) = when (val result = rangingResult) {
                UwbRangingResult.Unsupported -> Triple(
                    "UWB Unsupported",
                    "Hardware feature android.hardware.uwb not present",
                    "UNSUPPORTED"
                )
                UwbRangingResult.Idle -> Triple(
                    "UWB Ready",
                    "Create a Controller or Controlee session scope to begin",
                    "IDLE"
                )
                UwbRangingResult.Initializing -> Triple(
                    "Initializing UWB Session...",
                    "Preparing ranging parameters with peer",
                    "INIT"
                )
                is UwbRangingResult.Active -> Triple(
                    "UWB Ranging Active",
                    "Peer: ${result.measurement.peerAddress}",
                    "ACTIVE"
                )
                is UwbRangingResult.PeerDisconnected -> Triple(
                    "Peer Disconnected",
                    "Peer ${result.peerAddress} disconnected (reason ${result.reason})",
                    "DISCONNECTED"
                )
                is UwbRangingResult.Error -> Triple(
                    "UWB Error",
                    result.message,
                    "ERROR"
                )
            }
            StatusBannerCard(
                title = title,
                subtitle = subtitle,
                badgeText = badge,
                containerColor = when (rangingResult) {
                    is UwbRangingResult.Active -> MaterialTheme.colorScheme.primaryContainer
                    is UwbRangingResult.Error,
                    is UwbRangingResult.PeerDisconnected -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = when (rangingResult) {
                    is UwbRangingResult.Active -> MaterialTheme.colorScheme.onPrimaryContainer
                    is UwbRangingResult.Error,
                    is UwbRangingResult.PeerDisconnected -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }

        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                PermissionBanner(
                    permissionLabel = "UWB_RANGING",
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.UWB_RANGING)
                    }
                )
            }
        }

        item {
            SectionHeader("Capabilities")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KeyValueRow("Hardware Supported", capabilities.isSupported.toString())
                    KeyValueRow("Distance", capabilities.supportsDistance.toString())
                    KeyValueRow("Azimuth Angle", capabilities.supportsAzimuth.toString())
                    KeyValueRow("Elevation Angle", capabilities.supportsElevation.toString())
                    KeyValueRow(
                        "Min Ranging Interval",
                        capabilities.minRangingIntervalMs?.let { "$it ms" } ?: "N/A"
                    )
                }
            }
        }

        item {
            SectionHeader("Session Setup")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UwbRole.entries.forEach { role ->
                            FilterChip(
                                selected = selectedRole == role,
                                onClick = {
                                    selectedRole = role
                                    activeScope = null
                                },
                                label = { Text(role.label) }
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val res = when (selectedRole) {
                                    UwbRole.CONTROLLER -> manager.createControllerSessionScope()
                                    UwbRole.CONTROLEE -> manager.createControleeSessionScope()
                                }
                                res.fold(
                                    onSuccess = { sessionScope ->
                                        activeScope = sessionScope
                                        if (sessionScope is UwbControllerSessionScope) {
                                            channelInput = sessionScope.uwbComplexChannel.channel.toString()
                                            preambleInput = sessionScope.uwbComplexChannel.preambleIndex.toString()
                                        }
                                        val localHex = sessionScope.localAddress.address.joinToString(":") {
                                            "%02X".format(it)
                                        }
                                        actionFeedback = "${selectedRole.label} scope ready (Local: $localHex)"
                                    },
                                    onFailure = { err ->
                                        actionFeedback = err.message ?: "Failed to create session scope"
                                    }
                                )
                            }
                        },
                        enabled = isSupported
                    ) {
                        Text("Create ${selectedRole.label} Scope")
                    }

                    activeScope?.let { s ->
                        val localHex = s.localAddress.address.joinToString(":") { "%02X".format(it) }
                        KeyValueRow("Local UWB Address", localHex)
                        if (s is UwbControllerSessionScope) {
                            KeyValueRow(
                                "Complex Channel",
                                "Ch ${s.uwbComplexChannel.channel}, Preamble ${s.uwbComplexChannel.preambleIndex}"
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = sessionIdInput,
                            onValueChange = { sessionIdInput = it.filter(Char::isDigit) },
                            label = { Text("Session ID") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = peerAddressInput,
                            onValueChange = { peerAddressInput = it },
                            label = { Text("Peer Addr (hex)") },
                            placeholder = { Text("01:02") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = channelInput,
                            onValueChange = { channelInput = it.filter(Char::isDigit) },
                            label = { Text("Channel") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = preambleInput,
                            onValueChange = { preambleInput = it.filter(Char::isDigit) },
                            label = { Text("Preamble") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val sessionScope = activeScope ?: return@Button
                                val peerBytes = parseHexAddress(peerAddressInput)
                                if (peerBytes == null) {
                                    actionFeedback = "Invalid peer hex address (e.g., 01:02)"
                                    return@Button
                                }
                                val sessionId = sessionIdInput.toIntOrNull() ?: 12345
                                val ch = channelInput.toIntOrNull() ?: 9
                                val pre = preambleInput.toIntOrNull() ?: 11
                                val complexChannel = if (sessionScope is UwbControllerSessionScope) {
                                    sessionScope.uwbComplexChannel
                                } else {
                                    UwbComplexChannel(channel = ch, preambleIndex = pre)
                                }

                                val params = RangingParameters(
                                    uwbConfigType = RangingParameters.CONFIG_UNICAST_DS_TWR,
                                    sessionId = sessionId,
                                    subSessionId = 0,
                                    sessionKeyInfo = null,
                                    subSessionKeyInfo = null,
                                    complexChannel = complexChannel,
                                    peerDevices = listOf(UwbDevice(UwbAddress(peerBytes))),
                                    updateRateType = RangingParameters.RANGING_UPDATE_RATE_AUTOMATIC
                                )

                                rangingJob?.cancel()
                                rangingJob = scope.launch {
                                    actionFeedback = "Ranging session started"
                                    manager.observeRanging(sessionScope, params).collect { }
                                }
                            },
                            enabled = isSupported && activeScope != null && rangingJob?.isActive != true
                        ) {
                            Icon(Icons.Default.NearMe, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Start Ranging")
                        }

                        OutlinedButton(
                            onClick = {
                                rangingJob?.cancel()
                                rangingJob = null
                                actionFeedback = "Ranging stopped"
                            },
                            enabled = rangingJob?.isActive == true
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Stop")
                        }
                    }
                }
            }
        }

        actionFeedback?.let { feedback ->
            item {
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        val activeMeasurement = (rangingResult as? UwbRangingResult.Active)?.measurement
        if (activeMeasurement != null) {
            item {
                SectionHeader("Live UWB Telemetry")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Peer ${activeMeasurement.peerAddress}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        KeyValueRow(
                            "Distance",
                            activeMeasurement.distanceMeters?.let { "${"%.2f".format(it)} m" } ?: "N/A"
                        )
                        KeyValueRow(
                            "Azimuth",
                            activeMeasurement.azimuthDegrees?.let { "${"%.1f".format(it)}°" } ?: "N/A"
                        )
                        KeyValueRow(
                            "Elevation",
                            activeMeasurement.elevationDegrees?.let { "${"%.1f".format(it)}°" } ?: "N/A"
                        )
                        KeyValueRow(
                            "Elapsed Nanos",
                            activeMeasurement.elapsedRealtimeNanos.toString()
                        )
                    }
                }
            }
        }
    }
}

/** Parses a hex address string (ignoring `:`, `-`, and spaces) into bytes, or `null` if invalid. */
private fun parseHexAddress(input: String): ByteArray? {
    val cleaned = input.trim().replace(":", "").replace("-", "").replace(" ", "")
    if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
    return runCatching {
        cleaned.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }.getOrNull()
}
