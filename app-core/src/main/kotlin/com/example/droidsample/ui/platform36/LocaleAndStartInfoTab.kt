package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.AppStartupDiagnostics
import com.example.droidsample.platform36.DeviceConfigAndLocaleLab
import com.example.droidsample.platform36.GrammaticalGender

/**
 * Interactive tab for inspecting and updating per-app locales, grammatical gender, and startup diagnostics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LocaleAndStartInfoTab(
    lab: DeviceConfigAndLocaleLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val localeState by lab.localeAndGrammarState.collectAsStateWithLifecycle()
    val startupHistory by lab.startupDiagnostics.collectAsStateWithLifecycle()
    var localeInput by rememberSaveable { mutableStateOf("en-US") }

    LaunchedEffect(lab) {
        lab.refreshAll()
    }

    val latestStart = remember(startupHistory) {
        startupHistory.firstOrNull() ?: lab.getLatestStartupDiagnostics()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Refresh All Header Button
        OutlinedButton(
            onClick = {
                lab.refreshAll()
                onShowMessage("Refreshed locale, grammar, and startup diagnostics")
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Refresh All Diagnostics")
        }

        // Per-App Locales Card (API 33+)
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
                        text = "Per-App Locales (API 33+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SupportBadge(supported = localeState.isPerAppLocaleSupported)
                }

                Text(
                    text = "App locales: ${
                        if (localeState.perAppLocales.isEmpty()) "Following system"
                        else localeState.perAppLocales.joinToString(", ")
                    }",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "System locales: ${
                        if (localeState.systemLocales.isEmpty()) "—"
                        else localeState.systemLocales.joinToString(", ")
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!localeState.isPerAppLocaleSupported) {
                    Text(
                        text = "LocaleManager requires Android 13 (API 33+). Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("en-US", "es-ES", "fr-FR", "ja-JP", "ar-SA").forEach { tag ->
                        AssistChip(
                            onClick = { localeInput = tag },
                            label = { Text(tag) }
                        )
                    }
                }

                OutlinedTextField(
                    value = localeInput,
                    onValueChange = { localeInput = it },
                    label = { Text("BCP-47 language tag(s)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            lab.setApplicationLocales(localeInput.trim())
                                .onSuccess {
                                    onShowMessage("Applied per-app locale: ${localeInput.trim()}")
                                }
                                .onFailure { err ->
                                    onShowMessage("Locale update failed: ${err.message}")
                                }
                        },
                        enabled = localeState.isPerAppLocaleSupported,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Locale")
                    }

                    OutlinedButton(
                        onClick = {
                            lab.setApplicationLocales("")
                                .onSuccess {
                                    onShowMessage("Cleared per-app locale override")
                                }
                                .onFailure { err ->
                                    onShowMessage("Clear locale failed: ${err.message}")
                                }
                        },
                        enabled = localeState.isPerAppLocaleSupported
                    ) {
                        Text("Follow System")
                    }
                }
            }
        }

        // Grammatical Inflection Card (API 34+)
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
                        text = "Grammatical Inflection (API 34+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SupportBadge(supported = localeState.isGrammaticalInflectionSupported)
                }

                Text(
                    text = "Current gender: ${localeState.grammaticalGender.name}",
                    style = MaterialTheme.typography.bodyMedium
                )

                if (!localeState.isGrammaticalInflectionSupported) {
                    Text(
                        text = "GrammaticalInflectionManager requires Android 14 (API 34+). Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                val selectableGenders = remember {
                    listOf(
                        GrammaticalGender.NOT_SPECIFIED,
                        GrammaticalGender.NEUTRAL,
                        GrammaticalGender.FEMININE,
                        GrammaticalGender.MASCULINE
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    selectableGenders.forEach { gender ->
                        FilterChip(
                            selected = localeState.grammaticalGender == gender,
                            onClick = {
                                lab.setGrammaticalGender(gender)
                                    .onSuccess {
                                        onShowMessage("Set grammatical gender: ${gender.name}")
                                    }
                                    .onFailure { err ->
                                        onShowMessage("Failed: ${err.message}")
                                    }
                            },
                            enabled = localeState.isGrammaticalInflectionSupported,
                            label = { Text(gender.name.replace('_', ' ')) }
                        )
                    }
                }
            }
        }

        // ApplicationStartInfo Diagnostics Card (API 35+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ApplicationStartInfo (API 35+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SupportBadge(supported = latestStart.isSupported)
                }

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    Text(
                        text = "ActivityManager.getHistoricalProcessStartReasons() requires Android 15 (API 35+). Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (startupHistory.isEmpty()) {
                    Text(
                        text = "No historical process start records returned yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Recent starts (${startupHistory.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    startupHistory.forEachIndexed { index, diag ->
                        if (index > 0) {
                            HorizontalDivider()
                        }
                        StartupDiagnosticsItem(index = index + 1, diagnostics = diag)
                    }
                }

                FilledTonalButton(
                    onClick = {
                        lab.refreshAll()
                        val latest = lab.getLatestStartupDiagnostics()
                        onShowMessage("Latest start: ${latest.startReason} (${latest.launchMode})")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Query Latest StartInfo")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/**
 * Renders an indexed [AppStartupDiagnostics] item displaying the startup reason and details.
 */
@Composable
private fun StartupDiagnosticsItem(
    index: Int,
    diagnostics: AppStartupDiagnostics
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#$index • ${diagnostics.startReason}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (diagnostics.wasForceStopped) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "FORCE STOPPED",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Text(
            text = "Launch mode: ${diagnostics.launchMode}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (diagnostics.startupTimestampsMs.isNotEmpty()) {
            diagnostics.startupTimestampsMs.entries
                .sortedBy { it.value }
                .forEach { (stage, ms) ->
                    Text(
                        text = "  $stage: ${ms} ms",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
        }
    }
}

/**
 * Renders a badge indicating whether a platform feature is supported.
 */
@Composable
private fun SupportBadge(supported: Boolean) {
    val containerColor = if (supported) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (supported) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = if (supported) "SUPPORTED" else "UNSUPPORTED",
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
