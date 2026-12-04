package com.example.droidsample.ui.telephony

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephony.TelephonyCapabilitiesSnapshot

/**
 * Displays hardware, modem, per-slot SIM/modem state, radio activity, carrier IDs,
 * and MMS/hardware metadata from [TelephonyCapabilitiesSnapshot].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelephonyCapabilitiesView(
    snapshot: TelephonyCapabilitiesSnapshot,
    hasTelephonyHardware: Boolean,
    hasReadPhoneStatePermission: Boolean,
    slotModemStates: Map<Int, Boolean>,
    carrierRestrictionStatus: String,
    subscriptionScopedOperator: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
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
                            imageVector = Icons.Default.Info,
                            contentDescription = "Telephony Capabilities",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Modem & Hardware Capabilities",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Hardware: ${if (hasTelephonyHardware) "Present" else "Absent"} • " +
                                "Phone State Perm: ${if (hasReadPhoneStatePermission) "Granted" else "Missing"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }

                    OutlinedButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Capabilities",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Modem & Slot States Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Modem & SIM Slot Telemetry",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    CapabilityRow("Active / Supported Modems", "${snapshot.activeModemCount} / ${snapshot.supportedModemCount}")
                    CapabilityRow("Phone Type", snapshot.phoneTypeLabel)
                    CapabilityRow("SIM State", snapshot.simStateLabel)
                    CapabilityRow("ICC Card Present", if (snapshot.hasIccCard) "Yes" else "No")
                    CapabilityRow("Call State", snapshot.callStateLabel)
                    CapabilityRow("Data Activity", snapshot.dataActivityLabel)
                    CapabilityRow("Data / Voice Network Type", "${snapshot.dataNetworkType} / ${snapshot.voiceNetworkType}")
                    CapabilityRow("Carrier Restriction (API 34+)", carrierRestrictionStatus)

                    if (snapshot.slotSimStates.isNotEmpty() || slotModemStates.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = "Per-Slot States",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val slots = (snapshot.slotSimStates.keys + slotModemStates.keys).sorted()
                        slots.forEach { slot ->
                            val simState = snapshot.slotSimStates[slot] ?: "Unknown"
                            val modemEnabled = slotModemStates[slot]
                            val modemText = when (modemEnabled) {
                                true -> "Modem ON"
                                false -> "Modem OFF"
                                null -> "Unknown"
                            }
                            CapabilityRow("Slot $slot", "$simState ($modemText)")
                        }
                    }
                }
            }
        }

        // Device & Radio Capabilities Flags Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Radio & Accessibility Flags",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CapabilityFlagChip("Telephony HW", snapshot.hasTelephonyHardware)
                        CapabilityFlagChip("Voice", snapshot.isVoiceCapable)
                        CapabilityFlagChip("SMS", snapshot.isSmsCapable)
                        CapabilityFlagChip("Data Capable", snapshot.isDataCapable)
                        CapabilityFlagChip("Data Enabled", snapshot.isDataEnabled)
                        CapabilityFlagChip("Data Allowed", snapshot.isDataConnectionAllowed)
                        CapabilityFlagChip("Data Roaming", snapshot.isDataRoamingEnabled)
                        CapabilityFlagChip("World Phone", snapshot.isWorldPhone)
                        CapabilityFlagChip("Concurrent Voice+Data", snapshot.isConcurrentVoiceAndDataSupported)
                        CapabilityFlagChip("Manual Net Select", snapshot.isManualNetworkSelectionAllowed)
                        CapabilityFlagChip("HAC", snapshot.isHearingAidCompatibilitySupported)
                        CapabilityFlagChip("TTY", snapshot.isTtyModeSupported)
                        CapabilityFlagChip("RTT", snapshot.isRttSupported)
                    }
                }
            }
        }

        // Carrier, MMS & Hardware Metadata Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Carrier, MMS & Hardware Metadata",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    CapabilityRow("SIM Operator", snapshot.simOperator.ifEmpty { "N/A" })
                    CapabilityRow("SIM Operator Name", snapshot.simOperatorName.ifEmpty { "N/A" })
                    CapabilityRow(
                        "Scoped Sub Operator",
                        subscriptionScopedOperator ?: "N/A"
                    )
                    CapabilityRow("Carrier ID", "${snapshot.simCarrierId}")
                    CapabilityRow("Carrier ID Name", snapshot.simCarrierIdName.ifEmpty { "N/A" })
                    CapabilityRow("Visual Voicemail Pkg", snapshot.visualVoicemailPackageName ?: "N/A")
                    CapabilityRow("MMS User-Agent", snapshot.mmsUserAgent ?: "N/A")
                    CapabilityRow("MMS UAProf URL", snapshot.mmsUaProfUrl ?: "N/A")
                    CapabilityRow("TAC (Type Allocation)", snapshot.typeAllocationCode ?: "N/A")
                    CapabilityRow("Manufacturer Code", snapshot.manufacturerCode ?: "N/A")
                    CapabilityRow("Emergency Numbers", "${snapshot.emergencyNumberCount}")
                    CapabilityRow(
                        "Allowed Net Types (User)",
                        "0x${snapshot.allowedNetworkTypesUser.toString(16)}"
                    )
                    CapabilityRow(
                        "Allowed Net Types (Carrier)",
                        "0x${snapshot.allowedNetworkTypesCarrier.toString(16)}"
                    )
                }
            }
        }
    }
}

/**
 * Key-value row displaying a single telephony capability property.
 */
@Composable
private fun CapabilityRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.5f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Compact pill chip indicating whether a boolean telephony capability flag is enabled.
 */
@Composable
private fun CapabilityFlagChip(label: String, enabled: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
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
