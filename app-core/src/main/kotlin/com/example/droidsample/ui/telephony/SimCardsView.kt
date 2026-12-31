package com.example.droidsample.ui.telephony

import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionPlan
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephony.CarrierConfigHelper
import com.example.droidsample.telephony.CarrierConfigSummary
import com.example.droidsample.telephony.NrCarrierConfig
import com.example.droidsample.telephony.SimSlotMonitor
import com.example.droidsample.telephony.SimSubscriptionData
import com.example.droidsample.telephony.SubscriptionsState
import com.example.droidsample.telephony.TelephonyCapabilityChecker
import com.example.droidsample.telephony.VoiceAndWifiCallingConfig
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Per-subscription verification, slot mapping, and carrier plan details for display in [SimSubscriptionCard].
 */
data class SimSubscriptionDetails(
    val isActive: Boolean = false,
    val isValidAndUsable: Boolean = false,
    val resolvedSlotIndex: Int = -1,
    val slotSubscriptionIds: List<Int> = emptyList(),
    val plans: List<SubscriptionPlan> = emptyList(),
)

/**
 * Displays a multi-SIM status summary and a list of active, opportunistic, and accessible SIM subscription cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimCardsView(
    subscriptionsState: SubscriptionsState,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
    opportunisticSubscriptions: List<SimSubscriptionData> = subscriptionsState.opportunisticSubscriptions,
    accessibleSubscriptions: List<SimSubscriptionData> = emptyList(),
    hasPhoneStatePermission: Boolean = subscriptionsState.hasPermission,
    hasPhoneNumbersPermission: Boolean = false,
    subscriptionDetailsById: Map<Int, SimSubscriptionDetails> = emptyMap(),
) {
    val context = LocalContext.current
    val simSlotMonitor = remember(context) { SimSlotMonitor(context) }
    val slotSnapshots by remember(simSlotMonitor, hasPhoneStatePermission) {
        simSlotMonitor.observeSimSlots()
    }.collectAsState(initial = emptyList())
    val capabilityMatrix = remember(context, hasPhoneStatePermission, hasPhoneNumbersPermission) {
        TelephonyCapabilityChecker.inspect(context)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = if (subscriptionsState.isMultiSimSupported) "Multi-SIM Device (Dual SIM)" else "Single SIM Device",
                subtitle = "${subscriptionsState.activeSubscriptionCount} / ${subscriptionsState.maxSubscriptionCount} active subscription(s) detected",
                icon = Icons.Default.SimCard,
                headerAction = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
                metrics = listOf(
                    LabMetric("Active SIMs", "${subscriptionsState.activeSubscriptionCount}", tone = LabTone.PRIMARY),
                    LabMetric("Opportunistic", "${opportunisticSubscriptions.size}", tone = LabTone.INFO),
                    LabMetric("Accessible eSIM", "${accessibleSubscriptions.size}", tone = LabTone.INFO),
                    LabMetric("Phone State", if (hasPhoneStatePermission) "Granted" else "Missing", tone = if (hasPhoneStatePermission) LabTone.SUCCESS else LabTone.ERROR),
                ),
            )
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LabStatusBadge("READ_PHONE_STATE: ${if (hasPhoneStatePermission) "OK" else "NO"}", tone = if (hasPhoneStatePermission) LabTone.SUCCESS else LabTone.NEUTRAL)
                LabStatusBadge("READ_PHONE_NUMBERS: ${if (hasPhoneNumbersPermission) "OK" else "NO"}", tone = if (hasPhoneNumbersPermission) LabTone.SUCCESS else LabTone.NEUTRAL)
            }
        }

        item {
            LabCollapsibleSection(
                title = "Telephony Capability Matrix",
                subtitle = "API ${capabilityMatrix.apiLevel} • Live permissions, roles & hardware",
                initialExpanded = false,
            ) {
                LabBooleanList(
                    "Telephony Hardware" to capabilityMatrix.hasTelephonyHardware,
                    "eSIM (eUICC)" to capabilityMatrix.hasEuiccFeature,
                    "Can Inspect SIMs" to capabilityMatrix.canInspectSubscriptions,
                    "Can Scan Cell Towers" to capabilityMatrix.canScanCellTowers,
                    "Can Place Direct Calls" to capabilityMatrix.canPlaceDirectCalls,
                    "Can Write SMS DB (Default SMS)" to capabilityMatrix.canWriteSmsDatabase,
                    "Default Dialer Role" to capabilityMatrix.isDefaultDialer,
                    "Default SMS Role" to capabilityMatrix.isDefaultSmsApp,
                    "Carrier Privileges" to capabilityMatrix.hasCarrierPrivileges,
                    "Restricted IDs (IMEI/IMSI)" to capabilityMatrix.canReadRestrictedIdentifiers,
                    trueLabel = "YES",
                    falseLabel = "NO",
                )
            }
        }

        if (slotSnapshots.isNotEmpty()) {
            item {
                LabCollapsibleSection(
                    title = "Live SIM Slot Snapshots (${slotSnapshots.size})",
                    subtitle = "SubscriptionInfo + scoped TelephonyManager",
                    initialExpanded = false,
                ) {
                    slotSnapshots.forEachIndexed { idx, snap ->
                        if (idx > 0) HorizontalDivider()
                        LabKeyValueList(
                            "Slot" to "${snap.subscription.displaySlotNumber} (SubId ${snap.subscription.subscriptionId})",
                            "SIM Ready" to if (snap.isSimReady) "READY" else "State ${snap.simState}",
                            "Network Operator" to (snap.scopedNetworkOperatorName ?: "N/A"),
                            "Network PLMN" to (snap.scopedNetworkOperatorNumeric ?: "N/A"),
                            "Default Role Assigned" to if (snap.hasAnyDefaultRole) "Yes" else "No",
                            monospace = true,
                        )
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "Default Subscription Routing & Limits", initialExpanded = false) {
                LabKeyValueList(
                    "Max Subscription Slots" to "${subscriptionsState.maxSubscriptionCount}",
                    "Default Sub ID" to formatSubscriptionId(subscriptionsState.defaultSubId),
                    "Default Voice Sub ID" to formatSubscriptionId(subscriptionsState.defaultVoiceSubId),
                    "Default SMS Sub ID" to formatSubscriptionId(subscriptionsState.defaultSmsSubId),
                    "Default Data Sub ID" to formatSubscriptionId(subscriptionsState.defaultDataSubId),
                    "Active Data Sub ID" to formatSubscriptionId(subscriptionsState.activeDataSubId),
                    monospace = true,
                )
            }
        }

        if (!subscriptionsState.hasPermission) {
            item {
                LabEmptyState(
                    icon = Icons.Default.SimCard,
                    title = "READ_PHONE_STATE Required",
                    subtitle = "Grant phone state permission to inspect active SIM subscriptions, carrier details, and slot allocations.",
                    actionLabel = "Grant Permission",
                    onAction = onRequestPermission,
                )
            }
        }

        if (subscriptionsState.hasPermission && subscriptionsState.activeSubscriptions.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.SimCard,
                    title = "No Active SIM Subscriptions Found",
                    subtitle = "Insert a physical SIM card or activate an eSIM profile in System Settings.",
                )
            }
        }

        items(subscriptionsState.activeSubscriptions) { sim ->
            val carrierConfig = remember(sim.subscriptionId) { CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId) }
            SimSubscriptionCard(
                sim = sim,
                config = carrierConfig,
                details = subscriptionDetailsById[sim.subscriptionId] ?: SimSubscriptionDetails(),
            )
        }

        if (opportunisticSubscriptions.isNotEmpty()) {
            item {
                Text("Opportunistic Subscriptions (${opportunisticSubscriptions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            items(opportunisticSubscriptions) { sim ->
                val carrierConfig = remember(sim.subscriptionId) { CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId) }
                SimSubscriptionCard(sim = sim, config = carrierConfig, details = subscriptionDetailsById[sim.subscriptionId] ?: SimSubscriptionDetails())
            }
        }

        if (accessibleSubscriptions.isNotEmpty()) {
            item {
                Text("Accessible eSIM Subscriptions (${accessibleSubscriptions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            items(accessibleSubscriptions) { sim ->
                val carrierConfig = remember(sim.subscriptionId) { CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId) }
                SimSubscriptionCard(sim = sim, config = carrierConfig, details = subscriptionDetailsById[sim.subscriptionId] ?: SimSubscriptionDetails())
            }
        }
    }
}

/**
 * Card displaying a SIM subscription's slot, carrier info, default roles, identifiers,
 * carrier plans, 5G NR / VoWiFi configs, and component-scoped carrier config.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimSubscriptionCard(
    sim: SimSubscriptionData,
    config: CarrierConfigSummary,
    details: SimSubscriptionDetails = SimSubscriptionDetails(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedPrefix by remember { mutableStateOf("wfc_") }
    val componentConfig = remember(sim.subscriptionId, selectedPrefix) {
        CarrierConfigHelper.getComponentConfig(context, selectedPrefix, sim.subscriptionId)
    }

    LabSectionCard(
        title = sim.carrierName,
        subtitle = sim.displayName,
        icon = Icons.Default.SimCard,
        modifier = modifier,
        badge = {
            LabStatusBadge(sim.displaySlotNumber, tone = LabTone.PRIMARY)
            if (sim.isEmbedded) LabStatusBadge("eSIM", tone = LabTone.INFO)
        },
    ) {
        val roleBadges = buildList {
            if (sim.isDefaultVoice) add("Default Calls" to LabTone.PRIMARY)
            if (sim.isDefaultSms) add("Default SMS" to LabTone.PRIMARY)
            if (sim.isDefaultData) add("Default Mobile Data" to LabTone.PRIMARY)
            if (sim.isDataRoaming) add("Data Roaming ON" to LabTone.ERROR)
        }
        if (roleBadges.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                roleBadges.forEach { (label, tone) -> LabStatusBadge(label, tone = tone) }
            }
        }

        HorizontalDivider()
        LabKeyValueList(
            *buildList {
                add("Subscription ID" to "${sim.subscriptionId}")
                add("Status (Active / Usable)" to "${if (details.isActive) "Active" else "Inactive"} / ${if (details.isValidAndUsable) "Usable" else "Unusable"}")
                add("Resolved Slot Index" to if (details.resolvedSlotIndex >= 0) "${details.resolvedSlotIndex}" else "N/A")
                if (details.slotSubscriptionIds.isNotEmpty()) add("Slot Sub IDs" to details.slotSubscriptionIds.joinToString(", "))
                add("Country ISO" to sim.countryIso.ifEmpty { "N/A" })
                add("PLMN (MCC-MNC)" to sim.plmn)
                add("Subscription Type" to sim.subscriptionTypeLabel)
                add("Usage Setting" to sim.usageSettingLabel)
                add("Group UUID" to (sim.groupUuid ?: "None"))
                add("Icon Tint" to String.format("#%08X", sim.iconTint))
                if (sim.cardId >= 0) add("Card ID" to "${sim.cardId}")
                add("Line Number" to (sim.phoneNumber ?: "Restricted / Carrier Unset"))
            }.toTypedArray(),
            monospace = true,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && details.plans.isNotEmpty()) {
            HorizontalDivider()
            Text("Carrier Subscription Plans (${details.plans.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            LabKeyValueList(
                details.plans.map {
                    (it.title?.toString().orEmpty().ifEmpty { "Carrier Plan" }) to (it.summary?.toString().orEmpty().ifEmpty { "No summary" })
                },
            )
        }

        HorizontalDivider()
        Text("Carrier Configuration & IMS Features", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        LabBooleanList(
            "VoLTE" to config.isVoLteAvailable,
            "Wi-Fi Calling (VoWiFi)" to config.isVoWifiAvailable,
            "Video Telephony (VT)" to config.isVtAvailable,
            "5G NR Allowed" to config.is5gNrEnabled,
            "Data Roaming Allowed" to config.isDataRoamingAllowed,
            "Identified Carrier" to config.isIdentifiedCarrier,
            "Always Show Data RAT Icon" to config.alwaysShowDataRatIcon,
            trueLabel = "YES",
            falseLabel = "NO",
        )
        LabKeyValueList(
            "Config Sub ID" to "${config.subId}",
            "Max MMS Size" to if (config.maxMmsSizeBytes > 0) LabFormatters.formatBytes(config.maxMmsSizeBytes.toLong()) else "N/A",
            monospace = true,
        )

        LabCollapsibleSection(title = "5G NR, VoWiFi & Component Config (API 34+)", initialExpanded = false) {
            NrCarrierConfigSection(nrConfig = config.nrConfig)
            HorizontalDivider()
            VoiceAndWifiCallingSection(voiceConfig = config.voiceAndWifiConfig)
            HorizontalDivider()
            Text("Component Config (API 34+)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            LabChipSelector(
                options = listOf("wfc_", "ims_", "5g_"),
                selected = selectedPrefix,
                onSelect = { selectedPrefix = it },
                labelProvider = { it },
            )
            if (componentConfig.isEmpty()) {
                Text("No component keys returned for '$selectedPrefix' (requires API 34+)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LabKeyValueList(componentConfig.entries.take(6).map { it.key to it.value }, monospace = true)
                if (componentConfig.size > 6) {
                    Text("+${componentConfig.size - 6} more keys", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (config.carrierProperties.isNotEmpty()) {
                HorizontalDivider()
                Text("Carrier Properties (${config.carrierProperties.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                LabKeyValueList(config.carrierProperties.entries.map { it.key to it.value }, monospace = true)
            }
        }
    }
}

/**
 * Displays detailed 5G NR availability flags and signal thresholds from [NrCarrierConfig].
 */
@Composable
private fun NrCarrierConfigSection(nrConfig: NrCarrierConfig) {
    Text("5G NR Carrier Config", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    LabBooleanList("5G NSA" to nrConfig.isNsaSupported, "5G SA" to nrConfig.isSaSupported, trueLabel = "YES", falseLabel = "NO")
    val thresholds = buildList {
        if (nrConfig.ssRsrpThresholds.isNotEmpty()) add("SS-RSRP Thresholds" to nrConfig.ssRsrpThresholds.joinToString(", "))
        if (nrConfig.ssRsrqThresholds.isNotEmpty()) add("SS-RSRQ Thresholds" to nrConfig.ssRsrqThresholds.joinToString(", "))
        if (nrConfig.ssSinrThresholds.isNotEmpty()) add("SS-SINR Thresholds" to nrConfig.ssSinrThresholds.joinToString(", "))
    }
    if (thresholds.isNotEmpty()) LabKeyValueList(thresholds, monospace = true)
}

/**
 * Displays detailed VoLTE, VoWiFi, and call-setting flags from [VoiceAndWifiCallingConfig].
 */
@Composable
private fun VoiceAndWifiCallingSection(voiceConfig: VoiceAndWifiCallingConfig) {
    Text("Voice & Wi-Fi Calling Flags", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    LabBooleanList(
        "VoLTE" to voiceConfig.isVoLteAvailable,
        "Editable 4G LTE" to voiceConfig.isEditableEnhanced4gLte,
        "VoWiFi" to voiceConfig.isVoWifiAvailable,
        "WFC Wi-Fi Only" to voiceConfig.isWfcWifiOnlySupported,
        "Merge Wi-Fi Calls" to voiceConfig.allowMergeWifiCallsWhenVoWifiOff,
        "Caller ID Setting" to voiceConfig.isCallerIdSettingsVisible,
        "Call Waiting Setting" to voiceConfig.isCallWaitingSettingsVisible,
        trueLabel = "YES",
        falseLabel = "NO",
    )
}

/**
 * Formats a subscription ID, labeling [SubscriptionManager.INVALID_SUBSCRIPTION_ID] as unset.
 */
private fun formatSubscriptionId(subId: Int): String =
    if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) "Unset (-1)" else "$subId"
