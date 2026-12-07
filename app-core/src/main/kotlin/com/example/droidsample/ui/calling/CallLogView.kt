package com.example.droidsample.ui.calling

import android.Manifest
import android.database.MatrixCursor
import android.provider.CallLog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhonePaused
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.CallLogEntry
import com.example.droidsample.calling.CallLogRepository
import com.example.droidsample.calling.CallTriggerHelper
import com.example.droidsample.calling.CallType
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.resolveLabToneColors
import kotlinx.coroutines.launch

/**
 * Displays the device call log with search, call-type filtering, permission handling, and direct calling.
 */
@Composable
fun CallLogView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<CallType?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var rawLogs by remember { mutableStateOf<List<CallLogEntry>>(emptyList()) }
    var hasPermission by remember { mutableStateOf(CallLogRepository.hasReadCallLogPermission(context)) }
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }

    fun refreshLogs() {
        scope.launch {
            isLoading = true
            hasPermission = CallLogRepository.hasReadCallLogPermission(context)
            rawLogs = if (hasPermission) {
                CallLogRepository.queryCallLogs(context).getOrElse { e ->
                    Toast.makeText(context, "Error reading call logs: ${e.message}", Toast.LENGTH_SHORT).show()
                    emptyList()
                }
            } else {
                emptyList()
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { refreshLogs() }

    val readPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        val msg = if (granted) "Permission granted. Reading real call logs..." else "READ_CALL_LOG permission is required to view call logs."
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        refreshLogs()
    }

    val callPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val numberToCall = pendingCallNumber
        pendingCallNumber = null
        if (granted && !numberToCall.isNullOrBlank()) {
            CallTriggerHelper.makeDirectCall(context, numberToCall).onFailure {
                Toast.makeText(context, "Call failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        } else if (!granted) {
            Toast.makeText(context, "CALL_PHONE permission is required to place direct calls", Toast.LENGTH_SHORT).show()
        }
    }

    val triggerCall: (String) -> Unit = { number ->
        if (number.isBlank()) {
            Toast.makeText(context, "Invalid phone number", Toast.LENGTH_SHORT).show()
        } else if (CallTriggerHelper.hasCallPhonePermission(context)) {
            CallTriggerHelper.makeDirectCall(context, number).onFailure {
                Toast.makeText(context, "Call failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            pendingCallNumber = number
            callPermLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    val filteredLogs = remember(rawLogs, searchQuery, selectedTypeFilter) {
        CallLogRepository.filterEntries(rawLogs, searchQuery, selectedTypeFilter)
    }

    LabTabPage(modifier = modifier) {
        if (!hasPermission) {
            item {
                LabBanner(
                    title = "Permission Notice",
                    message = "Grant READ_CALL_LOG to view real phone call history.",
                    tone = LabTone.WARNING,
                    actionLabel = "Grant",
                    onAction = { readPermLauncher.launch(Manifest.permission.READ_CALL_LOG) },
                )
            }
        }
        item {
            LabMetricCard(
                title = "Call History Summary",
                metrics = listOf(
                    LabMetric("Visible Logs", "${filteredLogs.size}", Icons.Default.History, if (filteredLogs.isNotEmpty()) LabTone.PRIMARY else LabTone.NEUTRAL),
                    LabMetric("Total Loaded", "${rawLogs.size}", Icons.Default.Call, if (hasPermission) LabTone.SUCCESS else LabTone.WARNING),
                ),
            )
        }
        item {
            LabSectionCard(title = "Filter & Controls") {
                LabTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search by name or number",
                    trailingIcon = { if (searchQuery.isNotEmpty()) IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, "Clear") } },
                )
                LabChipSelector(
                    options = listOf<CallType?>(null) + CallType.entries,
                    selected = selectedTypeFilter,
                    onSelect = { selectedTypeFilter = if (selectedTypeFilter == it) null else it },
                    labelProvider = { it?.displayName ?: "All" },
                    scrollable = true,
                )
                LabQuickActions(
                    "Refresh" to { refreshLogs() },
                    "Add Sample Row" to {
                        MatrixCursor(CallLogRepository.PROJECTION).apply {
                            addRow(arrayOf<Any?>(999L, "+1 (555) 010-9988", "Sample Telecom Contact", System.currentTimeMillis(), 95L, CallLog.Calls.INCOMING_TYPE))
                        }.use { c ->
                            if (c.moveToFirst()) {
                                val parsed = CallLogRepository.parseCursorRow(c)
                                rawLogs = listOf(parsed) + rawLogs.filterNot { it.id == parsed.id }
                            }
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        when {
            isLoading -> item { Box(modifier = Modifier.fillMaxWidth().padding(DroidSpacing.xl), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            filteredLogs.isEmpty() -> item {
                LabEmptyState(
                    icon = Icons.Default.History,
                    title = if (!hasPermission) "Call Log Permission Needed" else "No Call Logs Found",
                    subtitle = if (!hasPermission) "Grant READ_CALL_LOG permission to view device calls" else "No matching call logs found on this device",
                    actionLabel = if (!hasPermission) "Grant Permission" else null,
                    onAction = if (!hasPermission) ({ readPermLauncher.launch(Manifest.permission.READ_CALL_LOG) }) else null,
                )
            }
            else -> items(filteredLogs, key = { it.id }) { log -> CallLogItemCard(log = log, onCallClick = { triggerCall(log.number) }) }
        }
    }
}

/**
 * Card displaying a single call log entry's type icon, caller name/number, timestamp, duration, and call button.
 */
@Composable
private fun CallLogItemCard(
    log: CallLogEntry,
    onCallClick: () -> Unit,
) {
    val (icon, tone) = getCallTypeIconAndTone(log.type)
    val toneColors = resolveLabToneColors(tone)

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DroidSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(modifier = Modifier.size(40.dp), shape = CircleShape, color = toneColors.container) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = log.type.displayName, tint = toneColors.accent, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(DroidSpacing.md))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(log.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                    LabStatusBadge(log.type.displayName, tone = tone)
                }
                if (!log.cachedName.isNullOrBlank()) {
                    Text(log.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = "${LabFormatters.formatTimestamp(log.dateEpochMillis, withDate = true)} • ${log.formattedDuration} (${log.durationSeconds}s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onCallClick) {
                Icon(Icons.Default.Call, contentDescription = "Call", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * Maps a [CallType] to its representative [ImageVector] icon and semantic [LabTone].
 */
private fun getCallTypeIconAndTone(type: CallType): Pair<ImageVector, LabTone> = when (type) {
    CallType.INCOMING -> Icons.AutoMirrored.Filled.CallReceived to LabTone.SUCCESS
    CallType.OUTGOING -> Icons.AutoMirrored.Filled.CallMade to LabTone.INFO
    CallType.MISSED -> Icons.AutoMirrored.Filled.CallMissed to LabTone.ERROR
    CallType.VOICEMAIL -> Icons.Default.Voicemail to LabTone.WARNING
    CallType.REJECTED -> Icons.Default.PhonePaused to LabTone.ERROR
    CallType.BLOCKED -> Icons.Default.Block to LabTone.NEUTRAL
    CallType.OTHER -> Icons.AutoMirrored.Filled.PhoneCallback to LabTone.PRIMARY
}
