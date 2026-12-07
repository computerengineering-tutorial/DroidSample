package com.example.droidsample.ui.diagnostics

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.diagnostics.DeviceDnaReport
import com.example.droidsample.diagnostics.DeviceDnaReportManager
import com.example.droidsample.diagnostics.DeviceDnaState
import com.example.droidsample.diagnostics.PlatformFlagsAndSecurityLab
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Supported serialization formats for exporting a device DNA report.
 *
 * @property label Human-readable format name.
 * @property mimeType MIME type used when sharing via [Intent.ACTION_SEND].
 */
private enum class DnaExportFormat(val label: String, val mimeType: String) {
    MARKDOWN("Markdown", "text/markdown"),
    JSON("JSON", "application/json"),
}

/** Descriptor for a categorized device DNA diagnostic section. */
private data class DnaSectionSpec(
    val title: String,
    val icon: ImageVector,
    val rows: List<Pair<String, String>>,
)

/**
 * Top-level screen for collecting, viewing, and exporting the device DNA profile.
 */
@Composable
fun DeviceDnaScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val manager = remember { DeviceDnaReportManager(context.applicationContext) }
    val flagsLab = remember(context) { PlatformFlagsAndSecurityLab(context) }
    val dnaState by manager.state.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var exportFormat by remember { mutableStateOf(DnaExportFormat.MARKDOWN) }

    DroidLabScaffold(
        title = "Device DNA Diagnostics",
        onBack = onBack,
        modifier = modifier,
        tabs = listOf(LabTab("Overview"), LabTab("Export & Raw"), LabTab("Flags & Keyguard")),
        selectedTabIndex = selectedTab,
        onSelectTab = { selectedTab = it },
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = { scope.launch { manager.collectReport() } },
                enabled = dnaState !is DeviceDnaState.Collecting,
            ) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Collect Device DNA")
            }
        },
    ) {
        when (selectedTab) {
            0 -> DnaOverviewTab(
                state = dnaState,
                onCollect = { scope.launch { manager.collectReport() } },
                onOpenExport = { selectedTab = 1 },
            )
            1 -> DnaExportTab(
                state = dnaState,
                exportFormat = exportFormat,
                onFormatChange = { exportFormat = it },
                onCollect = { scope.launch { manager.collectReport() } },
                onCopy = { text, label ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Device DNA $label", text))
                    scope.launch { snackbarHostState.showSnackbar("Copied $label report to clipboard") }
                },
                onShare = { report, text, format ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = format.mimeType
                        putExtra(Intent.EXTRA_SUBJECT, "Device DNA Report - ${report.build.manufacturer} ${report.build.model}")
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    val launched = runCatching {
                        context.startActivity(Intent.createChooser(intent, "Share Device DNA Report"))
                    }.isSuccess
                    if (!launched) {
                        scope.launch { snackbarHostState.showSnackbar("No app available to share report") }
                    }
                },
            )
            2 -> FlagsAndKeyguardTab(
                lab = flagsLab,
                onShowMessage = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
            )
        }
    }
}

/**
 * Displays the collection trigger card, summary KPIs, and categorized device DNA sections.
 */
@Composable
private fun DnaOverviewTab(
    state: DeviceDnaState,
    onCollect: () -> Unit,
    onOpenExport: () -> Unit,
) {
    val subtitle = when (state) {
        is DeviceDnaState.Idle -> "No snapshot collected yet."
        is DeviceDnaState.Collecting -> "Scanning hardware and OS subsystems..."
        is DeviceDnaState.Error -> "Last collection failed: ${state.message}"
        is DeviceDnaState.Ready -> "Snapshot captured: ${DateFormat.getDateTimeInstance().format(Date(state.report.generatedAtEpochMs))}"
    }

    LabTabPage {
        item {
            LabSectionCard(title = "Device DNA Profiler", subtitle = subtitle, tone = LabTone.PRIMARY) {
                LabActionRow(
                    actions = buildList {
                        add(LabAction(if (state is DeviceDnaState.Ready) "Re-collect DNA" else "Collect DNA", onCollect, Icons.Default.Refresh, enabled = state !is DeviceDnaState.Collecting))
                        if (state is DeviceDnaState.Ready) {
                            add(LabAction("Export JSON / MD", onOpenExport, style = LabActionStyle.OUTLINED))
                        }
                    },
                )
            }
        }

        when (state) {
            is DeviceDnaState.Idle -> item {
                LabEmptyState(
                    icon = Icons.Default.PhoneAndroid,
                    title = "Ready to Profile Hardware & OS",
                    subtitle = "Tap \"Collect DNA\" to inspect SoC, memory, display HDR modes, camera capabilities, audio spatializer, sensors, telephony/5G, connectivity radios, and StrongBox/Biometric security.",
                )
            }
            is DeviceDnaState.Collecting -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Collecting hardware and OS diagnostics...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is DeviceDnaState.Error -> item {
                LabBanner(title = "Collection Failed", message = state.message, tone = LabTone.ERROR)
            }
            is DeviceDnaState.Ready -> {
                val report = state.report
                val sections = buildDnaSections(report)
                item {
                    LabMetricCard(
                        title = "Device Snapshot",
                        metrics = listOf(
                            LabMetric("Android API", "${report.build.sdkInt}", Icons.Default.PhoneAndroid, LabTone.INFO),
                            LabMetric("Total RAM", "${formatMb(report.memoryStorage.totalRamBytes)} MB", Icons.Default.Memory, LabTone.PRIMARY),
                            LabMetric("CPU Cores", "${report.memoryStorage.cpuCores}", tone = LabTone.SUCCESS),
                            LabMetric("Sensors", "${report.sensors.totalSensors}", Icons.Default.Sensors, LabTone.NEUTRAL),
                        ),
                        columns = 2,
                    )
                }
                sections.forEach { section ->
                    item {
                        LabInfoSection(
                            title = section.title,
                            *section.rows.toTypedArray(),
                            icon = section.icon,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tab for previewing, copying, and sharing the device DNA report as Markdown or JSON.
 */
@Composable
private fun DnaExportTab(
    state: DeviceDnaState,
    exportFormat: DnaExportFormat,
    onFormatChange: (DnaExportFormat) -> Unit,
    onCollect: () -> Unit,
    onCopy: (String, String) -> Unit,
    onShare: (DeviceDnaReport, String, DnaExportFormat) -> Unit,
) {
    if (state !is DeviceDnaState.Ready) {
        LabScrollPage {
            LabEmptyState(
                icon = Icons.Default.PhoneAndroid,
                title = "No Device DNA Report Available",
                subtitle = "Collect a Device DNA snapshot first to inspect, copy, or share JSON and Markdown reports.",
                actionLabel = if (state !is DeviceDnaState.Collecting) "Collect DNA Now" else null,
                onAction = onCollect,
            )
        }
        return
    }

    val report = state.report
    val exportedText = remember(report, exportFormat) {
        when (exportFormat) {
            DnaExportFormat.MARKDOWN -> report.toMarkdown()
            DnaExportFormat.JSON -> report.toJson()
        }
    }

    LabScrollPage {
        LabChipSelector(
            options = DnaExportFormat.entries,
            selected = exportFormat,
            onSelect = onFormatChange,
            labelProvider = { it.label },
        )
        LabActionRow(
            actions = listOf(
                LabAction("Copy ${exportFormat.label}", { onCopy(exportedText, exportFormat.label) }, Icons.Default.ContentCopy),
                LabAction("Share", { onShare(report, exportedText, exportFormat) }, Icons.Default.Share, style = LabActionStyle.OUTLINED),
            ),
        )
        LabCodeBlock(
            text = exportedText,
            title = "${exportFormat.label} Export",
            maxHeight = 460.dp,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Builds the 9 categorized [DnaSectionSpec] entries from a collected [DeviceDnaReport]. */
private fun buildDnaSections(report: DeviceDnaReport): List<DnaSectionSpec> {
    val cameraRows = buildList {
        add("Camera Feature" to "${report.camera.hasCameraFeature}")
        add("Front Camera" to "${report.camera.hasFrontCamera}")
        add("Concurrent Camera" to "${report.camera.hasConcurrentCamera}")
        if (report.camera.cameras.isEmpty()) add("Units" to "None detected")
        else report.camera.cameras.forEach { cam ->
            add("Camera ${cam.cameraId} (${cam.lensFacing})" to "${cam.hardwareLevel} [${cam.capabilities.joinToString(", ")}]")
        }
    }
    return listOf(
        DnaSectionSpec("1. Build, SoC & ABIs", Icons.Default.PhoneAndroid, listOf(
            "Device" to "${report.build.manufacturer} ${report.build.brand} ${report.build.model} (${report.build.device})",
            "Android" to "${report.build.release} (API ${report.build.sdkInt})",
            "Security Patch" to report.build.securityPatch,
            "Hardware / Board" to "${report.build.hardware} / ${report.build.board}",
            "SoC" to listOfNotNull(report.build.socManufacturer, report.build.socModel).joinToString(" ").ifBlank { "Unavailable (< API 31)" },
            "ABIs" to report.build.supportedAbis.joinToString(", ").ifEmpty { "None" },
        )),
        DnaSectionSpec("2. Memory & Storage", Icons.Default.Memory, listOf(
            "CPU Cores" to "${report.memoryStorage.cpuCores}",
            "RAM" to "${formatMb(report.memoryStorage.availableRamBytes)} MB free / ${formatMb(report.memoryStorage.totalRamBytes)} MB total",
            "Low Memory" to "${report.memoryStorage.lowMemory}",
            "App Heap Class" to "${report.memoryStorage.memoryClassMb} MB (Large: ${report.memoryStorage.largeMemoryClassMb} MB)",
            "Internal Storage" to "${formatMb(report.memoryStorage.internalStorageAvailableBytes)} MB free / ${formatMb(report.memoryStorage.internalStorageTotalBytes)} MB total",
        )),
        DnaSectionSpec("3. Display, HDR & Refresh", Icons.Default.DisplaySettings, listOf(
            "Resolution" to "${report.display.widthPx} x ${report.display.heightPx} px",
            "Density" to "${report.display.densityDpi} dpi (${report.display.density}x)",
            "Refresh Rate" to "${report.display.refreshRateHz} Hz",
            "Supported Rates" to report.display.supportedRefreshRatesHz.joinToString(", ") { "${it}Hz" },
            "HDR" to if (report.display.isHdr) report.display.hdrTypes.joinToString(", ") else "Not supported",
            "Wide Color Gamut" to "${report.display.isWideColorGamut}",
        )),
        DnaSectionSpec("4. Camera Hardware", Icons.Default.CameraAlt, cameraRows),
        DnaSectionSpec("5. Audio, Spatializer & MIDI", Icons.Default.Mic, listOf(
            "Microphone" to "${report.audio.hasMicrophone}",
            "Low-Latency / Pro Audio" to "LowLatency=${report.audio.hasLowLatencyAudio}, Pro=${report.audio.hasProAudio}",
            "Audio Endpoints" to "${report.audio.outputDevicesCount} outputs, ${report.audio.inputDevicesCount} inputs",
            "Spatializer" to "Supported=${report.audio.spatializerSupported}, Enabled=${report.audio.spatializerEnabled}, HeadTracker=${report.audio.spatializerHeadTrackerAvailable}",
            "MIDI" to "Feature=${report.audio.hasMidi}, Devices=${report.audio.midiDeviceCount}",
        )),
        DnaSectionSpec("6. Sensors (${report.sensors.totalSensors} total)", Icons.Default.Sensors, listOf(
            "Motion" to "Accel=${report.sensors.hasAccelerometer}, Gyro=${report.sensors.hasGyroscope}, Mag=${report.sensors.hasMagnetometer}",
            "Environment" to "Baro=${report.sensors.hasBarometer}, Proximity=${report.sensors.hasProximity}, Light=${report.sensors.hasLight}",
            "Health / Activity" to "StepCounter=${report.sensors.hasStepCounter}, HeartRate=${report.sensors.hasHeartRate}",
            "Sample Sensors" to report.sensors.sensorNames.take(6).joinToString(", ").ifEmpty { "None" },
        )),
        DnaSectionSpec("7. Telephony, eSIM & 5G", Icons.Default.SimCard, listOf(
            "Telephony Feature" to "${report.telephony.hasTelephonyFeature}",
            "Phone Type / SIM" to "${report.telephony.phoneType} / ${report.telephony.simState}",
            "Operator" to (report.telephony.networkOperatorName ?: "N/A"),
            "eSIM / 5G Capable" to "eSIM=${report.telephony.isEsimSupported}, 5G=${report.telephony.is5gCapable}",
            "Active Transports" to report.telephony.activeNetworkTransports.joinToString(", ").ifEmpty { "None" },
        )),
        DnaSectionSpec("8. Connectivity Radios", Icons.Default.Wifi, listOf(
            "NFC" to "Feature=${report.connectivity.hasNfc}, Enabled=${report.connectivity.isNfcEnabled}, HCE=${report.connectivity.hasNfcHce}",
            "Bluetooth" to "Classic=${report.connectivity.hasBluetooth}, BLE=${report.connectivity.hasBluetoothLe}",
            "BLE Advanced" to "ExtAdv=${report.connectivity.isBleExtendedAdvertisingSupported}, LE Audio=${report.connectivity.isBleLeAudioSupported}",
            "Wi-Fi" to "Feature=${report.connectivity.hasWifi}, Direct=${report.connectivity.hasWifiDirect}, Aware=${report.connectivity.hasWifiAware}, RTT=${report.connectivity.hasWifiRtt}",
            "UWB" to "${report.connectivity.hasUwb}",
        )),
        DnaSectionSpec("9. Keystore & Biometric Security", Icons.Default.Security, listOf(
            "StrongBox Keystore" to "${report.security.hasStrongBoxKeystore}",
            "Device Secure (Lock)" to "${report.security.isDeviceSecure}",
            "Biometric Strong" to report.security.biometricStrongStatus,
            "Biometric Weak" to report.security.biometricWeakStatus,
            "Device Credential" to report.security.deviceCredentialStatus,
        )),
    )
}

/** Converts a byte count into whole mebibytes. */
private fun formatMb(bytes: Long): Long = bytes / (1024L * 1024L)

/**
 * Tab for inspecting live [android.app.KeyguardManager] lock state/listeners and probing
 * Android 16 (API 36) [android.os.flagging.AconfigPackage] feature flags.
 */
@Composable
private fun FlagsAndKeyguardTab(
    lab: PlatformFlagsAndSecurityLab,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var keyguardSnapshot by remember(lab) { mutableStateOf(lab.inspectKeyguard()) }
    var listenKeyguard by remember { mutableStateOf(false) }
    var aconfigPkgName by remember { mutableStateOf("com.android.internal.os") }
    var aconfigFlagName by remember { mutableStateOf("enable_some_flag") }
    var aconfigDefault by remember { mutableStateOf(false) }
    var aconfigResult by remember(lab) {
        mutableStateOf(lab.probeAconfigFlag("com.android.internal.os", "enable_some_flag", false))
    }
    var hwSnapshot by remember(lab) {
        mutableStateOf(lab.inspectHardwareAndDebugMetrics())
    }
    var dropBoxTag by remember { mutableStateOf("data_app_crash") }
    var dropBoxSnapshot by remember(lab) {
        mutableStateOf(lab.inspectDropBox("data_app_crash"))
    }
    var watchFilesDir by remember { mutableStateOf(false) }
    var fileObserverLogs by remember { mutableStateOf(listOf<String>()) }

    DisposableEffect(listenKeyguard, lab) {
        if (!listenKeyguard) {
            onDispose {}
        } else {
            val unregister = lab.observeKeyguardLockedState { locked ->
                keyguardSnapshot = lab.inspectKeyguard("LockedStateChanged: locked=$locked")
            }
            onDispose { unregister() }
        }
    }

    DisposableEffect(watchFilesDir, lab) {
        if (!watchFilesDir) {
            onDispose {}
        } else {
            val unregister = lab.observeFilesDirEvents { event ->
                fileObserverLogs = (listOf(event) + fileObserverLogs).take(30)
            }
            onDispose { unregister() }
        }
    }

    LabTabPage {
        item {
            LabSectionCard(
                title = "KeyguardManager Live State",
                subtitle = "Lock screen posture, KeyguardLockedStateListener (API 33+) & dismiss actions",
                icon = Icons.Default.Security,
            ) {
                LabBooleanRow("Keyguard Locked", keyguardSnapshot.isKeyguardLocked, trueLabel = "Locked", falseLabel = "Unlocked")
                LabBooleanRow("Keyguard Secure", keyguardSnapshot.isKeyguardSecure, trueLabel = "Secure", falseLabel = "Insecure")
                LabBooleanRow("Device Locked", keyguardSnapshot.isDeviceLocked, trueLabel = "Locked", falseLabel = "Unlocked")
                LabBooleanRow("Device Secure", keyguardSnapshot.isDeviceSecure, trueLabel = "Secure", falseLabel = "Insecure")
                LabBooleanRow("Restricted Input Mode", keyguardSnapshot.inRestrictedInputMode, trueLabel = "Active", falseLabel = "Normal")
                LabBooleanRow("LockedStateListener (API 33+)", keyguardSnapshot.listenerSupportedApi33, trueLabel = "Supported", falseLabel = "Requires API 33+")
                LabKeyValueList(
                    "Last Listener Event" to keyguardSnapshot.lastListenerEvent,
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Observe KeyguardLockedStateListener (API 33+)",
                    checked = listenKeyguard,
                    enabled = keyguardSnapshot.listenerSupportedApi33,
                    onCheckedChange = { listenKeyguard = it },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Refresh", {
                            keyguardSnapshot = lab.inspectKeyguard(keyguardSnapshot.lastListenerEvent)
                            onShowMessage("Refreshed KeyguardManager snapshot")
                        }, Icons.Default.Refresh),
                        LabAction("Request Dismiss (API 26+)", {
                            val activity = context.findActivity()
                            if (activity == null) {
                                onShowMessage("No Activity context available for requestDismissKeyguard")
                            } else {
                                lab.requestKeyguardDismiss(activity, onShowMessage)
                            }
                        }, style = LabActionStyle.TONAL),
                        LabAction("Confirm Credential Intent", {
                            val intent = lab.buildConfirmCredentialIntent(
                                title = "DroidSample Verification",
                                description = "Verify device credential",
                            )
                            if (intent == null) {
                                onShowMessage("Confirm device credential intent unavailable")
                            } else {
                                runCatching { context.startActivity(intent) }.onFailure {
                                    onShowMessage("Unable to launch credential intent: ${it.message}")
                                }
                            }
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "AconfigPackage Feature Flags (API 36)",
                subtitle = "android.os.flagging.AconfigPackage & AconfigStorageReadException",
                icon = Icons.Default.Memory,
            ) {
                LabTextField(
                    value = aconfigPkgName,
                    onValueChange = { aconfigPkgName = it },
                    label = "Aconfig Package Name",
                    monospace = true,
                )
                LabTextField(
                    value = aconfigFlagName,
                    onValueChange = { aconfigFlagName = it },
                    label = "Boolean Flag Name",
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Default Value",
                    checked = aconfigDefault,
                    onCheckedChange = { aconfigDefault = it },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Probe Aconfig Flag", {
                            aconfigResult = lab.probeAconfigFlag(
                                packageName = aconfigPkgName.trim(),
                                flagName = aconfigFlagName.trim(),
                                defaultValue = aconfigDefault,
                            )
                            onShowMessage("Aconfig probe: ${aconfigResult.statusLabel}")
                        }),
                    ),
                )
                LabBooleanRow("API 36 Supported", aconfigResult.supportedApi36, trueLabel = "Supported", falseLabel = "Requires API 36+")
                LabKeyValueList(
                    "Package" to aconfigResult.packageName,
                    "Flag" to aconfigResult.flagName,
                    "Default Value" to aconfigResult.defaultValue.toString(),
                    "Resolved Value" to (aconfigResult.resolvedValue?.toString() ?: "N/A"),
                    "Status" to aconfigResult.statusLabel,
                    "Error Code" to (aconfigResult.errorCodeLabel ?: "None"),
                    "Error Message" to (aconfigResult.errorMessage ?: "None"),
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(
                title = "HardwareProperties & Debug Memory",
                subtitle = "HardwarePropertiesManager (CPU/Thermal/Fans) & android.os.Debug",
                icon = Icons.Default.Memory,
            ) {
                LabBooleanRow(
                    "HardwarePropertiesManager",
                    hwSnapshot.hardwarePropertiesAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabBooleanRow(
                    "Debugger Connected",
                    hwSnapshot.debuggerConnected,
                    trueLabel = "Connected",
                    falseLabel = "Detached",
                )
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric(
                            "Native Heap",
                            LabFormatters.formatBytes(hwSnapshot.nativeHeapSizeBytes),
                            Icons.Default.Memory,
                            LabTone.PRIMARY,
                        ),
                        LabMetric(
                            "Native Alloc",
                            LabFormatters.formatBytes(hwSnapshot.nativeHeapAllocatedBytes),
                            Icons.Default.Memory,
                            LabTone.INFO,
                        ),
                        LabMetric(
                            "Native Free",
                            LabFormatters.formatBytes(hwSnapshot.nativeHeapFreeBytes),
                            Icons.Default.Memory,
                            LabTone.SUCCESS,
                        ),
                        LabMetric(
                            "Total PSS",
                            "${hwSnapshot.totalPssKb} KB",
                            Icons.Default.Memory,
                            LabTone.WARNING,
                        ),
                    ),
                    columns = 2,
                )
                LabKeyValueList(
                    "HW Properties Status" to hwSnapshot.hardwarePropertiesStatus,
                    "CPU Usages (active/total)" to hwSnapshot.cpuUsagesSummary,
                    "CPU Temps (Current °C)" to hwSnapshot.cpuTempsCurrentC,
                    "CPU Temps (Throttling °C)" to hwSnapshot.cpuTempsThrottlingC,
                    "GPU Temps (Current °C)" to hwSnapshot.gpuTempsCurrentC,
                    "GPU Temps (Throttling °C)" to hwSnapshot.gpuTempsThrottlingC,
                    "Battery Temps (Current °C)" to hwSnapshot.batteryTempsCurrentC,
                    "Battery Temps (Throttling °C)" to hwSnapshot.batteryTempsThrottlingC,
                    "Skin Temps (Current °C)" to hwSnapshot.skinTempsCurrentC,
                    "Skin Temps (Throttling °C)" to hwSnapshot.skinTempsThrottlingC,
                    "Fan Speeds (RPM)" to hwSnapshot.fanSpeedsRpm,
                    "Debug.getPss()" to "${hwSnapshot.pssKb} KB",
                    "Dalvik PSS" to "${hwSnapshot.dalvikPssKb} KB",
                    "Native PSS" to "${hwSnapshot.nativePssKb} KB",
                    "Other PSS" to "${hwSnapshot.otherPssKb} KB",
                    monospace = true,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            "Sample Hardware & Debug",
                            {
                                hwSnapshot = lab.inspectHardwareAndDebugMetrics()
                                onShowMessage("Sampled HardwarePropertiesManager & Debug metrics")
                            },
                            Icons.Default.Refresh,
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "DropBoxManager Diagnostics",
                subtitle = "android.os.DropBoxManager tag status & entry preview",
                icon = Icons.Default.Security,
            ) {
                LabTextField(
                    value = dropBoxTag,
                    onValueChange = { dropBoxTag = it },
                    label = "DropBox Tag",
                    monospace = true,
                )
                LabBooleanRow(
                    "DropBoxManager Service",
                    dropBoxSnapshot.serviceAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabBooleanRow(
                    "Tag Enabled",
                    dropBoxSnapshot.tagEnabled,
                    trueLabel = "Enabled",
                    falseLabel = "Disabled",
                )
                LabKeyValueList(
                    "Queried Tag" to dropBoxSnapshot.queriedTag,
                    "Status" to dropBoxSnapshot.status,
                    "Entry Tag" to (dropBoxSnapshot.entryTag ?: "None"),
                    "Entry Time" to (dropBoxSnapshot.entryTimeMillis?.let {
                        LabFormatters.formatTimestamp(it, withDate = true)
                    } ?: "N/A"),
                    monospace = true,
                )
                LabCodeBlock(
                    text = dropBoxSnapshot.entryTextPreview ?: "No DropBox entry text available",
                    title = "Entry Text Preview (512 chars)",
                )
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            "Inspect DropBox",
                            {
                                dropBoxSnapshot = lab.inspectDropBox(dropBoxTag.trim().ifEmpty { "data_app_crash" })
                                onShowMessage("DropBox: ${dropBoxSnapshot.status}")
                            },
                            Icons.Default.Refresh,
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "FileObserver (filesDir Watcher)",
                subtitle = "android.os.FileObserver (API 29 File(File, int)) CREATE | MODIFY | DELETE",
                icon = Icons.Default.Memory,
            ) {
                LabSwitchRow(
                    title = "Watch context.filesDir",
                    subtitle = "startWatching() / stopWatching() on CREATE | MODIFY | DELETE",
                    checked = watchFilesDir,
                    onCheckedChange = { watchFilesDir = it },
                )
                LabKeyValueList(
                    "Watched Directory" to context.filesDir.absolutePath,
                    "API 29 File(File, int)" to (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q).toString(),
                    monospace = true,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            "Write & Delete Test File",
                            {
                                val summary = lab.triggerFilesDirTestCycle()
                                onShowMessage(summary)
                            },
                        ),
                    ),
                )
                LabLogConsole(
                    title = "FileObserver Events",
                    logs = fileObserverLogs,
                    onClear = { fileObserverLogs = emptyList() },
                    emptyMessage = "Enable watcher and trigger a test file cycle",
                )
            }
        }
    }
}

/** Unwraps a [Context] chain to locate the hosting [Activity], if present. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
