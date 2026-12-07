package com.example.droidsample.ui.system

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.system.EventCategory
import com.example.droidsample.system.SystemBroadcastEvent
import com.example.droidsample.system.SystemBroadcastReceiver
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Real-time stream of detected system broadcasts with category filtering,
 * search query matching, and expandable extras payload inspector.
 */
@Composable
fun SystemEventLogView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val events by SystemBroadcastReceiver.eventFlow.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<EventCategory?>(null) }
    var isReceiverActive by remember { mutableStateOf(SystemBroadcastReceiver.isDynamicallyRegistered()) }

    val filteredEvents = remember(events, searchQuery, selectedCategory) {
        events.filter { event ->
            val matchesCategory = selectedCategory == null || event.category == selectedCategory
            val matchesSearch = searchQuery.isBlank() ||
                event.action.contains(searchQuery, ignoreCase = true) ||
                event.summary.contains(searchQuery, ignoreCase = true) ||
                event.extras.any { (k, v) ->
                    k.contains(searchQuery, ignoreCase = true) || v.contains(searchQuery, ignoreCase = true)
                }
            matchesCategory && matchesSearch
        }
    }
    val categoryOptions = remember { listOf<EventCategory?>(null) + EventCategory.entries }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Broadcast Receiver & Filter",
                badge = { LabStatusBadge("${filteredEvents.size} / ${events.size}", tone = LabTone.INFO) },
                headerAction = {
                    LabQuickActions("Clear" to { SystemBroadcastReceiver.clearEvents() }, style = LabActionStyle.OUTLINED)
                },
            ) {
                LabSwitchRow(
                    title = "Dynamic Receiver",
                    checked = isReceiverActive,
                    onCheckedChange = { active ->
                        if (active) SystemBroadcastReceiver.registerDynamic(context) else SystemBroadcastReceiver.unregisterDynamic(context)
                        isReceiverActive = SystemBroadcastReceiver.isDynamicallyRegistered()
                    },
                )
                LabTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search Broadcasts",
                    placeholder = "Filter by action, extra key, or payload...",
                )
                LabChipSelector(
                    options = categoryOptions,
                    selected = selectedCategory,
                    onSelect = { selectedCategory = if (selectedCategory == it && it != null) null else it },
                    labelProvider = { cat ->
                        if (cat == null) "ALL (${events.size})"
                        else "${cat.name} (${events.count { it.category == cat }})"
                    },
                )
            }
        }

        if (filteredEvents.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Search,
                    title = "No broadcast events recorded yet",
                    subtitle = "Plug/unplug charger, toggle airplane mode, or lock screen to trigger events.",
                )
            }
        } else {
            items(filteredEvents, key = { it.id }) { event ->
                EventCardItem(event = event)
            }
        }
    }
}

/**
 * Expandable card displaying a [SystemBroadcastEvent] with its category badge, timestamp,
 * summary, and collapsible intent extras payload.
 */
@Composable
private fun EventCardItem(event: SystemBroadcastEvent) {
    val tone = when (event.category) {
        EventCategory.BATTERY -> LabTone.WARNING
        EventCategory.POWER -> LabTone.PRIMARY
        EventCategory.SCREEN -> LabTone.INFO
        EventCategory.ALARM -> LabTone.ERROR
        EventCategory.CONNECTIVITY -> LabTone.SUCCESS
        else -> LabTone.NEUTRAL
    }
    val payload = remember(event) {
        buildString {
            appendLine("Full Intent Action: ${event.action}")
            if (event.extras.isEmpty()) append("No intent extras available.")
            else event.extras.forEach { (k, v) -> appendLine("$k = $v") }
        }.trimEnd()
    }

    LabCollapsibleSection(
        title = event.action.substringAfterLast("."),
        subtitle = "${event.formattedTime} • ${event.summary}",
        badge = { LabStatusBadge(event.category.name, tone = tone) },
    ) {
        LabKeyValueRow("Epoch Timestamp", "${event.timestamp} ms", monospace = true)
        LabCodeBlock(text = payload, title = "${event.extras.size} Extras")
    }
}
