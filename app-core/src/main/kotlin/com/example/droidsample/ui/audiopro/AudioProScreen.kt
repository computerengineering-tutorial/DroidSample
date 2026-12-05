package com.example.droidsample.ui.audiopro

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.audiopro.AudioTrackExtendedLab
import com.example.droidsample.audiopro.DynamicsProcessingEngine
import com.example.droidsample.audiopro.MidiDeviceLab
import com.example.droidsample.audiopro.PcmSynthGenerator
import com.example.droidsample.audiopro.SpatialAudioController
import kotlinx.coroutines.launch

/** Tabs available in [AudioProScreen], each with a display [title]. */
private enum class AudioProTab(val title: String) {
    PCM_SYNTH("PCM Synth"),
    DYNAMICS_DSP("Dynamics DSP"),
    SPATIALIZER("Spatializer"),
    MIDI_LAB("MIDI Lab"),
    TRACK_LAB("AudioTrack Lab"),
}

/** Top-level Audio Pro screen hosting PCM synthesis, dynamics DSP, spatializer, and MIDI lab tabs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val showFeedback: (String) -> Unit = { message ->
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    val synth = remember { PcmSynthGenerator() }
    val synthState by synth.state.collectAsStateWithLifecycle()

    val midiLab = remember(context) { MidiDeviceLab(context) }
    val midiState by midiLab.state.collectAsStateWithLifecycle()
    val midiPacketLogs by midiLab.packetLogs.collectAsStateWithLifecycle()
    var isMidiDiscovering by remember { mutableStateOf(false) }

    val trackLab = remember(context) { AudioTrackExtendedLab(context) }
    val trackLabState by trackLab.state.collectAsStateWithLifecycle()

    DisposableEffect(synth, midiLab, trackLab) {
        onDispose {
            synth.release()
            midiLab.release()
            trackLab.release()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Audio Pro Lab") },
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
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
            ) {
                AudioProTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                    )
                }
            }

            when (AudioProTab.entries[selectedTabIndex]) {
                AudioProTab.PCM_SYNTH -> PcmSynthTab(
                    synth = synth,
                    synthState = synthState,
                    onActionFeedback = showFeedback,
                )

                AudioProTab.DYNAMICS_DSP -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        DynamicsProcessingTabHost(
                            synthSessionId = synthState.audioSessionId,
                            onPrepareSynthSession = { synth.prepare().getOrNull() },
                            onActionFeedback = showFeedback,
                        )
                    } else {
                        DynamicsUnsupportedTab()
                    }
                }

                AudioProTab.SPATIALIZER -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                        SpatializerTabHost(context = context)
                    } else {
                        SpatializerUnsupportedTab()
                    }
                }

                AudioProTab.MIDI_LAB -> MidiDeviceLabTab(
                    lab = midiLab,
                    midiState = midiState,
                    packetLogs = midiPacketLogs,
                    isDiscovering = isMidiDiscovering,
                    onToggleDiscovery = { enable ->
                        if (enable) {
                            midiLab.startDiscovery()
                        } else {
                            midiLab.stopDiscovery()
                        }
                        isMidiDiscovering = enable
                    },
                    onActionFeedback = showFeedback,
                )

                AudioProTab.TRACK_LAB -> AudioTrackExtendedTab(
                    lab = trackLab,
                    state = trackLabState,
                    onActionFeedback = showFeedback,
                )
            }
        }
    }
}

/** Stateful host that manages a [DynamicsProcessingEngine] lifecycle for [DynamicsProcessingTab]. */
@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun DynamicsProcessingTabHost(
    synthSessionId: Int,
    onPrepareSynthSession: () -> Int?,
    onActionFeedback: (String) -> Unit,
) {
    val engine = remember { DynamicsProcessingEngine() }
    val engineState by engine.state.collectAsStateWithLifecycle()
    val stageConfig by engine.config.collectAsStateWithLifecycle()

    DisposableEffect(engine) {
        onDispose {
            engine.release()
        }
    }

    DynamicsProcessingTab(
        engine = engine,
        engineState = engineState,
        stageConfig = stageConfig,
        synthSessionId = synthSessionId,
        onPrepareSynthSession = onPrepareSynthSession,
        onActionFeedback = onActionFeedback,
    )
}

/** Stateful host that manages a [SpatialAudioController] lifecycle for [SpatializerTab]. */
@RequiresApi(Build.VERSION_CODES.S_V2)
@Composable
private fun SpatializerTabHost(
    context: Context,
) {
    val controller = remember(context) { SpatialAudioController(context) }
    val spatializerState by controller.state.collectAsStateWithLifecycle()
    var isListening by remember { mutableStateOf(false) }

    DisposableEffect(controller) {
        onDispose {
            controller.stopListening()
        }
    }

    SpatializerTab(
        controller = controller,
        spatializerState = spatializerState,
        isListening = isListening,
        onToggleListening = { enable ->
            if (enable) {
                controller.startListening()
            } else {
                controller.stopListening()
            }
            isListening = enable
        },
    )
}
