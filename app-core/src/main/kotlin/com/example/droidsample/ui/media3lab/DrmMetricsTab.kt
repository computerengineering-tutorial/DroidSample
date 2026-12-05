package com.example.droidsample.ui.media3lab

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
