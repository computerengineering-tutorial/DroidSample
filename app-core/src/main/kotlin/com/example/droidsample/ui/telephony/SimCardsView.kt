package com.example.droidsample.ui.telephony

import android.os.Build
import android.telephony.SubscriptionPlan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.telephony.CarrierConfigHelper
import com.example.droidsample.telephony.CarrierConfigSummary
import com.example.droidsample.telephony.NrCarrierConfig
import com.example.droidsample.telephony.SimSubscriptionData
import com.example.droidsample.telephony.SubscriptionsState
import com.example.droidsample.telephony.VoiceAndWifiCallingConfig

/**
 * Per-subscription verification, slot mapping, and carrier plan details for display in [SimSubscriptionCard].
 */
data class SimSubscriptionDetails(
    val isActive: Boolean = false,
    val isValidAndUsable: Boolean = false,
    val resolvedSlotIndex: Int = -1,
    val slotSubscriptionIds: List<Int> = emptyList(),
    val plans: List<SubscriptionPlan> = emptyList()
)

/**
 * Displays a multi-SIM status summary and a list of active SIM subscription cards with carrier configuration details.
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
    subscriptionDetailsById: Map<Int, SimSubscriptionDetails> = emptyMap()
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Multi-SIM Status Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SimCard,
                            contentDescription = "SIM Card",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (subscriptionsState.isMultiSimSupported) "Multi-SIM Device (Dual SIM)" else "Single SIM Device",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${subscriptionsState.activeSubscriptionCount} active subscription(s) detected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }

                    OutlinedButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Permission & Subscription Summary Chips
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureIndicator(label = "READ_PHONE_STATE", enabled = hasPhoneStatePermission)
                FeatureIndicator(label = "READ_PHONE_NUMBERS", enabled = hasPhoneNumbersPermission)
                BadgeChip(
                    text = "Opportunistic: ${opportunisticSubscriptions.size}",
                    color = MaterialTheme.colorScheme.secondary
                )
                BadgeChip(
                    text = "Accessible eSIM: ${accessibleSubscriptions.size}",
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }

        // Permission Required Banner
        if (!subscriptionsState.hasPermission) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Permission Required",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = "READ_PHONE_STATE permission is required to inspect active SIM subscriptions, carrier details, and slot allocations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Grant Permission")
                        }
                    }
                }
            }
        }

        // No SIMs detected
        if (subscriptionsState.hasPermission && subscriptionsState.activeSubscriptions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SimCard,
                            contentDescription = "No SIM",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = "No Active SIM Subscriptions Found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Insert a physical SIM card or activate an eSIM profile in System Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // List each SIM Card
        items(subscriptionsState.activeSubscriptions) { sim ->
            val carrierConfig = remember(sim.subscriptionId) {
                CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId)
            }
            SimSubscriptionCard(
                sim = sim,
                config = carrierConfig,
                details = subscriptionDetailsById[sim.subscriptionId] ?: SimSubscriptionDetails()
            )
        }

        // Opportunistic Subscriptions (CBRS / Secondary Data)
        if (opportunisticSubscriptions.isNotEmpty()) {
            item {
                Text(
                    text = "Opportunistic Subscriptions (${opportunisticSubscriptions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(opportunisticSubscriptions) { sim ->
                val carrierConfig = remember(sim.subscriptionId) {
                    CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId)
                }
                SimSubscriptionCard(
                    sim = sim,
                    config = carrierConfig,
                    details = subscriptionDetailsById[sim.subscriptionId] ?: SimSubscriptionDetails()
                )
            }
        }

        // Accessible eSIM / Manageable Subscriptions
        if (accessibleSubscriptions.isNotEmpty()) {
            item {
                Text(
                    text = "Accessible eSIM Subscriptions (${accessibleSubscriptions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(accessibleSubscriptions) { sim ->
                val carrierConfig = remember(sim.subscriptionId) {
                    CarrierConfigHelper.getCarrierConfig(context, sim.subscriptionId)
                }
                SimSubscriptionCard(
                    sim = sim,
                    config = carrierConfig,
                    details = subscriptionDetailsById[sim.subscriptionId] ?: SimSubscriptionDetails()
                )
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPrefix by remember { mutableStateOf("wfc_") }
    val componentConfig = remember(sim.subscriptionId, selectedPrefix) {
        CarrierConfigHelper.getComponentConfig(context, selectedPrefix, sim.subscriptionId)
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Slot badge + Carrier
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = sim.displaySlotNumber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sim.carrierName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = sim.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (sim.isEmbedded) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "eSIM",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            // Role Badges (Default Voice, SMS, Data)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (sim.isDefaultVoice) {
                    BadgeChip(text = "Default Calls", color = MaterialTheme.colorScheme.primary)
                }
                if (sim.isDefaultSms) {
                    BadgeChip(text = "Default SMS", color = MaterialTheme.colorScheme.primary)
                }
                if (sim.isDefaultData) {
                    BadgeChip(text = "Default Mobile Data", color = MaterialTheme.colorScheme.primary)
                }
                if (sim.isDataRoaming) {
                    BadgeChip(text = "Data Roaming ON", color = MaterialTheme.colorScheme.error)
                }
            }

            HorizontalDivider()

            // Details Grid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SimDetailRow(label = "Subscription ID", value = "${sim.subscriptionId}")
                SimDetailRow(
                    label = "Status (Active / Usable)",
                    value = "${if (details.isActive) "Active" else "Inactive"} / ${if (details.isValidAndUsable) "Usable" else "Unusable"}"
                )
                SimDetailRow(
                    label = "Resolved Slot Index",
                    value = if (details.resolvedSlotIndex >= 0) "${details.resolvedSlotIndex}" else "N/A"
                )
                if (details.slotSubscriptionIds.isNotEmpty()) {
                    SimDetailRow(
                        label = "Slot Sub IDs",
                        value = details.slotSubscriptionIds.joinToString(", ")
                    )
                }
                SimDetailRow(label = "Country ISO", value = sim.countryIso.ifEmpty { "N/A" })
                SimDetailRow(label = "PLMN (MCC-MNC)", value = sim.plmn)
                if (sim.cardId >= 0) {
                    SimDetailRow(label = "Card ID", value = "${sim.cardId}")
                }
                SimDetailRow(
                    label = "Line Number",
                    value = sim.phoneNumber ?: "Restricted / Carrier Unset"
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && details.plans.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Carrier Subscription Plans (${details.plans.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                details.plans.forEach { plan ->
                    val title = plan.title?.toString().orEmpty().ifEmpty { "Carrier Plan" }
                    val summary = plan.summary?.toString().orEmpty().ifEmpty { "No summary" }
                    SimDetailRow(label = title, value = summary)
                }
            }

            HorizontalDivider()

            // Carrier Capabilities (VoLTE, VoWiFi, 5G)
            Text(
                text = "Carrier Configuration & IMS Features",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureIndicator(label = "VoLTE", enabled = config.isVoLteAvailable)
                FeatureIndicator(label = "Wi-Fi Calling (VoWiFi)", enabled = config.isVoWifiAvailable)
                FeatureIndicator(label = "Video Telephony (VT)", enabled = config.isVtAvailable)
                FeatureIndicator(label = "5G NR Allowed", enabled = config.is5gNrEnabled)
            }

            HorizontalDivider()

            NrCarrierConfigSection(nrConfig = config.nrConfig)

            HorizontalDivider()

            VoiceAndWifiCallingSection(voiceConfig = config.voiceAndWifiConfig)

            HorizontalDivider()

            // Component-Scoped Carrier Config (API 34+)
            Text(
                text = "Component Config (API 34+)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("wfc_", "ims_", "5g_").forEach { prefix ->
                    FilterChip(
                        selected = selectedPrefix == prefix,
                        onClick = { selectedPrefix = prefix },
                        label = { Text(prefix, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (componentConfig.isEmpty()) {
                Text(
                    text = "No component keys returned for '$selectedPrefix' (requires API 34+)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    componentConfig.entries.take(6).forEach { (key, value) ->
                        SimDetailRow(label = key, value = value)
                    }
                    if (componentConfig.size > 6) {
                        Text(
                            text = "+${componentConfig.size - 6} more keys",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Displays detailed 5G NR availability flags and signal thresholds from [NrCarrierConfig].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NrCarrierConfigSection(nrConfig: NrCarrierConfig) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "5G NR Carrier Config",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FeatureIndicator(label = "5G NSA", enabled = nrConfig.isNsaSupported)
            FeatureIndicator(label = "5G SA", enabled = nrConfig.isSaSupported)
        }
        if (nrConfig.ssRsrpThresholds.isNotEmpty()) {
            SimDetailRow("SS-RSRP Thresholds", nrConfig.ssRsrpThresholds.joinToString(", "))
        }
        if (nrConfig.ssRsrqThresholds.isNotEmpty()) {
            SimDetailRow("SS-RSRQ Thresholds", nrConfig.ssRsrqThresholds.joinToString(", "))
        }
        if (nrConfig.ssSinrThresholds.isNotEmpty()) {
            SimDetailRow("SS-SINR Thresholds", nrConfig.ssSinrThresholds.joinToString(", "))
        }
    }
}

/**
 * Displays detailed VoLTE, VoWiFi, and call-setting flags from [VoiceAndWifiCallingConfig].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceAndWifiCallingSection(voiceConfig: VoiceAndWifiCallingConfig) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Voice & Wi-Fi Calling Flags",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FeatureIndicator(label = "VoLTE", enabled = voiceConfig.isVoLteAvailable)
            FeatureIndicator(label = "Editable 4G LTE", enabled = voiceConfig.isEditableEnhanced4gLte)
            FeatureIndicator(label = "VoWiFi", enabled = voiceConfig.isVoWifiAvailable)
            FeatureIndicator(label = "WFC Wi-Fi Only", enabled = voiceConfig.isWfcWifiOnlySupported)
            FeatureIndicator(label = "Merge Wi-Fi Calls", enabled = voiceConfig.allowMergeWifiCallsWhenVoWifiOff)
            FeatureIndicator(label = "Caller ID Setting", enabled = voiceConfig.isCallerIdSettingsVisible)
            FeatureIndicator(label = "Call Waiting Setting", enabled = voiceConfig.isCallWaitingSettingsVisible)
        }
    }
}

/**
 * Tinted pill chip displaying a SIM role or status label such as default calls, SMS, data, or roaming.
 */
@Composable
private fun BadgeChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.15f)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

/**
 * Key-value row displaying a single SIM subscription property.
 */
@Composable
private fun SimDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Chip with a status dot indicating whether a carrier or IMS feature is enabled.
 */
@Composable
private fun FeatureIndicator(label: String, enabled: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (enabled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (enabled) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
