package com.example.droidsample.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.diagnostics.DeviceDnaReport
import com.example.droidsample.diagnostics.DeviceDnaReportManager
import com.example.droidsample.diagnostics.DeviceDnaState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Supported serialization formats for exporting a device DNA report.
 */
private enum class DnaExportFormat(val label: String, val mimeType: String) {
    MARKDOWN("Markdown", "text/markdown"),
    JSON("JSON", "application/json")
}

/**
 * Top-level screen for collecting, viewing, and exporting the device DNA profile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDnaScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val manager = remember { DeviceDnaReportManager(context.applicationContext) }
    val dnaState by manager.state.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var exportFormat by remember { mutableStateOf(DnaExportFormat.MARKDOWN) }
    val tabs = listOf("Overview", "Export & Raw")

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Device DNA Diagnostics") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { scope.launch { manager.collectReport() } },
                        enabled = dnaState !is DeviceDnaState.Collecting
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Collect Device DNA"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    titleContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> DnaOverviewTab(
                    state = dnaState,
                    onCollect = { scope.launch { manager.collectReport() } },
                    onOpenExport = { selectedTab = 1 }
                )
                1 -> DnaExportTab(
                    state = dnaState,
                    exportFormat = exportFormat,
                    onFormatChange = { exportFormat = it },
                    onCollect = { scope.launch { manager.collectReport() } },
                    onCopy = { text, label ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Device DNA $label", text))
                        scope.launch {
                            snackbarHostState.showSnackbar("Copied $label report to clipboard")
                        }
                    },
                    onShare = { report, text, format ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = format.mimeType
                            putExtra(
                                Intent.EXTRA_SUBJECT,
                                "Device DNA Report - ${report.build.manufacturer} ${report.build.model}"
                            )
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        val launched = runCatching {
                            context.startActivity(Intent.createChooser(intent, "Share Device DNA Report"))
                        }.isSuccess
                        if (!launched) {
                            scope.launch {
                                snackbarHostState.showSnackbar("No app available to share report")
                            }
                        }
                    }
                )
            }
        }
    }
}

/**
 * Displays the collection trigger card and categorized device DNA summary sections.
 */
@Composable
private fun DnaOverviewTab(
    state: DeviceDnaState,
    onCollect: () -> Unit,
    onOpenExport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CollectActionCard(
                state = state,
                onCollect = onCollect,
                onOpenExport = onOpenExport
            )
        }

        when (state) {
            is DeviceDnaState.Idle -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Ready to Profile Hardware & OS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap \"Collect Device DNA\" to inspect SoC, memory, display HDR modes, camera capabilities, audio spatializer, sensors, telephony/5G, connectivity radios, and StrongBox/Biometric security.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is DeviceDnaState.Collecting -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Collecting hardware and OS diagnostics...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            is DeviceDnaState.Error -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Collection Failed",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            is DeviceDnaState.Ready -> {
                val report = state.report
                item {
                    DnaSectionCard(
                        title = "1. Build, SoC & ABIs",
                        icon = Icons.Default.PhoneAndroid,
                        rows = listOf(
                            "Device" to "${report.build.manufacturer} ${report.build.brand} ${report.build.model} (${report.build.device})",
                            "Android" to "${report.build.release} (API ${report.build.sdkInt})",
                            "Security Patch" to report.build.securityPatch,
                            "Hardware / Board" to "${report.build.hardware} / ${report.build.board}",
                            "SoC" to listOfNotNull(report.build.socManufacturer, report.build.socModel)
                                .joinToString(" ").ifBlank { "Unavailable (< API 31)" },
                            "ABIs" to report.build.supportedAbis.joinToString(", ").ifEmpty { "None" }
                        )
                    )
                }
                item {
                    DnaSectionCard(
                        title = "2. Memory & Storage",
                        icon = Icons.Default.Memory,
                        rows = listOf(
                            "CPU Cores" to "${report.memoryStorage.cpuCores}",
                            "RAM" to "${formatMb(report.memoryStorage.availableRamBytes)} MB free / ${formatMb(report.memoryStorage.totalRamBytes)} MB total",
                            "Low Memory" to "${report.memoryStorage.lowMemory}",
                            "App Heap Class" to "${report.memoryStorage.memoryClassMb} MB (Large: ${report.memoryStorage.largeMemoryClassMb} MB)",
                            "Internal Storage" to "${formatMb(report.memoryStorage.internalStorageAvailableBytes)} MB free / ${formatMb(report.memoryStorage.internalStorageTotalBytes)} MB total"
                        )
                    )
                }
                item {
                    DnaSectionCard(
                        title = "3. Display, HDR & Refresh",
                        icon = Icons.Default.DisplaySettings,
                        rows = listOf(
                            "Resolution" to "${report.display.widthPx} x ${report.display.heightPx} px",
                            "Density" to "${report.display.densityDpi} dpi (${report.display.density}x)",
                            "Refresh Rate" to "${report.display.refreshRateHz} Hz",
                            "Supported Rates" to report.display.supportedRefreshRatesHz.joinToString(", ") { "${it}Hz" },
                            "HDR" to if (report.display.isHdr) report.display.hdrTypes.joinToString(", ") else "Not supported",
                            "Wide Color Gamut" to "${report.display.isWideColorGamut}"
                        )
                    )
                }
                item {
                    val cameraRows = buildList {
                        add("Camera Feature" to "${report.camera.hasCameraFeature}")
                        add("Front Camera" to "${report.camera.hasFrontCamera}")
                        add("Concurrent Camera" to "${report.camera.hasConcurrentCamera}")
                        if (report.camera.cameras.isEmpty()) {
                            add("Units" to "None detected")
                        } else {
                            report.camera.cameras.forEach { cam ->
                                add(
                                    "Camera ${cam.cameraId} (${cam.lensFacing})" to
                                        "${cam.hardwareLevel} [${cam.capabilities.joinToString(", ")}]"
                                )
                            }
                        }
                    }
                    DnaSectionCard(
                        title = "4. Camera Hardware",
                        icon = Icons.Default.CameraAlt,
                        rows = cameraRows
                    )
                }
                item {
                    DnaSectionCard(
                        title = "5. Audio, Spatializer & MIDI",
                        icon = Icons.Default.Mic,
                        rows = listOf(
                            "Microphone" to "${report.audio.hasMicrophone}",
                            "Low-Latency / Pro Audio" to "LowLatency=${report.audio.hasLowLatencyAudio}, Pro=${report.audio.hasProAudio}",
                            "Audio Endpoints" to "${report.audio.outputDevicesCount} outputs, ${report.audio.inputDevicesCount} inputs",
                            "Spatializer" to "Supported=${report.audio.spatializerSupported}, Enabled=${report.audio.spatializerEnabled}, HeadTracker=${report.audio.spatializerHeadTrackerAvailable}",
                            "MIDI" to "Feature=${report.audio.hasMidi}, Devices=${report.audio.midiDeviceCount}"
                        )
                    )
                }
                item {
                    DnaSectionCard(
                        title = "6. Sensors (${report.sensors.totalSensors} total)",
                        icon = Icons.Default.Sensors,
                        rows = listOf(
                            "Motion" to "Accel=${report.sensors.hasAccelerometer}, Gyro=${report.sensors.hasGyroscope}, Mag=${report.sensors.hasMagnetometer}",
                            "Environment" to "Baro=${report.sensors.hasBarometer}, Proximity=${report.sensors.hasProximity}, Light=${report.sensors.hasLight}",
                            "Health / Activity" to "StepCounter=${report.sensors.hasStepCounter}, HeartRate=${report.sensors.hasHeartRate}",
                            "Sample Sensors" to report.sensors.sensorNames.take(6).joinToString(", ").ifEmpty { "None" }
                        )
                    )
                }
                item {
                    DnaSectionCard(
                        title = "7. Telephony, eSIM & 5G",
                        icon = Icons.Default.SimCard,
                        rows = listOf(
                            "Telephony Feature" to "${report.telephony.hasTelephonyFeature}",
                            "Phone Type / SIM" to "${report.telephony.phoneType} / ${report.telephony.simState}",
                            "Operator" to (report.telephony.networkOperatorName ?: "N/A"),
                            "eSIM / 5G Capable" to "eSIM=${report.telephony.isEsimSupported}, 5G=${report.telephony.is5gCapable}",
                            "Active Transports" to report.telephony.activeNetworkTransports.joinToString(", ").ifEmpty { "None" }
                        )
                    )
                }
                item {
                    DnaSectionCard(
                        title = "8. Connectivity Radios",
                        icon = Icons.Default.Wifi,
                        rows = listOf(
                            "NFC" to "Feature=${report.connectivity.hasNfc}, Enabled=${report.connectivity.isNfcEnabled}, HCE=${report.connectivity.hasNfcHce}",
                            "Bluetooth" to "Classic=${report.connectivity.hasBluetooth}, BLE=${report.connectivity.hasBluetoothLe}",
                            "BLE Advanced" to "ExtAdv=${report.connectivity.isBleExtendedAdvertisingSupported}, LE Audio=${report.connectivity.isBleLeAudioSupported}",
                            "Wi-Fi" to "Feature=${report.connectivity.hasWifi}, Direct=${report.connectivity.hasWifiDirect}, Aware=${report.connectivity.hasWifiAware}, RTT=${report.connectivity.hasWifiRtt}",
                            "UWB" to "${report.connectivity.hasUwb}"
                        )
                    )
                }
                item {
                    DnaSectionCard(
                        title = "9. Keystore & Biometric Security",
                        icon = Icons.Default.Security,
                        rows = listOf(
                            "StrongBox Keystore" to "${report.security.hasStrongBoxKeystore}",
                            "Device Secure (Lock)" to "${report.security.isDeviceSecure}",
                            "Biometric Strong" to report.security.biometricStrongStatus,
                            "Biometric Weak" to report.security.biometricWeakStatus,
                            "Device Credential" to report.security.deviceCredentialStatus
                        )
                    )
                }
            }
        }
    }
}

/**
 * Action card showing current DNA collection status and controls to collect or export.
 */
@Composable
private fun CollectActionCard(
    state: DeviceDnaState,
    onCollect: () -> Unit,
    onOpenExport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Device DNA Profiler",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(4.dp))
            val subtitle = when (state) {
                is DeviceDnaState.Idle -> "No snapshot collected yet."
                is DeviceDnaState.Collecting -> "Scanning hardware and OS subsystems..."
                is DeviceDnaState.Error -> "Last collection failed: ${state.message}"
                is DeviceDnaState.Ready -> {
                    val timestamp = DateFormat.getDateTimeInstance().format(Date(state.report.generatedAtEpochMs))
                    "Snapshot captured: $timestamp"
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onCollect,
                    enabled = state !is DeviceDnaState.Collecting
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state is DeviceDnaState.Ready) "Re-collect DNA" else "Collect DNA")
                }
                if (state is DeviceDnaState.Ready) {
                    OutlinedButton(onClick = onOpenExport) {
                        Text("Export JSON / MD")
                    }
                }
            }
        }
    }
}

/**
 * Reusable card rendering a titled section with an icon and key-value rows.
 */
@Composable
private fun DnaSectionCard(
    title: String,
    icon: ImageVector,
    rows: List<Pair<String, String>>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.42f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(0.58f)
                    )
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
    onShare: (DeviceDnaReport, String, DnaExportFormat) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state !is DeviceDnaState.Ready) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "No Device DNA Report Available",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Collect a Device DNA snapshot first to inspect, copy, or share JSON and Markdown reports.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onCollect,
                        enabled = state !is DeviceDnaState.Collecting
                    ) {
                        Text("Collect DNA Now")
                    }
                }
            }
            return@Column
        }

        val report = state.report
        val exportedText = remember(report, exportFormat) {
            when (exportFormat) {
                DnaExportFormat.MARKDOWN -> report.toMarkdown()
                DnaExportFormat.JSON -> report.toJson()
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DnaExportFormat.entries.forEach { format ->
                FilterChip(
                    selected = exportFormat == format,
                    onClick = { onFormatChange(format) },
                    label = { Text(format.label) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onCopy(exportedText, exportFormat.label) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy ${exportFormat.label}")
            }
            OutlinedButton(
                onClick = { onShare(report, exportedText, exportFormat) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            SelectionContainer {
                Text(
                    text = exportedText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }
        }
    }
}

/**
 * Converts a byte count into whole mebibytes.
 */
private fun formatMb(bytes: Long): Long = bytes / (1024L * 1024L)
