package com.example.droidsample.ui.localnet

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.uwb.RangingParameters
import androidx.core.uwb.UwbAddress
import androidx.core.uwb.UwbClientSessionScope
import androidx.core.uwb.UwbComplexChannel
import androidx.core.uwb.UwbControllerSessionScope
import androidx.core.uwb.UwbDevice
import com.example.droidsample.localnet.UwbRangingManager
import com.example.droidsample.localnet.UwbRangingResult
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Ultra-Wideband (UWB) ranging role options selectable in [UwbTab]. */
private enum class UwbRole(val label: String) {
    CONTROLLER("Controller"),
    CONTROLEE("Controlee"),
}

/** Ultra-Wideband (UWB) tab for checking capabilities and running controller/controlee ranging. */
@Composable
internal fun UwbTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { UwbRangingManager(context) }

    val isSupported by manager.isSupported.collectAsState()
    val capabilities by manager.capabilities.collectAsState()
    val rangingResult by manager.rangingResult.collectAsState()

    val perms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.UWB_RANGING) else emptyList()
    }
    var hasPermission by remember { mutableStateOf(manager.hasRequiredPermission()) }
    val permissionState = rememberLabPermissionState(perms) {
        hasPermission = it.values.all { g -> g } || manager.hasRequiredPermission()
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
        onDispose { rangingJob?.cancel(); rangingJob = null }
    }

    val (statusTitle, statusMsg, statusTone) = when (val result = rangingResult) {
        UwbRangingResult.Unsupported -> Triple("UWB Unsupported", "Hardware feature android.hardware.uwb not present", LabTone.WARNING)
        UwbRangingResult.Idle -> Triple("UWB Ready", "Create a Controller or Controlee session scope to begin", LabTone.NEUTRAL)
        UwbRangingResult.Initializing -> Triple("Initializing UWB Session...", "Preparing ranging parameters with peer", LabTone.PRIMARY)
        is UwbRangingResult.Active -> Triple("UWB Ranging Active", "Peer: ${result.measurement.peerAddress}", LabTone.SUCCESS)
        is UwbRangingResult.PeerDisconnected -> Triple("Peer Disconnected", "Peer ${result.peerAddress} disconnected (reason ${result.reason})", LabTone.ERROR)
        is UwbRangingResult.Error -> Triple("UWB Error", result.message, LabTone.ERROR)
    }

    LabTabPage(modifier = modifier) {
        item { LabBanner(message = statusMsg, title = statusTitle, tone = statusTone) }

        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                LabPermissionBanner(
                    state = permissionState,
                    title = "UWB Permission Required",
                    description = "Grant UWB_RANGING to use ultra-wideband ranging.",
                )
            }
        }

        item {
            LabSectionCard(title = "Capabilities") {
                LabBooleanList(
                    "Hardware Supported" to capabilities.isSupported,
                    "Distance" to capabilities.supportsDistance,
                    "Azimuth Angle" to capabilities.supportsAzimuth,
                    "Elevation Angle" to capabilities.supportsElevation,
                )
                LabKeyValueRow("Min Ranging Interval", capabilities.minRangingIntervalMs?.let { "$it ms" } ?: "N/A", monospace = true)
            }
        }

        item {
            LabSectionCard(title = "Session Setup", icon = Icons.Default.NearMe) {
                LabChipSelector(UwbRole.entries, selectedRole, { selectedRole = it; activeScope = null }, { it.label })
                LabQuickActions(
                    "Create ${selectedRole.label} Scope" to {
                        scope.launch {
                            val res = when (selectedRole) {
                                UwbRole.CONTROLLER -> manager.createControllerSessionScope()
                                UwbRole.CONTROLEE -> manager.createControleeSessionScope()
                            }
                            actionFeedback = res.fold(
                                onSuccess = { s ->
                                    activeScope = s
                                    if (s is UwbControllerSessionScope) {
                                        channelInput = s.uwbComplexChannel.channel.toString()
                                        preambleInput = s.uwbComplexChannel.preambleIndex.toString()
                                    }
                                    val localHex = s.localAddress.address.joinToString(":") { "%02X".format(it) }
                                    "${selectedRole.label} scope ready (Local: $localHex)"
                                },
                                onFailure = { it.message ?: "Failed to create session scope" },
                            )
                        }
                    },
                    enabled = isSupported,
                )
                activeScope?.let { s ->
                    val localHex = s.localAddress.address.joinToString(":") { "%02X".format(it) }
                    val rows = buildList {
                        add("Local UWB Address" to localHex)
                        if (s is UwbControllerSessionScope) {
                            add("Complex Channel" to "Ch ${s.uwbComplexChannel.channel}, Preamble ${s.uwbComplexChannel.preambleIndex}")
                        }
                    }
                    LabKeyValueList(items = rows, monospace = true, copyable = true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(sessionIdInput, { sessionIdInput = it.filter(Char::isDigit) }, "Session ID", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                    LabTextField(peerAddressInput, { peerAddressInput = it }, "Peer Addr (hex)", Modifier.weight(1f), placeholder = "01:02", monospace = true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(channelInput, { channelInput = it.filter(Char::isDigit) }, "Channel", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                    LabTextField(preambleInput, { preambleInput = it.filter(Char::isDigit) }, "Preamble", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Start Ranging",
                            icon = Icons.Default.NearMe,
                            enabled = isSupported && activeScope != null && rangingJob?.isActive != true,
                            onClick = {
                                val sessionScope = activeScope ?: return@LabAction
                                val peerBytes = parseHexAddress(peerAddressInput)
                                if (peerBytes == null) {
                                    actionFeedback = "Invalid peer hex address (e.g., 01:02)"
                                    return@LabAction
                                }
                                val complexChannel = if (sessionScope is UwbControllerSessionScope) {
                                    sessionScope.uwbComplexChannel
                                } else {
                                    UwbComplexChannel(channelInput.toIntOrNull() ?: 9, preambleInput.toIntOrNull() ?: 11)
                                }
                                val params = RangingParameters(
                                    uwbConfigType = RangingParameters.CONFIG_UNICAST_DS_TWR,
                                    sessionId = sessionIdInput.toIntOrNull() ?: 12345,
                                    subSessionId = 0,
                                    sessionKeyInfo = null,
                                    subSessionKeyInfo = null,
                                    complexChannel = complexChannel,
                                    peerDevices = listOf(UwbDevice(UwbAddress(peerBytes))),
                                    updateRateType = RangingParameters.RANGING_UPDATE_RATE_AUTOMATIC,
                                )
                                rangingJob?.cancel()
                                rangingJob = scope.launch {
                                    actionFeedback = "Ranging session started"
                                    manager.observeRanging(sessionScope, params).collect { }
                                }
                            },
                        ),
                        LabAction(
                            label = "Stop",
                            icon = Icons.Default.Stop,
                            style = LabActionStyle.OUTLINED,
                            enabled = rangingJob?.isActive == true,
                            onClick = { rangingJob?.cancel(); rangingJob = null; actionFeedback = "Ranging stopped" },
                        ),
                    ),
                )
            }
        }

        actionFeedback?.let { feedback -> item { LabBanner(message = feedback, tone = LabTone.INFO) } }

        (rangingResult as? UwbRangingResult.Active)?.measurement?.let { m ->
            item {
                LabMetricCard(
                    title = "Live UWB Telemetry",
                    subtitle = "Peer ${m.peerAddress}",
                    icon = Icons.Default.NearMe,
                    columns = 2,
                    metrics = listOf(
                        LabMetric("Distance", m.distanceMeters?.let { "${"%.2f".format(it)} m" } ?: "N/A", tone = LabTone.SUCCESS),
                        LabMetric("Azimuth", m.azimuthDegrees?.let { "${"%.1f".format(it)}°" } ?: "N/A", tone = LabTone.INFO),
                        LabMetric("Elevation", m.elevationDegrees?.let { "${"%.1f".format(it)}°" } ?: "N/A", tone = LabTone.INFO),
                        LabMetric("Elapsed ns", m.elapsedRealtimeNanos.toString(), tone = LabTone.NEUTRAL),
                    ),
                )
            }
        }
    }
}

/** Parses a hex address string (ignoring `:`, `-`, and spaces) into bytes, or `null` if invalid. */
private fun parseHexAddress(input: String): ByteArray? {
    val cleaned = input.trim().replace(":", "").replace("-", "").replace(" ", "")
    if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
    return runCatching { cleaned.chunked(2).map { it.toInt(16).toByte() }.toByteArray() }.getOrNull()
}
