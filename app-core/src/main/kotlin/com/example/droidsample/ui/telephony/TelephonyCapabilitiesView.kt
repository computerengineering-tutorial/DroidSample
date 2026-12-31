package com.example.droidsample.ui.telephony

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.telephony.TelephonyCapabilitiesSnapshot
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Displays hardware, modem, per-slot SIM/modem state, radio activity, carrier IDs,
 * and MMS/hardware metadata from [TelephonyCapabilitiesSnapshot].
 */
@Composable
fun TelephonyCapabilitiesView(
    snapshot: TelephonyCapabilitiesSnapshot,
    hasTelephonyHardware: Boolean,
    hasReadPhoneStatePermission: Boolean,
    slotModemStates: Map<Int, Boolean>,
    carrierRestrictionStatus: String,
    subscriptionScopedOperator: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Modem & Hardware Capabilities",
                subtitle = "Hardware: ${if (hasTelephonyHardware) "Present" else "Absent"} • Phone State Perm: ${if (hasReadPhoneStatePermission) "Granted" else "Missing"}",
                icon = Icons.Default.Info,
                headerAction = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Capabilities")
                    }
                },
                metrics = listOf(
                    LabMetric("Telephony HW", if (hasTelephonyHardware) "Present" else "Absent", tone = if (hasTelephonyHardware) LabTone.SUCCESS else LabTone.ERROR),
                    LabMetric("Phone State", if (hasReadPhoneStatePermission) "Granted" else "Missing", tone = if (hasReadPhoneStatePermission) LabTone.SUCCESS else LabTone.WARNING),
                    LabMetric("Modems", "${snapshot.activeModemCount}/${snapshot.supportedModemCount}", tone = LabTone.INFO),
                    LabMetric("SIM State", snapshot.simStateLabel, tone = LabTone.PRIMARY),
                ),
            )
        }

        item {
            LabSectionCard(title = "Modem & SIM Slot Telemetry") {
                val slotEntries = if (snapshot.slotSimStates.isNotEmpty() || slotModemStates.isNotEmpty()) {
                    (snapshot.slotSimStates.keys + slotModemStates.keys).sorted().map { slot ->
                        val simState = snapshot.slotSimStates[slot] ?: "Unknown"
                        val modemText = when (slotModemStates[slot]) {
                            true -> "Modem ON"
                            false -> "Modem OFF"
                            null -> "Unknown"
                        }
                        "Slot $slot" to "$simState ($modemText)"
                    }
                } else {
                    emptyList()
                }
                LabKeyValueList(
                    "Active / Supported Modems" to "${snapshot.activeModemCount} / ${snapshot.supportedModemCount}",
                    "Phone Type" to snapshot.phoneTypeLabel,
                    "SIM State" to snapshot.simStateLabel,
                    "ICC Card Present" to if (snapshot.hasIccCard) "Yes" else "No",
                    "Call State" to snapshot.callStateLabel,
                    "Data Activity" to snapshot.dataActivityLabel,
                    "Data / Voice Network Type" to "${snapshot.dataNetworkType} / ${snapshot.voiceNetworkType}",
                    "Carrier Restriction (API 34+)" to carrierRestrictionStatus,
                    monospace = true,
                )
                if (slotEntries.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Per-Slot States", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    LabKeyValueList(slotEntries, monospace = true)
                }
            }
        }

        item {
            LabSectionCard(title = "Radio & Accessibility Flags") {
                LabBooleanList(
                    "Telephony HW" to snapshot.hasTelephonyHardware,
                    "Voice" to snapshot.isVoiceCapable,
                    "SMS" to snapshot.isSmsCapable,
                    "Data Capable" to snapshot.isDataCapable,
                    "Data Enabled" to snapshot.isDataEnabled,
                    "Data Allowed" to snapshot.isDataConnectionAllowed,
                    "Data Roaming" to snapshot.isDataRoamingEnabled,
                    "World Phone" to snapshot.isWorldPhone,
                    "Concurrent Voice+Data" to snapshot.isConcurrentVoiceAndDataSupported,
                    "Manual Net Select" to snapshot.isManualNetworkSelectionAllowed,
                    "HAC" to snapshot.isHearingAidCompatibilitySupported,
                    "TTY" to snapshot.isTtyModeSupported,
                    "RTT" to snapshot.isRttSupported,
                    trueLabel = "YES",
                    falseLabel = "NO",
                )
            }
        }

        item {
            LabCollapsibleSection(title = "Carrier, MMS & Hardware Metadata", initialExpanded = true) {
                LabKeyValueList(
                    "SIM Operator" to snapshot.simOperator.ifEmpty { "N/A" },
                    "SIM Operator Name" to snapshot.simOperatorName.ifEmpty { "N/A" },
                    "Scoped Sub Operator" to (subscriptionScopedOperator ?: "N/A"),
                    "Carrier ID" to "${snapshot.simCarrierId}",
                    "Carrier ID Name" to snapshot.simCarrierIdName.ifEmpty { "N/A" },
                    "Visual Voicemail Pkg" to (snapshot.visualVoicemailPackageName ?: "N/A"),
                    "MMS User-Agent" to (snapshot.mmsUserAgent ?: "N/A"),
                    "MMS UAProf URL" to (snapshot.mmsUaProfUrl ?: "N/A"),
                    "TAC (Type Allocation)" to (snapshot.typeAllocationCode ?: "N/A"),
                    "Manufacturer Code" to (snapshot.manufacturerCode ?: "N/A"),
                    "Emergency Numbers" to "${snapshot.emergencyNumberCount}",
                    "Allowed Net Types (User)" to "0x${snapshot.allowedNetworkTypesUser.toString(16)}",
                    "Allowed Net Types (Carrier)" to "0x${snapshot.allowedNetworkTypesCarrier.toString(16)}",
                    monospace = true,
                    copyable = true,
                )
            }
        }
    }
}
