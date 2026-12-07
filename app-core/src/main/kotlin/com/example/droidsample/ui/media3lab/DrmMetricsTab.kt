package com.example.droidsample.ui.media3lab

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MiscellaneousServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.media3lab.AppCameraPrewarmService
import com.example.droidsample.media3lab.AppMediaBrowserService
import com.example.droidsample.media3lab.DrmOperationResult
import com.example.droidsample.media3lab.DrmSchemeCapability
import com.example.droidsample.media3lab.MediaDrmInspector
import com.example.droidsample.media3lab.PlaybackSessionMetricsInfo
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.UUID

/** Tab UI for inspecting playback session metrics and MediaDrm scheme capabilities. */
@Composable
internal fun DrmMetricsTab(
    inspector: MediaDrmInspector,
    modifier: Modifier = Modifier,
) {
    var metricsInfo by remember { mutableStateOf<PlaybackSessionMetricsInfo>(inspector.inspectPlaybackSessionMetrics()) }
    var generatedLogSessionId by remember { mutableStateOf<String?>(null) }
    var drmSchemes by remember { mutableStateOf<List<DrmSchemeCapability>>(inspector.inspectAllSchemes()) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "MediaMetricsManager (LogSessionId)",
                subtitle = "MediaDrm & MediaMetrics inspection",
                icon = Icons.Default.Analytics,
                headerAction = {
                    LabActionRow(
                        listOf(
                            LabAction("Re-inspect All", {
                                metricsInfo = inspector.inspectPlaybackSessionMetrics()
                                drmSchemes = inspector.inspectAllSchemes()
                            }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                        ),
                    )
                },
            ) {
                LabBooleanRow("Supported", metricsInfo.isSupported, trueLabel = "Yes (API ${Build.VERSION.SDK_INT})", falseLabel = "No")
                LabKeyValueRow("Session LogSessionId", metricsInfo.logSessionId ?: "—", monospace = true, copyable = metricsInfo.logSessionId != null)
                metricsInfo.note?.takeIf { it.isNotBlank() }?.let { LabBanner(message = it, tone = LabTone.INFO) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    LabActionRow(
                        listOf(
                            LabAction("Create New LogSessionId", {
                                generatedLogSessionId = inspector.createLogSessionId()?.stringId ?: "Unavailable"
                            }, style = LabActionStyle.FILLED),
                        ),
                    )
                    generatedLogSessionId?.let { LabKeyValueRow("Generated ID", it, monospace = true, copyable = true) }
                } else {
                    LabBanner(message = "LogSessionId generation requires Android 12+ (API 31).", tone = LabTone.WARNING)
                }
            }
        }

        drmSchemes.forEachIndexed { index, scheme ->
            item(key = scheme.schemeUuid) {
                DrmSchemeCard(
                    capability = scheme,
                    onReinspect = {
                        val refreshed = inspector.inspectScheme(schemeName = scheme.schemeName, schemeUuid = UUID.fromString(scheme.schemeUuid))
                        drmSchemes = drmSchemes.toMutableList().also { it[index] = refreshed }
                    },
                )
            }
        }

        item { MediaDrmApiLabCard(inspector) }

        item { MediaServicesStatusCard() }
    }
}

/** Interactive card exposing all 37 [MediaDrmInspector] operations for the selected DRM scheme. */
@Composable
private fun MediaDrmApiLabCard(inspector: MediaDrmInspector) {
    val schemes = remember {
        listOf(
            "Widevine" to MediaDrmInspector.WIDEVINE_UUID,
            "ClearKey" to MediaDrmInspector.CLEARKEY_UUID,
            "PlayReady" to MediaDrmInspector.PLAYREADY_UUID,
        )
    }
    var selectedSchemeIndex by remember { mutableIntStateOf(0) }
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

    val operationGroups: List<Pair<String, List<Pair<String, () -> DrmOperationResult>>>> = listOf(
        "Platform & Capabilities" to listOf(
            "getSupportedCryptoSchemes" to { inspector.getSupportedCryptoSchemes() },
            "getMaxSecurityLevel" to { inspector.getMaxSecurityLevel() },
            "requiresSecureDecoder" to { inspector.requiresSecureDecoder(selectedUuid) },
            "inspectDrmConstants" to { inspector.inspectDrmConstantsAndProperties(selectedUuid) },
            "inspectAllMetricsSessions" to { inspector.inspectAllMetricsSessions() },
            "probeMediaDrmException" to { inspector.probeMediaDrmException() },
        ),
        "Session & Crypto" to listOf(
            "openSession" to { inspector.openSession(selectedUuid) },
            "closeSession" to { inspector.closeSession() },
            "getCryptoSession" to { inspector.getCryptoSession(selectedUuid) },
            "getPlaybackComponent" to { inspector.getPlaybackComponent(selectedUuid) },
        ),
        "Keys & Provisioning" to listOf(
            "getKeyRequest" to { inspector.getKeyRequest(selectedUuid) },
            "provideKeyResponse" to { inspector.provideKeyResponse(selectedUuid) },
            "queryKeyStatus" to { inspector.queryKeyStatus(selectedUuid) },
            "removeKeys" to { inspector.removeKeys(selectedUuid) },
            "restoreKeys" to { inspector.restoreKeys(selectedUuid) },
            "getProvisionRequest" to { inspector.getProvisionRequest(selectedUuid) },
            "provideProvisionResponse" to { inspector.provideProvisionResponse(selectedUuid) },
        ),
        "Properties, Metrics & Logs" to listOf(
            "getPropertyByteArray" to { inspector.getPropertyByteArray(selectedUuid) },
            "setPropertyByteArray" to { inspector.setPropertyByteArray(selectedUuid) },
            "setPropertyString" to { inspector.setPropertyString(selectedUuid) },
            "getMetrics" to { inspector.getMetrics(selectedUuid) },
            "getLogMessages" to { inspector.getLogMessages(selectedUuid) },
        ),
        "Offline Licenses & Secure Stops" to listOf(
            "getOfflineLicenseKeySetIds" to { inspector.getOfflineLicenseKeySetIds(selectedUuid) },
            "getOfflineLicenseState" to { inspector.getOfflineLicenseState(selectedUuid) },
            "removeOfflineLicense" to { inspector.removeOfflineLicense(selectedUuid) },
            "getSecureStopIds" to { inspector.getSecureStopIds(selectedUuid) },
            "getSecureStops" to { inspector.getSecureStops(selectedUuid) },
            "getSecureStop" to { inspector.getSecureStop(selectedUuid) },
            "removeSecureStop" to { inspector.removeSecureStop(selectedUuid) },
            "removeAllSecureStops" to { inspector.removeAllSecureStops(selectedUuid) },
            "releaseSecureStops" to { inspector.releaseSecureStops(selectedUuid) },
            "releaseAllSecureStops" to { inspector.releaseAllSecureStops(selectedUuid) },
        ),
        "Listeners" to listOf(
            "setOnEventListener" to { inspector.setOnEventListener(selectedUuid, ::appendEvent) },
            "clearOnEventListener" to { inspector.clearOnEventListener() },
            "setOnExpirationUpdateListener" to { inspector.setOnExpirationUpdateListener(selectedUuid, ::appendEvent) },
            "clearOnExpirationUpdateListener" to { inspector.clearOnExpirationUpdateListener() },
            "setOnKeyStatusChangeListener" to { inspector.setOnKeyStatusChangeListener(selectedUuid, ::appendEvent) },
            "clearOnKeyStatusChangeListener" to { inspector.clearOnKeyStatusChangeListener() },
            "setOnSessionLostStateListener" to { inspector.setOnSessionLostStateListener(selectedUuid, ::appendEvent) },
            "clearOnSessionLostStateListener" to { inspector.clearOnSessionLostStateListener() },
        ),
    )

    LabSectionCard("MediaDrm API Lab", icon = Icons.Default.Key) {
        LabChipSelector(schemes, schemes[selectedSchemeIndex], { selectedSchemeIndex = schemes.indexOf(it) }, { it.first })
        LabKeyValueRow("Active Session", activeSessionHex ?: "None", monospace = true, copyable = activeSessionHex != null)

        lastResult?.let { result ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(DroidSpacing.tileCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    LabStatusBadge("${result.operation}: ${if (result.success) "OK" else "Error/Info"}", if (result.success) LabTone.SUCCESS else LabTone.ERROR)
                    Text(result.summary, style = MaterialTheme.typography.bodySmall)
                    if (result.details.isNotEmpty()) LabKeyValueList(result.details.toList(), monospace = true)
                }
            }
        }

        operationGroups.forEach { (heading, ops) ->
            Text(heading, style = MaterialTheme.typography.labelLarge)
            LabQuickActions(*ops.map { (label, op) -> label to { execute(op); Unit } }.toTypedArray(), style = LabActionStyle.OUTLINED)
        }

        if (listenerEvents.isNotEmpty()) {
            LabLogConsole("Listener Events", listenerEvents, onClear = { listenerEvents = emptyList() })
        }
    }
}

/** Card displaying capability details and a reinspect action for a [DrmSchemeCapability]. */
@Composable
private fun DrmSchemeCard(
    capability: DrmSchemeCapability,
    onReinspect: () -> Unit,
) {
    val tone = if (capability.isSupported) LabTone.SUCCESS else LabTone.ERROR
    LabSectionCard(
        title = capability.schemeName,
        subtitle = capability.schemeUuid,
        icon = Icons.Default.Security,
        tone = tone,
        badge = { LabStatusBadge(if (capability.isSupported) "Supported" else "Unsupported", tone) },
        headerAction = {
            IconButton(onClick = onReinspect) {
                Icon(Icons.Default.Refresh, contentDescription = "Re-inspect ${capability.schemeName}")
            }
        },
    ) {
        if (capability.isSupported) {
            LabKeyValueList(
                "Security Level" to (capability.securityLevel ?: "—"),
                "Max HDCP Level" to (capability.maxHdcpLevel ?: "—"),
                "Connected HDCP" to (capability.connectedHdcpLevel ?: "—"),
                "Sessions (Open / Max)" to "${capability.openSessionCount ?: "—"} / ${capability.maxSessionCount ?: "—"}",
                "Vendor" to (capability.vendor ?: "—"),
                "Version" to (capability.version ?: "—"),
            )
        }
        if (!capability.errorMessage.isNullOrBlank()) {
            LabBanner(message = "Note: ${capability.errorMessage}", tone = LabTone.ERROR)
        }
    }
}

/** Card displaying status and catalog details for [AppMediaBrowserService] and [AppCameraPrewarmService]. */
@Composable
private fun MediaServicesStatusCard() {
    var refreshTick by remember { mutableIntStateOf(0) }
    val catalog = remember(refreshTick) { AppMediaBrowserService.buildSampleCatalog() }
    val serviceCreated = remember(refreshTick) { AppMediaBrowserService.isServiceCreated }
    val lastClient = remember(refreshTick) { AppMediaBrowserService.lastClientPackage }
    val prewarmCount = remember(refreshTick) { AppCameraPrewarmService.prewarmCount }
    val cooldownCount = remember(refreshTick) { AppCameraPrewarmService.cooldownCount }
    val lastIntentFired = remember(refreshTick) { AppCameraPrewarmService.lastCameraIntentFired }
    val prewarmState = remember(refreshTick) { AppCameraPrewarmService.lastState }

    LabSectionCard(
        title = "Platform Media Services (android.service.media)",
        subtitle = "AppMediaBrowserService & AppCameraPrewarmService",
        icon = Icons.Default.MiscellaneousServices,
        headerAction = {
            IconButton(onClick = { refreshTick += 1 }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh service status")
            }
        },
    ) {
        LabBooleanRow("MediaBrowserService Active", serviceCreated, trueLabel = "Created", falseLabel = "Idle")
        LabKeyValueList(
            "Root ID" to AppMediaBrowserService.ROOT_ID,
            "Sample Catalog Items" to "${catalog.size} (${catalog.joinToString { it.description.title?.toString() ?: it.mediaId.orEmpty() }})",
            "Last Browser Client" to (lastClient ?: "None"),
            "CameraPrewarm State" to prewarmState,
            "Prewarm / Cooldown Count" to "$prewarmCount / $cooldownCount",
            "Last Intent Fired" to (lastIntentFired?.toString() ?: "N/A"),
        )
    }
}
