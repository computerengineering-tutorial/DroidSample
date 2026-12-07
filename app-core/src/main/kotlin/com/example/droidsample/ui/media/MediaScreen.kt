package com.example.droidsample.ui.media

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Top-level media studio screen with tabs for Camera Studio, Screen Recorder, Codec Explorer,
 * Media Inspector, and Effects & Quality.
 */
@Composable
fun MediaScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = remember {
        listOf(
            LabTab("Camera Studio", Icons.Default.Videocam),
            LabTab("Screen Recorder", Icons.AutoMirrored.Filled.ScreenShare),
            LabTab("Codec Explorer", Icons.Default.Code),
            LabTab("Media Inspector", Icons.Default.Info),
            LabTab("Effects & Quality", Icons.Default.AutoFixHigh),
        )
    }

    DroidLabScaffold(
        title = "Media & Video Studio",
        subtitle = "CameraX • Camera2 • Projection • Codecs",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (selectedTabIndex) {
            0 -> VideoCaptureView()
            1 -> ScreenCaptureView()
            2 -> CodecCapabilityBrowserView()
            3 -> MediaInspectorView()
            4 -> MediaEffectsQualityTab()
        }
    }
}
