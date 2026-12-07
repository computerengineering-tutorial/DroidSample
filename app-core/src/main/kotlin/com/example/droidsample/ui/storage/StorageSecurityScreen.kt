package com.example.droidsample.ui.storage

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Navigation tabs available inside [StorageSecurityScreen].
 */
private enum class StorageSecurityTab(val title: String, val icon: ImageVector) {
    /** App storage, SAF, and FileProvider explorer. */
    STORAGE("Storage", Icons.Default.Folder),

    /** Shared MediaStore browser. */
    MEDIA_STORE("MediaStore", Icons.Default.PhotoLibrary),

    /** Device hardware, RAM, display, and build diagnostics. */
    DEVICE_INFO("Device Info", Icons.Default.PhoneAndroid),

    /** Biometrics, runtime permissions, special access, and roles. */
    PERMISSIONS("Permissions", Icons.Default.Security),

    /** Automated master API diagnostic test suite. */
    TEST_RUNNER("Test Runner", Icons.Default.CheckCircle),
}

/**
 * Displays the top-level Storage, Security & Diagnostics screen with a scrollable tab bar
 * switching between storage, MediaStore, device info, permissions, and API test runner views.
 */
@Composable
fun StorageSecurityScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = StorageSecurityTab.entries

    DroidLabScaffold(
        title = "Storage, Security & Diagnostics",
        onBack = onNavigateBack ?: onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(title = it.title, icon = it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (tabs[selectedTabIndex]) {
            StorageSecurityTab.STORAGE -> StorageExplorerView()
            StorageSecurityTab.MEDIA_STORE -> MediaStoreBrowserView()
            StorageSecurityTab.DEVICE_INFO -> DeviceInfoView()
            StorageSecurityTab.PERMISSIONS -> PermissionsRoleView()
            StorageSecurityTab.TEST_RUNNER -> ApiTestRunnerView()
        }
    }
}
