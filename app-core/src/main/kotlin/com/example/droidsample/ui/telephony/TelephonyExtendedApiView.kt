package com.example.droidsample.ui.telephony

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephony.CellInfoScanner
import com.example.droidsample.telephony.TelephonyCapabilitiesInspector
import com.example.droidsample.telephony.TelephonyExtendedApiManager
import com.example.droidsample.telephony.TelephonyListenersAndCallbacksLab
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField

/**
 * Interactive diagnostic view exposing all extended [android.telephony.TelephonyManager]
 * read-only queries, voicemail/PhoneAccountHandle controls, ICC/APDU operations,
 * network slicing, call composer, and modem/network configuration APIs.
 */
@Composable
fun TelephonyExtendedApiView(
    manager: TelephonyExtendedApiManager,
    defaultSubId: Int,
    modifier: Modifier = Modifier,
) {
    var snapshot by remember { mutableStateOf(manager.inspectAll()) }
    val context = LocalContext.current
    var lastActionResult by remember { mutableStateOf("Tap any action below to invoke TelephonyManager API.") }
    var emergencyQuery by remember { mutableStateOf("911") }
    var dialerCode by remember { mutableStateOf("4636") }
    var manualPlmn by remember { mutableStateOf("310260") }

    val listenersLab = remember(context) { TelephonyListenersAndCallbacksLab(context) }
    val capabilitiesInspector = remember(context) { TelephonyCapabilitiesInspector(context) }
    val cellInfoScanner = remember(context) { CellInfoScanner(context) }
    var listenersRegistered by remember { mutableStateOf(false) }
    var listenersLabOutput by remember { mutableStateOf("Tap any button below to run listener, action, feature flag, or constant probes.") }

    DisposableEffect(listenersLab) {
        onDispose {
            listenersLab.unregisterCompositeTelephonyListener()
            listenersLab.unregisterCarrierConfigChangeListener()
            listenersLab.stopNetworkScan()
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Extended TelephonyManager APIs",
                headerAction = {
                    LabQuickActions("Refresh All" to { snapshot = manager.inspectAll() }, style = LabActionStyle.FILLED)
                },
            ) {
                LabCodeBlock(text = lastActionResult, title = "Last API Output")
            }
        }

        item {
            LabCollapsibleSection(title = "Read-Only Extended Diagnostics", initialExpanded = false) {
                LabKeyValueList(
                    "DTMF Tone Length Changeable" to snapshot.canChangeDtmfToneLength,
                    "Multi-SIM Switch Reboot" to snapshot.doesSwitchMultiSimConfigTriggerReboot,
                    "Call Composer Status" to snapshot.callComposerStatus,
                    "Default eUICC Card ID" to snapshot.cardIdForDefaultEuicc,
                    "Carrier Config" to snapshot.carrierConfigSummary,
                    "Carrier ID (SIM MCC/MNC)" to snapshot.carrierIdFromSimMccMnc,
                    "Cell Location (Legacy)" to snapshot.cellLocationSummary,
                    "Device SW Version" to snapshot.deviceSoftwareVersion,
                    "Equivalent Home PLMNs" to snapshot.equivalentHomePlmns,
                    "Forbidden PLMNs" to snapshot.forbiddenPlmns,
                    "Group ID Level 1" to snapshot.groupIdLevel1,
                    "Manual Network PLMN" to snapshot.manualNetworkSelectionPlmn,
                    "Max Call Composer Pic" to snapshot.maximumCallComposerPictureSize,
                    "NAI" to snapshot.nai,
                    "Network Selection Mode" to snapshot.networkSelectionMode,
                    "Network Specifier" to snapshot.networkSpecifier,
                    "PhoneAccountHandle" to snapshot.phoneAccountHandleSummary,
                    "Preferred Opportunistic Sub" to snapshot.preferredOpportunisticDataSub,
                    "Primary IMEI" to snapshot.primaryImei,
                    "SIM Specific Carrier ID" to snapshot.simSpecificCarrierId,
                    "SIM Specific Carrier Name" to snapshot.simSpecificCarrierIdName,
                    "Voicemail Alpha Tag" to snapshot.voiceMailAlphaTag,
                    "Voicemail Number" to snapshot.voiceMailNumber,
                    "Data Enabled (User)" to snapshot.isDataEnabledForUserReason,
                    "Device SMS Capable (34+)" to snapshot.isDeviceSmsCapable,
                    "Device Voice Capable (34+)" to snapshot.isDeviceVoiceCapable,
                    "Radio Interface Cap (30+)" to snapshot.isRadioInterfaceCapSupported,
                    "Premium Cap Available (34+)" to snapshot.isPremiumCapAvailable,
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(title = "PhoneAccountHandle & Voicemail") {
                LabQuickActions(
                    "Create For Account" to { lastActionResult = manager.createForPhoneAccountHandle() },
                    "Get VM Ringtone" to { lastActionResult = manager.getVoicemailRingtoneUri() },
                    "Is VM Vibration" to { lastActionResult = manager.isVoicemailVibrationEnabled() },
                    "Set VM Ringtone" to { lastActionResult = manager.setVoicemailRingtoneUri("content://settings/system/notification_sound") },
                    "Toggle VM Vibration" to { lastActionResult = manager.setVoicemailVibrationEnabled(true) },
                    "Set VM Number" to { lastActionResult = manager.setVoiceMailNumber("Voicemail", "*86") },
                    "Send VVM SMS" to { lastActionResult = manager.sendVisualVoicemailSms("1234", 0, "STATUS") },
                    "Set VVM Filter" to { lastActionResult = manager.setVisualVoicemailSmsFilterSettings("//VVM") },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard(title = "Async, Slicing, Call Composer & Emergency") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(emergencyQuery, { emergencyQuery = it }, "Number", monospace = true, modifier = Modifier.weight(1f))
                    Button(onClick = { lastActionResult = manager.isEmergencyNumber(emergencyQuery) }) { Text("Check Emergency") }
                }
                LabQuickActions(
                    "Network Slicing" to { manager.getNetworkSlicingConfiguration { lastActionResult = it } },
                    "Request Cell Update" to { manager.requestCellInfoUpdate { lastActionResult = it } },
                    "Purchase Premium" to { manager.purchasePremiumCapability { lastActionResult = it } },
                    "Upload Composer Pic" to { manager.uploadCallComposerPicture { lastActionResult = it } },
                    "Composer ON" to { lastActionResult = manager.setCallComposerStatus(true) },
                    "Composer OFF" to { lastActionResult = manager.setCallComposerStatus(false) },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard(title = "ICC / APDU & Dialer") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(dialerCode, { dialerCode = it }, "Special Code", monospace = true, modifier = Modifier.weight(1f))
                    Button(onClick = { lastActionResult = manager.sendDialerSpecialCode(dialerCode) }) { Text("Send Code") }
                }
                LabQuickActions(
                    "ICC Auth" to { lastActionResult = manager.getIccAuthentication() },
                    "ICC Exchange IO" to { lastActionResult = manager.iccExchangeSimIO() },
                    "Transmit APDU" to { lastActionResult = manager.iccTransmitApduBasicChannel() },
                    "Send Envelope" to { lastActionResult = manager.sendEnvelopeWithStatus() },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard(title = "Network, Data & Multi-SIM Configuration") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(manualPlmn, { manualPlmn = it }, "PLMN (MCC+MNC)", monospace = true, modifier = Modifier.weight(1f))
                    Button(onClick = { lastActionResult = manager.setNetworkSelectionModeManual(manualPlmn) }) { Text("Manual Net") }
                }
                LabQuickActions(
                    "Data ON (Legacy)" to { lastActionResult = manager.setDataEnabled(true) },
                    "Data ON (Reason)" to { lastActionResult = manager.setDataEnabledForReason(enabled = true) },
                    "Set Allowed Net Types" to { lastActionResult = manager.setAllowedNetworkTypesForReason() },
                    "Auto Net Select" to { lastActionResult = manager.setNetworkSelectionModeAutomatic() },
                    "Global Net Type" to { lastActionResult = manager.setPreferredNetworkTypeToGlobal() },
                    "Set Opportunistic Sub" to { manager.setPreferredOpportunisticDataSubscription(defaultSubId) { lastActionResult = it } },
                    "Set Forbidden PLMNs" to { lastActionResult = manager.setForbiddenPlmns(emptyList()) },
                    "Set Line1 Display" to { lastActionResult = manager.setLine1NumberForDisplay("DroidSample", null) },
                    "Override Brand" to { lastActionResult = manager.setOperatorBrandOverride("DroidCarrier") },
                    "Set Signal Request" to { lastActionResult = manager.setSignalStrengthUpdateRequest() },
                    "Clear Signal Request" to { lastActionResult = manager.clearSignalStrengthUpdateRequest() },
                    "Switch Multi-SIM (2)" to { lastActionResult = manager.switchMultiSimConfig(2) },
                    "Reboot Modem" to { lastActionResult = manager.rebootModem() },
                    "Update Avail Networks" to { manager.updateAvailableNetworks(defaultSubId) { lastActionResult = it } },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard(title = "Data, Signal, Subscription & NR CSI/CQI") {
                LabQuickActions(
                    "Build ApnSetting" to { lastActionResult = manager.buildAndInspectApnSetting() },
                    "SignalThreshold Builder" to { lastActionResult = manager.inspectSignalThresholdBuilder() },
                    "SubscriptionPlans & Manage" to { lastActionResult = manager.inspectSubscriptionPlansAndGrouping(defaultSubId) },
                    "Create Sub Group" to { lastActionResult = manager.tryCreateSubscriptionGroup(listOf(defaultSubId)) },
                    "NR CSI/CQI" to { lastActionResult = manager.inspectNrCsiCqi() },
                    "Inspect BarringInfo" to { manager.inspectBarringInfoOnce { lastActionResult = it } },
                    "Inspect DisplayInfo" to { manager.inspectDisplayInfoOnce { lastActionResult = it } },
                    "Inspect ApnSetting" to { lastActionResult = manager.inspectApnSettingDetails() },
                    "Slice & AvailableNet" to { lastActionResult = manager.inspectNetworkSliceAndAvailableNetwork(manualPlmn) },
                    "Signal & UpdateReq" to { lastActionResult = manager.inspectSignalStrengthUpdateAndLive() },
                    "CellIdentity & CSG" to { lastActionResult = manager.inspectCellIdentityAndServiceState() },
                    "SubscriptionPlan" to { lastActionResult = manager.inspectSubscriptionPlanBuilder(defaultSubId) },
                    "SubManager Extended" to { lastActionResult = manager.inspectSubscriptionManagerExtended(defaultSubId) },
                    "IMS Provisioning & UCE" to { lastActionResult = manager.inspectImsProvisioningAndUce(defaultSubId) },
                    "NetworkScan & RegInfo" to { lastActionResult = manager.inspectNetworkScanAndRegistrationInfo() },
                    "Decode DataFailCause" to { lastActionResult = manager.decodeDataFailCause(0) },
                    "PhysicalChannelConfig (31+)" to { manager.inspectPhysicalChannelConfigOnce { lastActionResult = it } },
                    "PreciseDataState (30+)" to { manager.inspectPreciseDataConnectionStateOnce { lastActionResult = it } },
                    "UiccPortInfo (33+)" to { lastActionResult = manager.inspectUiccPortInfo() },
                    "Telephony DisconnectCause (31+)" to { lastActionResult = manager.inspectTelephonyDisconnectCauses() },
                    "Sub Overrides & Number" to {
                        val pi = PendingIntent.getBroadcast(
                            context,
                            0,
                            Intent("com.example.droidsample.SUB_EXT_CALLBACK"),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        lastActionResult = manager.manageSubscriptionExtensions(defaultSubId, pi)
                    },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard(title = "Listeners, Actions & Feature Flags") {
                LabQuickActions(
                    (if (listenersRegistered) "Unregister Listeners" else "Register Listeners") to {
                        if (!listenersRegistered) {
                            val cbStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                listenersLab.registerCompositeTelephonyListener { event ->
                                    listenersLabOutput = "[${event.source}] ${event.detail}"
                                }
                            } else {
                                "CompositeTelephonyListener: Requires API 31+"
                            }
                            val ccStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                listenersLab.registerCarrierConfigChangeListener { event ->
                                    listenersLabOutput = "[${event.source}] ${event.detail}"
                                }
                            } else {
                                "CarrierConfigChangeListener: Requires API 34+"
                            }
                            val satStatus = listenersLab.probeSatelliteStateChangeListener { event ->
                                listenersLabOutput = "[${event.source}] ${event.detail}"
                            }
                            val scanProbe = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                listenersLab.buildAndInspectNetworkScanRequest()
                            } else {
                                "NetworkScanRequest: Requires API 28+"
                            }
                            listenersRegistered =
                                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && cbStatus.startsWith("Registered")) ||
                                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && ccStatus.startsWith("Registered"))
                            listenersLabOutput = "$cbStatus\n$ccStatus\n$satStatus\n$scanProbe"
                        } else {
                            val cbStatus = listenersLab.unregisterCompositeTelephonyListener()
                            val ccStatus = listenersLab.unregisterCarrierConfigChangeListener()
                            listenersRegistered = false
                            listenersLabOutput = "$cbStatus\n$ccStatus"
                        }
                    },
                    "Action Catalog" to {
                        val catalog = manager.getTelephonyActionCatalog()
                        listenersLabOutput = buildString {
                            append("TelephonyManager ACTION_* (${catalog.size}):\n")
                            catalog.forEach { (key, value) -> append("$key = $value\n") }
                        }.trimEnd()
                    },
                    "Feature Flags" to {
                        val flags = capabilitiesInspector.inspectTelephonyFeatureFlags()
                        val supported = flags.count { it.value }
                        listenersLabOutput = buildString {
                            append("FEATURE_TELEPHONY_* ($supported/${flags.size} supported):\n")
                            flags.forEach { (key, value) -> append("$key = $value\n") }
                        }.trimEnd()
                    },
                    "Constants & State" to {
                        val serviceState = cellInfoScanner.inspectServiceStateApis()
                        val accessTypes = cellInfoScanner.accessNetworkTypeConstants().size
                        val eutranBands = cellInfoScanner.eutranBandConstants().size
                        val geranBands = cellInfoScanner.geranBandConstants().size
                        val utranBands = cellInfoScanner.utranBandConstants().size
                        val ngranBands = cellInfoScanner.ngranBandConstants().size
                        val failCauses = cellInfoScanner.dataFailCauseConstants().size
                        val api28Note = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) "" else " (Requires API 28+)"
                        val api30Note = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "" else " (Requires API 30+)"
                        listenersLabOutput = buildString {
                            append("$serviceState\n")
                            append("AccessNetworkTypes=$accessTypes, EutranBands=$eutranBands, GeranBands=$geranBands, UtranBands=$utranBands$api28Note\n")
                            append("NgranBands=$ngranBands, DataFailCauses=$failCauses$api30Note")
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                LabCodeBlock(text = listenersLabOutput, title = "Lab Output")
            }
        }
    }
}
