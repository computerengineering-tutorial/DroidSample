package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.example.droidsample.telephonypro.CarrierAndImsSnapshot
import com.example.droidsample.telephonypro.CarrierConfigChangeEvent
import com.example.droidsample.telephonypro.CarrierConfigDeepInspector
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.catch

/**
 * Tab for auditing carrier configuration values by subscription ID and observing live config changes.
 */
@Composable
internal fun CarrierConfigAuditTab(
    inspector: CarrierConfigDeepInspector,
    modifier: Modifier = Modifier,
) {
    val latestAudit by inspector.latestAudit.collectAsState()
    val defaultSubId = remember { SubscriptionManager.getDefaultSubscriptionId() }
    var subIdInput by rememberSaveable { mutableStateOf(defaultSubId.toString()) }
    var listenForChanges by rememberSaveable { mutableStateOf(false) }
    var listenerError by remember { mutableStateOf<String?>(null) }
    var carrierImsSnapshot by remember { mutableStateOf<CarrierAndImsSnapshot?>(null) }
    val changeEvents = remember { mutableStateListOf<CarrierConfigChangeEvent>() }

    LaunchedEffect(Unit) {
        if (latestAudit == null) inspector.refresh(defaultSubId)
        if (carrierImsSnapshot == null) carrierImsSnapshot = inspector.inspectCarrierAndImsCapabilities(defaultSubId)
    }

    LaunchedEffect(listenForChanges) {
        listenerError = null
        if (listenForChanges) {
            inspector.observeCarrierConfigChanges()
                .catch { throwable ->
                    listenerError = throwable.message ?: "CarrierConfig listener failed."
                    listenForChanges = false
                }
                .collect { event ->
                    changeEvents.add(0, event)
                    if (changeEvents.size > 25) changeEvents.removeAt(changeEvents.lastIndex)
                }
        }
    }

    LabTabPage(modifier = modifier) {
        latestAudit?.let { audit ->
            item {
                LabMetricCard(
                    title = "Audit Summary (subId=${audit.subId})",
                    subtitle = "Captured at ${LabFormatters.formatTimestamp(audit.timestampMs)}",
                    icon = Icons.Default.Settings,
                    metrics = listOf(
                        LabMetric("Raw Keys", "${audit.rawKeysCount}", tone = LabTone.INFO),
                        LabMetric("VoLTE", if (audit.volteAvailable) "Ready" else "Off", tone = if (audit.volteAvailable) LabTone.SUCCESS else LabTone.NEUTRAL),
                        LabMetric("VoNR", if (audit.vonrEnabled) "Enabled" else "Off", tone = if (audit.vonrEnabled) LabTone.SUCCESS else LabTone.NEUTRAL),
                        LabMetric("WFC", if (audit.wfcAvailable) "Available" else "Off", tone = if (audit.wfcAvailable) LabTone.SUCCESS else LabTone.NEUTRAL),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "CarrierConfig Deep Audit",
                subtitle = "Inspect VoNR, VoLTE, Wi-Fi Calling, Call Composer, RCS & Satellite flags",
            ) {
                LabTextField(
                    value = subIdInput,
                    onValueChange = { subIdInput = it },
                    label = "Subscription ID (subId)",
                    keyboardType = KeyboardType.Number,
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Run Audit", {
                            val parsedSubId = subIdInput.trim().toIntOrNull() ?: defaultSubId
                            subIdInput = parsedSubId.toString()
                            inspector.refresh(parsedSubId)
                        }),
                        LabAction("Default ($defaultSubId)", {
                            val currentDefault = SubscriptionManager.getDefaultSubscriptionId()
                            subIdInput = currentDefault.toString()
                            inspector.refresh(currentDefault)
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        latestAudit?.let { audit ->
            item {
                LabSectionCard(
                    title = "Audit Snapshot (subId=${audit.subId})",
                    subtitle = "Captured at ${LabFormatters.formatTimestamp(audit.timestampMs)} • ${audit.rawKeysCount} keys",
                ) {
                    audit.errorMessage?.let { LabBanner(it, tone = LabTone.ERROR) }
                    LabBooleanList(
                        "Identified" to audit.isIdentifiedCarrier,
                        "VoLTE" to audit.volteAvailable,
                        "VoNR" to audit.vonrEnabled,
                        "VoNR Default" to audit.vonrOnByDefault,
                        "WFC" to audit.wfcAvailable,
                        "Call Composer" to audit.callComposerSupported,
                        "Biz Composer" to audit.businessCallComposerSupported,
                        "ACS for RCS" to audit.useAcsForRcs,
                        "Sat Attach" to audit.satelliteAttachSupported,
                        "Sat Entitlement" to audit.satelliteEntitlementSupported,
                        trueLabel = "YES",
                        falseLabel = "NO",
                    )
                    LabKeyValueList(
                        "WFC Default Mode" to (audit.wfcDefaultMode?.toString() ?: "N/A"),
                        "RCS Config URL" to (audit.rcsConfigUrl?.ifBlank { "(empty)" } ?: "N/A"),
                        "Raw Bundle Keys" to audit.rawKeysCount.toString(),
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "CarrierService & IMS Registration Inspector",
                subtitle = "CarrierService, CarrierMessagingClientService, CarrierIdentifier & ImsRegistrationImplBase",
            ) {
                LabQuickActions(
                    "Inspect Carrier & IMS" to {
                        val parsedSubId = subIdInput.trim().toIntOrNull() ?: defaultSubId
                        carrierImsSnapshot = inspector.inspectCarrierAndImsCapabilities(parsedSubId)
                    },
                    style = LabActionStyle.OUTLINED,
                )
                carrierImsSnapshot?.let { snap ->
                    LabBooleanList(
                        "Carrier Privileges" to snap.hasCarrierPrivileges,
                        "Messaging Client Service" to snap.carrierMessagingClientSupported,
                        trueLabel = "YES",
                        falseLabel = "NO",
                    )
                    LabKeyValueList(
                        "CarrierService Interface" to snap.carrierServiceInterface,
                        "CarrierIdentifier" to snap.carrierIdentifierSummary,
                        "SIM Carrier ID" to "${snap.simCarrierId}",
                        "IMS Reg Techs (API 33+)" to snap.imsRegistrationTechsSummary,
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "Live CarrierConfig Change Listener",
                subtitle = "CarrierConfigManager.CarrierConfigChangeListener (API 34+)",
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    LabBanner("Live CarrierConfigChangeListener requires Android 14 (API 34+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    LabSwitchRow(
                        title = if (listenForChanges) "Observing changes..." else "Listener idle",
                        checked = listenForChanges,
                        onCheckedChange = { listenForChanges = it },
                    )
                    listenerError?.let { LabBanner(it, tone = LabTone.ERROR) }
                    if (changeEvents.isNotEmpty()) {
                        LabQuickActions("Clear Events (${changeEvents.size})" to { changeEvents.clear() }, style = LabActionStyle.OUTLINED)
                    }
                }
            }
        }

        items(changeEvents, key = { "${it.timestampMs}_${it.slotIndex}_${it.subId}" }) { event ->
            LabInfoSection(
                "Config Changed • Slot ${event.slotIndex}",
                "Subscription ID" to "${event.subId}",
                "Carrier ID" to "${event.carrierId}",
                "Specific Carrier ID" to "${event.specificCarrierId}",
                subtitle = LabFormatters.formatTimestamp(event.timestampMs),
                monospace = true,
            )
        }
    }
}
