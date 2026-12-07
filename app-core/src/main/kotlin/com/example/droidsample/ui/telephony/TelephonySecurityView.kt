package com.example.droidsample.ui.telephony

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.telephony.IdentifierAuditResult
import com.example.droidsample.telephony.TelephonySecurityReport
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Displays the platform telephony security audit header, summary KPIs, and per-identifier audit cards with a re-run action.
 */
@Composable
fun TelephonySecurityView(
    securityReport: TelephonySecurityReport,
    onRerunAudit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Platform Security Audit",
                subtitle = "Android ${securityReport.apiLevel} Security Sandbox",
                icon = Icons.Default.Security,
                headerAction = {
                    IconButton(onClick = onRerunAudit) {
                        Icon(Icons.Default.Refresh, contentDescription = "Re-audit")
                    }
                },
                metrics = listOf(
                    LabMetric("Carrier Privileges", if (securityReport.hasCarrierPrivileges) "Granted" else "None", tone = if (securityReport.hasCarrierPrivileges) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("eSIM (eUICC)", if (securityReport.isEuiccSupported) "Supported" else "Not Present", tone = if (securityReport.isEuiccSupported) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        item { LabBanner(securityReport.overallSummary, tone = LabTone.INFO) }

        items(securityReport.results) { auditResult -> IdentifierAuditCard(auditResult) }

        item {
            LabCollapsibleSection(
                title = "Why Are Hardware Identifiers Protected?",
                icon = Icons.Default.Info,
                initialExpanded = false,
            ) {
                Text(
                    text = "Starting with Android 10 (API 29), non-resettable hardware IDs (IMEI, MEID, IMSI, and SIM serial number) are strictly protected. " +
                        "Standard third-party apps holding READ_PHONE_STATE will receive a SecurityException when querying them. Access is strictly restricted to:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    "• Apps with READ_PRIVILEGED_PHONE_STATE (System image apps only)",
                    "• Apps with UICC Carrier Privileges (verified via SIM certificate)",
                    "• Device Owner or Profile Owner apps in enterprise environments",
                ).forEach { bullet ->
                    Text(bullet, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                }
                Text(
                    text = "For device tracking and analytics, Google guidelines mandate the use of resettable identifiers like Settings.Secure.ANDROID_ID or custom UUIDs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Card detailing an individual restricted telephony identifier's accessibility, masked value, required permission, and restriction reason.
 */
@Composable
private fun IdentifierAuditCard(result: IdentifierAuditResult) {
    val tone = if (result.accessible) LabTone.SUCCESS else LabTone.ERROR
    LabSectionCard(
        title = result.identifierName,
        icon = if (result.accessible) Icons.Default.VerifiedUser else Icons.Default.Lock,
        tone = tone,
        badge = { LabStatusBadge(result.statusChipText, tone = tone) },
    ) {
        LabKeyValueList(
            *buildList {
                if (result.accessible && result.valueOrMasked != null) add("Probed Value (Masked)" to result.valueOrMasked)
                add("Required Permission" to result.requiredPermission)
                add("Severity" to result.severity.label)
                add("Restriction Introduced" to "API ${result.apiLevelIntroducedRestriction}+")
            }.toTypedArray(),
            monospace = true,
        )
        HorizontalDivider()
        Text(result.restrictionReason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
