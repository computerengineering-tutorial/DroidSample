package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.ExtendedGrammaticalGender
import com.example.droidsample.platform36.Platform36ExtendedLab
import com.example.droidsample.platform36.StartInfoRecord

/**
 * Extended Platform36 tab covering Override LocaleConfig editor, System/App Grammatical
 * Gender switcher, and ActivityManager StartInfo completion listener & memory class card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Platform36ExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    val lab = remember { Platform36ExtendedLab(context) }

    val localeState by lab.localeSnapshot.collectAsStateWithLifecycle()
    val grammarState by lab.grammarSnapshot.collectAsStateWithLifecycle()
    val startupState by lab.startupSnapshot.collectAsStateWithLifecycle()

    var overrideLocalesInput by rememberSaveable { mutableStateOf("en-US,es-ES,fr-FR,ja-JP") }

    LaunchedEffect(lab) {
        lab.refreshAll()
    }

    DisposableEffect(lab) {
        onDispose {
            lab.unregisterStartInfoCompletionListener()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = {
                lab.refreshAll()
                onShowMessage("Refreshed Platform36 extended diagnostics")
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Refresh Platform36 Extended")
        }

        // Override LocaleConfig Editor Card (API 34+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Override LocaleConfig (API 34+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ExtendedSupportBadge(supported = localeState.isOverrideConfigSupported)
                }

                InfoRow(
                    "App Locales",
                    localeState.applicationLocales.ifEmpty { listOf("Following system") }
                        .joinToString(", ")
                )
                InfoRow(
                    "System Locales",
                    localeState.systemLocales.ifEmpty { listOf("—") }.joinToString(", ")
                )
                InfoRow("Override Status", localeState.overrideConfigStatus)
                InfoRow(
                    "Override Locales",
                    localeState.overrideConfigLocales.ifEmpty { listOf("None") }.joinToString(", ")
                )

                if (!localeState.isOverrideConfigSupported) {
                    Text(
                        text = "LocaleManager.setOverrideLocaleConfig requires API 34+. Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "en-US,es-ES",
                        "en-US,fr-FR,de-DE",
                        "en-US,ja-JP,ko-KR"
                    ).forEach { preset ->
                        AssistChip(
                            onClick = { overrideLocalesInput = preset },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = overrideLocalesInput,
                    onValueChange = { overrideLocalesInput = it },
                    label = { Text("Override LocaleConfig tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            lab.setOverrideLocaleConfig(overrideLocalesInput)
                                .onSuccess { onShowMessage("Applied Override LocaleConfig") }
                                .onFailure { onShowMessage("Override failed: ${it.message}") }
                        },
                        enabled = localeState.isOverrideConfigSupported,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Override")
                    }
                    OutlinedButton(
                        onClick = {
                            lab.setOverrideLocaleConfig("")
                                .onSuccess { onShowMessage("Cleared Override LocaleConfig") }
                                .onFailure { onShowMessage("Clear failed: ${it.message}") }
                        },
                        enabled = localeState.isOverrideConfigSupported
                    ) {
                        Text("Clear")
                    }
                }
            }
        }

        // System / App Grammatical Gender Switcher Card (API 34+ / 35+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Grammatical Gender (API 34+ / 35+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ExtendedSupportBadge(supported = grammarState.isAppGenderSupported)
                }

                InfoRow("App Grammatical Gender (API 34+)", grammarState.appGender.label)
                InfoRow(
                    "System Grammatical Gender (API 35+)",
                    if (grammarState.isSystemGenderSupported) {
                        grammarState.systemGender.label
                    } else {
                        "API 35+"
                    }
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExtendedGrammaticalGender.entries.forEach { gender ->
                        FilterChip(
                            selected = grammarState.appGender == gender,
                            onClick = {
                                lab.setApplicationGrammaticalGender(gender)
                                    .onSuccess {
                                        onShowMessage("Set app grammatical gender: ${gender.label}")
                                    }
                                    .onFailure {
                                        onShowMessage("Update gender failed: ${it.message}")
                                    }
                            },
                            enabled = grammarState.isAppGenderSupported,
                            label = { Text(gender.label) }
                        )
                    }
                }
            }
        }

        // ActivityManager StartInfo Completion Listener & Memory Class Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ActivityManager StartInfo & Memory",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ExtendedSupportBadge(supported = startupState.isStartInfoSupported)
                }

                InfoRow("Low RAM Device", startupState.isLowRamDevice.toString())
                InfoRow("Memory Class", "${startupState.memoryClassMb} MB")
                InfoRow("Large Memory Class", "${startupState.largeMemoryClassMb} MB")
                InfoRow(
                    "Completion Listener",
                    if (startupState.completionListenerRegistered) "Registered" else "Not registered"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            lab.registerStartInfoCompletionListener()
                                .onSuccess { onShowMessage("Registered StartInfo completion listener") }
                                .onFailure { onShowMessage("Listener failed: ${it.message}") }
                        },
                        enabled = startupState.isStartInfoSupported &&
                            !startupState.completionListenerRegistered,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Register Completion Listener")
                    }
                    OutlinedButton(
                        onClick = {
                            lab.unregisterStartInfoCompletionListener()
                            onShowMessage("Unregistered StartInfo listener")
                        },
                        enabled = startupState.completionListenerRegistered
                    ) {
                        Text("Unregister")
                    }
                }

                startupState.latestCompletionStart?.let { latest ->
                    HorizontalDivider()
                    Text(
                        text = "Latest Completion Callback",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    StartInfoCardContent(record = latest)
                }

                if (startupState.historicalStarts.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Historical Process Starts (${startupState.historicalStarts.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    startupState.historicalStarts.take(3).forEach { record ->
                        StartInfoCardContent(record = record)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** Displays startup reason, type, launch mode, and timestamp breakdown for a [StartInfoRecord]. */
@Composable
private fun StartInfoCardContent(record: StartInfoRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "${record.reasonLabel} • ${record.startTypeLabel} (${record.startupStateLabel})",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "LaunchMode: ${record.launchModeLabel} • ForceStopped: ${record.wasForceStopped}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (record.timestampsMs.isNotEmpty()) {
            val summary = record.timestampsMs.entries
                .sortedBy { it.value }
                .joinToString(" | ") { "${it.key}:${it.value}ms" }
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Displays a label-value row for a platform capability or metric. */
@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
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

/** Badge indicating whether an Android 16 extended API is supported. */
@Composable
private fun ExtendedSupportBadge(supported: Boolean) {
    Surface(
        color = if (supported) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = if (supported) "SUPPORTED" else "UNSUPPORTED",
            style = MaterialTheme.typography.labelSmall,
            color = if (supported) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
