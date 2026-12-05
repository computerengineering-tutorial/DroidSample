package com.example.droidsample.ui.blepro

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.blepro.BleExtendedAdvertiser
import com.example.droidsample.blepro.BleGattClientEngine
import com.example.droidsample.blepro.BleGattLogEntry
import com.example.droidsample.blepro.BleGattServerEngine
import com.example.droidsample.blepro.BleProfileCodecInspector
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tabs hosted within [BleProScreen] for GATT client, GATT server, and BLE 5.0 advertiser demos.
 */
private enum class BleProTab(val title: String) {
    CLIENT("GATT Client"),
    SERVER("GATT Server"),
    ADVERTISER("BLE 5.0 Advertiser"),
    PROFILES("Profiles & Codecs"),
}

/**
 * Entry point for the BLE Pro feature screen, hosting interactive tabs for:
 * - BLE GATT Client
 * - BLE GATT Server
 * - BLE 5.0 Extended & Periodic Advertiser
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }

    val clientEngine = remember(appContext) { BleGattClientEngine(appContext) }
    val serverEngine = remember(appContext) { BleGattServerEngine(appContext) }
    val advertiser = remember(appContext) { BleExtendedAdvertiser(appContext) }
    val profileInspector = remember(appContext) { BleProfileCodecInspector(appContext) }

    DisposableEffect(clientEngine, serverEngine, advertiser, profileInspector) {
        onDispose {
            clientEngine.close()
            serverEngine.stopServer()
            advertiser.stopAdvertising()
            profileInspector.releaseProxies()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    val requiredPermissions = remember { requiredBlePermissions() }
    var hasAllPermissions by remember {
        mutableStateOf(checkPermissionsGranted(appContext, requiredPermissions))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasAllPermissions = results.values.all { it } ||
            checkPermissionsGranted(appContext, requiredPermissions)
        if (hasAllPermissions) {
            advertiser.refreshCapabilities()
            showMessage("BLE permissions granted")
        } else {
            showMessage("BLE permissions are required for GATT & Advertising operations")
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = BleProTab.entries

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text("BLE Pro")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!hasAllPermissions && requiredPermissions.isNotEmpty()) {
                BlePermissionBanner(
                    permissions = requiredPermissions,
                    onRequestPermissions = {
                        permissionLauncher.launch(requiredPermissions.toTypedArray())
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex),
                edgePadding = 16.dp,
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                    )
                }
            }

            when (tabs[selectedTabIndex.coerceIn(0, tabs.lastIndex)]) {
                BleProTab.CLIENT -> BleGattClientTab(
                    engine = clientEngine,
                    onFeedback = showMessage,
                    modifier = Modifier.fillMaxSize(),
                )

                BleProTab.SERVER -> BleGattServerTab(
                    engine = serverEngine,
                    onFeedback = showMessage,
                    modifier = Modifier.fillMaxSize(),
                )

                BleProTab.ADVERTISER -> BleExtendedAdvertiserTab(
                    advertiser = advertiser,
                    onFeedback = showMessage,
                    modifier = Modifier.fillMaxSize(),
                )

                BleProTab.PROFILES -> BleAudioProfileTab(
                    inspector = profileInspector,
                    onFeedback = showMessage,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Error-styled banner prompting the user to grant required Bluetooth permissions.
 */
@Composable
private fun BlePermissionBanner(
    permissions: List<String>,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bluetooth Permissions Required",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = permissions.joinToString(", ") { it.substringAfterLast('.') },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(onClick = onRequestPermissions) {
                Text("Grant")
            }
        }
    }
}

/**
 * Card displaying a titled list of [BleGattLogEntry] items.
 */
@Composable
internal fun BleLogSection(
    title: String,
    logs: List<BleGattLogEntry>,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${logs.size} entries",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (logs.isEmpty()) {
                Text(
                    text = "No events recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                logs.asReversed().take(30).forEach { entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "[${entry.tag}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontFamily = FontFamily.Monospace,
                                )
                                Text(
                                    text = formatBleTimestamp(entry.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (!entry.payloadHex.isNullOrBlank()) {
                                Text(
                                    text = "HEX: ${entry.payloadHex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Parses a UTF-8 or hexadecimal [input] string into a [ByteArray], failing on invalid hex input.
 */
internal fun parsePayloadInput(input: String, isHex: Boolean): Result<ByteArray> {
    if (!isHex) {
        return Result.success(input.toByteArray(Charsets.UTF_8))
    }
    val cleaned = input.replace("\\s+".toRegex(), "").removePrefix("0x").removePrefix("0X")
    if (cleaned.isEmpty()) {
        return Result.success(ByteArray(0))
    }
    if (cleaned.length % 2 != 0) {
        return Result.failure(IllegalArgumentException("Hex payload must have an even number of characters"))
    }
    return try {
        val bytes = ByteArray(cleaned.length / 2) { index ->
            cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        Result.success(bytes)
    } catch (e: NumberFormatException) {
        Result.failure(IllegalArgumentException("Invalid hexadecimal characters in payload", e))
    }
}

/**
 * Formats [timestampMillis] as `HH:mm:ss.SSS` using [Locale.US].
 */
internal fun formatBleTimestamp(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    return formatter.format(Date(timestampMillis))
}

/**
 * Returns the runtime Bluetooth permissions required for the current Android SDK version.
 */
private fun requiredBlePermissions(): List<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
    } else {
        listOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN,
        )
    }
}

/**
 * Returns whether all [permissions] are currently granted for [context].
 */
private fun checkPermissionsGranted(context: android.content.Context, permissions: List<String>): Boolean {
    return permissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
}
