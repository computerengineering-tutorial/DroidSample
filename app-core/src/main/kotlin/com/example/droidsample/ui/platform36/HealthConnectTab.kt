package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.HealthConnectLab
import com.example.droidsample.platform36.HealthConnectSdkStatus
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabCommandCard
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

/**
 * Interactive Health Connect tab for inspecting SDK status, requesting permissions, and reading or writing steps.
 */
@Composable
internal fun HealthConnectTab(
    lab: HealthConnectLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val status by lab.status.collectAsStateWithLifecycle()
    val platformSummary by lab.platformSummary.collectAsStateWithLifecycle()
    val groupedExtendedSummary by lab.groupedExtendedSummary.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stepInput by rememberSaveable { mutableStateOf("1250") }
    var filterBySelfOrigin by rememberSaveable { mutableStateOf(false) }
    var lastActionSummary by rememberSaveable { mutableStateOf<String?>(null) }

    fun report(msg: String) {
        lastActionSummary = msg
        onShowMessage(msg)
    }

    fun runLab(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        runLab {
            lab.refreshStatus()
            report("Granted ${granted.size} of ${lab.requiredPermissions.size} Health Connect permissions")
        }
    }

    LaunchedEffect(lab) { lab.refreshStatus() }

    val sdkTone = when (status.sdkStatus) {
        HealthConnectSdkStatus.AVAILABLE -> LabTone.SUCCESS
        HealthConnectSdkStatus.UPDATE_REQUIRED -> LabTone.WARNING
        HealthConnectSdkStatus.NOT_INSTALLED, HealthConnectSdkStatus.NOT_SUPPORTED -> LabTone.ERROR
    }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Health Connect Overview",
            icon = Icons.Default.MonitorHeart,
            badge = { LabStatusBadge(text = status.sdkStatus.name, tone = sdkTone) },
            metrics = listOf(
                LabMetric("Permissions", "${status.grantedPermissions.size}/${lab.requiredPermissions.size}", Icons.Default.Lock, LabTone.PRIMARY),
                LabMetric("Today's Steps", status.todaySteps?.toString() ?: "—", Icons.AutoMirrored.Filled.DirectionsWalk, LabTone.SUCCESS),
                LabMetric("Heart Rate", status.latestHeartRateBpm?.let { "$it bpm" } ?: "—", Icons.Default.Favorite, LabTone.INFO),
                LabMetric("Sleep (24h)", status.sleepMinutes?.let { "$it min" } ?: "—", Icons.Default.Bedtime, LabTone.NEUTRAL),
            ),
        )

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            LabBanner("Health Connect requires Android 8.0 (API 26) or higher. Current API: ${Build.VERSION.SDK_INT}.", tone = LabTone.ERROR)
        } else if (!status.isAvailable) {
            val guidance = when (status.sdkStatus) {
                HealthConnectSdkStatus.NOT_INSTALLED -> "Health Connect provider is not installed on this device."
                HealthConnectSdkStatus.UPDATE_REQUIRED -> "Health Connect provider requires an update before reading/writing records."
                HealthConnectSdkStatus.NOT_SUPPORTED -> "Health Connect is not supported on this device."
                HealthConnectSdkStatus.AVAILABLE -> ""
            }
            if (guidance.isNotEmpty()) LabBanner(guidance, tone = LabTone.WARNING)
        }

        status.errorMessage?.let { err -> LabBanner("Error: $err", tone = LabTone.ERROR) }

        LabSectionCard(
            title = "SDK & Permissions",
            subtitle = "Permissions granted: ${status.grantedPermissions.size} / ${lab.requiredPermissions.size}",
            icon = Icons.Default.HealthAndSafety,
        ) {
            LabActionRow(
                listOf(
                    LabAction("Request Permissions", { runCatching { permissionLauncher.launch(lab.requiredPermissions) }.onFailure { onShowMessage("Unable to launch permission screen: ${it.message}") } }, style = LabActionStyle.FILLED, enabled = status.isAvailable),
                    LabAction("Refresh", { runLab { val u = lab.refreshStatus(); val g = lab.getGrantedPermissions(); report("Refreshed (${u.sdkStatus.name}, ${g.size} perms)") } }, style = LabActionStyle.OUTLINED),
                ),
            )
            if (status.grantedPermissions.isNotEmpty()) {
                LabCollapsibleSection("Granted Permissions (${status.grantedPermissions.size})") {
                    status.grantedPermissions.forEach { perm ->
                        Text("• ${perm.substringAfterLast('.')}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        LabSectionCard(title = "Live Health Telemetry", icon = Icons.Default.Favorite) {
            LabKeyValueList(
                "Today's Steps" to (status.todaySteps?.toString() ?: "—"),
                "Latest Heart Rate" to (status.latestHeartRateBpm?.let { "$it bpm" } ?: "—"),
                "Recent Sleep (24h)" to (status.sleepMinutes?.let { "$it min" } ?: "—"),
                monospace = true,
            )
            LabQuickActions(
                "Read Steps" to {
                    runLab {
                        lab.readTodaySteps()
                            .onSuccess { steps -> lab.refreshStatus(); report("Today's steps: $steps") }
                            .onFailure { report("Read steps failed: ${it.message}") }
                    }
                },
                "Read HR" to {
                    runLab {
                        lab.readLatestHeartRate()
                            .onSuccess { bpm ->
                                lab.refreshStatus()
                                report(bpm?.let { "Latest heart rate: $it bpm" } ?: "No heart rate samples in last 7 days")
                            }
                            .onFailure { report("Read HR failed: ${it.message}") }
                    }
                },
                "Read Sleep" to {
                    runLab {
                        lab.readRecentSleepMinutes()
                            .onSuccess { mins -> lab.refreshStatus(); report("Recent sleep: $mins minutes") }
                            .onFailure { report("Read sleep failed: ${it.message}") }
                    }
                },
                style = LabActionStyle.OUTLINED,
                enabled = status.isAvailable,
            )
        }

        LabCommandCard(
            title = "Write Sample Steps Record",
            subtitle = "Inserts a manual StepsRecord over the last 15 minutes.",
            value = stepInput,
            onValueChange = { stepInput = it.filter(Char::isDigit) },
            fieldLabel = "Step count",
            buttonLabel = "Insert Sample Steps",
            monospace = true,
            enabled = status.isAvailable,
            onExecute = {
                val count = stepInput.toLongOrNull() ?: 0L
                runLab {
                    lab.insertSampleSteps(count)
                        .onSuccess { lab.refreshStatus(); report("Inserted $count steps") }
                        .onFailure { report("Insert failed: ${it.message}") }
                }
            },
            extraContent = { LabChipSelector(listOf("500", "1250", "2500", "5000"), stepInput, { stepInput = it }, { "+$it" }) },
        )

        LabSectionCard(
            title = "Platform HealthConnectManager (API 34–36)",
            subtitle = "android.health.connect.* aggregations, intensity & changelogs",
            icon = Icons.Default.MonitorHeart,
            badge = { SupportStatusBadge(platformSummary.isPlatformManagerSupported) },
        ) {
            LabBooleanList(
                "Platform HealthConnectManager (API 34+)" to platformSummary.isPlatformManagerSupported,
                "ActivityIntensityRecord (API 36+)" to platformSummary.isActivityIntensitySupported,
                "Has More ChangeLog Pages" to platformSummary.hasMoreChangeLogPages,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabSwitchRow(
                title = "Filter by app DataOrigin",
                checked = filterBySelfOrigin,
                onCheckedChange = { filterBySelfOrigin = it },
                enabled = platformSummary.isPlatformManagerSupported,
            )
            LabKeyValueList(
                "Platform Steps (Today)" to (platformSummary.aggregatedSteps?.toString() ?: "—"),
                "HR Avg / Min / Max" to listOf(
                    platformSummary.averageHeartRateBpm?.toString() ?: "—",
                    platformSummary.minHeartRateBpm?.toString() ?: "—",
                    platformSummary.maxHeartRateBpm?.toString() ?: "—",
                ).joinToString(" / "),
                "HR Measurements" to (platformSummary.heartRateMeasurementCount?.toString() ?: "—"),
                "Active Calories" to (platformSummary.activeCaloriesKcal?.let { "%.1f kcal".format(it) } ?: "—"),
                "Activity Intensity (API 36)" to (platformSummary.activityIntensityMinutes?.let { "$it min" } ?: "—"),
                "Moderate / Vigorous" to "${platformSummary.moderateDurationMinutes ?: "—"} / ${platformSummary.vigorousDurationMinutes ?: "—"} min",
                "Blood Glucose" to (platformSummary.latestBloodGlucoseSummary ?: "—"),
                "ChangeLog Token" to (platformSummary.changeLogToken?.take(24) ?: "None"),
                "ChangeLog Delta" to "upserted=${platformSummary.upsertedRecordsCount}, deleted=${platformSummary.deletedLogsCount}",
                "Manage Perms Action" to platformSummary.managePermissionsIntentAction,
                "Perms Category" to platformSummary.healthPermissionsCategory,
                "Platform Status" to platformSummary.lastOperationStatus,
                monospace = true,
            )
            LabActionRow(
                listOf(
                    LabAction("Aggregate Platform", {
                        runLab {
                            lab.refreshPlatformHealthSummary(filterBySelfOrigin)
                                .onSuccess { report("Platform HealthConnectManager refreshed") }
                                .onFailure { report("Platform aggregate failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.FILLED, enabled = platformSummary.isPlatformManagerSupported),
                    LabAction("Insert Platform Steps", {
                        val count = stepInput.toLongOrNull() ?: 500L
                        runLab {
                            lab.insertPlatformSteps(count)
                                .onSuccess { report("Inserted $it platform StepsRecord(s)") }
                                .onFailure { report("Platform insert failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.TONAL, enabled = platformSummary.isPlatformManagerSupported),
                    LabAction("Delete Today Steps", {
                        runLab {
                            lab.deletePlatformStepsToday()
                                .onSuccess { report("Deleted today's platform steps") }
                                .onFailure { report("Platform delete failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.OUTLINED, enabled = platformSummary.isPlatformManagerSupported),
                    LabAction("Get ChangeLog Token", {
                        runLab {
                            lab.requestChangeLogToken()
                                .onSuccess { report("Acquired changelog token") }
                                .onFailure { report("Token failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.TONAL, enabled = platformSummary.isPlatformManagerSupported),
                    LabAction("Poll ChangeLogs", {
                        runLab {
                            lab.pollChangeLogs()
                                .onSuccess { report(it.lastOperationStatus) }
                                .onFailure { report("Poll failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.OUTLINED, enabled = platformSummary.isPlatformManagerSupported),
                    LabAction("Manage Health Perms", {
                        val intent = lab.buildManageHealthPermissionsIntent()
                        if (intent != null) {
                            runCatching { context.startActivity(intent) }
                                .onFailure { report("Permissions activity unavailable: ${it.message}") }
                        }
                    }, style = LabActionStyle.TEXT, enabled = platformSummary.isPlatformManagerSupported),
                ),
            )
        }

        LabSectionCard(
            title = "Grouped Aggregations & Extended Datatypes (API 34+)",
            subtitle = "aggregateGroupByDuration/Period, updateRecords & 6 extended record types",
            icon = Icons.Default.Timeline,
            badge = { SupportStatusBadge(groupedExtendedSummary.isGroupedAggregationSupported) },
        ) {
            LabBooleanList(
                "Grouped Aggregations (API 34+)" to groupedExtendedSummary.isGroupedAggregationSupported,
                trueLabel = "Supported",
                falseLabel = "API 34+",
            )
            LabKeyValueList(
                "Duration Buckets (6h)" to "${groupedExtendedSummary.durationBucketCount}: ${groupedExtendedSummary.durationBucketsSummary}",
                "Period Buckets (1d)" to "${groupedExtendedSummary.periodBucketCount}: ${groupedExtendedSummary.periodBucketsSummary}",
                "Update Record Status" to groupedExtendedSummary.lastUpdatedRecordStatus,
                "Blood Pressure" to groupedExtendedSummary.bloodPressureSummary,
                "Body Fat" to (groupedExtendedSummary.bodyFatPercent?.let { "%.1f %%".format(it) } ?: "—"),
                "Basal Body Temp" to (groupedExtendedSummary.basalTempCelsius?.let { "%.2f °C".format(it) } ?: "—"),
                "Basal Metabolic Rate" to (groupedExtendedSummary.basalMetabolicWatts?.let { "%.1f W".format(it) } ?: "—"),
                "Sleep Session" to (groupedExtendedSummary.sleepSessionMinutes?.let { "$it min" } ?: "—"),
                "Exercise Session" to groupedExtendedSummary.exerciseSessionSummary,
                "Extended Status" to groupedExtendedSummary.lastOperationStatus,
                monospace = true,
            )
            LabActionRow(
                listOf(
                    LabAction("Aggregate 6h Duration", {
                        runLab {
                            lab.aggregateStepsByDuration()
                                .onSuccess { report(it.lastOperationStatus) }
                                .onFailure { report("Duration agg failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.FILLED, enabled = groupedExtendedSummary.isGroupedAggregationSupported),
                    LabAction("Aggregate 1d Period", {
                        runLab {
                            lab.aggregateStepsByPeriod()
                                .onSuccess { report(it.lastOperationStatus) }
                                .onFailure { report("Period agg failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.TONAL, enabled = groupedExtendedSummary.isGroupedAggregationSupported),
                    LabAction("Update Latest Steps", {
                        val count = stepInput.toLongOrNull() ?: 750L
                        runLab {
                            lab.updateSampleStepsRecord(count)
                                .onSuccess { report(it) }
                                .onFailure { report("Update failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.OUTLINED, enabled = groupedExtendedSummary.isGroupedAggregationSupported),
                    LabAction("Read Extended Types", {
                        runLab {
                            lab.readExtendedHealthDatatypes()
                                .onSuccess { report(it.lastOperationStatus) }
                                .onFailure { report("Extended read failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.TONAL, enabled = groupedExtendedSummary.isGroupedAggregationSupported),
                ),
            )
        }

        LabSectionCard(
            title = "Personal Health Records / FHIR (API 36)",
            subtitle = "MedicalDataSource & MedicalResource lifecycle probe",
            icon = Icons.Default.MedicalServices,
            badge = { SupportStatusBadge(groupedExtendedSummary.isMedicalRecordsSupported) },
        ) {
            LabBooleanList(
                "PHR / FHIR API (API 36+)" to groupedExtendedSummary.isMedicalRecordsSupported,
                trueLabel = "Supported",
                falseLabel = "API 36+",
            )
            LabKeyValueList(
                "Medical Data Sources" to groupedExtendedSummary.medicalDataSourceCount.toString(),
                "Medical Resources" to groupedExtendedSummary.medicalResourceCount.toString(),
                monospace = true,
            )
            LabCodeBlock(
                text = groupedExtendedSummary.medicalFhirSummary,
                title = "FHIR / PHR Probe Output",
            )
            LabActionRow(
                listOf(
                    LabAction("Probe PHR / FHIR", {
                        runLab {
                            lab.probeMedicalRecordsFhir()
                                .onSuccess { report(it.lastOperationStatus) }
                                .onFailure { report("PHR probe failed: ${it.message}") }
                        }
                    }, style = LabActionStyle.FILLED, enabled = groupedExtendedSummary.isMedicalRecordsSupported),
                ),
            )
        }

        lastActionSummary?.let { summary -> LabBanner("Last action: $summary", tone = LabTone.INFO) }
    }
}
