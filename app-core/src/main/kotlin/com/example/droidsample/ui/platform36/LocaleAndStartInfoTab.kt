package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.example.droidsample.platform36.IcuLocalizationProbeResult
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for inspecting and updating per-app locales, grammatical gender, and startup diagnostics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LocaleAndStartInfoTab(
    lab: DeviceConfigAndLocaleLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val localeState by lab.localeAndGrammarState.collectAsStateWithLifecycle()
    val startupHistory by lab.startupDiagnostics.collectAsStateWithLifecycle()
    var localeInput by rememberSaveable { mutableStateOf("en-US") }

    LaunchedEffect(lab) { lab.refreshAll() }

    val latestStart = remember(startupHistory) {
        startupHistory.firstOrNull() ?: lab.getLatestStartupDiagnostics()
    }

    val selectableGenders = remember {
        listOf(
            GrammaticalGender.NOT_SPECIFIED,
            GrammaticalGender.NEUTRAL,
            GrammaticalGender.FEMININE,
            GrammaticalGender.MASCULINE,
        )
    }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Locale, Grammar & StartInfo",
            metrics = listOf(
                LabMetric("Per-App Locale", if (localeState.isPerAppLocaleSupported) "API 33+" else "Unsupported", Icons.Default.Language, if (localeState.isPerAppLocaleSupported) LabTone.SUCCESS else LabTone.ERROR),
                LabMetric("Grammar API", if (localeState.isGrammaticalInflectionSupported) "API 34+" else "Unsupported", Icons.Default.RecordVoiceOver, if (localeState.isGrammaticalInflectionSupported) LabTone.SUCCESS else LabTone.ERROR),
                LabMetric("StartInfo", if (latestStart.isSupported) "API 35+" else "Unsupported", Icons.Default.Speed, if (latestStart.isSupported) LabTone.SUCCESS else LabTone.WARNING),
                LabMetric("Start Records", "${startupHistory.size}", Icons.Default.History, LabTone.INFO),
            ),
        )

        LabQuickActions(
            "Refresh All Diagnostics" to {
                lab.refreshAll()
                onShowMessage("Refreshed locale, grammar, and startup diagnostics")
            },
            style = LabActionStyle.OUTLINED,
        )

        LabSectionCard(
            title = "Per-App Locales (API 33+)",
            icon = Icons.Default.Language,
            badge = { SupportStatusBadge(localeState.isPerAppLocaleSupported) },
        ) {
            LabKeyValueList(
                "App Locales" to localeState.perAppLocales.ifEmpty { listOf("Following system") }.joinToString(", "),
                "System Locales" to localeState.systemLocales.ifEmpty { listOf("—") }.joinToString(", "),
                monospace = true,
            )
            if (!localeState.isPerAppLocaleSupported) {
                LabBanner("LocaleManager requires Android 13 (API 33+). Current API: ${Build.VERSION.SDK_INT}.", tone = LabTone.ERROR)
            }
            LabChipSelector(listOf("en-US", "es-ES", "fr-FR", "ja-JP", "ar-SA"), localeInput, { localeInput = it }, { it })
            LabTextField(value = localeInput, onValueChange = { localeInput = it }, label = "BCP-47 language tag(s)", monospace = true)
            LabActionRow(
                listOf(
                    LabAction("Apply Locale", { lab.setApplicationLocales(localeInput.trim()).onSuccess { onShowMessage("Applied per-app locale: ${localeInput.trim()}") }.onFailure { onShowMessage("Locale update failed: ${it.message}") } }, style = LabActionStyle.FILLED, enabled = localeState.isPerAppLocaleSupported),
                    LabAction("Follow System", { lab.setApplicationLocales("").onSuccess { onShowMessage("Cleared per-app locale override") }.onFailure { onShowMessage("Clear locale failed: ${it.message}") } }, style = LabActionStyle.OUTLINED, enabled = localeState.isPerAppLocaleSupported),
                ),
            )
        }

        LabSectionCard(
            title = "Grammatical Inflection (API 34+)",
            icon = Icons.Default.RecordVoiceOver,
            badge = { SupportStatusBadge(localeState.isGrammaticalInflectionSupported) },
        ) {
            LabKeyValueList("Current Gender" to localeState.grammaticalGender.name, monospace = true)
            if (!localeState.isGrammaticalInflectionSupported) {
                LabBanner("GrammaticalInflectionManager requires Android 14 (API 34+). Current API: ${Build.VERSION.SDK_INT}.", tone = LabTone.ERROR)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                selectableGenders.forEach { gender ->
                    FilterChip(
                        selected = localeState.grammaticalGender == gender,
                        onClick = {
                            lab.setGrammaticalGender(gender)
                                .onSuccess { onShowMessage("Set grammatical gender: ${gender.name}") }
                                .onFailure { onShowMessage("Failed: ${it.message}") }
                        },
                        enabled = localeState.isGrammaticalInflectionSupported,
                        label = { Text(gender.name.replace('_', ' ')) },
                    )
                }
            }
        }

        LabSectionCard(
            title = "ApplicationStartInfo (API 35+)",
            icon = Icons.Default.Speed,
            badge = { SupportStatusBadge(latestStart.isSupported) },
        ) {
            when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                    LabBanner("ActivityManager.getHistoricalProcessStartReasons() requires Android 15 (API 35+). Current API: ${Build.VERSION.SDK_INT}.", tone = LabTone.WARNING)
                startupHistory.isEmpty() ->
                    LabBanner("No historical process start records returned yet.", tone = LabTone.INFO)
                else -> {
                    Text("Recent starts (${startupHistory.size}):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    startupHistory.forEachIndexed { index, diag ->
                        if (index > 0) HorizontalDivider()
                        StartupDiagnosticsItem(index = index + 1, diagnostics = diag)
                    }
                }
            }
            LabQuickActions(
                "Query Latest StartInfo" to {
                    lab.refreshAll()
                    val latest = lab.getLatestStartupDiagnostics()
                    onShowMessage("Latest start: ${latest.startReason} (${latest.launchMode})")
                },
            )
        }

        var icuSampleText by rememberSaveable { mutableStateOf("Café 東京 2026") }
        var icuCurrencyCode by rememberSaveable { mutableStateOf("INR") }
        var icuResult by remember {
            mutableStateOf<IcuLocalizationProbeResult?>(
                lab.probeIcuLocalization(
                    languageTag = localeInput,
                    sampleText = icuSampleText,
                    amount = 1_234_567.0,
                    currencyCode = icuCurrencyCode,
                ),
            )
        }

        LabSectionCard(
            title = "ICU NumberFormatter, Transliterator & ULocale Lab",
            subtitle = "ULocale subtags, NumberFormatter (API 30+), Transliterator (API 29+), RelativeDateTimeFormatter, AlphabeticIndex, Bidi, UCharacter & ICU BigDecimal",
            icon = Icons.Default.Language,
        ) {
            LabTextField(
                value = icuSampleText,
                onValueChange = { icuSampleText = it },
                label = "Sample Text (Transliterator / Bidi / UCharacter)",
            )
            LabTextField(
                value = icuCurrencyCode,
                onValueChange = { icuCurrencyCode = it },
                label = "ISO 4217 Currency Code (e.g. INR, USD, EUR)",
                monospace = true,
            )
            LabActionRow(
                listOf(
                    LabAction(
                        label = "Run ICU & ULocale Probe",
                        onClick = {
                            val result = lab.probeIcuLocalization(
                                languageTag = localeInput,
                                sampleText = icuSampleText,
                                amount = 1_234_567.0,
                                currencyCode = icuCurrencyCode,
                            )
                            icuResult = result
                            onShowMessage("ICU probe: ${result.formattedCurrencyCompact} • ${result.transliteratedText}")
                        },
                        style = LabActionStyle.FILLED,
                    ),
                ),
            )

            icuResult?.let { res ->
                LabBooleanList(
                    "NumberFormatter (API 30+)" to res.numberFormatterSupported,
                    "Transliterator (API 29+)" to res.transliteratorSupported,
                )
                LabKeyValueList(
                    "ULocale Tag" to res.localeTag,
                    "Display Language" to res.displayLanguage,
                    "Script" to res.script,
                    "Likely Subtags" to res.likelySubtagsTag,
                    "Minimized Subtags" to res.minimizedSubtagsTag,
                    "Compact Currency" to res.formattedCurrencyCompact,
                    "Relative DateTime" to res.relativeTimeText,
                    "Transliterated" to res.transliteratedText,
                    "Alphabetic Bucket" to res.alphabeticBucketLabel,
                    "Bidi Direction" to res.bidiDirectionLabel,
                    "UCharacter Probe" to res.uCharacterSummary,
                    "ICU BigDecimal" to res.icuBigDecimalResult,
                    monospace = true,
                )
            }
        }
    }
}

/** Renders an indexed [AppStartupDiagnostics] item displaying startup reason, mode, and stage timestamps. */
@Composable
private fun StartupDiagnosticsItem(
    index: Int,
    diagnostics: AppStartupDiagnostics,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#$index • ${diagnostics.startReason}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (diagnostics.wasForceStopped) LabStatusBadge(text = "FORCE STOPPED", tone = LabTone.ERROR)
        }
        Text("Launch mode: ${diagnostics.launchMode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (diagnostics.startupTimestampsMs.isNotEmpty()) {
            val summary = diagnostics.startupTimestampsMs.entries
                .sortedBy { it.value }
                .joinToString(" | ") { "${it.key}: ${it.value}ms" }
            Text(summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Semantic support badge indicating whether a platform feature is supported. */
@Composable
internal fun SupportStatusBadge(supported: Boolean) {
    LabStatusBadge(
        text = if (supported) "SUPPORTED" else "UNSUPPORTED",
        tone = if (supported) LabTone.SUCCESS else LabTone.ERROR,
    )
}
