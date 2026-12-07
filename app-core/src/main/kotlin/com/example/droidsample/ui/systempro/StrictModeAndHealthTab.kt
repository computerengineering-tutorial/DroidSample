package com.example.droidsample.ui.systempro

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.DiagnosticOutcome
import com.example.droidsample.systempro.PowerMonitorRecord
import com.example.droidsample.systempro.StrictModeLab
import com.example.droidsample.systempro.StrictModeThreadConfig
import com.example.droidsample.systempro.StrictModeVmConfig
import com.example.droidsample.systempro.SystemHealthLab
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Interactive tab for `StrictMode` ThreadPolicy/VmPolicy configuration & violation logging,
 * plus `SystemHealthManager` (`HealthStats`, API 35+ `PowerMonitor`, and API 36+ CPU/GPU headroom).
 */
@Composable
internal fun StrictModeAndHealthTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val strictLab = remember(context) { StrictModeLab(context) }
    val healthLab = remember(context) { SystemHealthLab(context) }

    val violationLogs by strictLab.violationLogs.collectAsStateWithLifecycle()

    var threadConfig by remember { mutableStateOf(StrictModeThreadConfig()) }
    var vmConfig by remember { mutableStateOf(StrictModeVmConfig()) }
    var activePolicies by remember { mutableStateOf(strictLab.readCurrentPolicies()) }

    var healthOutcome by remember { mutableStateOf(healthLab.takeMyUidHealthSnapshot()) }
    var powerMonitorsOutcome by remember {
        mutableStateOf<DiagnosticOutcome<List<PowerMonitorRecord>>?>(null)
    }
    var headroomSnapshot by remember { mutableStateOf(healthLab.sampleHeadroom()) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "StrictMode ThreadPolicy",
                subtitle = "Detects disk, network, custom slow calls, and explicit GC (API 34+)",
                badge = { LabStatusBadge("API ${Build.VERSION.SDK_INT}", tone = LabTone.INFO) },
            ) {
                LabSwitchList(
                    Triple("detectDiskReads", threadConfig.detectDiskReads) {
                        threadConfig = threadConfig.copy(detectDiskReads = it)
                    },
                    Triple("detectDiskWrites", threadConfig.detectDiskWrites) {
                        threadConfig = threadConfig.copy(detectDiskWrites = it)
                    },
                    Triple("detectNetwork", threadConfig.detectNetwork) {
                        threadConfig = threadConfig.copy(detectNetwork = it)
                    },
                    Triple("detectCustomSlowCalls", threadConfig.detectCustomSlowCalls) {
                        threadConfig = threadConfig.copy(detectCustomSlowCalls = it)
                    },
                    Triple("detectResourceMismatches", threadConfig.detectResourceMismatches) {
                        threadConfig = threadConfig.copy(detectResourceMismatches = it)
                    },
                    Triple("detectUnbufferedIo (API 26+)", threadConfig.detectUnbufferedIo) {
                        threadConfig = threadConfig.copy(detectUnbufferedIo = it)
                    },
                    Triple("detectExplicitGc (API 34+)", threadConfig.detectExplicitGc) {
                        threadConfig = threadConfig.copy(detectExplicitGc = it)
                    },
                    Triple("penaltyLog / penaltyDropBox / penaltyFlashScreen", threadConfig.penaltyLog) {
                        threadConfig = threadConfig.copy(
                            penaltyLog = it,
                            penaltyDropBox = it,
                            penaltyFlashScreen = false,
                        )
                    },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Apply ThreadPolicy", {
                            strictLab.applyThreadPolicy(threadConfig)
                            activePolicies = strictLab.readCurrentPolicies()
                            onShowMessage("Applied StrictMode ThreadPolicy")
                        }),
                        LabAction("Permit All", {
                            activePolicies = strictLab.permitAllThreadPolicy()
                            onShowMessage("Reset ThreadPolicy to permitAll()")
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Enable Defaults", {
                            activePolicies = strictLab.enableDefaults()
                            onShowMessage("Enabled StrictMode defaults")
                        }, style = LabActionStyle.TONAL),
                    ),
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Trigger Slow Call", {
                            strictLab.triggerSafeSlowCall()
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Safe Scoped I/O", {
                            strictLab.triggerSafeDiskReadDemo(triggerViolation = false)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Listener DiskRead", {
                            strictLab.triggerSafeDiskReadDemo(triggerViolation = true)
                        }, style = LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "StrictMode VmPolicy & Active Masks",
                subtitle = "Activity/Closable/SQLite leaks, UnsafeIntentLaunch, BAL (API 36+)",
                initialExpanded = false,
            ) {
                LabSwitchList(
                    Triple("detectActivityLeaks", vmConfig.detectActivityLeaks) {
                        vmConfig = vmConfig.copy(detectActivityLeaks = it)
                    },
                    Triple("detectLeakedClosableObjects", vmConfig.detectLeakedClosableObjects) {
                        vmConfig = vmConfig.copy(detectLeakedClosableObjects = it)
                    },
                    Triple("detectLeakedSqlLiteObjects", vmConfig.detectLeakedSqlLiteObjects) {
                        vmConfig = vmConfig.copy(detectLeakedSqlLiteObjects = it)
                    },
                    Triple("detectLeakedRegistrationObjects", vmConfig.detectLeakedRegistrationObjects) {
                        vmConfig = vmConfig.copy(detectLeakedRegistrationObjects = it)
                    },
                    Triple("detectCleartextNetwork", vmConfig.detectCleartextNetwork) {
                        vmConfig = vmConfig.copy(detectCleartextNetwork = it)
                    },
                    Triple("detectFileUriExposure", vmConfig.detectFileUriExposure) {
                        vmConfig = vmConfig.copy(detectFileUriExposure = it)
                    },
                    Triple("detectUntaggedSockets", vmConfig.detectUntaggedSockets) {
                        vmConfig = vmConfig.copy(detectUntaggedSockets = it)
                    },
                    Triple("detectContentUriWithoutPermission", vmConfig.detectContentUriWithoutPermission) {
                        vmConfig = vmConfig.copy(detectContentUriWithoutPermission = it)
                    },
                    Triple("detectNonSdkApiUsage (API 28+)", vmConfig.detectNonSdkApiUsage) {
                        vmConfig = vmConfig.copy(detectNonSdkApiUsage = it)
                    },
                    Triple("detectCredentialProtectedWhileLocked", vmConfig.detectCredentialProtectedWhileLocked) {
                        vmConfig = vmConfig.copy(detectCredentialProtectedWhileLocked = it)
                    },
                    Triple("detectImplicitDirectBoot", vmConfig.detectImplicitDirectBoot) {
                        vmConfig = vmConfig.copy(detectImplicitDirectBoot = it)
                    },
                    Triple("detectIncorrectContextUse (API 31+)", vmConfig.detectIncorrectContextUse) {
                        vmConfig = vmConfig.copy(detectIncorrectContextUse = it)
                    },
                    Triple("detectUnsafeIntentLaunch (API 31+)", vmConfig.detectUnsafeIntentLaunch) {
                        vmConfig = vmConfig.copy(detectUnsafeIntentLaunch = it)
                    },
                    Triple("detectBlockedBackgroundActivityLaunch (API 36+)", vmConfig.detectBlockedBackgroundActivityLaunch) {
                        vmConfig = vmConfig.copy(detectBlockedBackgroundActivityLaunch = it)
                    },
                    Triple("VM penaltyLog & penaltyDropBox", vmConfig.penaltyLog && vmConfig.penaltyDropBox) {
                        vmConfig = vmConfig.copy(penaltyLog = it, penaltyDropBox = it)
                    },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Apply VmPolicy", {
                            strictLab.applyVmPolicy(vmConfig)
                            activePolicies = strictLab.readCurrentPolicies()
                            onShowMessage("Applied StrictMode VmPolicy")
                        }),
                    ),
                )
                LabCodeBlock(text = "Thread: ${activePolicies.first}\nVM: ${activePolicies.second}", title = "Active Policies")
            }
        }

        item {
            LabLogConsole(
                title = "StrictMode Violation Log",
                logs = violationLogs,
                onClear = { strictLab.clearLogs() },
                emptyMessage = "No StrictMode violations captured yet.",
            )
        }

        item {
            when (val outcome = healthOutcome) {
                is DiagnosticOutcome.Available -> {
                    val snap = outcome.data
                    LabMetricCard(
                        title = "SystemHealthManager (${snap.dataType})",
                        subtitle = "UidHealthStats, Package/Pid/Process counts",
                        metrics = listOf(
                            LabMetric("User CPU", LabFormatters.formatDurationMs(snap.userCpuTimeMs)),
                            LabMetric("System CPU", LabFormatters.formatDurationMs(snap.systemCpuTimeMs)),
                            LabMetric("Wi-Fi Rx / Tx", "${LabFormatters.formatBytes(snap.wifiRxBytes)} / ${LabFormatters.formatBytes(snap.wifiTxBytes)}"),
                            LabMetric("Mobile Rx / Tx", "${LabFormatters.formatBytes(snap.mobileRxBytes)} / ${LabFormatters.formatBytes(snap.mobileTxBytes)}"),
                            LabMetric("WakeLocks", "${snap.partialWakelockCount} (${LabFormatters.formatDurationMs(snap.partialWakelockTimeMs)})"),
                            LabMetric("FG Activity", "${snap.foregroundActivityCount} (${LabFormatters.formatDurationMs(snap.foregroundActivityTimeMs)})"),
                        ),
                        headerAction = {
                            LabStatusBadge("Jobs=${snap.jobTimerCount} Sensors=${snap.sensorTimerCount}", tone = LabTone.INFO)
                        },
                    )
                    LabSectionCard(title = "HealthStats Child Tables & Refresh") {
                        LabKeyValueList(
                            "Package / PID / Process Stats" to "${snap.packageStatsCount} / ${snap.pidStatsCount} / ${snap.processStatsCount}",
                        )
                        LabActionRow(
                            actions = listOf(
                                LabAction("Refresh HealthStats", {
                                    healthOutcome = healthLab.takeMyUidHealthSnapshot()
                                }),
                                LabAction("Query PowerMonitors (API 35+)", {
                                    healthLab.queryPowerMonitors { res -> powerMonitorsOutcome = res }
                                }, style = LabActionStyle.TONAL),
                            ),
                        )
                    }
                }
                is DiagnosticOutcome.UnsupportedApi -> LabBanner(
                    message = "${outcome.feature} requires API ${outcome.minApi}+.",
                    tone = LabTone.WARNING,
                )
                is DiagnosticOutcome.Error -> LabBanner(message = outcome.message, tone = LabTone.ERROR)
            }
        }

        item {
            powerMonitorsOutcome?.let { pmOutcome ->
                LabSectionCard(title = "PowerMonitor Readings (API 35+)") {
                    when (pmOutcome) {
                        is DiagnosticOutcome.UnsupportedApi -> LabBanner(
                            message = "${pmOutcome.feature} requires API ${pmOutcome.minApi}+.",
                            tone = LabTone.WARNING,
                        )
                        is DiagnosticOutcome.Error -> LabBanner(message = pmOutcome.message, tone = LabTone.ERROR)
                        is DiagnosticOutcome.Available -> {
                            if (pmOutcome.data.isEmpty()) {
                                LabBanner(message = "No PowerMonitor rails reported on this device.", tone = LabTone.INFO)
                            } else {
                                LabKeyValueList(
                                    items = pmOutcome.data.take(8).map { rec ->
                                        "${rec.name} (${rec.typeLabel})" to "${rec.consumedEnergyUws} uWs @ ${LabFormatters.formatTimestamp(rec.timestampMs)}"
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "CPU & GPU Headroom (API 36+)",
                badge = {
                    LabStatusBadge(
                        text = if (headroomSnapshot.supported) "API 36+" else "UNSUPPORTED",
                        tone = if (headroomSnapshot.supported) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
            ) {
                headroomSnapshot.error?.let { LabBanner(message = it, tone = LabTone.INFO) }
                LabBooleanRow("Headroom Supported", headroomSnapshot.supported)
                LabKeyValueList(
                    "CPU Headroom" to (headroomSnapshot.cpuHeadroom?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"),
                    "CPU Window / Min Interval" to "${headroomSnapshot.cpuWindowRangeMs} / ${headroomSnapshot.cpuMinIntervalMs} ms",
                    "Max CPU TIDs" to headroomSnapshot.maxCpuTidsSize.toString(),
                    "GPU Headroom" to (headroomSnapshot.gpuHeadroom?.let { String.format(Locale.US, "%.2f", it) } ?: "N/A"),
                    "GPU Window / Min Interval" to "${headroomSnapshot.gpuWindowRangeMs} / ${headroomSnapshot.gpuMinIntervalMs} ms",
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Sample CPU/GPU Headroom", {
                            headroomSnapshot = healthLab.sampleHeadroom()
                        }),
                    ),
                )
            }
        }
    }
}
