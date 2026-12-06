package com.example.droidsample.ui.blepro

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.droidsample.blepro.BleExtendedAdvertiser
import com.example.droidsample.blepro.BleGattClientEngine
import com.example.droidsample.blepro.BleGattLogEntry
import com.example.droidsample.blepro.BleGattServerEngine
import com.example.droidsample.blepro.BleProfileCodecInspector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/**
 * Tabs hosted within [BleProScreen] for GATT client, GATT server, BLE 5.0 advertiser, and audio profiles.
 */
private enum class BleProTab(val title: String) {
    /** Interactive GATT central client tab. */
    CLIENT("GATT Client"),

    /** Local GATT peripheral server tab. */
    SERVER("GATT Server"),

    /** BLE 5.0 extended and periodic advertiser tab. */
    ADVERTISER("BLE 5.0 Advertiser"),

    /** Bluetooth profile proxies, HID device, and LE Audio codec inspector tab. */
    PROFILES("Profiles & Codecs"),
}

/**
 * Entry point for the BLE Pro feature screen hosting GATT Client, GATT Server,
 * BLE 5.0 Extended & Periodic Advertiser, and Profile/Codec Inspector tabs.
 */
@Composable
fun BleProScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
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
    val permissionState = rememberLabPermissionState(requiredPermissions) { results ->
        val granted = results.values.all { it } || requiredPermissions.all {
            ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            advertiser.refreshCapabilities()
            showMessage("BLE permissions granted")
        } else {
            showMessage("BLE permissions are required for GATT & Advertising operations")
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = BleProTab.entries

    DroidLabScaffold(
        title = "BLE Pro",
        onBack = onBack,
        modifier = modifier.fillMaxSize(),
        subtitle = "GATT Client, Server, BLE 5.0 & LE Audio",
        tabs = tabs.map { LabTab(it.title) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
        actions = {
            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Bluetooth Permissions Required",
                description = requiredPermissions.joinToString(", ") { it.substringAfterLast('.') },
            )
        },
    ) {
        when (tabs[selectedTabIndex.coerceIn(0, tabs.lastIndex)]) {
            BleProTab.CLIENT -> BleGattClientTab(clientEngine, showMessage, Modifier.fillMaxSize())
            BleProTab.SERVER -> BleGattServerTab(serverEngine, showMessage, Modifier.fillMaxSize())
            BleProTab.ADVERTISER -> BleExtendedAdvertiserTab(advertiser, showMessage, Modifier.fillMaxSize())
            BleProTab.PROFILES -> BleAudioProfileTab(profileInspector, showMessage, Modifier.fillMaxSize())
        }
    }
}

/**
 * Displays a terminal-style log card for [BleGattLogEntry] items using [LabLogConsole].
 */
@Composable
internal fun BleLogSection(
    title: String,
    logs: List<BleGattLogEntry>,
    modifier: Modifier = Modifier,
) {
    val lines = remember(logs) {
        logs.asReversed().take(30).map { entry ->
            val hexSuffix = entry.payloadHex?.takeIf { it.isNotBlank() }?.let { " | HEX: $it" }.orEmpty()
            "${LabFormatters.formatTimestamp(entry.timestampMillis)} [${entry.tag}] ${entry.message}$hexSuffix"
        }
    }
    LabLogConsole(title = title, logs = lines, modifier = modifier)
}

/**
 * Parses a UTF-8 or hexadecimal [input] string into a [ByteArray], failing on invalid hex input.
 */
internal fun parsePayloadInput(input: String, isHex: Boolean): Result<ByteArray> {
    if (!isHex) return Result.success(input.toByteArray(Charsets.UTF_8))
    val cleaned = input.replace("\\s+".toRegex(), "").removePrefix("0x").removePrefix("0X")
    if (cleaned.isEmpty()) return Result.success(ByteArray(0))
    if (cleaned.length % 2 != 0) {
        return Result.failure(IllegalArgumentException("Hex payload must have an even number of characters"))
    }
    return try {
        Result.success(ByteArray(cleaned.length / 2) { i -> cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte() })
    } catch (e: NumberFormatException) {
        Result.failure(IllegalArgumentException("Invalid hexadecimal characters in payload", e))
    }
}

/**
 * Returns the runtime Bluetooth permissions required for the current Android SDK version.
 */
private fun requiredBlePermissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
} else {
    listOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN)
}
