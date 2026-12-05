package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.persistence.DeviceEventEntity
import com.example.droidsample.persistence.DomainEventCount
import com.example.droidsample.persistence.Severity
import com.example.droidsample.persistence.TelemetryPagingRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

    val domainCounts by repository.observeDomainCounts()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val eventsFlow = remember(ftsQuery, repository) {
        if (ftsQuery.isBlank()) {
            repository.observeRecentEvents(limit = 100)
        } else {
            repository.searchEventsFts(ftsQuery)
        }
    }
    val events by eventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DomainCountsCard(
                domainCounts = domainCounts,
                selectedDomain = domainInput,
                onSelectDomain = { domainInput = it },
            )
        }

        item {
            InsertEventCard(
                domain = domainInput,
                onDomainChange = { domainInput = it },
                eventType = eventTypeInput,
                onEventTypeChange = { eventTypeInput = it },
                payloadJson = payloadInput,
                onPayloadChange = { payloadInput = it },
                selectedSeverity = selectedSeverity,
                onSeverityChange = { selectedSeverity = it },
                onInsertSingle = {
                    val trimmedDomain = domainInput.trim().ifEmpty { "system" }
                    val trimmedType = eventTypeInput.trim().ifEmpty { "CUSTOM_EVENT" }
                    val trimmedPayload = payloadInput.trim().ifEmpty { "{}" }
                    scope.launch {
                        repository.logEvent(
                            domain = trimmedDomain,
                            eventType = trimmedType,
                            payloadJson = trimmedPayload,
                            severity = selectedSeverity,
                        ).onSuccess { rowId ->
                            onShowMessage("Inserted event #$rowId ($trimmedDomain / $selectedSeverity)")
                        }.onFailure { err ->
                            onShowMessage("Insert failed: ${err.message ?: "unknown error"}")
                        }
                    }
                },
                onInsertBatch = {
                    scope.launch {
                        var insertedCount = 0
                        SAMPLE_DOMAINS.forEachIndexed { idx, sampleDomain ->
                            val sev = Severity.entries[idx % Severity.entries.size]
                            val result = repository.logEvent(
                                domain = sampleDomain,
                                eventType = "SAMPLE_${sev.name}",
                                payloadJson = """{"batchIndex":$idx,"domain":"$sampleDomain"}""",
                                severity = sev,
                            )
                            if (result.isSuccess) insertedCount++
                        }
                        onShowMessage("Inserted $insertedCount sample events")
                    }
                },
            )
        }

        item {
            SearchAndPruneCard(
                ftsQuery = ftsQuery,
                onFtsQueryChange = { ftsQuery = it },
                resultCount = events.size,
                onPruneOlderThanMs = { ageMs, label ->
                    scope.launch {
                        val cutoff = System.currentTimeMillis() - ageMs
                        repository.pruneOlderThan(cutoff)
                            .onSuccess { deleted ->
                                onShowMessage("Pruned $deleted events ($label)")
                            }
                            .onFailure { err ->
                                onShowMessage("Prune failed: ${err.message ?: "unknown error"}")
                            }
                    }
                },
            )
        }

        item {
            Text(
                text = if (ftsQuery.isBlank()) {
                    "Recent Room Events (${events.size})"
                } else {
                    "FTS4 Matches for \"$ftsQuery\" (${events.size})"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (events.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Text(
                        text = if (ftsQuery.isBlank()) {
                            "No events in Room database. Insert an event above."
                        } else {
                            "No FTS4 matches found for \"$ftsQuery\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(events, key = { it.id }) { event ->
                DeviceEventRowCard(event = event)
            }
        }
    }
}

/**
 * Displays per-domain event counts and lets the user filter by [selectedDomain].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DomainCountsCard(
    domainCounts: List<DomainEventCount>,
    selectedDomain: String,
    onSelectDomain: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val total = domainCounts.sumOf { it.count }
            Text(
                text = "Domain Counts (Total: $total)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (domainCounts.isEmpty()) {
                Text(
                    text = "No domain counts recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    domainCounts.forEach { item ->
                        FilterChip(
                            selected = selectedDomain == item.domain,
                            onClick = { onSelectDomain(item.domain) },
                            label = { Text("${item.domain}: ${item.count}") },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Card form for composing and inserting single or batched Room device events.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsertEventCard(
    domain: String,
    onDomainChange: (String) -> Unit,
    eventType: String,
    onEventTypeChange: (String) -> Unit,
    payloadJson: String,
    onPayloadChange: (String) -> Unit,
    selectedSeverity: Severity,
    onSeverityChange: (Severity) -> Unit,
    onInsertSingle: () -> Unit,
    onInsertBatch: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Insert Room Event",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Text(
                text = "Domain",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SAMPLE_DOMAINS.forEach { preset ->
                    FilterChip(
                        selected = domain == preset,
                        onClick = { onDomainChange(preset) },
                        label = { Text(preset) },
                    )
                }
            }

            OutlinedTextField(
                value = domain,
                onValueChange = onDomainChange,
                label = { Text("Domain") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Severity",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Severity.entries.forEach { severity ->
                    FilterChip(
                        selected = selectedSeverity == severity,
                        onClick = { onSeverityChange(severity) },
                        label = { Text(severity.name) },
                    )
                }
            }

            OutlinedTextField(
                value = eventType,
                onValueChange = onEventTypeChange,
                label = { Text("Event Type") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = payloadJson,
                onValueChange = onPayloadChange,
                label = { Text("Payload JSON") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onInsertSingle,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("Insert Event")
                }
                OutlinedButton(
                    onClick = onInsertBatch,
                ) {
                    Text("Seed 5")
                }
            }
        }
    }
}

/**
 * Card for entering an FTS4 search query, showing [resultCount], and pruning older events.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchAndPruneCard(
    ftsQuery: String,
    onFtsQueryChange: (String) -> Unit,
    resultCount: Int,
    onPruneOlderThanMs: (Long, String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "FTS4 Full-Text Search & Pruning",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            OutlinedTextField(
                value = ftsQuery,
                onValueChange = onFtsQueryChange,
                label = { Text("Search domain, event_type, or payload_json") },
                placeholder = { Text("e.g. KEYSTORE, network, WAL") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (ftsQuery.isNotEmpty()) {
                        IconButton(onClick = { onFtsQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Showing $resultCount event(s)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Prune Events",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OutlinedButton(onClick = { onPruneOlderThanMs(60_000L, "> 1 min") }) {
                    Text("> 1 min")
                }
                OutlinedButton(onClick = { onPruneOlderThanMs(3_600_000L, "> 1 hr") }) {
                    Text("> 1 hr")
                }
                OutlinedButton(onClick = { onPruneOlderThanMs(-1_000L, "all") }) {
                    Text("Prune All")
                }
            }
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
    val formattedTime = remember(event.createdAtMs) {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(event.createdAtMs))
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeverityBadge(severity = event.severity)
                    Text(
                        text = event.domain,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "#${event.id} • $formattedTime",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = event.eventType,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = event.payloadJson,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Color-coded badge displaying the [Severity] level name.
 */
@Composable
private fun SeverityBadge(severity: Severity) {
    val (containerColor, contentColor) = when (severity) {
        Severity.DEBUG -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        Severity.INFO -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        Severity.WARN -> Color(0xFFFFF3CD) to Color(0xFF664D03)
        Severity.ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        Severity.CRITICAL -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
    }
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.extraSmall,
    ) {
        Text(
            text = severity.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
