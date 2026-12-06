package com.example.droidsample.ui.media3lab

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.media3lab.DrmOperationResult
import com.example.droidsample.media3lab.DrmSchemeCapability
import com.example.droidsample.media3lab.MediaDrmInspector
import com.example.droidsample.media3lab.PlaybackSessionMetricsInfo
import java.util.UUID

/** Tab UI for inspecting playback session metrics and MediaDrm scheme capabilities. */
@Composable
internal fun DrmMetricsTab(
    inspector: MediaDrmInspector,
    modifier: Modifier = Modifier
) {
    var metricsInfo by remember {
        mutableStateOf<PlaybackSessionMetricsInfo>(inspector.inspectPlaybackSessionMetrics())
    }
    var generatedLogSessionId by remember { mutableStateOf<String?>(null) }
    var drmSchemes by remember {
        mutableStateOf<List<DrmSchemeCapability>>(inspector.inspectAllSchemes())
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Global Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MediaDrm & MediaMetrics", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = {
                    metricsInfo = inspector.inspectPlaybackSessionMetrics()
                    drmSchemes = inspector.inspectAllSchemes()
                }
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text("Re-inspect All", modifier = Modifier.padding(start = 6.dp))
            }
        }

        // MediaMetricsManager / LogSessionId Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("MediaMetricsManager (LogSessionId)", style = MaterialTheme.typography.titleMedium)
                TelemetryRow("Supported", if (metricsInfo.isSupported) "Yes (API ${Build.VERSION.SDK_INT})" else "No")
                TelemetryRow("Session LogSessionId", metricsInfo.logSessionId ?: "—")
                if (!metricsInfo.note.isNullOrBlank()) {
                    Text(
                        text = metricsInfo.note.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Button(
                        onClick = {
                            generatedLogSessionId = inspector.createLogSessionId()?.stringId
                                ?: "Unavailable"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create New LogSessionId")
                    }
                    if (generatedLogSessionId != null) {
                        TelemetryRow("Generated ID", generatedLogSessionId!!)
                    }
                } else {
                    Text(
                        text = "LogSessionId generation requires Android 12+ (API 31).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // DRM Scheme Capability Cards
        drmSchemes.forEachIndexed { index, scheme ->
            DrmSchemeCard(
                capability = scheme,
                onReinspect = {
                    val refreshed = inspector.inspectScheme(
                        schemeName = scheme.schemeName,
                        schemeUuid = UUID.fromString(scheme.schemeUuid)
                    )
                    drmSchemes = drmSchemes.toMutableList().also { list ->
                        list[index] = refreshed
                    }
                }
            )
        }

        // Interactive MediaDrm API Lab (wires all 37 MediaDrm operations)
        MediaDrmApiLabCard(inspector = inspector)
    }
}

/** Interactive card exposing all 37 [MediaDrmInspector] operations for the selected DRM scheme. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaDrmApiLabCard(inspector: MediaDrmInspector) {
    val schemes = remember {
        listOf(
            "Widevine" to MediaDrmInspector.WIDEVINE_UUID,
            "ClearKey" to MediaDrmInspector.CLEARKEY_UUID,
            "PlayReady" to MediaDrmInspector.PLAYREADY_UUID
        )
    }
    var selectedSchemeIndex by remember { mutableStateOf(0) }
    val selectedUuid = schemes[selectedSchemeIndex].second
    var activeSessionHex by remember { mutableStateOf(inspector.getActiveSessionHex()) }
    var lastResult by remember { mutableStateOf<DrmOperationResult?>(null) }
    var listenerEvents by remember { mutableStateOf<List<String>>(emptyList()) }

    fun execute(block: () -> DrmOperationResult) {
        lastResult = block()
        activeSessionHex = inspector.getActiveSessionHex()
    }

    fun appendEvent(event: String) {
        listenerEvents = (listOf(event) + listenerEvents).take(10)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("MediaDrm API Lab", style = MaterialTheme.typography.titleMedium)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                schemes.forEachIndexed { index, (name, _) ->
                    FilterChip(
                        selected = selectedSchemeIndex == index,
                        onClick = { selectedSchemeIndex = index },
                        label = { Text(name) }
                    )
                }
            }

            TelemetryRow("Active Session", activeSessionHex ?: "None")

            lastResult?.let { result ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${result.operation}: ${if (result.success) "OK" else "Error/Info"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (result.success) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        Text(result.summary, style = MaterialTheme.typography.bodySmall)
                        result.details.forEach { (k, v) ->
                            TelemetryRow(k, v)
                        }
                    }
                }
            }

            Text("Platform & Capabilities", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrmActionButton("getSupportedCryptoSchemes") {
                    execute { inspector.getSupportedCryptoSchemes() }
                }
                DrmActionButton("getMaxSecurityLevel") {
                    execute { inspector.getMaxSecurityLevel() }
                }
                DrmActionButton("requiresSecureDecoder") {
                    execute { inspector.requiresSecureDecoder(selectedUuid) }
                }
            }

            Text("Session & Crypto", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrmActionButton("openSession") {
                    execute { inspector.openSession(selectedUuid) }
                }
                DrmActionButton("closeSession") {
                    execute { inspector.closeSession() }
                }
                DrmActionButton("getCryptoSession") {
                    execute { inspector.getCryptoSession(selectedUuid) }
                }
                DrmActionButton("getPlaybackComponent") {
                    execute { inspector.getPlaybackComponent(selectedUuid) }
                }
            }

            Text("Keys & Provisioning", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrmActionButton("getKeyRequest") {
                    execute { inspector.getKeyRequest(selectedUuid) }
                }
                DrmActionButton("provideKeyResponse") {
                    execute { inspector.provideKeyResponse(selectedUuid) }
                }
                DrmActionButton("queryKeyStatus") {
                    execute { inspector.queryKeyStatus(selectedUuid) }
                }
                DrmActionButton("removeKeys") {
                    execute { inspector.removeKeys(selectedUuid) }
                }
                DrmActionButton("restoreKeys") {
                    execute { inspector.restoreKeys(selectedUuid) }
                }
                DrmActionButton("getProvisionRequest") {
                    execute { inspector.getProvisionRequest(selectedUuid) }
                }
                DrmActionButton("provideProvisionResponse") {
                    execute { inspector.provideProvisionResponse(selectedUuid) }
                }
            }

            Text("Properties, Metrics & Logs", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrmActionButton("getPropertyByteArray") {
                    execute { inspector.getPropertyByteArray(selectedUuid) }
                }
                DrmActionButton("setPropertyByteArray") {
                    execute { inspector.setPropertyByteArray(selectedUuid) }
                }
                DrmActionButton("setPropertyString") {
                    execute { inspector.setPropertyString(selectedUuid) }
                }
                DrmActionButton("getMetrics") {
                    execute { inspector.getMetrics(selectedUuid) }
                }
                DrmActionButton("getLogMessages") {
                    execute { inspector.getLogMessages(selectedUuid) }
                }
            }

            Text("Offline Licenses & Secure Stops", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrmActionButton("getOfflineLicenseKeySetIds") {
                    execute { inspector.getOfflineLicenseKeySetIds(selectedUuid) }
                }
                DrmActionButton("getOfflineLicenseState") {
                    execute { inspector.getOfflineLicenseState(selectedUuid) }
                }
                DrmActionButton("removeOfflineLicense") {
                    execute { inspector.removeOfflineLicense(selectedUuid) }
                }
                DrmActionButton("getSecureStopIds") {
                    execute { inspector.getSecureStopIds(selectedUuid) }
                }
                DrmActionButton("getSecureStops") {
                    execute { inspector.getSecureStops(selectedUuid) }
                }
                DrmActionButton("getSecureStop") {
                    execute { inspector.getSecureStop(selectedUuid) }
                }
                DrmActionButton("removeSecureStop") {
                    execute { inspector.removeSecureStop(selectedUuid) }
                }
                DrmActionButton("removeAllSecureStops") {
                    execute { inspector.removeAllSecureStops(selectedUuid) }
                }
                DrmActionButton("releaseSecureStops") {
                    execute { inspector.releaseSecureStops(selectedUuid) }
                }
                DrmActionButton("releaseAllSecureStops") {
                    execute { inspector.releaseAllSecureStops(selectedUuid) }
                }
            }

            Text("Listeners", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DrmActionButton("setOnEventListener") {
                    execute { inspector.setOnEventListener(selectedUuid, ::appendEvent) }
                }
                DrmActionButton("clearOnEventListener") {
                    execute { inspector.clearOnEventListener() }
                }
                DrmActionButton("setOnExpirationUpdateListener") {
                    execute { inspector.setOnExpirationUpdateListener(selectedUuid, ::appendEvent) }
                }
                DrmActionButton("clearOnExpirationUpdateListener") {
                    execute { inspector.clearOnExpirationUpdateListener() }
                }
                DrmActionButton("setOnKeyStatusChangeListener") {
                    execute { inspector.setOnKeyStatusChangeListener(selectedUuid, ::appendEvent) }
                }
                DrmActionButton("clearOnKeyStatusChangeListener") {
                    execute { inspector.clearOnKeyStatusChangeListener() }
                }
                DrmActionButton("setOnSessionLostStateListener") {
                    execute { inspector.setOnSessionLostStateListener(selectedUuid, ::appendEvent) }
                }
                DrmActionButton("clearOnSessionLostStateListener") {
                    execute { inspector.clearOnSessionLostStateListener() }
                }
            }

            if (listenerEvents.isNotEmpty()) {
                Text("Listener Events", style = MaterialTheme.typography.labelLarge)
                listenerEvents.forEach { event ->
                    Text(
                        text = event,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Compact outlined button for triggering a DRM inspection or session action. */
@Composable
private fun DrmActionButton(
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(onClick = onClick) {
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Card displaying capability details and a reinspect action for a [DrmSchemeCapability]. */
@Composable
private fun DrmSchemeCard(
    capability: DrmSchemeCapability,
    onReinspect: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(capability.schemeName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = capability.schemeUuid,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (capability.isSupported) "Supported" else "Unsupported",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (capability.isSupported) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    IconButton(onClick = onReinspect) {
                        Icon(Icons.Default.Refresh, contentDescription = "Re-inspect ${capability.schemeName}")
                    }
                }
            }

            if (capability.isSupported) {
                TelemetryRow("Security Level", capability.securityLevel ?: "—")
                TelemetryRow("Max HDCP Level", capability.maxHdcpLevel ?: "—")
                TelemetryRow("Connected HDCP", capability.connectedHdcpLevel ?: "—")
                TelemetryRow(
                    "Sessions (Open / Max)",
                    "${capability.openSessionCount ?: "—"} / ${capability.maxSessionCount ?: "—"}"
                )
                TelemetryRow("Vendor", capability.vendor ?: "—")
                TelemetryRow("Version", capability.version ?: "—")
            }

            if (!capability.errorMessage.isNullOrBlank()) {
                Text(
                    text = "Note: ${capability.errorMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
