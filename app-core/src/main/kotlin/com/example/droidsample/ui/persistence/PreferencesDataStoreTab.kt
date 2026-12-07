package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.persistence.AppPreferencesDataStore
import com.example.droidsample.persistence.AppPreferencesSnapshot
import com.example.droidsample.persistence.ExportFormat
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabMultiChipSelector
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

private val PRESET_DOMAINS = listOf("system", "connectivity", "security", "sensors", "media")
private val PRESET_FEATURES = listOf("persistence", "connectivity", "security", "media", "camera", "sensors", "workmanager", "graphics")

/**
 * Interactive tab for reading and mutating [AppPreferencesDataStore] values:
 * last visited domain, telemetry toggle, export format chips, and pinned features.
 */
@Composable
internal fun PreferencesDataStoreTab(
    preferencesDataStore: AppPreferencesDataStore,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val snapshot by preferencesDataStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferencesSnapshot())

    var domainDraft by rememberSaveable(snapshot.lastVisitedDomain) { mutableStateOf(snapshot.lastVisitedDomain) }
    var customFeatureInput by rememberSaveable { mutableStateOf("") }

    LabTabPage(modifier = modifier) {
        item {
            LabInfoSection(
                "Live DataStore Snapshot",
                "lastVisitedDomain" to "\"${snapshot.lastVisitedDomain}\"",
                "telemetryEnabled" to snapshot.telemetryEnabled.toString(),
                "preferredExportFormat" to snapshot.preferredExportFormat.name,
                "pinnedFeatures" to snapshot.pinnedFeatures.sorted().toString(),
                tone = LabTone.INFO,
                monospace = true,
                copyable = true,
            )
        }

        item {
            LabSectionCard(title = "Last Visited Domain") {
                LabChipSelector(
                    options = PRESET_DOMAINS,
                    selected = snapshot.lastVisitedDomain,
                    onSelect = { domain ->
                        domainDraft = domain
                        scope.launch {
                            preferencesDataStore.setLastVisitedDomain(domain)
                            onShowMessage("Saved last domain: $domain")
                        }
                    },
                    labelProvider = { it },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(value = domainDraft, onValueChange = { domainDraft = it }, label = "Custom domain", modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            val cleaned = domainDraft.trim().ifEmpty { AppPreferencesSnapshot.DEFAULT_DOMAIN }
                            scope.launch {
                                preferencesDataStore.setLastVisitedDomain(cleaned)
                                onShowMessage("Saved last domain: $cleaned")
                            }
                        },
                    ) { Text("Save") }
                }
            }
        }

        item {
            LabSectionCard(title = "Telemetry & Export") {
                LabSwitchRow(
                    title = "Telemetry Enabled",
                    subtitle = if (snapshot.telemetryEnabled) "Background & UI telemetry collection active" else "Telemetry collection paused",
                    checked = snapshot.telemetryEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            preferencesDataStore.setTelemetryEnabled(enabled)
                            onShowMessage("Telemetry ${if (enabled) "enabled" else "disabled"}")
                        }
                    },
                )
                HorizontalDivider()
                Text("Preferred Export Format", style = MaterialTheme.typography.titleSmall)
                LabChipSelector(
                    options = ExportFormat.entries,
                    selected = snapshot.preferredExportFormat,
                    onSelect = { format ->
                        scope.launch {
                            preferencesDataStore.setPreferredExportFormat(format)
                            onShowMessage("Export format set to ${format.name}")
                        }
                    },
                    labelProvider = { it.name },
                )
            }
        }

        item {
            val allChips = (PRESET_FEATURES + snapshot.pinnedFeatures).distinct()
            LabSectionCard(title = "Pinned Features (${snapshot.pinnedFeatures.size})", icon = Icons.Filled.PushPin) {
                LabMultiChipSelector(
                    options = allChips,
                    selected = snapshot.pinnedFeatures,
                    onToggle = { featureId ->
                        scope.launch { preferencesDataStore.togglePinnedFeature(featureId) }
                    },
                    labelProvider = { it },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(value = customFeatureInput, onValueChange = { customFeatureInput = it }, label = "Custom feature ID", modifier = Modifier.weight(1f))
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
                    ) { Text("Toggle") }
                }
                LabActionRow(
                    listOf(
                        LabAction("Pin Presets", {
                            scope.launch {
                                preferencesDataStore.setPinnedFeatures(PRESET_FEATURES.toSet())
                                onShowMessage("Pinned all preset features")
                            }
                            Unit
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Reset All", {
                            scope.launch {
                                preferencesDataStore.clearAll()
                                onShowMessage("Cleared all DataStore preferences")
                            }
                            Unit
                        }, Icons.Filled.RestartAlt, LabActionStyle.DESTRUCTIVE),
                    ),
                )
            }
        }
    }
}
