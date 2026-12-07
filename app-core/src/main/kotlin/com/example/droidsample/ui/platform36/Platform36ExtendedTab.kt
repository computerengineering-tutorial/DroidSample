package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.ExtendedGrammaticalGender
import com.example.droidsample.platform36.Platform36ExtendedLab
import com.example.droidsample.platform36.StartInfoRecord
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Extended Platform36 tab covering Override LocaleConfig editor, System/App Grammatical
 * Gender switcher, and ActivityManager StartInfo completion listener & memory class card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Platform36ExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val lab = remember { Platform36ExtendedLab(context) }

    val localeState by lab.localeSnapshot.collectAsStateWithLifecycle()
    val grammarState by lab.grammarSnapshot.collectAsStateWithLifecycle()
    val startupState by lab.startupSnapshot.collectAsStateWithLifecycle()
    val jankState by lab.jankSnapshot.collectAsStateWithLifecycle()
    val configLocaleDeep by lab.configLocaleDeep.collectAsStateWithLifecycle()
    val amDeep by lab.amDeep.collectAsStateWithLifecycle()

    var overrideLocalesInput by rememberSaveable { mutableStateOf("en-US,es-ES,fr-FR,ja-JP") }
    var jankCategoryIdx by rememberSaveable { mutableStateOf(0) }
    var jankStateIdx by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(lab) { lab.refreshAll() }
    DisposableEffect(lab) { onDispose { lab.unregisterStartInfoCompletionListener() } }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Platform 36 Extended Overview",
            metrics = listOf(
                LabMetric("Override Config", if (localeState.isOverrideConfigSupported) "API 34+" else "Unsupported", Icons.Default.Language, if (localeState.isOverrideConfigSupported) LabTone.SUCCESS else LabTone.ERROR),
                LabMetric("App Gender", grammarState.appGender.label, Icons.Default.RecordVoiceOver, LabTone.PRIMARY),
                LabMetric("Memory Class", "${startupState.memoryClassMb} MB", Icons.Default.Memory, LabTone.INFO),
                LabMetric("Large Heap", "${startupState.largeMemoryClassMb} MB", Icons.Default.Speed, LabTone.NEUTRAL),
            ),
        )

        LabQuickActions(
            "Refresh Platform36 Extended" to {
                lab.refreshAll()
                onShowMessage("Refreshed Platform36 extended diagnostics")
            },
            style = LabActionStyle.OUTLINED,
        )

        LabSectionCard(
            title = "Override LocaleConfig (API 34+)",
            icon = Icons.Default.Language,
            badge = { SupportStatusBadge(localeState.isOverrideConfigSupported) },
        ) {
            LabBooleanRow(
                label = "LocaleManager Supported (API 33+)",
                enabled = localeState.isLocaleManagerSupported,
            )
            LabKeyValueList(
                "App Locales" to localeState.applicationLocales.ifEmpty { listOf("Following system") }.joinToString(", "),
                "System Locales" to localeState.systemLocales.ifEmpty { listOf("—") }.joinToString(", "),
                "Override Status" to localeState.overrideConfigStatus,
                "Override Locales" to localeState.overrideConfigLocales.ifEmpty { listOf("None") }.joinToString(", "),
                monospace = true,
            )
            if (!localeState.isOverrideConfigSupported) {
                LabBanner("LocaleManager.setOverrideLocaleConfig requires API 34+. Current API: ${Build.VERSION.SDK_INT}.", tone = LabTone.ERROR)
            }
            LabChipSelector(listOf("en-US,es-ES", "en-US,fr-FR,de-DE", "en-US,ja-JP,ko-KR"), overrideLocalesInput, { overrideLocalesInput = it }, { it })
            LabTextField(overrideLocalesInput, { overrideLocalesInput = it }, "Override LocaleConfig tags (comma-separated)", monospace = true)
            LabActionRow(
                listOf(
                    LabAction("Set App Locales", { lab.setApplicationLocales(overrideLocalesInput).onSuccess { onShowMessage("Applied app locales") }.onFailure { onShowMessage("Set locales failed: ${it.message}") } }, style = LabActionStyle.TONAL, enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU),
                    LabAction("Apply Override", { lab.setOverrideLocaleConfig(overrideLocalesInput).onSuccess { onShowMessage("Applied Override LocaleConfig") }.onFailure { onShowMessage("Override failed: ${it.message}") } }, style = LabActionStyle.FILLED, enabled = localeState.isOverrideConfigSupported),
                    LabAction("Clear", { lab.setOverrideLocaleConfig("").onSuccess { onShowMessage("Cleared Override LocaleConfig") }.onFailure { onShowMessage("Clear failed: ${it.message}") } }, style = LabActionStyle.OUTLINED, enabled = localeState.isOverrideConfigSupported),
                ),
            )
        }

        LabSectionCard(
            title = "Grammatical Gender (API 34+ / 35+)",
            icon = Icons.Default.RecordVoiceOver,
            badge = { SupportStatusBadge(grammarState.isAppGenderSupported) },
        ) {
            LabKeyValueList(
                "App Grammatical Gender (API 34+)" to grammarState.appGender.label,
                "System Grammatical Gender (API 35+)" to if (grammarState.isSystemGenderSupported) grammarState.systemGender.label else "API 35+",
                monospace = true,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ExtendedGrammaticalGender.entries.forEach { gender ->
                    FilterChip(
                        selected = grammarState.appGender == gender,
                        onClick = {
                            lab.setApplicationGrammaticalGender(gender)
                                .onSuccess { onShowMessage("Set app grammatical gender: ${gender.label}") }
                                .onFailure { onShowMessage("Update gender failed: ${it.message}") }
                        },
                        enabled = grammarState.isAppGenderSupported,
                        label = { Text(gender.label) },
                    )
                }
            }
        }

        LabSectionCard(
            title = "ActivityManager StartInfo & Memory",
            icon = Icons.Default.Memory,
            badge = { SupportStatusBadge(startupState.isStartInfoSupported) },
        ) {
            LabKeyValueList(
                "Low RAM Device" to startupState.isLowRamDevice.toString(),
                "Memory Class" to "${startupState.memoryClassMb} MB",
                "Large Memory Class" to "${startupState.largeMemoryClassMb} MB",
                "Completion Listener" to if (startupState.completionListenerRegistered) "Registered" else "Not registered",
                monospace = true,
            )
            LabActionRow(
                listOf(
                    LabAction("Register Completion Listener", { lab.registerStartInfoCompletionListener().onSuccess { onShowMessage("Registered StartInfo completion listener") }.onFailure { onShowMessage("Listener failed: ${it.message}") } }, style = LabActionStyle.FILLED, enabled = startupState.isStartInfoSupported && !startupState.completionListenerRegistered),
                    LabAction("Unregister", { lab.unregisterStartInfoCompletionListener(); onShowMessage("Unregistered StartInfo listener") }, style = LabActionStyle.OUTLINED, enabled = startupState.completionListenerRegistered),
                ),
            )
            startupState.latestCompletionStart?.let { latest ->
                HorizontalDivider()
                Text("Latest Completion Callback", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                StartInfoCardContent(record = latest)
            }
            if (startupState.historicalStarts.isNotEmpty()) {
                LabCollapsibleSection("Historical Process Starts (${startupState.historicalStarts.size})", initialExpanded = true) {
                    startupState.historicalStarts.take(3).forEachIndexed { idx, record ->
                        if (idx > 0) HorizontalDivider()
                        StartInfoCardContent(record = record)
                    }
                }
            }
        }

        LabSectionCard(
            title = "AppJankStats & Frame Histogram (API 36)",
            subtitle = "android.app.jank.AppJankStats & RelativeFrameTimeHistogram",
            icon = Icons.Default.Speed,
            badge = { SupportStatusBadge(jankState.isJankStatsSupported) },
        ) {
            LabBooleanRow("AppJankStats Supported (API 36+)", jankState.isJankStatsSupported)
            LabMetricGrid(
                metrics = listOf(
                    LabMetric("Total Frames", jankState.totalFrameCount.toString(), Icons.Default.Speed, LabTone.PRIMARY),
                    LabMetric("Janky Frames", jankState.jankyFrameCount.toString(), Icons.Default.Speed, if (jankState.jankyFrameCount > 0) LabTone.WARNING else LabTone.SUCCESS),
                ),
            )
            LabKeyValueList(
                "Widget ID" to jankState.widgetId,
                "Navigation Component" to jankState.navigationComponent,
                "Widget Category" to jankState.widgetCategory,
                "Widget State" to jankState.widgetState,
                "Histogram Buckets" to jankState.bucketSummary,
                monospace = true,
            )
            LabChipSelector(
                options = listOf(0 to "SCROLL", 1 to "ANIMATION", 2 to "NAVIGATION"),
                selected = jankCategoryIdx to when (jankCategoryIdx) {
                    1 -> "ANIMATION"
                    2 -> "NAVIGATION"
                    else -> "SCROLL"
                },
                onSelect = { jankCategoryIdx = it.first },
                labelProvider = { it.second },
            )
            LabChipSelector(
                options = listOf(0 to "SCROLLING", 1 to "ANIMATING", 2 to "PREDICTIVE_BACK"),
                selected = jankStateIdx to when (jankStateIdx) {
                    1 -> "ANIMATING"
                    2 -> "PREDICTIVE_BACK"
                    else -> "SCROLLING"
                },
                onSelect = { jankStateIdx = it.first },
                labelProvider = { it.second },
            )
            LabQuickActions(
                "Record 8ms" to {
                    val s = lab.recordSampleFrame(8, jankCategoryIdx, jankStateIdx)
                    onShowMessage("Recorded 8ms frame (total=${s.totalFrameCount})")
                },
                "Record 16ms" to {
                    val s = lab.recordSampleFrame(16, jankCategoryIdx, jankStateIdx)
                    onShowMessage("Recorded 16ms frame (total=${s.totalFrameCount})")
                },
                "Record 28ms (Jank)" to {
                    val s = lab.recordSampleFrame(28, jankCategoryIdx, jankStateIdx)
                    onShowMessage("Recorded 28ms janky frame (janky=${s.jankyFrameCount})")
                },
                "Record 48ms (Jank)" to {
                    val s = lab.recordSampleFrame(48, jankCategoryIdx, jankStateIdx)
                    onShowMessage("Recorded 48ms janky frame (janky=${s.jankyFrameCount})")
                },
                style = LabActionStyle.TONAL,
            )
        }

        LabCollapsibleSection(
            title = "Configuration & LocaleList Deep Inspector",
            subtitle = "Delta flags, HDR/round/gamut, LocaleList & LocaleConfig",
            icon = Icons.Default.Language,
        ) {
            LabQuickActions(
                "Re-inspect Configuration" to {
                    lab.inspectConfigurationAndLocales()
                    onShowMessage("Inspected Configuration, LocaleList & LocaleConfig")
                },
                style = LabActionStyle.OUTLINED,
            )
            LabKeyValueList(
                "Orientation" to configLocaleDeep.orientationLabel,
                "Layout Direction" to configLocaleDeep.layoutDirectionLabel,
                "Screen Size" to configLocaleDeep.screenSizeLabel,
                "Delta Diff Flags" to "0x${configLocaleDeep.deltaDiffFlags.toString(16)}",
                "Input / Flags" to configLocaleDeep.keyboardTouchSummary,
                "Default LocaleList" to configLocaleDeep.defaultLocaleListTags,
                "Adjusted Default" to configLocaleDeep.adjustedDefaultTags,
                "First Match" to configLocaleDeep.firstMatchTag,
                "Ignoring Override" to configLocaleDeep.ignoringOverrideLocales.ifEmpty { listOf("None") }.joinToString(", "),
                "Default Locale (API 36)" to configLocaleDeep.localeConfigDefaultLocale,
                "LocaleConfig Tags" to configLocaleDeep.localeConfigTagNames,
                monospace = true,
            )
            LabBooleanList(
                "Night Mode Active" to configLocaleDeep.nightModeActive,
                "Screen HDR" to configLocaleDeep.isScreenHdr,
                "Screen Round" to configLocaleDeep.isScreenRound,
                "Wide Color Gamut" to configLocaleDeep.isScreenWideColorGamut,
                "Need New Resources" to configLocaleDeep.needNewResources,
                "Pseudo Locale (en-US)" to configLocaleDeep.pseudoLocaleCheck,
                "en-US ~ en-GB Match" to configLocaleDeep.languageScriptMatch,
                trueLabel = "Yes",
                falseLabel = "No",
            )
        }

        LabCollapsibleSection(
            title = "ActivityManager Deep Diagnostics",
            subtitle = "MemoryInfo, LockTask, ExitReasons & StartInfo Timestamp",
            icon = Icons.Default.Memory,
        ) {
            LabActionRow(
                listOf(
                    LabAction("Inspect ActivityManager", {
                        lab.inspectActivityManagerDeep()
                        onShowMessage("Refreshed ActivityManager deep diagnostics")
                    }, style = LabActionStyle.OUTLINED),
                    LabAction("Add StartInfo Timestamp", {
                        lab.addCustomStartInfoTimestamp()
                            .onSuccess { onShowMessage(it) }
                            .onFailure { onShowMessage("Timestamp failed: ${it.message}") }
                    }, style = LabActionStyle.TONAL, enabled = startupState.isStartInfoSupported),
                ),
            )
            LabKeyValueList(
                "Lock Task Mode" to amDeep.lockTaskModeLabel,
                "System RAM" to "${amDeep.availMemoryMb} / ${amDeep.totalMemoryMb} MB",
                "My Importance" to amDeep.myImportance.toString(),
                "My Total PSS" to "${amDeep.myPssKb} KB",
                "Running Processes" to amDeep.runningProcessesCount.toString(),
                "App Tasks" to amDeep.appTasksCount.toString(),
                "Thumbnail Size" to amDeep.thumbnailSize,
                "Launcher Icon" to amDeep.launcherIconSpec,
                "Exit Reasons (${amDeep.exitReasonsCount})" to amDeep.latestExitReason,
                "Custom Timestamp" to amDeep.lastCustomTimestampAdded,
                monospace = true,
            )
            LabBooleanList(
                "In Lock Task Mode" to amDeep.isInLockTaskMode,
                "Low Memory" to amDeep.lowMemory,
                "Background Restricted" to amDeep.isBackgroundRestricted,
                "LMK Report Supported" to amDeep.isLowMemoryKillReportSupported,
                "User A Monkey" to amDeep.isUserAMonkey,
                "Test Harness" to amDeep.isRunningInUserTestHarness,
                "Start Allowed Display 0" to amDeep.activityStartAllowedOnDefaultDisplay,
                trueLabel = "Yes",
                falseLabel = "No",
            )
        }
    }
}

/** Displays startup reason, type, launch mode, UIDs, intent, and timestamp breakdown for a [StartInfoRecord]. */
@Composable
private fun StartInfoCardContent(record: StartInfoRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${record.processName} • ${record.reasonLabel} • ${record.startTypeLabel} (${record.startupStateLabel})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Text("Component: ${record.startComponentLabel} • LaunchMode: ${record.launchModeLabel} • ForceStopped: ${record.wasForceStopped}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("PID=${record.pid} • UID=${record.realUid} • PkgUID=${record.packageUid} • DefUID=${record.definingUid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Intent: ${record.intentSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (record.timestampsMs.isNotEmpty()) {
            val summary = record.timestampsMs.entries.sortedBy { it.value }.joinToString(" | ") { "${it.key}:${it.value}ms" }
            Text(summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
