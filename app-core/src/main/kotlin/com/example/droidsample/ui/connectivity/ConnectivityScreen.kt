package com.example.droidsample.ui.connectivity

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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

/** Top-level screen for the Device Connectivity Hub, managing runtime permissions and tabbed views for BLE, Classic BT, USB, and GATT Server/CDM. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectivityScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val classicManager = remember { BluetoothClassicManager(context.applicationContext) }
    val scannerManager = remember { BleScannerManager(context.applicationContext) }
    val gattManager = remember { BleGattClientManager(context.applicationContext) }
    val serverManager = remember { BleGattServerManager(context.applicationContext) }
    val usbManager = remember { UsbHostManager(context.applicationContext) }
    val companionHelper = remember { CompanionDeviceHelper(context.applicationContext) }
    val virtualDeviceInspector = remember { VirtualDeviceInspector(context.applicationContext) }

    DisposableEffect(Unit) {
        onDispose {
            classicManager.unregisterReceiver()
            scannerManager.stopScan()
            gattManager.close()
            serverManager.stopServer()
            usbManager.unregisterReceiver()
        }
    }

    // Permission state
    var hasPermissions by remember { mutableStateOf(checkAllPermissions(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermissions = checkAllPermissions(context)
        if (hasPermissions) {
            classicManager.refreshPairedDevices()
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }

    val tabs = listOf(
        "BLE Scanner" to Icons.AutoMirrored.Filled.BluetoothSearching,
        "GATT Explorer" to Icons.Default.Devices,
        "Classic BT" to Icons.Default.Bluetooth,
        "USB Host" to Icons.Default.Usb,
        "GATT Server / CDM" to Icons.Default.Watch
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Device Connectivity Hub", fontWeight = FontWeight.Bold) }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Permission Banner if missing
            if (!hasPermissions) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Bluetooth & Location permissions required for scanning and GATT.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Button(
                            onClick = { permissionLauncher.launch(getRequiredPermissions()) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Grant")
                        }
                    }
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                tabs.forEachIndexed { index, (title, icon) ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(title) },
                        icon = { Icon(imageVector = icon, contentDescription = title) }
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTabIndex) {
                    0 -> BleScannerView(
                        scannerManager = scannerManager,
                        onConnectDevice = { bleDevice ->
                            gattManager.connect(bleDevice.device)
                            selectedTabIndex = 1
                        }
                    )
                    1 -> GattExplorerView(gattManager = gattManager)
                    2 -> BluetoothClassicView(classicManager = classicManager)
                    3 -> UsbDevicesView(usbManager = usbManager)
                    4 -> GattServerAndCompanionTab(
                        serverManager = serverManager,
                        companionHelper = companionHelper,
                        virtualDeviceInspector = virtualDeviceInspector
                    )
                }
            }
        }
    }
}

/** Tab content for hosting a BLE GATT server/advertiser, sending notifications, and managing Companion Device Manager associations. */
@SuppressLint("MissingPermission")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GattServerAndCompanionTab(
    serverManager: BleGattServerManager,
    companionHelper: CompanionDeviceHelper,
    virtualDeviceInspector: VirtualDeviceInspector,
    modifier: Modifier = Modifier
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
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        companionHelper.decodeAssociationActivityResult(result.resultCode, result.data)
        companionHelper.refreshAssociations()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section 1: GATT Server Hosting & Advertising
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "BLE Peripheral (GATT Server & Advertiser)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Hosts custom Service (0xFFE0) with Echo Read/Write (0xFFE1) & Telemetry (0xFFE2).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isServerRunning) {
                                    serverManager.stopServer()
                                    registeredServices = emptyList()
                                } else {
                                    serverManager.startServer()
                                    registeredServices = serverManager.getRegisteredServices()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isServerRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(imageVector = if (isServerRunning) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isServerRunning) "Stop Server" else "Start Server")
                        }

                        OutlinedButton(
                            onClick = {
                                if (isAdvertising) {
                                    serverManager.stopAdvertising()
                                } else {
                                    serverManager.startAdvertising()
                                }
                            },
                            enabled = isServerRunning && isAdvSupported
                        ) {
                            Text(if (isAdvertising) "Stop Adv" else "Start Adv")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Server: ${if (isServerRunning) "RUNNING" else "STOPPED"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Adv: ${if (!isAdvSupported) "UNSUPPORTED" else if (isAdvertising) "ACTIVE" else "OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Clients: $connectedClients",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isServerRunning) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = notifyMessage,
                            onValueChange = { notifyMessage = it },
                            label = { Text("Notify / Telemetry Payload") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    serverManager.clearServices()
                                    registeredServices = serverManager.getRegisteredServices()
                                }
                            ) {
                                Text("Clear Services", fontSize = 11.sp)
                            }
                            FilledTonalButton(
                                onClick = { serverManager.sendNotification(notifyMessage) },
                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                            ) {
                                Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Send Notification")
                            }
                        }

                        if (registeredServices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Registered Services (${registeredServices.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            registeredServices.forEach { svc ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = svc.uuid.toString().take(13) + "...",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            serverManager.removeService(svc.uuid)
                                            registeredServices = serverManager.getRegisteredServices()
                                        }
                                    ) {
                                        Text("Remove", fontSize = 10.sp)
                                    }
                                }
                            }
                        }

                        if (connectedGattDevices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Connected Clients (${connectedGattDevices.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            connectedGattDevices.forEach { dev ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        text = "${dev.name ?: "Client"} (${dev.address})",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        OutlinedButton(onClick = { serverManager.readPhy(dev) }) {
                                            Text("Read PHY", fontSize = 10.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                serverManager.setPreferredPhy(
                                                    device = dev,
                                                    txPhy = BluetoothDevice.PHY_LE_2M_MASK,
                                                    rxPhy = BluetoothDevice.PHY_LE_2M_MASK
                                                )
                                            }
                                        ) {
                                            Text("Set 2M PHY", fontSize = 10.sp)
                                        }
                                        OutlinedButton(onClick = { serverManager.cancelConnection(dev) }) {
                                            Text("Cancel Conn", fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Companion Device Manager (CDM)
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Companion Device Manager (${if (isCdmSupported) "Supported" else "Unsupported"})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Associated wearables and fitness trackers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { companionHelper.refreshAssociations() }) {
                            Icon(imageVector = Icons.Default.Devices, contentDescription = null)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = namePattern,
                        onValueChange = { namePattern = it },
                        label = { Text("Optional Name Pattern Filter") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "AssociationRequest Profile",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CompanionDeviceProfile.entries.forEach { profile ->
                            FilterChip(
                                selected = selectedProfile == profile,
                                onClick = { selectedProfile = profile },
                                label = { Text(profile.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                companionHelper.requestClassicBluetoothAssociation(
                                    activityLauncher = companionLauncher,
                                    namePattern = namePattern.ifBlank { null },
                                    profile = selectedProfile
                                )
                            },
                            enabled = isCdmSupported,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Associate Classic", fontSize = 11.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                companionHelper.requestBleAssociation(
                                    activityLauncher = companionLauncher,
                                    namePattern = namePattern.ifBlank { null },
                                    profile = selectedProfile
                                )
                            },
                            enabled = isCdmSupported,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Associate BLE", fontSize = 11.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                companionHelper.requestWifiAssociation(
                                    activityLauncher = companionLauncher,
                                    namePattern = namePattern.ifBlank { null },
                                    profile = selectedProfile
                                )
                            },
                            enabled = isCdmSupported,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Associate Wi-Fi", fontSize = 11.sp)
                        }
                    }

                    companionStatus?.let { status ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = status,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                companionHelper.inspectBleDeviceFilter(
                                    namePattern = namePattern.ifBlank { null },
                                    rawDataFilter = byteArrayOf(0x02, 0x01),
                                    rawDataFilterMask = byteArrayOf(0xFF.toByte(), 0x01),
                                )
                            },
                            enabled = isCdmSupported
                        ) {
                            Text("Inspect BLE Filter", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                companionHelper.inspectWifiDeviceFilter(
                                    namePattern = namePattern.ifBlank { null }
                                )
                            },
                            enabled = isCdmSupported
                        ) {
                            Text("Inspect Wi-Fi Filter", fontSize = 11.sp)
                        }
                        if (presenceEvents.isNotEmpty()) {
                            OutlinedButton(onClick = { companionHelper.clearPresenceEvents() }) {
                                Text("Clear Events", fontSize = 11.sp)
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        val listenerComp = remember(context) {
                            ComponentName(
                                context.packageName,
                                "com.example.droidsample.connectivity.AppCompanionDeviceService"
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val has = companionHelper.hasNotificationAccess(listenerComp)
                                companionHelper.requestNotificationAccess(listenerComp)
                                if (has) {
                                    companionHelper.refreshAssociations()
                                }
                            },
                            enabled = isCdmSupported
                        ) {
                            Text("Notif Access", fontSize = 11.sp)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            OutlinedButton(
                                onClick = {
                                    companionHelper.buildCancellationIntentSender()?.let { sender ->
                                        companionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                                    }
                                },
                                enabled = isCdmSupported
                            ) {
                                Text("Cancel Assoc (34+)", fontSize = 11.sp)
                            }
                        }
                    }

                    bleFilterSummary?.let { summary ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "BLE Filter: $summary",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    latestPresenceSummary?.let { latest ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Service Presence: $latest (${presenceEvents.size} total)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (presenceEvents.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        presenceEvents.take(5).forEach { ev ->
                            Text(
                                text = "• ${ev.eventLabel} | assoc=${ev.associationId} | ${ev.deviceName ?: ev.macAddress ?: ev.serviceUuid ?: "N/A"}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (associations.isEmpty()) {
                        Text(
                            text = "No associated companion devices found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else {
                        associations.forEach { assoc ->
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
                                onRemoveBond = {
                                    companionHelper.removeBond(assoc.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Section 2b: VirtualDeviceManager Inspector (API 34+)
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VirtualDeviceManager (API 34+)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = virtualState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { virtualDeviceInspector.refreshVirtualDevices() }) {
                                Text("Refresh", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val firstId = virtualState.devices.firstOrNull()?.deviceId ?: 0
                                    virtualDeviceInspector.inspectVirtualDeviceById(firstId)
                                }
                            ) {
                                Text("By ID", fontSize = 11.sp)
                            }
                        }
                    }
                    DisposableEffect(virtualDeviceInspector) {
                        virtualDeviceInspector.startListening()
                        onDispose { virtualDeviceInspector.stopListening() }
                    }
                    if (virtualState.devices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        virtualState.devices.forEach { vd ->
                            Text(
                                text = "#${vd.deviceId} ${vd.name} | displays=${vd.displayIds.joinToString()} | customSensors=${vd.hasCustomSensorSupport}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Server Logs
        if (logs.isNotEmpty()) {
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Server Activity Logs",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        logs.take(15).forEach { log ->
                            Text(
                                text = log,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Renders a single [CompanionAssociation] row with its address, profile, transport/consent actions, and disassociate button. */
@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = association.displayName, fontWeight = FontWeight.Medium)
                Text(
                    text = "${association.deviceAddress}${if (association.isSelfManaged) " · Self-managed" else ""}" +
                        (association.deviceProfile?.let { " · $it" } ?: ""),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = onDisassociate) {
                Text("Remove")
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                OutlinedButton(onClick = onPermissionConsent) {
                    Text("Transfer Consent", fontSize = 10.sp)
                }
                OutlinedButton(onClick = onStartDataTransfer) {
                    Text("Start Transfer", fontSize = 10.sp)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    OutlinedButton(onClick = onAttachTransport) {
                        Text("Attach Transport", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onDetachTransport) {
                        Text("Detach Transport", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onToggleCallSync(true) }) {
                        Text("Call Sync On", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onToggleCallSync(false) }) {
                        Text("Call Sync Off", fontSize = 10.sp)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    OutlinedButton(onClick = onObservePresence) {
                        Text("Observe Presence", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onStopObservingPresence) {
                        Text("Stop Presence", fontSize = 10.sp)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    OutlinedButton(onClick = onRemoveBond) {
                        Text("Remove Bond", fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

/** Returns the runtime Bluetooth and location permissions required for the current Android SDK version. */
private fun getRequiredPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}

/** Checks whether all permissions returned by [getRequiredPermissions] are granted for [context]. */
private fun checkAllPermissions(context: Context): Boolean {
    val perms = getRequiredPermissions()
    return perms.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}
