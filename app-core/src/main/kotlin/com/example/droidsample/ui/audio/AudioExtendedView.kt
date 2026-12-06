package com.example.droidsample.ui.audio

import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.audio.AudioExtendedManager
import com.example.droidsample.audio.AudioRoutingManager
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive Compose console exposing all extended [AudioManager] APIs:
 * volume/stream/group controls, ringer/vibration/sound effects, legacy routing,
 * HAL parameters/properties, direct/offload/surround capabilities, preferred mixer
 * attributes (API 34+), and playback/recording/media-button callbacks.
 */
@Composable
fun AudioExtendedView(
    extendedManager: AudioExtendedManager,
    routingManager: AudioRoutingManager,
    modifier: Modifier = Modifier,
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

    val surroundModes = remember {
        listOf(
            AudioManager.ENCODED_SURROUND_OUTPUT_AUTO to "Auto",
            AudioManager.ENCODED_SURROUND_OUTPUT_NEVER to "Never",
            AudioManager.ENCODED_SURROUND_OUTPUT_ALWAYS to "Always",
            AudioManager.ENCODED_SURROUND_OUTPUT_MANUAL to "Manual",
        )
    }

    LabTabPage(modifier = modifier) {
        item(key = "status_banner") {
            LabSectionCard(title = "Extended AudioManager Console", icon = Icons.Default.Settings, tone = LabTone.PRIMARY) {
                LabKeyValueRow("Last Action", state.lastActionStatus, maxLines = 3)
                LabActionRow(listOf(LabAction("Refresh Platform Flags & Capabilities", { extendedManager.refreshStatus() }, Icons.Default.Refresh, LabActionStyle.OUTLINED)))
            }
        }

        item(key = "volume_groups") {
            LabSectionCard(title = "Volume, Streams & Volume Groups", icon = Icons.Default.VolumeUp) {
                LabBooleanRow("Volume Fixed", state.isVolumeFixed, trueLabel = "Fixed", falseLabel = "Variable")
                LabBooleanRow("Music Muted", state.isStreamMute, trueLabel = "Muted", falseLabel = "Unmuted")
                LabQuickActions(
                    "Stream -" to { extendedManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER) },
                    "Stream +" to { extendedManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE) },
                    "Suggested -" to { extendedManager.adjustSuggestedStreamVolume(AudioManager.ADJUST_LOWER) },
                    "Suggested +" to { extendedManager.adjustSuggestedStreamVolume(AudioManager.ADJUST_RAISE) },
                    "Active Vol -" to { extendedManager.adjustVolume(AudioManager.ADJUST_LOWER) },
                    "Active Vol +" to { extendedManager.adjustVolume(AudioManager.ADJUST_RAISE) },
                    "Set Vol 5" to { extendedManager.setStreamVolume(AudioManager.STREAM_MUSIC, 5) },
                    (if (state.isStreamMute) "Unmute Music" else "Mute Music") to { extendedManager.setStreamMute(AudioManager.STREAM_MUSIC, !state.isStreamMute) },
                    "Solo On" to { extendedManager.setStreamSolo(AudioManager.STREAM_MUSIC, true) },
                    "Solo Off" to { extendedManager.setStreamSolo(AudioManager.STREAM_MUSIC, false) },
                    style = LabActionStyle.OUTLINED,
                )
                LabKeyValueRow("Volume Group (API 34+)", "id=$volumeGroupId | muted=$isGroupMuted", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Query Group ID & Mute", {
                            volumeGroupId = extendedManager.getVolumeGroupIdForAttributes()
                            isGroupMuted = extendedManager.isVolumeGroupMuted(volumeGroupId)
                        }, style = LabActionStyle.FILLED),
                        LabAction("Group -", { extendedManager.adjustVolumeGroupVolume(volumeGroupId, AudioManager.ADJUST_LOWER) }, style = LabActionStyle.OUTLINED),
                        LabAction("Group +", { extendedManager.adjustVolumeGroupVolume(volumeGroupId, AudioManager.ADJUST_RAISE) }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item(key = "ringer_fx") {
            LabSectionCard(title = "Ringer, Vibration & Sound Effects", icon = Icons.Default.Notifications) {
                LabBooleanRow("Ramping Ringer (API 33+)", state.isRampingRingerEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabKeyValueRow("Vibrate Query", vibrateSettingResult, monospace = true)
                @Suppress("DEPRECATION")
                LabActionRow(
                    listOf(
                        LabAction("Query Vibrate", {
                            val setting = extendedManager.getVibrateSetting(AudioManager.VIBRATE_TYPE_RINGER)
                            val should = extendedManager.shouldVibrate(AudioManager.VIBRATE_TYPE_RINGER)
                            vibrateSettingResult = "setting=$setting, shouldVibrate=$should"
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Vibrate On", { extendedManager.setVibrateSetting(AudioManager.VIBRATE_TYPE_RINGER, AudioManager.VIBRATE_SETTING_ON) }, style = LabActionStyle.OUTLINED),
                        LabAction("Vibrate Off", { extendedManager.setVibrateSetting(AudioManager.VIBRATE_TYPE_RINGER, AudioManager.VIBRATE_SETTING_OFF) }, style = LabActionStyle.OUTLINED),
                        LabAction("Load FX", { extendedManager.loadSoundEffects() }, style = LabActionStyle.OUTLINED),
                        LabAction("Unload FX", { extendedManager.unloadSoundEffects() }, style = LabActionStyle.OUTLINED),
                        LabAction("Play Click FX", { extendedManager.playSoundEffect(AudioManager.FX_KEY_CLICK) }, style = LabActionStyle.FILLED),
                        LabAction("Play Nav FX (0.5)", { extendedManager.playSoundEffect(AudioManager.FX_FOCUS_NAVIGATION_DOWN, 0.5f) }, style = LabActionStyle.FILLED),
                    ),
                )
            }
        }

        item(key = "legacy_routing") {
            LabSectionCard(title = "Legacy Routing, Hardware & Properties", icon = Icons.Default.Router) {
                LabBooleanList("A2DP On" to state.isBluetoothA2dpOn, "Wired Headset On" to state.isWiredHeadsetOn, trueLabel = "On", falseLabel = "Off")
                LabBooleanList("SCO Off-Call" to state.isBluetoothScoAvailableOffCall, "Call Screening" to state.isCallScreeningModeSupported)
                LabKeyValueList(
                    "Routing" to routingBitmaskResult,
                    "HW Sync" to hwSyncResult,
                    "Properties" to propertiesSummary,
                    "HAL Params" to paramsResult,
                    monospace = true,
                )
                LabSwitchList(
                    Triple("Legacy Bluetooth A2DP On", state.isBluetoothA2dpOn) { extendedManager.setBluetoothA2dpOn(it) },
                    Triple("Legacy Wired Headset On", state.isWiredHeadsetOn) { extendedManager.setWiredHeadsetOn(it) },
                )
                @Suppress("DEPRECATION")
                LabQuickActions(
                    "Get Routing" to { routingBitmaskResult = "0x${extendedManager.getRouting(AudioManager.MODE_NORMAL).toString(16)}" },
                    "Set Routing (Spk)" to { extendedManager.setRouting(AudioManager.MODE_NORMAL, AudioManager.ROUTE_SPEAKER, AudioManager.ROUTE_ALL) },
                    "Query Properties" to {
                        val rate = extendedManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
                        val fpb = extendedManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
                        propertiesSummary = "rate=${rate ?: "?"}, frames/buf=${fpb ?: "?"}"
                    },
                    "Get HAL Params" to { paramsResult = extendedManager.getParameters("routing").ifBlank { "<empty>" } },
                    "Set HAL Param" to { extendedManager.setParameters("droidsample_probe=1") },
                    "Query HW Sync" to {
                        val sessionId = routingManager.generateAudioSessionId()
                        hwSyncResult = "session=$sessionId -> sync=${extendedManager.getAudioHwSyncForSession(sessionId)}"
                    },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item(key = "direct_offload_surround") {
            LabSectionCard(title = "Direct, Offload, Surround & Device Types", icon = Icons.Default.Speaker) {
                LabBooleanRow("AC3 Enabled", state.isAc3SurroundEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabKeyValueList(
                    "Encoded Surround Mode" to state.encodedSurroundMode.toString(),
                    "Direct Support" to directSupportResult,
                    "Offload Support" to offloadSupportResult,
                    "Supported Types (API 35+)" to "in=${state.supportedInputDeviceTypes.size}, out=${state.supportedOutputDeviceTypes.size}",
                    monospace = true,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                    Text(text = "Encoded Surround Output", style = MaterialTheme.typography.labelLarge)
                    LabChipSelector(
                        options = surroundModes.map { it.first },
                        selected = state.encodedSurroundMode,
                        onSelect = { extendedManager.setEncodedSurroundMode(it) },
                        labelProvider = { mode -> surroundModes.firstOrNull { it.first == mode }?.second ?: "$mode" },
                    )
                    LabSwitchRow("AC3 Surround Format Enabled", state.isAc3SurroundEnabled, { extendedManager.setSurroundFormatEnabled(AudioFormat.ENCODING_AC3, it) })
                }
                LabActionRow(
                    listOf(
                        LabAction("Direct Support", { directSupportResult = "level=${extendedManager.getDirectPlaybackSupport()}" }, style = LabActionStyle.FILLED),
                        LabAction("Direct Profiles (${state.directProfilesSummary.size})", { directSupportResult = "profiles=${extendedManager.getDirectProfilesForAttributes().size}" }, style = LabActionStyle.FILLED),
                        LabAction("Offload Support", { offloadSupportResult = "level=${extendedManager.getPlaybackOffloadSupport()}, legacy=${extendedManager.isOffloadedPlaybackSupported()}" }, style = LabActionStyle.OUTLINED),
                    ),
                )
                state.directProfilesSummary.take(4).forEachIndexed { index, summary ->
                    LabKeyValueRow("Profile #${index + 1}", summary, maxLines = 3)
                }
            }
        }

        item(key = "preferred_mixer") {
            val firstOutputDevice = routingState.outputDevices.firstOrNull()?.rawDevice
            LabSectionCard(
                title = "Preferred Mixer Attributes",
                subtitle = "API 34+",
                icon = Icons.Default.Tune,
                badge = { LabStatusBadge(if (state.mixerListenerRegistered) "Listening" else "Idle", tone = if (state.mixerListenerRegistered) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabKeyValueRow("Pref Mixer", preferredMixerSummary, monospace = true)
                LabKeyValueRow("Listener (${state.mixerListenerRegistered})", state.lastMixerChangeSummary, maxLines = 3)
                val mixerActions = buildList {
                    add((if (state.mixerListenerRegistered) "Unregister Mixer Listener" else "Register Mixer Listener") to {
                        if (state.mixerListenerRegistered) extendedManager.removeOnPreferredMixerAttributesChangedListener()
                        else extendedManager.addOnPreferredMixerAttributesChangedListener()
                    })
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && firstOutputDevice != null) {
                        add("Query Mixer Attrs" to {
                            val list = extendedManager.getSupportedMixerAttributes(firstOutputDevice)
                            val current = extendedManager.getPreferredMixerAttributes(firstOutputDevice)
                            preferredMixerSummary = "supported=${list.size}, current=${current?.mixerBehavior}"
                        })
                        add("Set First Pref" to {
                            extendedManager.getSupportedMixerAttributes(firstOutputDevice).firstOrNull()?.let {
                                extendedManager.setPreferredMixerAttributes(firstOutputDevice, it)
                            }
                        })
                        add("Clear Pref" to { extendedManager.clearPreferredMixerAttributes(firstOutputDevice) })
                    }
                }
                LabQuickActions(*mixerActions.toTypedArray(), style = LabActionStyle.OUTLINED)
                state.supportedMixerAttributesSummary.take(4).forEachIndexed { index, summary ->
                    LabKeyValueRow("Mixer #${index + 1}", summary, maxLines = 3)
                }
            }
        }

        item(key = "callbacks_media_controls") {
            LabSectionCard(title = "Callbacks & Legacy Media Controls", icon = Icons.Default.Headset) {
                LabKeyValueList(
                    "Playback CB (${state.playbackCallbackRegistered})" to state.activePlaybackEvents.toString(),
                    "Recording CB (${state.recordingCallbackRegistered})" to state.activeRecordingEvents.toString(),
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction(if (state.playbackCallbackRegistered) "Unreg Playback CB" else "Reg Playback CB", { if (state.playbackCallbackRegistered) extendedManager.unregisterAudioPlaybackCallback() else extendedManager.registerAudioPlaybackCallback() }, style = LabActionStyle.OUTLINED),
                        LabAction(if (state.recordingCallbackRegistered) "Unreg Recording CB" else "Reg Recording CB", { if (state.recordingCallbackRegistered) extendedManager.unregisterAudioRecordingCallback() else extendedManager.registerAudioRecordingCallback() }, style = LabActionStyle.OUTLINED),
                        LabAction("Dispatch Play/Pause Key", { extendedManager.dispatchMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, style = LabActionStyle.FILLED),
                        LabAction(if (state.mediaButtonReceiverRegistered) "Unreg MediaBtn" else "Reg MediaBtn", { if (state.mediaButtonReceiverRegistered) extendedManager.unregisterMediaButtonEventReceiver() else extendedManager.registerMediaButtonEventReceiver() }, style = LabActionStyle.OUTLINED),
                        LabAction(if (state.remoteControlClientRegistered) "Unreg RCC" else "Reg RCC", { if (state.remoteControlClientRegistered) extendedManager.unregisterRemoteControlClient() else extendedManager.registerRemoteControlClient() }, style = LabActionStyle.OUTLINED),
                        LabAction(if (state.remoteControllerRegistered) "Unreg RemoteCtrl" else "Reg RemoteCtrl", { if (state.remoteControllerRegistered) extendedManager.unregisterRemoteController() else extendedManager.registerRemoteController() }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }
    }
}
