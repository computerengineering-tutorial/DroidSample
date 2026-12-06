package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephonypro.EmergencyNumberInspectionResult
import com.example.droidsample.telephonypro.MbmsAndEmergencyLab
import com.example.droidsample.telephonypro.MbmsConfigSnapshot
import com.example.droidsample.telephonypro.MbmsDownloadLifecycleSummary
import com.example.droidsample.telephonypro.MbmsDownloadRequestPreview
import com.example.droidsample.telephonypro.MbmsGroupCallSnapshot

/**
 * Tab for inspecting [android.telephony.emergency.EmergencyNumber] lists (API 29+) and
 * [android.telephony.MbmsDownloadSession] / [android.telephony.MbmsStreamingSession] /
 * [android.telephony.mbms.DownloadRequest] capabilities (API 28+).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MbmsEmergencyTab(
    lab: MbmsAndEmergencyLab,
    modifier: Modifier = Modifier
) {
    var emergencyResult by remember { mutableStateOf<EmergencyNumberInspectionResult?>(null) }
    var mbmsSnapshot by remember { mutableStateOf<MbmsConfigSnapshot?>(null) }
    var groupCallSnapshot by remember { mutableStateOf<MbmsGroupCallSnapshot?>(null) }
    var sourceUriInput by rememberSaveable { mutableStateOf("https://example.com/mbms/content.bin") }
    var destUriInput by rememberSaveable { mutableStateOf("file:///data/local/tmp/mbms_out.bin") }
    var requestPreview by remember { mutableStateOf<MbmsDownloadRequestPreview?>(null) }
    var downloadLifecycle by remember { mutableStateOf<MbmsDownloadLifecycleSummary?>(null) }

    LaunchedEffect(Unit) {
        if (emergencyResult == null) {
            emergencyResult = lab.inspectEmergencyNumbers()
        }
        if (mbmsSnapshot == null) {
            mbmsSnapshot = lab.inspectMbmsCapabilities()
        }
        if (groupCallSnapshot == null) {
            groupCallSnapshot = lab.inspectMbmsGroupCallAndDownloadListeners()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "MBMS Broadcast & Streaming Lab",
                subtitle = "MbmsDownloadSession, MbmsStreamingSession & DownloadRequest (API 28+)"
            ) {
                OutlinedButton(
                    onClick = { mbmsSnapshot = lab.inspectMbmsCapabilities() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probe MBMS Middleware & Limits")
                }

                mbmsSnapshot?.let { snap ->
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BooleanFlagChip("API 28+ Supported", snap.isApi28Supported)
                    }
                    KeyValueRow(
                        label = "Max Announcement Size",
                        value = snap.maxServiceAnnouncementSizeBytes?.let { "$it B" } ?: "N/A",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "Max App Intent Size",
                        value = snap.maxAppIntentSizeBytes?.let { "$it B" } ?: "N/A",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "Max Dest URI Size",
                        value = snap.maxDestinationUriSizeBytes?.let { "$it B" } ?: "N/A",
                        monospace = true
                    )
                    KeyValueRow("Download Session", snap.downloadSessionStatus)
                    KeyValueRow("Streaming Session", snap.streamingSessionStatus)
                }

                var streamingProbeStatus by remember { mutableStateOf<String?>(null) }
                OutlinedButton(
                    onClick = { streamingProbeStatus = lab.probeStreamingSessionLifecycle() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probe StreamingService & Callback")
                }
                streamingProbeStatus?.let { InfoBanner(it) }

                HorizontalDivider()
                Text(
                    text = "DownloadRequest.Builder Inspector",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = sourceUriInput,
                    onValueChange = { sourceUriInput = it },
                    label = { Text("Source URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = destUriInput,
                    onValueChange = { destUriInput = it },
                    label = { Text("Destination File URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        requestPreview = lab.buildAndInspectDownloadRequest(
                            sourceUriText = sourceUriInput,
                            destinationUriText = destUriInput,
                            subId = SubscriptionManager.getDefaultSubscriptionId()
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Build & Serialize DownloadRequest")
                }

                requestPreview?.let { preview ->
                    if (preview.errorMessage != null) {
                        ErrorBanner(preview.errorMessage)
                    } else {
                        BooleanFlagChip("Round-Trip Verified", preview.roundTripVerified)
                        KeyValueRow("Subscription ID", preview.subscriptionId.toString(), monospace = true)
                        KeyValueRow("Serialized Size", "${preview.serializedByteCount} bytes", monospace = true)
                    }
                }

                OutlinedButton(
                    onClick = {
                        downloadLifecycle = lab.probeDownloadSessionLifecycle(sourceUriInput, destUriInput)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probe DownloadSession Lifecycle & Constants")
                }

                downloadLifecycle?.let { dl ->
                    KeyValueRow("Default Temp Dir", dl.defaultTempDirName, monospace = true)
                    KeyValueRow("Lifecycle Status", dl.lifecycleStatus)
                    KeyValueRow("EXTRA_MBMS_*", dl.extrasSummary, monospace = true)
                    KeyValueRow("RESULT_* Codes", dl.resultCodesSummary, monospace = true)
                }
            }
        }

        item {
            SectionCard(
                title = "MBMS GroupCall & Download Listeners",
                subtitle = "MbmsGroupCallSession (API 29+), GroupCallCallback & FileServiceInfo"
            ) {
                OutlinedButton(
                    onClick = { groupCallSnapshot = lab.inspectMbmsGroupCallAndDownloadListeners() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probe GroupCall & Download Listeners")
                }
                groupCallSnapshot?.let { gc ->
                    BooleanFlagChip("API 29+ Supported", gc.isApi29Supported)
                    KeyValueRow("GroupCall Session", gc.groupCallSessionStatus)
                    KeyValueRow("Download Listeners", gc.downloadListenerStatus)
                    KeyValueRow("FileServiceInfo", gc.fileServiceInfoSummary)
                    gc.groupCallCallbackEvents.forEachIndexed { index, event ->
                        KeyValueRow("Event #${index + 1}", event, monospace = true)
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Emergency Number Inspector",
                subtitle = "TelephonyManager.getEmergencyNumberList() (API 29+)"
            ) {
                Button(
                    onClick = { emergencyResult = lab.inspectEmergencyNumbers() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Emergency Number List")
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    InfoBanner("EmergencyNumber list inspection requires Android 10 (API 29+).")
                }
                emergencyResult?.errorMessage?.let { err ->
                    ErrorBanner(err)
                }
            }
        }

        val entries = emergencyResult?.entries.orEmpty()
        if (entries.isNotEmpty()) {
            item {
                Text(
                    text = "Discovered Emergency Numbers (${entries.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(
                items = entries.take(30),
                key = { "${it.categoryKey}_${it.number}_${it.countryIso}_${it.mnc}" }
            ) { entry ->
                SectionCard(
                    title = "${entry.number} (${entry.countryIso})",
                    subtitle = "Routing: ${entry.routingLabel} • MNC: ${entry.mnc}"
                ) {
                    KeyValueRow("Categories", entry.categories.joinToString(", "))
                    KeyValueRow("Sources", entry.sources.joinToString(", "))
                    if (entry.urns.isNotEmpty()) {
                        KeyValueRow("URNs", entry.urns.joinToString(", "), monospace = true)
                    }
                }
            }
        }
    }
}
