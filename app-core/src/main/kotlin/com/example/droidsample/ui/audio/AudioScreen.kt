package com.example.droidsample.ui.audio

import android.Manifest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.audio.AudioEffectsManager
import com.example.droidsample.audio.AudioExtendedManager
import com.example.droidsample.audio.AudioRoutingManager
import com.example.droidsample.audio.MediaAudioRecorder
import com.example.droidsample.audio.PcmAudioRecorder
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Main audio playground screen that requests audio permissions and hosts tabbed views for
 * MediaRecorder, live PCM streaming, audio effects, and routing diagnostics.
 */
@Composable
fun AudioScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val permissionState = rememberLabPermissionState(
        listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.MODIFY_AUDIO_SETTINGS),
    )

    LaunchedEffect(Unit) {
        if (!permissionState.allGranted) permissionState.launchRequest()
    }

    val mediaRecorder = remember { MediaAudioRecorder(context) }
    val pcmRecorder = remember { PcmAudioRecorder(context) }
    val routingManager = remember { AudioRoutingManager(context) }
    val extendedManager = remember { AudioExtendedManager(context) }
    val effectsManager = remember { AudioEffectsManager() }

    DisposableEffect(Unit) {
        onDispose {
            mediaRecorder.release()
            pcmRecorder.stopRecording()
            routingManager.release()
            extendedManager.release()
            effectsManager.release()
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = remember {
        listOf(
            LabTab("MediaRecorder", Icons.Default.Mic),
            LabTab("PCM Stream", Icons.Default.GraphicEq),
            LabTab("Effects Console", Icons.Default.Equalizer),
            LabTab("Routing & Mics", Icons.Default.Router),
            LabTab("AudioMgr", Icons.Default.Settings),
        )
    }

    DroidLabScaffold(
        title = "Audio Studio",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Microphone Permission Required",
                description = "Audio recording and live PCM analysis require RECORD_AUDIO permission.",
                actionLabel = "Grant Permission",
            )
        },
    ) {
        when (selectedTabIndex) {
            0 -> MediaRecorderView(mediaRecorder, routingManager)
            1 -> PcmRecorderView(pcmRecorder, routingManager)
            2 -> AudioEffectsView(effectsManager, pcmRecorder.audioSessionId)
            3 -> AudioRoutingView(routingManager)
            4 -> AudioExtendedView(extendedManager, routingManager)
        }
    }
}
