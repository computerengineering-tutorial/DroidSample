package com.example.droidsample.ui.audio

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecord
import android.media.Spatializer
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audio.AudioPlaybackCaptureHelper
import com.example.droidsample.audio.AudioRoutingManager
import com.example.droidsample.audio.MicrophoneCharacteristicsManager
import com.example.droidsample.audio.NativeAudioBridge
import java.util.Locale
import kotlin.math.abs

/**
 * Displays audio routing controls for communication devices, speakerphone and Bluetooth SCO
 * toggles, microphone mute, audio mode, stream volume in dB, spatializer and haptic capabilities,
 * playback capture policy, attribute-based device queries, audio focus management, internal
 * playback capture diagnostics, native AAudio bridge diagnostics, connected input/output devices,
 * and microphone characteristics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioRoutingView(
    routingManager: AudioRoutingManager,
    modifier: Modifier = Modifier
) {
    val routingState by routingManager.routingState.collectAsState()
    val context = LocalContext.current
    val micManager = remember { MicrophoneCharacteristicsManager(context) }
    val microphones = remember { micManager.queryAvailableMicrophones() }

    var commDevices by remember { mutableStateOf(routingManager.getAvailableCommunicationDevices()) }
    var generatedSessionId by remember { mutableStateOf<Int?>(null) }
    var activePlaybackCount by remember { mutableIntStateOf(routingManager.getActivePlaybackCount()) }
    var activeRecordingCount by remember { mutableIntStateOf(routingManager.getActiveRecordingCount()) }
    var streamVolumeDb by remember {
        mutableStateOf(
            routingManager.getStreamVolumeDb(
                streamType = AudioManager.STREAM_MUSIC,
                index = routingState.musicStreamVolume,
                deviceType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            )
        )
    }

    var selectedAttrUsage by remember { mutableIntStateOf(AudioAttributes.USAGE_MEDIA) }
    var selectedAttrContentType by remember { mutableIntStateOf(AudioAttributes.CONTENT_TYPE_MUSIC) }
    var attributeDevices by remember {
        mutableStateOf(
            routingManager.getAudioDevicesForAttributes(selectedAttrUsage, selectedAttrContentType)
        )
    }

    var playbackCaptureStatus by remember { mutableStateOf("Not tested yet") }
    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        ) {
            try {
                val projManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = projManager.getMediaProjection(result.resultCode, result.data!!)
                if (projection != null) {
                    val captureConfig = AudioPlaybackCaptureHelper.buildCaptureConfiguration(projection)
                    val record = AudioPlaybackCaptureHelper.createPlaybackCaptureRecord(projection)
                    val isReady = record?.state == AudioRecord.STATE_INITIALIZED
                    playbackCaptureStatus =
                        "Config built ($captureConfig); AudioRecord initialized=$isReady, session=${record?.audioSessionId ?: 0}"
                    record?.release()
                    projection.stop()
                } else {
                    playbackCaptureStatus = "MediaProjection returned null"
                }
            } catch (e: Exception) {
                playbackCaptureStatus = "Capture setup error: ${e.message}"
            }
        } else {
            playbackCaptureStatus = "MediaProjection consent cancelled or unavailable"
        }
    }

    val nativeDiagnostics = remember { NativeAudioBridge.getHardwareDiagnostics() }
    var nativeStreamStatus by remember { mutableStateOf("Idle") }
    var nativeCallbackStatus by remember { mutableStateOf("No native callbacks received yet") }
    val nativeCallback = remember {
        object : NativeAudioBridge.NativeAudioCallback {
            override fun onAudioData(audioData: FloatArray, numFrames: Int) {
                var peak = 0f
                val count = minOf(numFrames, audioData.size)
                for (i in 0 until count) {
                    val sampleAbs = abs(audioData[i])
                    if (sampleAbs > peak) peak = sampleAbs
                }
                nativeCallbackStatus = String.format(
                    Locale.US,
                    "onAudioData: %d frames (buf=%d, peak=%.3f)",
                    numFrames,
                    audioData.size,
                    peak
                )
            }

            override fun onError(errorCode: Int, errorMessage: String) {
                nativeCallbackStatus = "onError($errorCode): $errorMessage"
            }
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Communication Device & Toggles
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Communication Routing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Active Comm Device: ${routingState.activeCommunicationDevice?.productName ?: "System Default"}",
                    style = MaterialTheme.typography.bodyMedium
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { commDevices = routingManager.getAvailableCommunicationDevices() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Refresh Comm (${commDevices.size})")
                        }
                        if (routingState.activeCommunicationDevice != null) {
                            OutlinedButton(
                                onClick = { routingManager.clearCommunicationDevice() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Reset Default")
                            }
                        }
                    }

                    if (commDevices.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            commDevices.forEach { dev ->
                                FilterChip(
                                    selected = routingState.activeCommunicationDevice?.id == dev.id,
                                    onClick = { routingManager.setCommunicationDevice(dev.rawDevice) },
                                    label = { Text("${dev.productName} (${dev.typeName})") }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Speakerphone On", fontWeight = FontWeight.Medium)
                    Switch(
                        checked = routingState.isSpeakerphoneOn,
                        onCheckedChange = { routingManager.setSpeakerphoneOn(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bluetooth SCO On", fontWeight = FontWeight.Medium)
                    Switch(
                        checked = routingState.isBluetoothScoOn,
                        onCheckedChange = { routingManager.setBluetoothScoOn(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Microphone Mute", fontWeight = FontWeight.Medium)
                    Switch(
                        checked = routingState.isMicrophoneMute,
                        onCheckedChange = { routingManager.setMicrophoneMute(it) }
                    )
                }
            }
        }

        // Audio Mode, Volume, Session & Activity Stats
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Audio Mode, Volume & Sessions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Current Mode: ${getAudioModeName(routingState.audioMode)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modes = buildList {
                        add(AudioManager.MODE_NORMAL to "Normal")
                        add(AudioManager.MODE_RINGTONE to "Ringtone")
                        add(AudioManager.MODE_IN_CALL to "In Call")
                        add(AudioManager.MODE_IN_COMMUNICATION to "In Comm")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            add(AudioManager.MODE_CALL_SCREENING to "Screening")
                        }
                    }
                    modes.forEach { (mode, label) ->
                        FilterChip(
                            selected = routingState.audioMode == mode,
                            onClick = { routingManager.setAudioMode(mode) },
                            label = { Text(label) }
                        )
                    }
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "Music Volume: %d / %d (min %d) | Gain: %.2f dB",
                        routingState.musicStreamVolume,
                        routingState.musicStreamMaxVolume,
                        routingState.musicStreamMinVolume,
                        streamVolumeDb
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Ringer: ${getRingerModeName(routingState.ringerMode)} | Music Active: ${routingState.isMusicActive} | Haptic Playback: ${routingState.isHapticPlaybackSupported}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Active Playbacks: $activePlaybackCount | Active Recordings: $activeRecordingCount",
                    style = MaterialTheme.typography.bodySmall
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            routingManager.refreshDevices()
                            activePlaybackCount = routingManager.getActivePlaybackCount()
                            activeRecordingCount = routingManager.getActiveRecordingCount()
                            streamVolumeDb = routingManager.getStreamVolumeDb(
                                streamType = AudioManager.STREAM_MUSIC,
                                index = routingState.musicStreamVolume,
                                deviceType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Refresh Stats")
                    }
                    Button(
                        onClick = { generatedSessionId = routingManager.generateAudioSessionId() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("New Session ID")
                    }
                }

                if (generatedSessionId != null) {
                    Text(
                        text = "Generated Audio Session ID: #$generatedSessionId",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Spatializer & Playback Capture Policy
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Spatializer & Capture Policy",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Spatializer: Available=${routingState.isSpatializerAvailable}, Enabled=${routingState.isSpatializerEnabled}, Level=${getSpatializerLevelName(routingState.spatializerImmersiveLevel)}",
                    style = MaterialTheme.typography.bodySmall
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Text(
                        text = "Allowed Capture Policy: ${getCapturePolicyName(routingState.allowedCapturePolicy)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            AudioAttributes.ALLOW_CAPTURE_BY_ALL to "All",
                            AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM to "System Only",
                            AudioAttributes.ALLOW_CAPTURE_BY_NONE to "None"
                        ).forEach { (policy, label) ->
                            FilterChip(
                                selected = routingState.allowedCapturePolicy == policy,
                                onClick = { routingManager.setAllowedCapturePolicy(policy) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Attributes Routing Query (API 33+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Devices for AudioAttributes (API 33+)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        AudioAttributes.USAGE_MEDIA to "Media",
                        AudioAttributes.USAGE_VOICE_COMMUNICATION to "Voice Comm",
                        AudioAttributes.USAGE_GAME to "Game",
                        AudioAttributes.USAGE_ALARM to "Alarm"
                    ).forEach { (usage, label) ->
                        FilterChip(
                            selected = selectedAttrUsage == usage,
                            onClick = { selectedAttrUsage = usage },
                            label = { Text(label) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        AudioAttributes.CONTENT_TYPE_MUSIC to "Music",
                        AudioAttributes.CONTENT_TYPE_SPEECH to "Speech",
                        AudioAttributes.CONTENT_TYPE_MOVIE to "Movie"
                    ).forEach { (contentType, label) ->
                        FilterChip(
                            selected = selectedAttrContentType == contentType,
                            onClick = { selectedAttrContentType = contentType },
                            label = { Text(label) }
                        )
                    }
                }
                Button(
                    onClick = {
                        attributeDevices = routingManager.getAudioDevicesForAttributes(
                            usage = selectedAttrUsage,
                            contentType = selectedAttrContentType
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Query Devices for Attributes (${attributeDevices.size})")
                }
                attributeDevices.forEach { dev ->
                    Text(
                        text = "• ${dev.productName} [${dev.typeName}] (ID ${dev.id})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Internal Audio Playback Capture Helper (API 29+)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Internal Playback Capture (API 29+)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Supported: ${AudioPlaybackCaptureHelper.isPlaybackCaptureSupported}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Status: $playbackCaptureStatus",
                    style = MaterialTheme.typography.bodySmall
                )
                if (AudioPlaybackCaptureHelper.isPlaybackCaptureSupported) {
                    OutlinedButton(
                        onClick = {
                            val projManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            projectionLauncher.launch(projManager.createScreenCaptureIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Test MediaProjection Capture Setup")
                    }
                }
            }
        }

        // Native Low-Latency Audio (AAudio / Oboe) Bridge
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Native Low-Latency Audio (AAudio / Oboe)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Native Engine Available: ${NativeAudioBridge.isNativeEngineAvailable}",
                    style = MaterialTheme.typography.bodySmall
                )
                nativeDiagnostics.forEach { (key, value) ->
                    Text(
                        text = "$key: $value",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    text = "Stream Action: $nativeStreamStatus",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Callback Status: $nativeCallbackStatus",
                    style = MaterialTheme.typography.bodySmall
                )
                val streamStats = remember(nativeStreamStatus) { NativeAudioBridge.getStreamStats() }
                Text(
                    text = "AAudio Stats: state=${streamStats.state} | xRuns=${streamStats.xRunCount} | buf=${streamStats.bufferSizeInFrames}/${streamStats.bufferCapacityInFrames} | latency=${String.format(Locale.US, "%.2f", streamStats.estimatedLatencyMs)} ms",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val ok = NativeAudioBridge.openStream(NativeAudioBridge.StreamConfig())
                            nativeStreamStatus = "openStream -> $ok"
                            if (!ok) {
                                nativeCallback.onError(-1, "openStream failed (nativeAvailable=${NativeAudioBridge.isNativeEngineAvailable})")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Open")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = NativeAudioBridge.startStream()
                            nativeStreamStatus = "startStream -> $ok"
                            if (!ok) {
                                nativeCallback.onError(-1, "startStream failed (nativeAvailable=${NativeAudioBridge.isNativeEngineAvailable})")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Start")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = NativeAudioBridge.stopStream()
                            nativeStreamStatus = "stopStream -> $ok"
                            if (!ok) {
                                nativeCallback.onError(-1, "stopStream failed (nativeAvailable=${NativeAudioBridge.isNativeEngineAvailable})")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stop")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = NativeAudioBridge.closeStream()
                            nativeStreamStatus = "closeStream -> $ok"
                            if (!ok) {
                                nativeCallback.onError(-1, "closeStream failed (nativeAvailable=${NativeAudioBridge.isNativeEngineAvailable})")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Close")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val probeBuffer = FloatArray(192) { index ->
                                if (index % 2 == 0) 0.25f else -0.25f
                            }
                            nativeCallback.onAudioData(probeBuffer, probeBuffer.size)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probe Audio Callback")
                    }
                    OutlinedButton(
                        onClick = {
                            nativeCallback.onError(-1, "Simulated AAudio XRun / error")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probe Error Callback")
                    }
                }
            }
        }

        // Audio Focus Test Panel
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Audio Focus Management",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Focus Status: ${getFocusStateName(routingState.audioFocusState)}",
                    style = MaterialTheme.typography.bodyMedium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { routingManager.requestAudioFocus(AudioManager.AUDIOFOCUS_GAIN) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Gain Focus")
                    }
                    Button(
                        onClick = { routingManager.requestAudioFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Duck Focus")
                    }
                }
                OutlinedButton(
                    onClick = { routingManager.abandonAudioFocus() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Abandon Focus")
                }
            }
        }

        // Connected Audio Input Devices
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Audio Input Devices (${routingState.inputDevices.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                if (routingState.inputDevices.isEmpty()) {
                    Text("No input devices detected", style = MaterialTheme.typography.bodySmall)
                }

                routingState.inputDevices.forEach { device ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(device.productName, fontWeight = FontWeight.Bold)
                                Text("ID: ${device.id}", style = MaterialTheme.typography.labelSmall)
                            }
                            Text("Type: ${device.typeName}", style = MaterialTheme.typography.bodySmall)
                            if (device.sampleRates.isNotEmpty()) {
                                Text("Sample Rates: ${device.sampleRates.joinToString()} Hz", style = MaterialTheme.typography.bodySmall)
                            }
                            if (device.channelCounts.isNotEmpty()) {
                                Text("Channels: ${device.channelCounts.joinToString()}", style = MaterialTheme.typography.bodySmall)
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = { routingManager.setCommunicationDevice(device.rawDevice) },
                                    modifier = Modifier.align(Alignment.End),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                ) {
                                    Text("Route Voice Here")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Connected Audio Output Devices
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Audio Output Devices (${routingState.outputDevices.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                routingState.outputDevices.forEach { device ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(device.productName, fontWeight = FontWeight.Bold)
                                Text("ID: ${device.id}", style = MaterialTheme.typography.labelSmall)
                            }
                            Text("Type: ${device.typeName}", style = MaterialTheme.typography.bodySmall)
                            if (device.sampleRates.isNotEmpty()) {
                                Text("Sample Rates: ${device.sampleRates.joinToString()} Hz", style = MaterialTheme.typography.bodySmall)
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = { routingManager.setCommunicationDevice(device.rawDevice) },
                                    modifier = Modifier.align(Alignment.End),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                ) {
                                    Text("Route Voice Here")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Physical Microphone Characteristics
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Microphone Characteristics (${microphones.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                if (microphones.isEmpty()) {
                    Text("No MicrophoneInfo available on this platform (API 28+ required)", style = MaterialTheme.typography.bodySmall)
                }

                microphones.forEach { mic ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Mic #${mic.id} (${mic.locationName})",
                                fontWeight = FontWeight.Bold
                            )
                            Text("Type: ${mic.typeName}", style = MaterialTheme.typography.bodySmall)
                            Text("Directionality: ${mic.directionalityName}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = String.format(Locale.US, "Position (x,y,z): (%.3f, %.3f, %.3f) m", mic.positionX, mic.positionY, mic.positionZ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = String.format(Locale.US, "Orientation: Az=%.1f°, El=%.1f°, Roll=%.1f°", mic.orientationAzimuth, mic.orientationElevation, mic.orientationRoll),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = String.format(Locale.US, "Sensitivity: %.1f dBFS | Max SPL: %.1f dB | Min SPL: %.1f dB", mic.sensitivityDbFs, mic.maxSplDb, mic.minSplDb),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (mic.frequencyResponse.isNotEmpty()) {
                                Text(
                                    text = "Freq Curve Points: ${mic.frequencyResponse.size} calibration points",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Returns a human-readable label for the given [AudioManager] audio focus [state] constant.
 */
private fun getFocusStateName(state: Int): String {
    return when (state) {
        AudioManager.AUDIOFOCUS_NONE -> "None"
        AudioManager.AUDIOFOCUS_GAIN -> "Active (AUDIOFOCUS_GAIN)"
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> "Active Transient"
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> "Active Transient (May Duck)"
        AudioManager.AUDIOFOCUS_LOSS -> "Focus Lost Permanently"
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> "Focus Lost Temporarily"
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> "Focus Lost (Ducking)"
        else -> "State $state"
    }
}

/**
 * Returns a human-readable label for the given [AudioManager] audio [mode] constant.
 */
private fun getAudioModeName(mode: Int): String {
    return when (mode) {
        AudioManager.MODE_NORMAL -> "Normal"
        AudioManager.MODE_RINGTONE -> "Ringtone"
        AudioManager.MODE_IN_CALL -> "In Call"
        AudioManager.MODE_IN_COMMUNICATION -> "In Communication"
        AudioManager.MODE_CALL_SCREENING -> "Call Screening"
        else -> "Mode $mode"
    }
}

/**
 * Returns a human-readable label for the given [AudioManager] ringer [mode] constant.
 */
private fun getRingerModeName(mode: Int): String {
    return when (mode) {
        AudioManager.RINGER_MODE_SILENT -> "Silent"
        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
        AudioManager.RINGER_MODE_NORMAL -> "Normal"
        else -> "Ringer $mode"
    }
}

/**
 * Returns a human-readable label for the given [Spatializer] immersive audio [level] constant.
 */
private fun getSpatializerLevelName(level: Int): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
        when (level) {
            Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE -> "None"
            Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "Multichannel"
            else -> "Level $level"
        }
    } else {
        "Unsupported"
    }
}

/**
 * Returns a human-readable label for the given [AudioAttributes] playback capture [policy] constant.
 */
private fun getCapturePolicyName(policy: Int): String {
    return when (policy) {
        AudioAttributes.ALLOW_CAPTURE_BY_ALL -> "Allow All"
        AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM -> "System Only"
        AudioAttributes.ALLOW_CAPTURE_BY_NONE -> "Disallow All"
        else -> "Policy $policy"
    }
}
