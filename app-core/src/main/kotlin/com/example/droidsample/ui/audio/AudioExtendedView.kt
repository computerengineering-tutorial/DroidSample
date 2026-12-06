package com.example.droidsample.ui.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audio.AudioExtendedManager
import com.example.droidsample.audio.AudioRoutingManager

/**
 * Interactive Compose console exposing all extended [AudioManager] APIs:
 * volume/stream/group controls, ringer/vibration/sound effects, legacy routing,
 * HAL parameters/properties, direct/offload/surround capabilities, preferred mixer
 * attributes (API 34+), and playback/recording/media-button callbacks.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioExtendedView(
    extendedManager: AudioExtendedManager,
    routingManager: AudioRoutingManager,
    modifier: Modifier = Modifier
) {
    val state by extendedManager.state.collectAsState()
    val routingState by routingManager.routingState.collectAsState()

    var volumeGroupId by remember { mutableIntStateOf(-1) }
    var isGroupMuted by remember { mutableStateOf(false) }
    var vibrateSettingResult by remember { mutableStateOf("Not queried") }
    var routingBitmaskResult by remember { mutableStateOf("Not queried") }
    var propertiesSummary by remember { mutableStateOf("Not queried") }
    var paramsResult by remember { mutableStateOf("Not queried") }
    var hwSyncResult by remember { mutableStateOf("Not queried") }
    var directSupportResult by remember { mutableStateOf("Not queried") }
    var offloadSupportResult by remember { mutableStateOf("Not queried") }
    var preferredMixerSummary by remember { mutableStateOf("Not queried") }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Extended AudioManager Console",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Last Action: ${state.lastActionStatus}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = { extendedManager.refreshStatus() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Platform Flags & Capabilities")
                }
            }
        }

        // Volume, Streams & Volume Groups
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Volume, Streams & Volume Groups",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Volume Fixed: ${state.isVolumeFixed} | Music Muted: ${state.isStreamMute}",
                    style = MaterialTheme.typography.bodySmall
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = {
                        extendedManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER)
                    }) { Text("Stream -") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE)
                    }) { Text("Stream +") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustSuggestedStreamVolume(AudioManager.ADJUST_LOWER)
                    }) { Text("Suggested -") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustSuggestedStreamVolume(AudioManager.ADJUST_RAISE)
                    }) { Text("Suggested +") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustVolume(AudioManager.ADJUST_LOWER)
                    }) { Text("Active Vol -") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustVolume(AudioManager.ADJUST_RAISE)
                    }) { Text("Active Vol +") }
                    OutlinedButton(onClick = {
                        extendedManager.setStreamVolume(AudioManager.STREAM_MUSIC, 5)
                    }) { Text("Set Vol 5") }
                    OutlinedButton(onClick = {
                        extendedManager.setStreamMute(AudioManager.STREAM_MUSIC, !state.isStreamMute)
                    }) { Text(if (state.isStreamMute) "Unmute Music" else "Mute Music") }
                    OutlinedButton(onClick = {
                        extendedManager.setStreamSolo(AudioManager.STREAM_MUSIC, true)
                    }) { Text("Solo On") }
                    OutlinedButton(onClick = {
                        extendedManager.setStreamSolo(AudioManager.STREAM_MUSIC, false)
                    }) { Text("Solo Off") }
                }

                Text(
                    text = "Volume Group (API 34+): id=$volumeGroupId | muted=$isGroupMuted",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(onClick = {
                        volumeGroupId = extendedManager.getVolumeGroupIdForAttributes()
                        isGroupMuted = extendedManager.isVolumeGroupMuted(volumeGroupId)
                    }) { Text("Query Group ID & Mute") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustVolumeGroupVolume(volumeGroupId, AudioManager.ADJUST_LOWER)
                    }) { Text("Group -") }
                    OutlinedButton(onClick = {
                        extendedManager.adjustVolumeGroupVolume(volumeGroupId, AudioManager.ADJUST_RAISE)
                    }) { Text("Group +") }
                }
            }
        }

        // Ringer, Vibration & Sound Effects
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Ringer, Vibration & Sound Effects",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ramping Ringer (API 33+): ${state.isRampingRingerEnabled}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Vibrate Query: $vibrateSettingResult",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = {
                        @Suppress("DEPRECATION")
                        val setting = extendedManager.getVibrateSetting(AudioManager.VIBRATE_TYPE_RINGER)
                        @Suppress("DEPRECATION")
                        val should = extendedManager.shouldVibrate(AudioManager.VIBRATE_TYPE_RINGER)
                        vibrateSettingResult = "setting=$setting, shouldVibrate=$should"
                    }) { Text("Query Vibrate") }
                    OutlinedButton(onClick = {
                        @Suppress("DEPRECATION")
                        extendedManager.setVibrateSetting(
                            AudioManager.VIBRATE_TYPE_RINGER,
                            AudioManager.VIBRATE_SETTING_ON
                        )
                    }) { Text("Vibrate On") }
                    OutlinedButton(onClick = {
                        @Suppress("DEPRECATION")
                        extendedManager.setVibrateSetting(
                            AudioManager.VIBRATE_TYPE_RINGER,
                            AudioManager.VIBRATE_SETTING_OFF
                        )
                    }) { Text("Vibrate Off") }
                    OutlinedButton(onClick = { extendedManager.loadSoundEffects() }) {
                        Text("Load FX")
                    }
                    OutlinedButton(onClick = { extendedManager.unloadSoundEffects() }) {
                        Text("Unload FX")
                    }
                    Button(onClick = {
                        extendedManager.playSoundEffect(AudioManager.FX_KEY_CLICK)
                    }) { Text("Play Click FX") }
                    Button(onClick = {
                        extendedManager.playSoundEffect(AudioManager.FX_FOCUS_NAVIGATION_DOWN, 0.5f)
                    }) { Text("Play Nav FX (0.5)") }
                }
            }
        }

        // Legacy Routing, Bluetooth, Headset & Properties
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Legacy Routing, Hardware & Properties",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "A2DP On: ${state.isBluetoothA2dpOn} | SCO Off-Call: ${state.isBluetoothScoAvailableOffCall}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Wired Headset On: ${state.isWiredHeadsetOn} | Call Screening: ${state.isCallScreeningModeSupported}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Routing: $routingBitmaskResult | HW Sync: $hwSyncResult",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Properties: $propertiesSummary",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "HAL Params: $paramsResult",
                    style = MaterialTheme.typography.bodySmall
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Legacy Bluetooth A2DP On")
                    Switch(
                        checked = state.isBluetoothA2dpOn,
                        onCheckedChange = { extendedManager.setBluetoothA2dpOn(it) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Legacy Wired Headset On")
                    Switch(
                        checked = state.isWiredHeadsetOn,
                        onCheckedChange = { extendedManager.setWiredHeadsetOn(it) }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = {
                        routingBitmaskResult = "0x${extendedManager.getRouting(AudioManager.MODE_NORMAL).toString(16)}"
                    }) { Text("Get Routing") }
                    OutlinedButton(onClick = {
                        @Suppress("DEPRECATION")
                        extendedManager.setRouting(
                            AudioManager.MODE_NORMAL,
                            AudioManager.ROUTE_SPEAKER,
                            AudioManager.ROUTE_ALL
                        )
                    }) { Text("Set Routing (Spk)") }
                    OutlinedButton(onClick = {
                        val rate = extendedManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
                        val fpb = extendedManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
                        propertiesSummary = "rate=${rate ?: "?"}, frames/buf=${fpb ?: "?"}"
                    }) { Text("Query Properties") }
                    OutlinedButton(onClick = {
                        paramsResult = extendedManager.getParameters("routing").ifBlank { "<empty>" }
                    }) { Text("Get HAL Params") }
                    OutlinedButton(onClick = {
                        extendedManager.setParameters("droidsample_probe=1")
                    }) { Text("Set HAL Param") }
                    OutlinedButton(onClick = {
                        val sessionId = routingManager.generateAudioSessionId()
                        hwSyncResult = "session=$sessionId -> sync=${extendedManager.getAudioHwSyncForSession(sessionId)}"
                    }) { Text("Query HW Sync") }
                }
            }
        }

        // Direct Playback, Offload, Surround & Supported Device Types
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Direct, Offload, Surround & Device Types",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Encoded Surround Mode: ${state.encodedSurroundMode} | AC3 Enabled: ${state.isAc3SurroundEnabled}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Direct Support: $directSupportResult",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Offload Support: $offloadSupportResult",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Supported Types (API 35+): in=${state.supportedInputDeviceTypes.size}, out=${state.supportedOutputDeviceTypes.size}",
                    style = MaterialTheme.typography.bodySmall
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            AudioManager.ENCODED_SURROUND_OUTPUT_AUTO to "Auto",
                            AudioManager.ENCODED_SURROUND_OUTPUT_NEVER to "Never",
                            AudioManager.ENCODED_SURROUND_OUTPUT_ALWAYS to "Always",
                            AudioManager.ENCODED_SURROUND_OUTPUT_MANUAL to "Manual"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = state.encodedSurroundMode == mode,
                                onClick = { extendedManager.setEncodedSurroundMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("AC3 Surround Format Enabled")
                        Switch(
                            checked = state.isAc3SurroundEnabled,
                            onCheckedChange = {
                                extendedManager.setSurroundFormatEnabled(AudioFormat.ENCODING_AC3, it)
                            }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(onClick = {
                        val level = extendedManager.getDirectPlaybackSupport()
                        directSupportResult = "level=$level"
                    }) { Text("Direct Support") }
                    Button(onClick = {
                        val profiles = extendedManager.getDirectProfilesForAttributes()
                        directSupportResult = "profiles=${profiles.size}"
                    }) { Text("Direct Profiles (${state.directProfilesSummary.size})") }
                    OutlinedButton(onClick = {
                        val offload = extendedManager.getPlaybackOffloadSupport()
                        val legacy = extendedManager.isOffloadedPlaybackSupported()
                        offloadSupportResult = "level=$offload, legacy=$legacy"
                    }) { Text("Offload Support") }
                }

                state.directProfilesSummary.take(4).forEach { summary ->
                    Text("• $summary", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Preferred Mixer Attributes (API 34+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Preferred Mixer Attributes (API 34+)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pref Mixer: $preferredMixerSummary",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Listener (${state.mixerListenerRegistered}): ${state.lastMixerChangeSummary}",
                    style = MaterialTheme.typography.bodySmall
                )

                val firstOutputDevice = routingState.outputDevices.firstOrNull()?.rawDevice
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = {
                        if (state.mixerListenerRegistered) {
                            extendedManager.removeOnPreferredMixerAttributesChangedListener()
                        } else {
                            extendedManager.addOnPreferredMixerAttributesChangedListener()
                        }
                    }) {
                        Text(if (state.mixerListenerRegistered) "Unregister Mixer Listener" else "Register Mixer Listener")
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && firstOutputDevice != null) {
                        OutlinedButton(onClick = {
                            val list = extendedManager.getSupportedMixerAttributes(firstOutputDevice)
                            val current = extendedManager.getPreferredMixerAttributes(firstOutputDevice)
                            preferredMixerSummary = "supported=${list.size}, current=${current?.mixerBehavior}"
                        }) { Text("Query Mixer Attrs") }

                        OutlinedButton(onClick = {
                            val supported = extendedManager.getSupportedMixerAttributes(firstOutputDevice)
                            val first = supported.firstOrNull()
                            if (first != null) {
                                extendedManager.setPreferredMixerAttributes(firstOutputDevice, first)
                            }
                        }) { Text("Set First Pref") }

                        OutlinedButton(onClick = {
                            extendedManager.clearPreferredMixerAttributes(firstOutputDevice)
                        }) { Text("Clear Pref") }
                    }
                }
                state.supportedMixerAttributesSummary.take(4).forEach { summary ->
                    Text("• $summary", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Playback, Recording & Media Key / Remote Control Callbacks
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Callbacks & Legacy Media Controls",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Playback CB (${state.playbackCallbackRegistered}): ${state.activePlaybackEvents} | Recording CB (${state.recordingCallbackRegistered}): ${state.activeRecordingEvents}",
                    style = MaterialTheme.typography.bodySmall
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = {
                        if (state.playbackCallbackRegistered) {
                            extendedManager.unregisterAudioPlaybackCallback()
                        } else {
                            extendedManager.registerAudioPlaybackCallback()
                        }
                    }) {
                        Text(if (state.playbackCallbackRegistered) "Unreg Playback CB" else "Reg Playback CB")
                    }
                    OutlinedButton(onClick = {
                        if (state.recordingCallbackRegistered) {
                            extendedManager.unregisterAudioRecordingCallback()
                        } else {
                            extendedManager.registerAudioRecordingCallback()
                        }
                    }) {
                        Text(if (state.recordingCallbackRegistered) "Unreg Recording CB" else "Reg Recording CB")
                    }
                    Button(onClick = {
                        extendedManager.dispatchMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    }) { Text("Dispatch Play/Pause Key") }
                    OutlinedButton(onClick = {
                        if (state.mediaButtonReceiverRegistered) {
                            extendedManager.unregisterMediaButtonEventReceiver()
                        } else {
                            extendedManager.registerMediaButtonEventReceiver()
                        }
                    }) {
                        Text(if (state.mediaButtonReceiverRegistered) "Unreg MediaBtn" else "Reg MediaBtn")
                    }
                    OutlinedButton(onClick = {
                        if (state.remoteControlClientRegistered) {
                            extendedManager.unregisterRemoteControlClient()
                        } else {
                            extendedManager.registerRemoteControlClient()
                        }
                    }) {
                        Text(if (state.remoteControlClientRegistered) "Unreg RCC" else "Reg RCC")
                    }
                    OutlinedButton(onClick = {
                        if (state.remoteControllerRegistered) {
                            extendedManager.unregisterRemoteController()
                        } else {
                            extendedManager.registerRemoteController()
                        }
                    }) {
                        Text(if (state.remoteControllerRegistered) "Unreg RemoteCtrl" else "Reg RemoteCtrl")
                    }
                }
            }
        }
    }
}
