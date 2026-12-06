package com.example.droidsample.ui.camera

import android.Manifest
import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.camera.CameraIntentExtrasHelper
import com.example.droidsample.camera.CameraIntentsHelper
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Navigation tabs available in the [CameraScreen] imaging suite.
 *
 * @property label Tab display title.
 * @property icon Icon rendered alongside the tab label.
 */
enum class CameraDashboardTab(val label: String, val icon: ImageVector) {
    /** Jetpack CameraX suite with extensions, concurrent cameras, and ML analysis. */
    CAMERAX("CameraX", Icons.Default.CameraAlt),

    /** Low-level Camera2 Pro viewfinder with manual sensor controls. */
    CAMERA2("Camera2 Pro", Icons.Default.Tune),

    /** Native NDK Camera2 viewfinder bridged via JNI. */
    NDK("NDK Camera", Icons.Default.DeveloperBoard),

    /** Legacy Camera1 API viewfinder with face detection and histogram. */
    CAMERA1("Camera1", Icons.Default.History),

    /** Hardware characteristics, CTS compliance, and pipeline diagnostics. */
    DIAGNOSTICS("Diagnostics", Icons.Default.Analytics),

    /** System camera capture intents and Android Photo Picker demos. */
    INTENTS("System Intents", Icons.Default.PhotoLibrary),
}

/**
 * Top-level camera and imaging suite screen with tabbed engine switching,
 * runtime permission management, and an Advanced Camera Lab action.
 */
@Composable
fun CameraScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableStateOf(CameraDashboardTab.CAMERAX) }
    var showAdvancedLab by remember { mutableStateOf(false) }

    val permissionState = rememberLabPermissionState(listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    val hasCameraPermission = Manifest.permission.CAMERA !in permissionState.missingPermissions
    val tabs = remember { CameraDashboardTab.entries.map { LabTab(it.label, it.icon) } }

    DroidLabScaffold(
        title = "Camera & Imaging Suite",
        subtitle = selectedTab.label,
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTab.ordinal,
        onSelectTab = { selectedTab = CameraDashboardTab.entries[it] },
        actions = {
            IconButton(onClick = { showAdvancedLab = true }) {
                Icon(Icons.Default.Science, contentDescription = "Advanced Camera Lab")
            }
        },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Camera & Audio Permissions",
                description = "Required for live CameraX, Camera2, NDK, and Camera1 streaming.",
            )
        },
    ) {
        if (!hasCameraPermission && selectedTab != CameraDashboardTab.DIAGNOSTICS && selectedTab != CameraDashboardTab.INTENTS) {
            CameraPermissionRationale(onRequestPermissions = { permissionState.launchRequest() })
        } else {
            when (selectedTab) {
                CameraDashboardTab.CAMERAX -> CameraXView()
                CameraDashboardTab.CAMERA2 -> Camera2View()
                CameraDashboardTab.NDK -> CameraNdkView()
                CameraDashboardTab.CAMERA1 -> Camera1View()
                CameraDashboardTab.DIAGNOSTICS -> CameraMetadataInspector()
                CameraDashboardTab.INTENTS -> CameraIntentsView()
            }
        }
    }

    if (showAdvancedLab) CameraAdvancedControlsDialog(onDismiss = { showAdvancedLab = false })
}

/**
 * Rationale view prompting the user to grant camera and microphone permissions.
 */
@Composable
fun CameraPermissionRationale(
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().padding(DroidSpacing.lg), contentAlignment = Alignment.Center) {
        LabEmptyState(
            icon = Icons.Default.CameraAlt,
            title = "Camera Permission Required",
            subtitle = "To access CameraX, Camera2, NDK, and legacy Camera1 streaming, camera and microphone permissions are required.",
            actionLabel = "Grant Permissions",
            onAction = onRequestPermissions,
        )
    }
}

/**
 * UI demonstrating system camera capture intents and the Android Photo Picker.
 */
@Composable
fun CameraIntentsView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedMediaUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var tempCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var quickCapture by remember { mutableStateOf(true) }
    var useFrontCamera by remember { mutableStateOf(false) }

    val enhancedIntentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            lastCapturedUri = tempCaptureUri
            Toast.makeText(context, "Enhanced camera intent completed!", Toast.LENGTH_SHORT).show()
        }
    }
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            lastCapturedUri = tempCaptureUri
            Toast.makeText(context, "System camera photo saved!", Toast.LENGTH_SHORT).show()
        }
    }
    val captureVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        if (ok) {
            lastCapturedUri = tempCaptureUri
            Toast.makeText(context, "System camera video saved!", Toast.LENGTH_SHORT).show()
        }
    }
    val pickSingleMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedMediaUris = listOf(uri)
            Toast.makeText(context, "Selected 1 item from Photo Picker", Toast.LENGTH_SHORT).show()
        }
    }
    val pickMultipleMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        selectedMediaUris = uris
        Toast.makeText(context, "Selected ${uris.size} items from Photo Picker", Toast.LENGTH_SHORT).show()
    }

    fun launchWithUri(isVideo: Boolean, action: (Uri) -> Unit) {
        try {
            val file = if (isVideo) CameraIntentsHelper.createVideoFile(context) else CameraIntentsHelper.createImageFile(context)
            val uri = CameraIntentsHelper.getUriForFile(context, file)
            tempCaptureUri = uri
            action(uri)
        } catch (e: Exception) {
            val label = if (isVideo) "video recorder" else "camera"
            Toast.makeText(context, "Failed to launch $label: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = "System Camera App Intents",
            subtitle = "Delegates capture to the default system camera app via FileProvider content:// URI.",
            icon = Icons.Default.CameraAlt,
            badge = { if (lastCapturedUri != null) LabStatusBadge("Captured", tone = LabTone.SUCCESS) },
        ) {
            LabActionRow(
                listOf(
                    LabAction("Capture Photo", { launchWithUri(false) { takePictureLauncher.launch(it) } }, Icons.Default.CameraAlt),
                    LabAction("Record Video", { launchWithUri(true) { captureVideoLauncher.launch(it) } }, Icons.Default.Videocam),
                    LabAction("Enhanced Photo", {
                        launchWithUri(false) { uri ->
                            enhancedIntentLauncher.launch(
                                CameraIntentExtrasHelper.enhanceCaptureIntent(CameraIntentsHelper.createCaptureImageIntent(uri), quickCapture, useFrontCamera),
                            )
                        }
                    }, style = LabActionStyle.TONAL),
                    LabAction("Enhanced Video", {
                        launchWithUri(true) { uri ->
                            enhancedIntentLauncher.launch(CameraIntentExtrasHelper.createVideoCaptureIntent(uri, quickCapture, useFrontCamera))
                        }
                    }, style = LabActionStyle.TONAL),
                ),
            )

            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(DroidSpacing.sm)) {
                FilterChip(quickCapture, { quickCapture = !quickCapture }, label = { Text("Quick Capture") })
                FilterChip(useFrontCamera, { useFrontCamera = !useFrontCamera }, label = { Text("Front Camera") })
            }

            LabActionRow(
                listOf(
                    LabAction("Photo Intent", {
                        launchWithUri(false) { enhancedIntentLauncher.launch(CameraIntentExtrasHelper.createPhotoCaptureIntent(it, quickCapture, useFrontCamera)) }
                    }, style = LabActionStyle.OUTLINED),
                    LabAction("Video Intent", {
                        launchWithUri(true) { enhancedIntentLauncher.launch(CameraIntentsHelper.createCaptureVideoIntent(it)) }
                    }, style = LabActionStyle.OUTLINED),
                ),
            )

            lastCapturedUri?.let { LabKeyValueRow("Last Output", it.toString(), monospace = true, copyable = true, tone = LabTone.SUCCESS) }
        }

        LabSectionCard(
            title = "Modern Android Photo Picker",
            subtitle = "Android 13+ Photo Picker with Play Services backport. Requires zero runtime storage permissions.",
            icon = Icons.Default.PhotoLibrary,
            badge = { if (selectedMediaUris.isNotEmpty()) LabStatusBadge("${selectedMediaUris.size} picked", tone = LabTone.PRIMARY) },
        ) {
            LabActionRow(
                listOf(
                    LabAction("Pick Image", { pickSingleMediaLauncher.launch(CameraIntentsHelper.buildImagePickRequest()) }),
                    LabAction("Pick Videos (5)", { pickMultipleMediaLauncher.launch(CameraIntentsHelper.buildVideoPickRequest()) }, style = LabActionStyle.TONAL),
                    LabAction("Pick Any", { pickSingleMediaLauncher.launch(CameraIntentsHelper.buildVisualMediaPickRequest()) }, style = LabActionStyle.OUTLINED),
                ),
            )
            if (selectedMediaUris.isNotEmpty()) {
                LabKeyValueList(selectedMediaUris.mapIndexed { i, uri -> "URI #${i + 1}" to uri.toString() }, monospace = true, copyable = true)
            } else {
                Text("No media selected yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
