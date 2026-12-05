package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.persistence.AppPreferencesDataStore
import com.example.droidsample.persistence.AppPreferencesSnapshot
import com.example.droidsample.persistence.ExportFormat
import kotlinx.coroutines.launch

private val PRESET_DOMAINS = listOf("system", "connectivity", "security", "sensors", "media")
private val PRESET_FEATURES = listOf(
    "persistence",
    "connectivity",
    "security",
    "media",
    "camera",
    "sensors",
    "workmanager",
    "graphics",
)

/**
 * Interactive tab for reading and mutating [AppPreferencesDataStore] values:
 * last visited domain, telemetry toggle, export format chips, and pinned features.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreferencesDataStoreTab(
    preferencesDataStore: AppPreferencesDataStore,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val snapshot by preferencesDataStore.preferencesFlow
        .collectAsStateWithLifecycle(initialValue = AppPreferencesSnapshot())

    var domainDraft by rememberSaveable(snapshot.lastVisitedDomain) {
        mutableStateOf(snapshot.lastVisitedDomain)
    }
    var customFeatureInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SnapshotSummaryCard(snapshot = snapshot)
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Last Visited Domain",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PRESET_DOMAINS.forEach { domain ->
                            FilterChip(
                                selected = snapshot.lastVisitedDomain == domain,
                                onClick = {
                                    domainDraft = domain
                                    scope.launch {
                                        preferencesDataStore.setLastVisitedDomain(domain)
                                        onShowMessage("Saved last domain: $domain")
                                    }
                                },
                                label = { Text(domain) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = domainDraft,
                            onValueChange = { domainDraft = it },
                            label = { Text("Custom domain") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val cleaned = domainDraft.trim()
                                    .ifEmpty { AppPreferencesSnapshot.DEFAULT_DOMAIN }
                                scope.launch {
                                    preferencesDataStore.setLastVisitedDomain(cleaned)
                                    onShowMessage("Saved last domain: $cleaned")
                                }
                            },
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Telemetry Enabled",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (snapshot.telemetryEnabled) {
                                    "Background & UI telemetry collection active"
                                } else {
                                    "Telemetry collection paused"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = snapshot.telemetryEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    preferencesDataStore.setTelemetryEnabled(enabled)
                                    onShowMessage("Telemetry ${if (enabled) "enabled" else "disabled"}")
                                }
                            },
                        )
                    }

                    HorizontalDivider()

                    Text(
                        text = "Preferred Export Format",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ExportFormat.entries.forEach { format ->
                            FilterChip(
                                selected = snapshot.preferredExportFormat == format,
                                onClick = {
                                    scope.launch {
                                        preferencesDataStore.setPreferredExportFormat(format)
                                        onShowMessage("Export format set to ${format.name}")
                                    }
                                },
                                label = { Text(format.name) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Pinned Features (${snapshot.pinnedFeatures.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    val allChips = (PRESET_FEATURES + snapshot.pinnedFeatures).distinct()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        allChips.forEach { featureId ->
                            val isPinned = featureId in snapshot.pinnedFeatures
                            FilterChip(
                                selected = isPinned,
                                onClick = {
                                    scope.launch {
                                        preferencesDataStore.togglePinnedFeature(featureId)
                                    }
                                },
                                label = { Text(featureId) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = customFeatureInput,
                            onValueChange = { customFeatureInput = it },
                            label = { Text("Custom feature ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val trimmed = customFeatureInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    scope.launch {
                                        preferencesDataStore.togglePinnedFeature(trimmed)
                                        customFeatureInput = ""
                                    }
                                }
                            },
                        ) {
                            Text("Toggle")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    preferencesDataStore.setPinnedFeatures(PRESET_FEATURES.toSet())
                                    onShowMessage("Pinned all preset features")
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Pin Presets")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    preferencesDataStore.clearAll()
                                    onShowMessage("Cleared all DataStore preferences")
                                }
                            },
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null)
                            Text("Reset All")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Displays a summary card showing the current live [AppPreferencesSnapshot].
 */
@Composable
private fun SnapshotSummaryCard(snapshot: AppPreferencesSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Live DataStore Snapshot",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = "lastVisitedDomain = \"${snapshot.lastVisitedDomain}\"",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "telemetryEnabled = ${snapshot.telemetryEnabled}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "preferredExportFormat = ${snapshot.preferredExportFormat.name}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "pinnedFeatures = ${snapshot.pinnedFeatures.sorted()}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
