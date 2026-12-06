package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.telephonypro.EmergencyNumberInspectionResult
import com.example.droidsample.telephonypro.MbmsAndEmergencyLab
import com.example.droidsample.telephonypro.MbmsConfigSnapshot
import com.example.droidsample.telephonypro.MbmsDownloadLifecycleSummary
import com.example.droidsample.telephonypro.MbmsDownloadRequestPreview
import com.example.droidsample.telephonypro.MbmsGroupCallSnapshot
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab for inspecting [android.telephony.emergency.EmergencyNumber] lists (API 29+) and
 * [android.telephony.MbmsDownloadSession] / [android.telephony.MbmsStreamingSession] /
 * [android.telephony.mbms.DownloadRequest] capabilities (API 28+).
 */
@Composable
internal fun MbmsEmergencyTab(
    lab: MbmsAndEmergencyLab,
    modifier: Modifier = Modifier,
) {
    var emergencyResult by remember { mutableStateOf<EmergencyNumberInspectionResult?>(null) }
    var mbmsSnapshot by remember { mutableStateOf<MbmsConfigSnapshot?>(null) }
    var groupCallSnapshot by remember { mutableStateOf<MbmsGroupCallSnapshot?>(null) }
    var streamingProbeStatus by remember { mutableStateOf<String?>(null) }
    var sourceUriInput by rememberSaveable { mutableStateOf("https://example.com/mbms/content.bin") }
    var destUriInput by rememberSaveable { mutableStateOf("file:///data/local/tmp/mbms_out.bin") }
    var requestPreview by remember { mutableStateOf<MbmsDownloadRequestPreview?>(null) }
    var downloadLifecycle by remember { mutableStateOf<MbmsDownloadLifecycleSummary?>(null) }

    LaunchedEffect(Unit) {
        if (emergencyResult == null) emergencyResult = lab.inspectEmergencyNumbers()
        if (mbmsSnapshot == null) mbmsSnapshot = lab.inspectMbmsCapabilities()
        if (groupCallSnapshot == null) groupCallSnapshot = lab.inspectMbmsGroupCallAndDownloadListeners()
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "MBMS Broadcast & Streaming Lab",
                subtitle = "MbmsDownloadSession, MbmsStreamingSession & DownloadRequest (API 28+)",
            ) {
                LabQuickActions("Probe MBMS Middleware & Limits" to { mbmsSnapshot = lab.inspectMbmsCapabilities() }, style = LabActionStyle.OUTLINED)
                mbmsSnapshot?.let { snap ->
                    LabBooleanRow("API 28+ Supported", snap.isApi28Supported, trueLabel = "YES", falseLabel = "NO")
                    LabKeyValueList(
                        "Max Announcement Size" to (snap.maxServiceAnnouncementSizeBytes?.let { "$it B" } ?: "N/A"),
                        "Max App Intent Size" to (snap.maxAppIntentSizeBytes?.let { "$it B" } ?: "N/A"),
                        "Max Dest URI Size" to (snap.maxDestinationUriSizeBytes?.let { "$it B" } ?: "N/A"),
                        "Download Session" to snap.downloadSessionStatus,
                        "Streaming Session" to snap.streamingSessionStatus,
                        monospace = true,
                    )
                }
                LabQuickActions("Probe StreamingService & Callback" to { streamingProbeStatus = lab.probeStreamingSessionLifecycle() }, style = LabActionStyle.OUTLINED)
                streamingProbeStatus?.let { LabBanner(it) }

                HorizontalDivider()
                Text("DownloadRequest.Builder Inspector", style = MaterialTheme.typography.titleSmall)
                LabTextField(value = sourceUriInput, onValueChange = { sourceUriInput = it }, label = "Source URI")
                LabTextField(value = destUriInput, onValueChange = { destUriInput = it }, label = "Destination File URI")
                LabQuickActions(
                    "Build & Serialize DownloadRequest" to {
                        requestPreview = lab.buildAndInspectDownloadRequest(
                            sourceUriText = sourceUriInput,
                            destinationUriText = destUriInput,
                            subId = SubscriptionManager.getDefaultSubscriptionId(),
                        )
                    },
                    style = LabActionStyle.FILLED,
                )
                requestPreview?.let { preview ->
                    if (preview.errorMessage != null) {
                        LabBanner(preview.errorMessage, tone = LabTone.ERROR)
                    } else {
                        LabBooleanRow("Round-Trip Verified", preview.roundTripVerified, trueLabel = "YES", falseLabel = "NO")
                        LabKeyValueList(
                            "Subscription ID" to "${preview.subscriptionId}",
                            "Serialized Size" to "${preview.serializedByteCount} bytes",
                            monospace = true,
                        )
                    }
                }
                LabQuickActions(
                    "Probe DownloadSession Lifecycle & Constants" to {
                        downloadLifecycle = lab.probeDownloadSessionLifecycle(sourceUriInput, destUriInput)
                    },
                    style = LabActionStyle.OUTLINED,
                )
                downloadLifecycle?.let { dl ->
                    LabKeyValueList(
                        "Default Temp Dir" to dl.defaultTempDirName,
                        "Lifecycle Status" to dl.lifecycleStatus,
                        "EXTRA_MBMS_*" to dl.extrasSummary,
                        "RESULT_* Codes" to dl.resultCodesSummary,
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "MBMS GroupCall & Download Listeners",
                subtitle = "MbmsGroupCallSession (API 29+), GroupCallCallback & FileServiceInfo",
            ) {
                LabQuickActions("Probe GroupCall & Download Listeners" to { groupCallSnapshot = lab.inspectMbmsGroupCallAndDownloadListeners() }, style = LabActionStyle.OUTLINED)
                groupCallSnapshot?.let { gc ->
                    LabBooleanRow("API 29+ Supported", gc.isApi29Supported, trueLabel = "YES", falseLabel = "NO")
                    LabKeyValueList(
                        listOf(
                            "GroupCall Session" to gc.groupCallSessionStatus,
                            "Download Listeners" to gc.downloadListenerStatus,
                            "FileServiceInfo" to gc.fileServiceInfoSummary,
                        ) + gc.groupCallCallbackEvents.mapIndexed { index, event -> "Event #${index + 1}" to event },
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "Emergency Number Inspector",
                subtitle = "TelephonyManager.getEmergencyNumberList() (API 29+)",
            ) {
                LabQuickActions("Refresh Emergency Number List" to { emergencyResult = lab.inspectEmergencyNumbers() }, style = LabActionStyle.FILLED)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    LabBanner("EmergencyNumber list inspection requires Android 10 (API 29+).")
                }
                emergencyResult?.errorMessage?.let { LabBanner(it, tone = LabTone.ERROR) }
            }
        }

        val entries = emergencyResult?.entries.orEmpty()
        if (entries.isNotEmpty()) {
            item { Text("Discovered Emergency Numbers (${entries.size})", style = MaterialTheme.typography.titleMedium) }
            items(entries.take(30), key = { "${it.categoryKey}_${it.number}_${it.countryIso}_${it.mnc}" }) { entry ->
                LabInfoSection(
                    "${entry.number} (${entry.countryIso})",
                    *buildList {
                        add("Categories" to entry.categories.joinToString(", "))
                        add("Sources" to entry.sources.joinToString(", "))
                        if (entry.urns.isNotEmpty()) add("URNs" to entry.urns.joinToString(", "))
                    }.toTypedArray(),
                    subtitle = "Routing: ${entry.routingLabel} • MNC: ${entry.mnc}",
                    monospace = true,
                )
            }
        }
    }
}
