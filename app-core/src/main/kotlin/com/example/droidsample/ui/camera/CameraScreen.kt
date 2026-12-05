package com.example.droidsample.ui.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.camera.CameraIntentExtrasHelper
import com.example.droidsample.camera.CameraIntentsHelper

/**
 * Navigation tabs available in the [CameraScreen] imaging suite.
 */
enum class CameraDashboardTab(val label: String, val icon: ImageVector) {
    CAMERAX("CameraX", Icons.Default.CameraAlt),
    CAMERA2("Camera2 Pro", Icons.Default.Tune),
    NDK("NDK Camera", Icons.Default.DeveloperBoard),
    CAMERA1("Camera1", Icons.Default.History),
    DIAGNOSTICS("Diagnostics", Icons.Default.Analytics),
    INTENTS("System Intents", Icons.Default.PhotoLibrary)
}

/**
 * Top-level camera and imaging suite screen with tab navigation and runtime permission handling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(CameraDashboardTab.CAMERAX) }
    var showAdvancedLab by remember { mutableStateOf(false) }

    // Permission state
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasCameraPermission = permissions[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasAudioPermission = permissions[Manifest.permission.RECORD_AUDIO] ?: hasAudioPermission
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Camera & Imaging Suite") },
                actions = {
                    IconButton(onClick = { showAdvancedLab = true }) {
                        Icon(Icons.Default.Science, contentDescription = "Advanced Camera Lab")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        },
        bottomBar = {
            NavigationBar {
                CameraDashboardTab.values().forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (!hasCameraPermission && selectedTab != CameraDashboardTab.DIAGNOSTICS) {
                // Permission Request Screen
                CameraPermissionRationale(
                    onRequestPermissions = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO
                            )
                        )
                    }
                )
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
    }

    if (showAdvancedLab) {
        CameraAdvancedControlsDialog(onDismiss = { showAdvancedLab = false })
    }
}

/**
 * Rationale view prompting the user to grant camera and microphone permissions.
 */
@Composable
fun CameraPermissionRationale(
    onRequestPermissions: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.CameraAlt,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Camera Permission Required",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "To access CameraX, Camera2, and legacy Camera1 streaming, camera and microphone permissions are required.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRequestPermissions) {
            Text("Grant Permissions")
        }
    }
}

/**
 * UI demonstrating system camera capture intents and the Android Photo Picker.
 */
@Composable
fun CameraIntentsView() {
    val context = LocalContext.current
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedMediaUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var tempCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var quickCapture by remember { mutableStateOf(true) }
    var useFrontCamera by remember { mutableStateOf(false) }

    val enhancedIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            lastCapturedUri = tempCaptureUri
            Toast.makeText(context, "Enhanced camera intent completed!", Toast.LENGTH_SHORT).show()
        }
    }

    // System Image Capture Launcher
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            lastCapturedUri = tempCaptureUri
            Toast.makeText(context, "System camera photo saved!", Toast.LENGTH_SHORT).show()
        }
    }

    // System Video Capture Launcher
    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success) {
            lastCapturedUri = tempCaptureUri
            Toast.makeText(context, "System camera video saved!", Toast.LENGTH_SHORT).show()
        }
    }

    // Photo Picker Launcher (Single)
    val pickSingleMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedMediaUris = listOf(uri)
            Toast.makeText(context, "Selected 1 item from Photo Picker", Toast.LENGTH_SHORT).show()
        }
    }

    // Photo Picker Launcher (Multiple)
    val pickMultipleMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        selectedMediaUris = uris
        Toast.makeText(context, "Selected ${uris.size} items from Photo Picker", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "System Camera Intents & Photo Picker",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "System Camera App Intents", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Delegates capture to default system camera app via FileProvider content:// URI.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        try {
                            val file = CameraIntentsHelper.createImageFile(context)
                            val uri = CameraIntentsHelper.getUriForFile(context, file)
                            tempCaptureUri = uri
                            takePictureLauncher.launch(uri)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Failed to launch camera: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }) {
                        Text("Capture Photo")
                    }

                    Button(onClick = {
                        try {
                            val file = CameraIntentsHelper.createVideoFile(context)
                            val uri = CameraIntentsHelper.getUriForFile(context, file)
                            tempCaptureUri = uri
                            captureVideoLauncher.launch(uri)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Failed to launch video recorder: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }) {
                        Text("Record Video")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        try {
                            val file = CameraIntentsHelper.createImageFile(context)
                            val uri = CameraIntentsHelper.getUriForFile(context, file)
                            tempCaptureUri = uri
                            val intent = CameraIntentExtrasHelper.enhanceCaptureIntent(
                                CameraIntentsHelper.createCaptureImageIntent(uri),
                                quickCapture = quickCapture,
                                useFrontCamera = useFrontCamera
                            )
                            enhancedIntentLauncher.launch(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Failed to launch camera: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }) {
                        Text("Enhanced Photo")
                    }

                    Button(onClick = {
                        try {
                            val file = CameraIntentsHelper.createVideoFile(context)
                            val uri = CameraIntentsHelper.getUriForFile(context, file)
                            tempCaptureUri = uri
                            val intent = CameraIntentExtrasHelper.createVideoCaptureIntent(
                                destinationUri = uri,
                                quickCapture = quickCapture,
                                useFrontCamera = useFrontCamera
                            )
                            enhancedIntentLauncher.launch(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Failed to launch video recorder: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }) {
                        Text("Enhanced Video")
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilterChip(
                        selected = quickCapture,
                        onClick = { quickCapture = !quickCapture },
                        label = { Text("Quick Capture") }
                    )
                    FilterChip(
                        selected = useFrontCamera,
                        onClick = { useFrontCamera = !useFrontCamera },
                        label = { Text("Front Camera") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        try {
                            val file = CameraIntentsHelper.createImageFile(context)
                            val uri = CameraIntentsHelper.getUriForFile(context, file)
                            tempCaptureUri = uri
                            enhancedIntentLauncher.launch(
                                CameraIntentExtrasHelper.createPhotoCaptureIntent(uri, quickCapture, useFrontCamera)
                            )
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Photo Intent")
                    }
                    OutlinedButton(onClick = {
                        try {
                            val file = CameraIntentsHelper.createVideoFile(context)
                            val uri = CameraIntentsHelper.getUriForFile(context, file)
                            tempCaptureUri = uri
                            enhancedIntentLauncher.launch(CameraIntentsHelper.createCaptureVideoIntent(uri))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Video Intent")
                    }
                }
                lastCapturedUri?.let {
                    Text("Last output: $it", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "Modern Android Photo Picker", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Standard Android 13+ Photo Picker (with backported Google Play Services support). Requires NO runtime storage permissions.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        pickSingleMediaLauncher.launch(CameraIntentsHelper.buildImagePickRequest())
                    }) {
                        Text("Pick Image")
                    }

                    Button(onClick = {
                        pickMultipleMediaLauncher.launch(CameraIntentsHelper.buildVideoPickRequest())
                    }) {
                        Text("Pick Videos (5)")
                    }

                    OutlinedButton(onClick = {
                        pickSingleMediaLauncher.launch(CameraIntentsHelper.buildVisualMediaPickRequest())
                    }) {
                        Text("Pick Any")
                    }
                }
                if (selectedMediaUris.isNotEmpty()) {
                    Text("Picked ${selectedMediaUris.size} URIs:", style = MaterialTheme.typography.labelMedium)
                    selectedMediaUris.forEach { uri ->
                        Text("• $uri", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
