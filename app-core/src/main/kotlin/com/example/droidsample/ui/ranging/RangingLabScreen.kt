package com.example.droidsample.ui.ranging

import android.Manifest
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.ranging.RangingLabManager
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/**
 * Tabs hosted within [RangingLabScreen].
 *
 * @property title Tab label shown in the scaffold tab strip.
 * @property icon Leading icon for the tab.
 */
private enum class RangingTab(val title: String, val icon: ImageVector) {
    /** Per-technology ranging capability matrix (`UWB`, `BLE_CS`, `BLE_RSSI`, `WIFI_NAN_RTT`). */
    CAPABILITIES("Capabilities", Icons.Default.Sensors),

    /** Interactive session builder, lifecycle controls, and live telemetry. */
    SESSION_LAB("Session Lab", Icons.Default.Radar),
}

/**
 * Interactive screen showcasing Android 16 (API 36) `android.ranging` unified ranging
 * across `UWB`, `BLE_CS`, `BLE_RSSI`, and `WIFI_NAN_RTT`.
 */
@Composable
fun RangingLabScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = remember(context) { RangingLabManager(context) }

    DisposableEffect(manager) { onDispose { manager.dispose() } }

    val permissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= 36) add("android.permission.RANGING")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.UWB_RANGING)
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
    }
    val permissionState = rememberLabPermissionState(permissions) { manager.refreshCapabilities() }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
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

    DroidLabScaffold(
        title = "Unified Ranging (API 36)",
        subtitle = "UWB • BLE CS • BLE RSSI • Wi-Fi NAN RTT",
        onBack = onBack,
        modifier = modifier,
        tabs = RangingTab.entries.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Ranging Permissions",
                description = "Grant UWB, Bluetooth, Wi-Fi NAN, and API 36 RANGING permissions to query capabilities and run sessions.",
                optional = true,
            )
        },
    ) {
        when (RangingTab.entries[selectedTabIndex]) {
            RangingTab.CAPABILITIES -> RangingCapabilitiesTab(manager = manager, onShowMessage = showMessage)
            RangingTab.SESSION_LAB -> RangingSessionTab(manager = manager, onShowMessage = showMessage)
        }
    }
}
