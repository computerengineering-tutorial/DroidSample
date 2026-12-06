package com.example.droidsample.ui.telephony

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephony.TelephonyExtendedApiManager
import com.example.droidsample.telephony.TelephonyExtendedSnapshot

/**
 * Interactive diagnostic view exposing all extended [android.telephony.TelephonyManager]
 * read-only queries, voicemail/PhoneAccountHandle controls, ICC/APDU operations,
 * network slicing, call composer, and modem/network configuration APIs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelephonyExtendedApiView(
    manager: TelephonyExtendedApiManager,
    defaultSubId: Int,
    modifier: Modifier = Modifier
) {
    var snapshot by remember { mutableStateOf(manager.inspectAll()) }
    val context = LocalContext.current
    var lastActionResult by remember { mutableStateOf("Tap any action below to invoke TelephonyManager API.") }
    var emergencyQuery by remember { mutableStateOf("911") }
    var dialerCode by remember { mutableStateOf("4636") }
    var manualPlmn by remember { mutableStateOf("310260") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Last Action Output Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Extended TelephonyManager APIs",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Button(onClick = { snapshot = manager.inspectAll() }) {
                            Text("Refresh All")
                        }
                    }
                    Text(
                        text = lastActionResult,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Read-Only Snapshot Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Read-Only Extended Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    ExtendedRow("DTMF Tone Length Changeable", snapshot.canChangeDtmfToneLength)
                    ExtendedRow("Multi-SIM Switch Reboot", snapshot.doesSwitchMultiSimConfigTriggerReboot)
                    ExtendedRow("Call Composer Status", snapshot.callComposerStatus)
                    ExtendedRow("Default eUICC Card ID", snapshot.cardIdForDefaultEuicc)
                    ExtendedRow("Carrier Config", snapshot.carrierConfigSummary)
                    ExtendedRow("Carrier ID (SIM MCC/MNC)", snapshot.carrierIdFromSimMccMnc)
                    ExtendedRow("Cell Location (Legacy)", snapshot.cellLocationSummary)
                    ExtendedRow("Device SW Version", snapshot.deviceSoftwareVersion)
                    ExtendedRow("Equivalent Home PLMNs", snapshot.equivalentHomePlmns)
                    ExtendedRow("Forbidden PLMNs", snapshot.forbiddenPlmns)
                    ExtendedRow("Group ID Level 1", snapshot.groupIdLevel1)
                    ExtendedRow("Manual Network PLMN", snapshot.manualNetworkSelectionPlmn)
                    ExtendedRow("Max Call Composer Pic", snapshot.maximumCallComposerPictureSize)
                    ExtendedRow("NAI", snapshot.nai)
                    ExtendedRow("Network Selection Mode", snapshot.networkSelectionMode)
                    ExtendedRow("Network Specifier", snapshot.networkSpecifier)
                    ExtendedRow("PhoneAccountHandle", snapshot.phoneAccountHandleSummary)
                    ExtendedRow("Preferred Opportunistic Sub", snapshot.preferredOpportunisticDataSub)
                    ExtendedRow("Primary IMEI", snapshot.primaryImei)
                    ExtendedRow("SIM Specific Carrier ID", snapshot.simSpecificCarrierId)
                    ExtendedRow("SIM Specific Carrier Name", snapshot.simSpecificCarrierIdName)
                    ExtendedRow("Voicemail Alpha Tag", snapshot.voiceMailAlphaTag)
                    ExtendedRow("Voicemail Number", snapshot.voiceMailNumber)
                    ExtendedRow("Data Enabled (User)", snapshot.isDataEnabledForUserReason)
                    ExtendedRow("Device SMS Capable (34+)", snapshot.isDeviceSmsCapable)
                    ExtendedRow("Device Voice Capable (34+)", snapshot.isDeviceVoiceCapable)
                    ExtendedRow("Radio Interface Cap (30+)", snapshot.isRadioInterfaceCapSupported)
                    ExtendedRow("Premium Cap Available (34+)", snapshot.isPremiumCapAvailable)
                }
            }
        }

        // PhoneAccountHandle & Voicemail Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "PhoneAccountHandle & Voicemail",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActionChipButton("Create For Account") {
                            lastActionResult = manager.createForPhoneAccountHandle()
                        }
                        ActionChipButton("Get VM Ringtone") {
                            lastActionResult = manager.getVoicemailRingtoneUri()
                        }
                        ActionChipButton("Is VM Vibration") {
                            lastActionResult = manager.isVoicemailVibrationEnabled()
                        }
                        ActionChipButton("Set VM Ringtone") {
                            lastActionResult = manager.setVoicemailRingtoneUri("content://settings/system/notification_sound")
                        }
                        ActionChipButton("Toggle VM Vibration") {
                            lastActionResult = manager.setVoicemailVibrationEnabled(true)
                        }
                        ActionChipButton("Set VM Number") {
                            lastActionResult = manager.setVoiceMailNumber("Voicemail", "*86")
                        }
                        ActionChipButton("Send VVM SMS") {
                            lastActionResult = manager.sendVisualVoicemailSms("1234", 0, "STATUS")
                        }
                        ActionChipButton("Set VVM Filter") {
                            lastActionResult = manager.setVisualVoicemailSmsFilterSettings("//VVM")
                        }
                    }
                }
            }
        }

        // Async, Slicing, Cell Update, Call Composer & Emergency Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Async, Slicing, Call Composer & Emergency",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = emergencyQuery,
                            onValueChange = { emergencyQuery = it },
                            label = { Text("Number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            lastActionResult = manager.isEmergencyNumber(emergencyQuery)
                        }) {
                            Text("Check Emergency")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActionChipButton("Network Slicing") {
                            manager.getNetworkSlicingConfiguration { lastActionResult = it }
                        }
                        ActionChipButton("Request Cell Update") {
                            manager.requestCellInfoUpdate { lastActionResult = it }
                        }
                        ActionChipButton("Purchase Premium") {
                            manager.purchasePremiumCapability { lastActionResult = it }
                        }
                        ActionChipButton("Upload Composer Pic") {
                            manager.uploadCallComposerPicture { lastActionResult = it }
                        }
                        ActionChipButton("Composer ON") {
                            lastActionResult = manager.setCallComposerStatus(true)
                        }
                        ActionChipButton("Composer OFF") {
                            lastActionResult = manager.setCallComposerStatus(false)
                        }
                    }
                }
            }
        }

        // ICC / APDU & Dialer Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ICC / APDU & Dialer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = dialerCode,
                            onValueChange = { dialerCode = it },
                            label = { Text("Special Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            lastActionResult = manager.sendDialerSpecialCode(dialerCode)
                        }) {
                            Text("Send Code")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActionChipButton("ICC Auth") {
                            lastActionResult = manager.getIccAuthentication()
                        }
                        ActionChipButton("ICC Exchange IO") {
                            lastActionResult = manager.iccExchangeSimIO()
                        }
                        ActionChipButton("Transmit APDU") {
                            lastActionResult = manager.iccTransmitApduBasicChannel()
                        }
                        ActionChipButton("Send Envelope") {
                            lastActionResult = manager.sendEnvelopeWithStatus()
                        }
                    }
                }
            }
        }

        // Network, Data & Multi-SIM Configuration Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Network, Data & Multi-SIM Configuration",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualPlmn,
                            onValueChange = { manualPlmn = it },
                            label = { Text("PLMN (MCC+MNC)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            lastActionResult = manager.setNetworkSelectionModeManual(manualPlmn)
                        }) {
                            Text("Manual Net")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActionChipButton("Data ON (Legacy)") {
                            lastActionResult = manager.setDataEnabled(true)
                        }
                        ActionChipButton("Data ON (Reason)") {
                            lastActionResult = manager.setDataEnabledForReason(enabled = true)
                        }
                        ActionChipButton("Set Allowed Net Types") {
                            lastActionResult = manager.setAllowedNetworkTypesForReason()
                        }
                        ActionChipButton("Auto Net Select") {
                            lastActionResult = manager.setNetworkSelectionModeAutomatic()
                        }
                        ActionChipButton("Global Net Type") {
                            lastActionResult = manager.setPreferredNetworkTypeToGlobal()
                        }
                        ActionChipButton("Set Opportunistic Sub") {
                            manager.setPreferredOpportunisticDataSubscription(defaultSubId) {
                                lastActionResult = it
                            }
                        }
                        ActionChipButton("Set Forbidden PLMNs") {
                            lastActionResult = manager.setForbiddenPlmns(emptyList())
                        }
                        ActionChipButton("Set Line1 Display") {
                            lastActionResult = manager.setLine1NumberForDisplay("DroidSample", null)
                        }
                        ActionChipButton("Override Brand") {
                            lastActionResult = manager.setOperatorBrandOverride("DroidCarrier")
                        }
                        ActionChipButton("Set Signal Request") {
                            lastActionResult = manager.setSignalStrengthUpdateRequest()
                        }
                        ActionChipButton("Clear Signal Request") {
                            lastActionResult = manager.clearSignalStrengthUpdateRequest()
                        }
                        ActionChipButton("Switch Multi-SIM (2)") {
                            lastActionResult = manager.switchMultiSimConfig(2)
                        }
                        ActionChipButton("Reboot Modem") {
                            lastActionResult = manager.rebootModem()
                        }
                        ActionChipButton("Update Avail Networks") {
                            manager.updateAvailableNetworks(defaultSubId) {
                                lastActionResult = it
                            }
                        }
                    }
                }
            }
        }

        // Data Slicing, APN, SignalThreshold, SubscriptionPlan, BarringInfo, NR CSI/CQI & DisplayInfo
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Data, Signal, Subscription & NR CSI/CQI",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActionChipButton("Build ApnSetting") {
                            lastActionResult = manager.buildAndInspectApnSetting()
                        }
                        ActionChipButton("SignalThreshold Builder") {
                            lastActionResult = manager.inspectSignalThresholdBuilder()
                        }
                        ActionChipButton("SubscriptionPlans & Manage") {
                            lastActionResult = manager.inspectSubscriptionPlansAndGrouping(defaultSubId)
                        }
                        ActionChipButton("Create Sub Group") {
                            lastActionResult = manager.tryCreateSubscriptionGroup(listOf(defaultSubId))
                        }
                        ActionChipButton("NR CSI/CQI") {
                            lastActionResult = manager.inspectNrCsiCqi()
                        }
                        ActionChipButton("Inspect BarringInfo") {
                            manager.inspectBarringInfoOnce { lastActionResult = it }
                        }
                        ActionChipButton("Inspect DisplayInfo") {
                            manager.inspectDisplayInfoOnce { lastActionResult = it }
                        }
                        ActionChipButton("Inspect ApnSetting") {
                            lastActionResult = manager.inspectApnSettingDetails()
                        }
                        ActionChipButton("Slice & AvailableNet") {
                            lastActionResult = manager.inspectNetworkSliceAndAvailableNetwork(manualPlmn)
                        }
                        ActionChipButton("Signal & UpdateReq") {
                            lastActionResult = manager.inspectSignalStrengthUpdateAndLive()
                        }
                        ActionChipButton("CellIdentity & CSG") {
                            lastActionResult = manager.inspectCellIdentityAndServiceState()
                        }
                        ActionChipButton("SubscriptionPlan") {
                            lastActionResult = manager.inspectSubscriptionPlanBuilder(defaultSubId)
                        }
                        ActionChipButton("SubManager Extended") {
                            lastActionResult = manager.inspectSubscriptionManagerExtended(defaultSubId)
                        }
                        ActionChipButton("IMS Provisioning & UCE") {
                            lastActionResult = manager.inspectImsProvisioningAndUce(defaultSubId)
                        }
                        ActionChipButton("NetworkScan & RegInfo") {
                            lastActionResult = manager.inspectNetworkScanAndRegistrationInfo()
                        }
                        ActionChipButton("Decode DataFailCause") {
                            lastActionResult = manager.decodeDataFailCause(0)
                        }
                        ActionChipButton("PhysicalChannelConfig (31+)") {
                            manager.inspectPhysicalChannelConfigOnce { lastActionResult = it }
                        }
                        ActionChipButton("PreciseDataState (30+)") {
                            manager.inspectPreciseDataConnectionStateOnce { lastActionResult = it }
                        }
                        ActionChipButton("UiccPortInfo (33+)") {
                            lastActionResult = manager.inspectUiccPortInfo()
                        }
                        ActionChipButton("Telephony DisconnectCause (31+)") {
                            lastActionResult = manager.inspectTelephonyDisconnectCauses()
                        }
                        ActionChipButton("Sub Overrides & Number") {
                            val pi = PendingIntent.getBroadcast(
                                context,
                                0,
                                Intent("com.example.droidsample.SUB_EXT_CALLBACK"),
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                            lastActionResult = manager.manageSubscriptionExtensions(defaultSubId, pi)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders a two-column monospace key-value row for extended telephony diagnostics.
 */
@Composable
private fun ExtendedRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.48f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.52f)
        )
    }
}

/**
 * Renders an outlined action chip button used to trigger a [TelephonyExtendedApiManager] operation.
 */
@Composable
private fun ActionChipButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
