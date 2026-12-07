package com.example.droidsample.ui.connectivity

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.connectivity.AppCompanionDeviceService
import com.example.droidsample.connectivity.BleGattClientManager
import com.example.droidsample.connectivity.BleGattServerManager
import com.example.droidsample.connectivity.BleScannerManager
import com.example.droidsample.connectivity.BluetoothClassicManager
import com.example.droidsample.connectivity.CompanionAssociation
import com.example.droidsample.connectivity.CompanionDeviceHelper
import com.example.droidsample.connectivity.CompanionDeviceProfile
import com.example.droidsample.connectivity.UsbHostManager
import com.example.droidsample.connectivity.VirtualDeviceInspector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Top-level screen for the Device Connectivity Hub, managing runtime permissions and tabbed views
 * for BLE scanning, GATT exploration, Classic Bluetooth, USB Host, and GATT Server / CDM.
 */
@Composable
fun ConnectivityScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val classicManager = remember { BluetoothClassicManager(appContext) }
    val scannerManager = remember { BleScannerManager(appContext) }
    val gattManager = remember { BleGattClientManager(appContext) }
    val serverManager = remember { BleGattServerManager(appContext) }
    val usbManager = remember { UsbHostManager(appContext) }
    val companionHelper = remember { CompanionDeviceHelper(appContext) }
    val virtualDeviceInspector = remember { VirtualDeviceInspector(appContext) }

    DisposableEffect(Unit) {
        onDispose {
            classicManager.unregisterReceiver()
            scannerManager.stopScan()
            gattManager.close()
            serverManager.stopServer()
            usbManager.unregisterReceiver()
        }
    }

    val requiredPermissions = remember { getRequiredPermissions() }
    val permissionState = rememberLabPermissionState(requiredPermissions) { results ->
        if (results.values.all { it }) classicManager.refreshPairedDevices()
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = remember {
        listOf(
            LabTab("BLE Scanner", Icons.AutoMirrored.Filled.BluetoothSearching),
            LabTab("GATT Explorer", Icons.Default.Devices),
            LabTab("Classic BT", Icons.Default.Bluetooth),
            LabTab("USB Host", Icons.Default.Usb),
            LabTab("GATT Server / CDM", Icons.Default.Watch),
        )
    }

    DroidLabScaffold(
        title = "Device Connectivity Hub",
        subtitle = "BLE · Classic BT · USB Host · GATT Server & CDM",
        onBack = onBack,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Bluetooth & Location Permissions",
                description = "Bluetooth & Location permissions required for scanning and GATT.",
            )
        },
        modifier = modifier,
    ) {
        when (selectedTabIndex) {
            0 -> BleScannerView(
                scannerManager = scannerManager,
                onConnectDevice = { bleDevice ->
                    gattManager.connect(bleDevice.device)
                    selectedTabIndex = 1
                },
            )
            1 -> GattExplorerView(gattManager = gattManager)
            2 -> BluetoothClassicView(classicManager = classicManager)
            3 -> UsbDevicesView(usbManager = usbManager)
            4 -> GattServerAndCompanionTab(
                serverManager = serverManager,
                companionHelper = companionHelper,
                virtualDeviceInspector = virtualDeviceInspector,
            )
        }
    }
}

/**
 * Tab content for hosting a BLE GATT server/advertiser, sending notifications, inspecting virtual
 * devices, and managing Companion Device Manager associations.
 */
@SuppressLint("MissingPermission")
@Composable
fun GattServerAndCompanionTab(
    serverManager: BleGattServerManager,
    companionHelper: CompanionDeviceHelper,
    virtualDeviceInspector: VirtualDeviceInspector,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isAdvertising by serverManager.isAdvertising.collectAsState()
    val isServerRunning by serverManager.isServerRunning.collectAsState()
    val connectedClients by serverManager.connectedDeviceCount.collectAsState()
    val logs by serverManager.serverLogs.collectAsState()

    val associations by companionHelper.associations.collectAsState()
    val companionStatus by companionHelper.statusMessage.collectAsState()
    val presenceEvents by companionHelper.presenceEvents.collectAsState()
    val latestPresenceSummary by companionHelper.latestPresenceSummary.collectAsState()
    val bleFilterSummary by companionHelper.bleFilterSummary.collectAsState()
    val isCdmSupported = remember(companionHelper) { companionHelper.isSupported() }
    var selectedProfile by remember { mutableStateOf(CompanionDeviceProfile.WATCH) }
    val virtualState by virtualDeviceInspector.state.collectAsState()
    val isAdvSupported = remember(isServerRunning) { serverManager.isAdvertisingSupported() }

    var notifyMessage by remember { mutableStateOf("Sensor Reading #42") }
    var namePattern by remember { mutableStateOf("") }
    var registeredServices by remember(isServerRunning) {
        mutableStateOf<List<BluetoothGattService>>(serverManager.getRegisteredServices())
    }

    val connectedGattDevices: List<BluetoothDevice> = remember(connectedClients, isServerRunning) {
        if (!isServerRunning) emptyList()
        else try {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btManager?.getConnectedDevices(BluetoothProfile.GATT) ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    val companionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        companionHelper.decodeAssociationActivityResult(result.resultCode, result.data)
        companionHelper.refreshAssociations()
    }

    DisposableEffect(virtualDeviceInspector) {
        virtualDeviceInspector.startListening()
        onDispose { virtualDeviceInspector.stopListening() }
    }

    val listenerComp = remember(context) {
        ComponentName(context.packageName, "com.example.droidsample.connectivity.AppCompanionDeviceService")
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "BLE Peripheral (GATT Server & Advertiser)",
                subtitle = "Hosts custom Service (0xFFE0) with Echo Read/Write (0xFFE1) & Telemetry (0xFFE2).",
                icon = Icons.Default.Bluetooth,
            ) {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Server", if (isServerRunning) "RUNNING" else "STOPPED", tone = if (isServerRunning) LabTone.SUCCESS else LabTone.NEUTRAL),
                        LabMetric("Advertising", if (!isAdvSupported) "UNSUPPORTED" else if (isAdvertising) "ACTIVE" else "OFF", tone = if (isAdvertising) LabTone.INFO else LabTone.NEUTRAL),
                        LabMetric("Clients", "$connectedClients", tone = if (connectedClients > 0) LabTone.PRIMARY else LabTone.NEUTRAL),
                    ),
                    columns = 3,
                )

                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isServerRunning) "Stop Server" else "Start Server",
                            onClick = {
                                if (isServerRunning) {
                                    serverManager.stopServer()
                                    registeredServices = emptyList()
                                } else {
                                    serverManager.startServer()
                                    registeredServices = serverManager.getRegisteredServices()
                                }
                            },
                            icon = if (isServerRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            style = if (isServerRunning) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                        ),
                        LabAction(
                            label = if (isAdvertising) "Stop Adv" else "Start Adv",
                            onClick = { if (isAdvertising) serverManager.stopAdvertising() else serverManager.startAdvertising() },
                            style = LabActionStyle.OUTLINED,
                            enabled = isServerRunning && isAdvSupported,
                        ),
                    ),
                )

                if (isServerRunning) {
                    LabTextField(notifyMessage, { notifyMessage = it }, "Notify / Telemetry Payload")
                    LabActionRow(
                        listOf(
                            LabAction("Send Notification", { serverManager.sendNotification(notifyMessage) }, Icons.AutoMirrored.Filled.Send, LabActionStyle.TONAL),
                            LabAction("Clear Services", { serverManager.clearServices(); registeredServices = serverManager.getRegisteredServices() }, style = LabActionStyle.OUTLINED),
                        ),
                    )
                }
            }
        }

        if (isServerRunning && (registeredServices.isNotEmpty() || connectedGattDevices.isNotEmpty())) {
            item {
                LabCollapsibleSection(
                    title = "Registered Services & Connected Clients",
                    subtitle = "${registeredServices.size} services · ${connectedGattDevices.size} clients",
                    initialExpanded = false,
                ) {
                    registeredServices.forEach { svc ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = svc.uuid.toString().take(13) + "...",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = {
                                serverManager.removeService(svc.uuid)
                                registeredServices = serverManager.getRegisteredServices()
                            }) { Text("Remove") }
                        }
                    }
                    connectedGattDevices.forEach { dev ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${dev.name ?: "Client"} (${dev.address})", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                            LabQuickActions(
                                "Read PHY" to { serverManager.readPhy(dev) },
                                "Set 2M PHY" to { serverManager.setPreferredPhy(dev, BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_LE_2M_MASK) },
                                "Cancel Conn" to { serverManager.cancelConnection(dev) },
                                style = LabActionStyle.OUTLINED,
                            )
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Companion Device Manager",
                subtitle = "Associated wearables and fitness trackers",
                icon = Icons.Default.Watch,
                badge = { LabStatusBadge(if (isCdmSupported) "Supported" else "Unsupported", if (isCdmSupported) LabTone.SUCCESS else LabTone.WARNING) },
                headerAction = {
                    IconButton(onClick = { companionHelper.refreshAssociations() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh associations")
                    }
                },
            ) {
                LabTextField(namePattern, { namePattern = it }, "Optional Name Pattern Filter")
                Text("AssociationRequest Profile", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                LabChipSelector(CompanionDeviceProfile.entries, selectedProfile, { selectedProfile = it }, { it.label })

                val pattern = namePattern.ifBlank { null }
                LabQuickActions(
                    "Associate Classic" to { companionHelper.requestClassicBluetoothAssociation(companionLauncher, pattern, profile = selectedProfile) },
                    "Associate BLE" to { companionHelper.requestBleAssociation(companionLauncher, pattern, profile = selectedProfile) },
                    "Associate Wi-Fi" to { companionHelper.requestWifiAssociation(companionLauncher, pattern, profile = selectedProfile) },
                    enabled = isCdmSupported,
                )

                companionStatus?.let { LabBanner(it, tone = LabTone.INFO) }

                if (associations.isEmpty()) {
                    Text("No associated companion devices found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                } else {
                    associations.forEachIndexed { idx, assoc ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        CompanionAssociationRow(
                            association = assoc,
                            onDisassociate = { companionHelper.disassociateDevice(assoc) },
                            onAttachTransport = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    companionHelper.attachSystemDataTransportLoopback(assoc.id)
                                    AppCompanionDeviceService.attachActiveTransport(assoc.id)
                                }
                            },
                            onPermissionConsent = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    companionHelper.requestPermissionTransferConsent(assoc.id, companionLauncher)
                                }
                            },
                            onObservePresence = {
                                companionHelper.startObservingPresence(assoc.deviceAddress)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                                    companionHelper.startObservingPresenceRequest(assoc.id)
                                    companionHelper.setAssociationDeviceId(assoc.id, "droid-${assoc.id}")
                                }
                            },
                            onStopObservingPresence = {
                                companionHelper.stopObservingPresence(assoc.deviceAddress)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                                    companionHelper.stopObservingPresenceRequest(assoc.id)
                                }
                            },
                            onDetachTransport = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    companionHelper.detachSystemDataTransport(assoc.id)
                                    AppCompanionDeviceService.detachActiveTransport(assoc.id)
                                }
                            },
                            onToggleCallSync = { enabled ->
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    companionHelper.setCallMetadataSyncEnabled(assoc.id, enabled)
                                }
                            },
                            onStartDataTransfer = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    companionHelper.startSystemDataTransfer(assoc.id)
                                }
                            },
                            onRemoveBond = { companionHelper.removeBond(assoc.id) },
                        )
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "CDM Filters, Access & Presence",
                subtitle = "${presenceEvents.size} presence event(s)",
                initialExpanded = false,
            ) {
                val pattern = namePattern.ifBlank { null }
                val actions = buildList {
                    add(LabAction("Inspect BLE Filter", { companionHelper.inspectBleDeviceFilter(pattern, rawDataFilter = byteArrayOf(0x02, 0x01), rawDataFilterMask = byteArrayOf(0xFF.toByte(), 0x01)) }, style = LabActionStyle.OUTLINED, enabled = isCdmSupported))
                    add(LabAction("Inspect Wi-Fi Filter", { companionHelper.inspectWifiDeviceFilter(pattern) }, style = LabActionStyle.OUTLINED, enabled = isCdmSupported))
                    add(LabAction("Notif Access", {
                        val has = companionHelper.hasNotificationAccess(listenerComp)
                        companionHelper.requestNotificationAccess(listenerComp)
                        if (has) companionHelper.refreshAssociations()
                    }, style = LabActionStyle.OUTLINED, enabled = isCdmSupported))
                    if (presenceEvents.isNotEmpty()) {
                        add(LabAction("Clear Events", { companionHelper.clearPresenceEvents() }, style = LabActionStyle.OUTLINED))
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        add(LabAction("Cancel Assoc (34+)", {
                            companionHelper.buildCancellationIntentSender()?.let { sender ->
                                companionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = isCdmSupported))
                    }
                }
                LabActionRow(actions)

                bleFilterSummary?.let { LabCodeBlock(it, title = "BLE Filter") }
                latestPresenceSummary?.let { LabKeyValueRow("Service Presence", "$it (${presenceEvents.size} total)") }
                if (presenceEvents.isNotEmpty()) {
                    LabCodeBlock(
                        text = presenceEvents.take(5).joinToString("\n") { ev ->
                            "• [${LabFormatters.formatTimestamp(ev.timestampMillis)}] ${ev.eventLabel} | assoc=${ev.associationId} | profile=${ev.profile ?: "N/A"} | ${ev.deviceName ?: ev.macAddress ?: ev.serviceUuid ?: "N/A"}"
                        },
                        title = "Recent Presence Events",
                    )
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "VirtualDeviceManager (API 34+)",
                subtitle = virtualState.statusMessage,
                icon = Icons.Default.Devices,
                initialExpanded = false,
            ) {
                LabQuickActions(
                    "Refresh" to { virtualDeviceInspector.refreshVirtualDevices() },
                    "Inspect By ID" to { virtualDeviceInspector.inspectVirtualDeviceById(virtualState.devices.firstOrNull()?.deviceId ?: 0) },
                    style = LabActionStyle.OUTLINED,
                )
                LabBooleanRow(
                    label = "VirtualDeviceManager API 34+",
                    enabled = virtualState.isApi34Supported,
                    trueLabel = "Supported",
                    falseLabel = "Unsupported",
                )
                LabKeyValueRow(
                    label = "Last Updated",
                    value = LabFormatters.formatTimestamp(virtualState.lastUpdatedMillis),
                    monospace = true,
                )
                if (virtualState.devices.isNotEmpty()) {
                    LabCodeBlock(
                        text = virtualState.devices.joinToString("\n") { vd ->
                            "#${vd.deviceId} ${vd.name} | displays=${vd.displayIds.joinToString()} | customSensors=${vd.hasCustomSensorSupport}"
                        },
                        title = "Virtual Devices",
                    )
                }
            }
        }

        if (logs.isNotEmpty()) {
            item { LabLogConsole(title = "Server Activity Logs", logs = logs) }
        }
    }
}

/**
 * Renders a single [CompanionAssociation] row with its address, profile, transport/consent actions,
 * and disassociate button.
 */
@Composable
fun CompanionAssociationRow(
    association: CompanionAssociation,
    onDisassociate: () -> Unit,
    onAttachTransport: () -> Unit = {},
    onPermissionConsent: () -> Unit = {},
    onObservePresence: () -> Unit = {},
    onStopObservingPresence: () -> Unit = {},
    onDetachTransport: () -> Unit = {},
    onToggleCallSync: (Boolean) -> Unit = {},
    onStartDataTransfer: () -> Unit = {},
    onRemoveBond: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(association.displayName, fontWeight = FontWeight.Medium)
                Text(
                    text = "${association.deviceAddress}${if (association.isSelfManaged) " · Self-managed" else ""}" +
                        (association.deviceProfile?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LabQuickActions("Remove" to onDisassociate, style = LabActionStyle.TONAL)
        }

        LabBooleanRow(
            label = "Permission Transfer Consent",
            enabled = association.isPermissionTransferConsented,
            trueLabel = "Consented",
            falseLabel = "Not Consented",
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val actions = buildList {
                add("Transfer Consent" to onPermissionConsent)
                add("Start Transfer" to onStartDataTransfer)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    add("Attach Transport" to onAttachTransport)
                    add("Detach Transport" to onDetachTransport)
                    add("Call Sync On" to { onToggleCallSync(true) })
                    add("Call Sync Off" to { onToggleCallSync(false) })
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add("Observe Presence" to onObservePresence)
                    add("Stop Presence" to onStopObservingPresence)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    add("Remove Bond" to onRemoveBond)
                }
            }
            LabActionRow(actions.map { (label, cb) -> LabAction(label, cb, style = LabActionStyle.OUTLINED) })
        }
    }
}

/** Returns the runtime Bluetooth and location permissions required for the current Android SDK version. */
private fun getRequiredPermissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    listOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.ACCESS_FINE_LOCATION,
    )
} else {
    listOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
}
