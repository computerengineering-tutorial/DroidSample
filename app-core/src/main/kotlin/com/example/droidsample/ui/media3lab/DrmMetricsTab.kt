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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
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
    var metricsInfo by remember {
        mutableStateOf<PlaybackSessionMetricsInfo>(inspector.inspectPlaybackSessionMetrics())
    }
    var generatedLogSessionId by remember { mutableStateOf<String?>(null) }
    var drmSchemes by remember {
        mutableStateOf<List<DrmSchemeCapability>>(inspector.inspectAllSchemes())
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "MediaMetricsManager (LogSessionId)",
                subtitle = "MediaDrm & MediaMetrics inspection",
                icon = Icons.Default.Analytics,
                headerAction = {
                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = "Re-inspect All",
                                icon = Icons.Default.Refresh,
                                style = LabActionStyle.OUTLINED,
                                onClick = {
                                    metricsInfo = inspector.inspectPlaybackSessionMetrics()
                                    drmSchemes = inspector.inspectAllSchemes()
                                },
                            ),
                        ),
                    )
                },
            ) {
                LabBooleanRow(
                    label = "Supported",
                    enabled = metricsInfo.isSupported,
                    trueLabel = "Yes (API ${Build.VERSION.SDK_INT})",
                    falseLabel = "No",
                )
                LabKeyValueRow(
                    label = "Session LogSessionId",
                    value = metricsInfo.logSessionId ?: "—",
                    monospace = true,
                    copyable = metricsInfo.logSessionId != null,
                )
                metricsInfo.note?.takeIf { it.isNotBlank() }?.let { note ->
                    LabBanner(message = note, tone = LabTone.INFO)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = "Create New LogSessionId",
                                style = LabActionStyle.FILLED,
                                onClick = {
                                    generatedLogSessionId = inspector.createLogSessionId()?.stringId
                                        ?: "Unavailable"
                                },
                            ),
                        ),
                    )
                    generatedLogSessionId?.let { generated ->
                        LabKeyValueRow(
                            label = "Generated ID",
                            value = generated,
                            monospace = true,
                            copyable = true,
                        )
                    }
                } else {
                    LabBanner(
                        message = "LogSessionId generation requires Android 12+ (API 31).",
                        tone = LabTone.WARNING,
                    )
                }
            }
        }

        drmSchemes.forEachIndexed { index, scheme ->
            item(key = scheme.schemeUuid) {
                DrmSchemeCard(
                    capability = scheme,
                    onReinspect = {
                        val refreshed = inspector.inspectScheme(
                            schemeName = scheme.schemeName,
                            schemeUuid = UUID.fromString(scheme.schemeUuid),
                        )
                        drmSchemes = drmSchemes.toMutableList().also { list ->
                            list[index] = refreshed
                        }
                    },
                )
            }
        }

        item {
            MediaDrmApiLabCard(inspector = inspector)
        }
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

    fun drmAction(label: String, block: () -> DrmOperationResult): LabAction =
        LabAction(
            label = label,
            style = LabActionStyle.OUTLINED,
            onClick = { execute(block) },
        )

    LabSectionCard(
        title = "MediaDrm API Lab",
        icon = Icons.Default.Key,
    ) {
        LabChipSelector(
            options = schemes,
            selected = schemes[selectedSchemeIndex],
            onSelect = { selectedSchemeIndex = schemes.indexOf(it) },
            labelProvider = { it.first },
        )

        LabKeyValueRow(
            label = "Active Session",
            value = activeSessionHex ?: "None",
            monospace = true,
            copyable = activeSessionHex != null,
        )

        lastResult?.let { result ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(DroidSpacing.tileCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                ) {
                    LabStatusBadge(
                        text = "${result.operation}: ${if (result.success) "OK" else "Error/Info"}",
                        tone = if (result.success) LabTone.SUCCESS else LabTone.ERROR,
                    )
                    Text(result.summary, style = MaterialTheme.typography.bodySmall)
                    result.details.forEach { (k, v) ->
                        LabKeyValueRow(label = k, value = v, monospace = true)
                    }
                }
            }
        }

        Text("Platform & Capabilities", style = MaterialTheme.typography.labelLarge)
        LabActionRow(
            actions = listOf(
                drmAction("getSupportedCryptoSchemes") { inspector.getSupportedCryptoSchemes() },
                drmAction("getMaxSecurityLevel") { inspector.getMaxSecurityLevel() },
                drmAction("requiresSecureDecoder") { inspector.requiresSecureDecoder(selectedUuid) },
            ),
        )

        Text("Session & Crypto", style = MaterialTheme.typography.labelLarge)
        LabActionRow(
            actions = listOf(
                drmAction("openSession") { inspector.openSession(selectedUuid) },
                drmAction("closeSession") { inspector.closeSession() },
                drmAction("getCryptoSession") { inspector.getCryptoSession(selectedUuid) },
                drmAction("getPlaybackComponent") { inspector.getPlaybackComponent(selectedUuid) },
            ),
        )

        Text("Keys & Provisioning", style = MaterialTheme.typography.labelLarge)
        LabActionRow(
            actions = listOf(
                drmAction("getKeyRequest") { inspector.getKeyRequest(selectedUuid) },
                drmAction("provideKeyResponse") { inspector.provideKeyResponse(selectedUuid) },
                drmAction("queryKeyStatus") { inspector.queryKeyStatus(selectedUuid) },
                drmAction("removeKeys") { inspector.removeKeys(selectedUuid) },
                drmAction("restoreKeys") { inspector.restoreKeys(selectedUuid) },
                drmAction("getProvisionRequest") { inspector.getProvisionRequest(selectedUuid) },
                drmAction("provideProvisionResponse") { inspector.provideProvisionResponse(selectedUuid) },
            ),
        )

        Text("Properties, Metrics & Logs", style = MaterialTheme.typography.labelLarge)
        LabActionRow(
            actions = listOf(
                drmAction("getPropertyByteArray") { inspector.getPropertyByteArray(selectedUuid) },
                drmAction("setPropertyByteArray") { inspector.setPropertyByteArray(selectedUuid) },
                drmAction("setPropertyString") { inspector.setPropertyString(selectedUuid) },
                drmAction("getMetrics") { inspector.getMetrics(selectedUuid) },
                drmAction("getLogMessages") { inspector.getLogMessages(selectedUuid) },
            ),
        )

        Text("Offline Licenses & Secure Stops", style = MaterialTheme.typography.labelLarge)
        LabActionRow(
            actions = listOf(
                drmAction("getOfflineLicenseKeySetIds") { inspector.getOfflineLicenseKeySetIds(selectedUuid) },
                drmAction("getOfflineLicenseState") { inspector.getOfflineLicenseState(selectedUuid) },
                drmAction("removeOfflineLicense") { inspector.removeOfflineLicense(selectedUuid) },
                drmAction("getSecureStopIds") { inspector.getSecureStopIds(selectedUuid) },
                drmAction("getSecureStops") { inspector.getSecureStops(selectedUuid) },
                drmAction("getSecureStop") { inspector.getSecureStop(selectedUuid) },
                drmAction("removeSecureStop") { inspector.removeSecureStop(selectedUuid) },
                drmAction("removeAllSecureStops") { inspector.removeAllSecureStops(selectedUuid) },
                drmAction("releaseSecureStops") { inspector.releaseSecureStops(selectedUuid) },
                drmAction("releaseAllSecureStops") { inspector.releaseAllSecureStops(selectedUuid) },
            ),
        )

        Text("Listeners", style = MaterialTheme.typography.labelLarge)
        LabActionRow(
            actions = listOf(
                drmAction("setOnEventListener") { inspector.setOnEventListener(selectedUuid, ::appendEvent) },
                drmAction("clearOnEventListener") { inspector.clearOnEventListener() },
                drmAction("setOnExpirationUpdateListener") {
                    inspector.setOnExpirationUpdateListener(selectedUuid, ::appendEvent)
                },
                drmAction("clearOnExpirationUpdateListener") { inspector.clearOnExpirationUpdateListener() },
                drmAction("setOnKeyStatusChangeListener") {
                    inspector.setOnKeyStatusChangeListener(selectedUuid, ::appendEvent)
                },
                drmAction("clearOnKeyStatusChangeListener") { inspector.clearOnKeyStatusChangeListener() },
                drmAction("setOnSessionLostStateListener") {
                    inspector.setOnSessionLostStateListener(selectedUuid, ::appendEvent)
                },
                drmAction("clearOnSessionLostStateListener") { inspector.clearOnSessionLostStateListener() },
            ),
        )

        if (listenerEvents.isNotEmpty()) {
            LabLogConsole(
                title = "Listener Events",
                logs = listenerEvents,
                onClear = { listenerEvents = emptyList() },
            )
        }
    }
}

/** Card displaying capability details and a reinspect action for a [DrmSchemeCapability]. */
@Composable
private fun DrmSchemeCard(
    capability: DrmSchemeCapability,
    onReinspect: () -> Unit,
) {
    LabSectionCard(
        title = capability.schemeName,
        subtitle = capability.schemeUuid,
        icon = Icons.Default.Security,
        tone = if (capability.isSupported) LabTone.SUCCESS else LabTone.ERROR,
        badge = {
            LabStatusBadge(
                text = if (capability.isSupported) "Supported" else "Unsupported",
                tone = if (capability.isSupported) LabTone.SUCCESS else LabTone.ERROR,
            )
        },
        headerAction = {
            IconButton(onClick = onReinspect) {
                Icon(Icons.Default.Refresh, contentDescription = "Re-inspect ${capability.schemeName}")
            }
        },
    ) {
        if (capability.isSupported) {
            LabKeyValueRow("Security Level", capability.securityLevel ?: "—")
            LabKeyValueRow("Max HDCP Level", capability.maxHdcpLevel ?: "—")
            LabKeyValueRow("Connected HDCP", capability.connectedHdcpLevel ?: "—")
            LabKeyValueRow(
                "Sessions (Open / Max)",
                "${capability.openSessionCount ?: "—"} / ${capability.maxSessionCount ?: "—"}",
            )
            LabKeyValueRow("Vendor", capability.vendor ?: "—")
            LabKeyValueRow("Version", capability.version ?: "—")
        }

        if (!capability.errorMessage.isNullOrBlank()) {
            LabBanner(
                message = "Note: ${capability.errorMessage}",
                tone = LabTone.ERROR,
            )
        }
    }
}
