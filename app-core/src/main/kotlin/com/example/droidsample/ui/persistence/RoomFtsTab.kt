package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.persistence.DeviceEventEntity
import com.example.droidsample.persistence.DeviceEventFtsEntity
import com.example.droidsample.persistence.Severity
import com.example.droidsample.persistence.TelemetryPagingRepository
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

private val SAMPLE_DOMAINS = listOf("system", "connectivity", "security", "sensors", "media")

/**
 * Interactive tab for inserting [DeviceEventEntity] records into Room, running live FTS4
 * full-text searches, inspecting domain counts, and pruning older telemetry records.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoomFtsTab(
    repository: TelemetryPagingRepository,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var domainInput by rememberSaveable { mutableStateOf("system") }
    var eventTypeInput by rememberSaveable { mutableStateOf("HEARTBEAT") }
    var payloadInput by rememberSaveable { mutableStateOf("""{"source":"ui","ok":true}""") }
    var selectedSeverity by rememberSaveable { mutableStateOf(Severity.INFO) }
    var ftsQuery by rememberSaveable { mutableStateOf("") }

    val domainCounts by repository.observeDomainCounts().collectAsStateWithLifecycle(initialValue = emptyList())
    val eventsFlow = remember(ftsQuery, repository) {
        if (ftsQuery.isBlank()) repository.observeRecentEvents(limit = 100) else repository.searchEventsFts(ftsQuery)
    }
    val events by eventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val pruneOlderThan: (Long, String) -> Unit = { ageMs, label ->
        scope.launch {
            repository.pruneOlderThan(System.currentTimeMillis() - ageMs)
                .onSuccess { onShowMessage("Pruned $it events ($label)") }
                .onFailure { onShowMessage("Prune failed: ${it.message ?: "unknown error"}") }
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            val total = domainCounts.sumOf { it.count }
            LabSectionCard(title = "Domain Counts (Total: $total)") {
                if (domainCounts.isEmpty()) {
                    Text("No domain counts recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        domainCounts.forEach { item ->
                            FilterChip(
                                selected = domainInput == item.domain,
                                onClick = { domainInput = item.domain },
                                label = { Text("${item.domain}: ${item.count}") },
                            )
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(title = "Insert Room Event") {
                Text("Domain", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabChipSelector(SAMPLE_DOMAINS, domainInput, { domainInput = it }, { it })
                LabTextField(value = domainInput, onValueChange = { domainInput = it }, label = "Domain")

                Text("Severity", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabChipSelector(Severity.entries, selectedSeverity, { selectedSeverity = it }, { it.name })

                LabTextField(value = eventTypeInput, onValueChange = { eventTypeInput = it }, label = "Event Type")
                LabTextField(value = payloadInput, onValueChange = { payloadInput = it }, label = "Payload JSON", singleLine = false, monospace = true)

                LabActionRow(
                    listOf(
                        LabAction("Insert Event", {
                            val d = domainInput.trim().ifEmpty { "system" }
                            val t = eventTypeInput.trim().ifEmpty { "CUSTOM_EVENT" }
                            val p = payloadInput.trim().ifEmpty { "{}" }
                            scope.launch {
                                repository.logEvent(domain = d, eventType = t, payloadJson = p, severity = selectedSeverity)
                                    .onSuccess { rowId -> onShowMessage("Inserted event #$rowId ($d / $selectedSeverity)") }
                                    .onFailure { err -> onShowMessage("Insert failed: ${err.message ?: "unknown error"}") }
                            }
                            Unit
                        }, Icons.Filled.Add),
                        LabAction("Seed 5", {
                            scope.launch {
                                var insertedCount = 0
                                SAMPLE_DOMAINS.forEachIndexed { idx, sampleDomain ->
                                    val sev = Severity.entries[idx % Severity.entries.size]
                                    val res = repository.logEvent(
                                        domain = sampleDomain,
                                        eventType = "SAMPLE_${sev.name}",
                                        payloadJson = """{"batchIndex":$idx,"domain":"$sampleDomain"}""",
                                        severity = sev,
                                    )
                                    if (res.isSuccess) insertedCount++
                                }
                                onShowMessage("Inserted $insertedCount sample events")
                            }
                            Unit
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "FTS4 Full-Text Search & Pruning",
                subtitle = "Showing ${events.size} event(s)",
                icon = Icons.Filled.Search,
            ) {
                LabTextField(
                    value = ftsQuery,
                    onValueChange = { ftsQuery = it },
                    label = "Search domain, event_type, or payload_json",
                    placeholder = "e.g. KEYSTORE, network, WAL",
                    trailingIcon = if (ftsQuery.isNotEmpty()) {
                        { IconButton(onClick = { ftsQuery = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") } }
                    } else null,
                )
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Prune Events", style = MaterialTheme.typography.labelLarge)
                }
                LabQuickActions(
                    "> 1 min" to { pruneOlderThan(60_000L, "> 1 min") },
                    "> 1 hr" to { pruneOlderThan(3_600_000L, "> 1 hr") },
                    "Prune All" to { pruneOlderThan(-1_000L, "all") },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            Text(
                text = if (ftsQuery.isBlank()) "Recent Room Events (${events.size})" else "FTS4 Matches for \"$ftsQuery\" (${events.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (events.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Filled.Storage,
                    title = if (ftsQuery.isBlank()) "No events in Room database" else "No FTS4 matches found",
                    subtitle = if (ftsQuery.isBlank()) "Insert an event above to populate Room + FTS4." else "No FTS4 matches found for \"$ftsQuery\".",
                )
            }
        } else {
            items(events, key = { it.id }) { event -> DeviceEventRowCard(event = event) }
        }
    }
}

/**
 * Renders a summary card for a single [DeviceEventEntity] record.
 */
@Composable
internal fun DeviceEventRowCard(
    event: DeviceEventEntity,
    modifier: Modifier = Modifier,
) {
    val formattedTime = remember(event.createdAtMs) { LabFormatters.formatTimestamp(event.createdAtMs) }
    val ftsProjection = remember(event.domain, event.eventType, event.payloadJson) {
        DeviceEventFtsEntity(
            domain = event.domain,
            eventType = event.eventType,
            payloadJson = event.payloadJson,
        )
    }
    Card(modifier = modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tone = when (event.severity) {
                        Severity.DEBUG -> LabTone.NEUTRAL
                        Severity.INFO -> LabTone.PRIMARY
                        Severity.WARN -> LabTone.WARNING
                        Severity.ERROR, Severity.CRITICAL -> LabTone.ERROR
                    }
                    LabStatusBadge(text = event.severity.name, tone = tone)
                    Text(ftsProjection.domain, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Text("#${event.id} • $formattedTime", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LabKeyValueRow(label = "FTS Domain / Type", value = "${ftsProjection.domain} • ${ftsProjection.eventType}")
            Text(event.eventType, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            LabCodeBlock(text = ftsProjection.payloadJson, title = "FTS4 Indexed Payload", maxHeight = 100.dp)
        }
    }
}
