package com.example.droidsample.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioProfile
import android.media.Spatializer
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages audio device hardware discovery, dynamic device hotplug callbacks,
 * communication device routing (API 31+ & legacy SCO), audio focus requests, and audio modes.
 */
@Suppress("DEPRECATION")
class AudioRoutingManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    data class DeviceInfoSummary(
        val id: Int,
        val productName: String,
        val type: Int,
        val typeName: String,
        val isSource: Boolean,
        val isSink: Boolean,
        val channelCounts: List<Int>,
        val sampleRates: List<Int>,
        val encodings: List<Int>,
        val address: String,
        val channelMasks: List<Int>,
        val channelIndexMasks: List<Int>,
        val encapsulationModes: List<Int>,
        val encapsulationMetadataTypes: List<Int>,
        val profilesSummary: String,
        val descriptorsCount: Int,
        val speakerLayoutMask: String,
        val rawDevice: AudioDeviceInfo
    )

    data class RoutingState(
        val inputDevices: List<DeviceInfoSummary> = emptyList(),
        val outputDevices: List<DeviceInfoSummary> = emptyList(),
        val availableCommunicationDevices: List<DeviceInfoSummary> = emptyList(),
        val activeCommunicationDevice: DeviceInfoSummary? = null,
        val isSpeakerphoneOn: Boolean = false,
        val isBluetoothScoOn: Boolean = false,
        val isMicrophoneMute: Boolean = false,
        val isMusicActive: Boolean = false,
        val isHapticPlaybackSupported: Boolean = false,
        val allowedCapturePolicy: Int = AudioAttributes.ALLOW_CAPTURE_BY_ALL,
        val isSpatializerAvailable: Boolean = false,
        val isSpatializerEnabled: Boolean = false,
        val spatializerImmersiveLevel: Int = 0,
        val ringerMode: Int = AudioManager.RINGER_MODE_NORMAL,
        val musicStreamVolume: Int = 0,
        val musicStreamMaxVolume: Int = 0,
        val musicStreamMinVolume: Int = 0,
        val audioMode: Int = AudioManager.MODE_NORMAL,
        val audioFocusState: Int = AudioManager.AUDIOFOCUS_NONE
    )

    private val _routingState = MutableStateFlow(RoutingState())
    val routingState: StateFlow<RoutingState> = _routingState.asStateFlow()

    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var communicationDeviceListener: Any? = null
    private var modeChangedListener: Any? = null
    private var activeFocusRequest: AudioFocusRequest? = null
    private var legacyFocusChangeListener: AudioManager.OnAudioFocusChangeListener? = null

    init {
        refreshDevices()
        registerDeviceCallback()
        registerRoutingListeners()
    }

    /**
     * Refreshes the list of currently connected input and output devices.
     */
    fun refreshDevices() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { mapDeviceInfo(it) }
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { mapDeviceInfo(it) }

        val activeCommDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.communicationDevice?.let { mapDeviceInfo(it) }
        } else null

        val availableCommDevices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.availableCommunicationDevices.map { mapDeviceInfo(it) }
        } else emptyList()

        val hapticSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            AudioManager.isHapticPlaybackSupported()
        } else false

        val capturePolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            audioManager.allowedCapturePolicy
        } else AudioAttributes.ALLOW_CAPTURE_BY_ALL

        val (spatialAvail, spatialEnabled, spatialLevel) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            try {
                val sp = audioManager.spatializer
                Triple(
                    sp.isAvailable,
                    sp.isEnabled,
                    sp.immersiveAudioLevel
                )
            } catch (e: Exception) {
                Triple(false, false, Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE)
            }
        } else {
            Triple(false, false, 0)
        }

        val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        } else 0

        _routingState.value = _routingState.value.copy(
            inputDevices = inputs,
            outputDevices = outputs,
            availableCommunicationDevices = availableCommDevices,
            activeCommunicationDevice = activeCommDevice,
            isSpeakerphoneOn = audioManager.isSpeakerphoneOn,
            isBluetoothScoOn = audioManager.isBluetoothScoOn,
            isMicrophoneMute = audioManager.isMicrophoneMute,
            isMusicActive = audioManager.isMusicActive,
            isHapticPlaybackSupported = hapticSupported,
            allowedCapturePolicy = capturePolicy,
            isSpatializerAvailable = spatialAvail,
            isSpatializerEnabled = spatialEnabled,
            spatializerImmersiveLevel = spatialLevel,
            ringerMode = audioManager.ringerMode,
            musicStreamVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
            musicStreamMaxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            musicStreamMinVolume = minVol,
            audioMode = audioManager.mode
        )
    }

    private fun registerDeviceCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshDevices()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshDevices()
                }
            }
            audioManager.registerAudioDeviceCallback(callback, null)
            audioDeviceCallback = callback
        }
    }

    private fun registerRoutingListeners() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val executor = ContextCompat.getMainExecutor(context)
            val commListener = AudioManager.OnCommunicationDeviceChangedListener { device ->
                _routingState.value = _routingState.value.copy(
                    activeCommunicationDevice = device?.let { mapDeviceInfo(it) }
                )
            }
            audioManager.addOnCommunicationDeviceChangedListener(executor, commListener)
            communicationDeviceListener = commListener

            val modeListener = AudioManager.OnModeChangedListener { mode ->
                _routingState.value = _routingState.value.copy(audioMode = mode)
            }
            audioManager.addOnModeChangedListener(executor, modeListener)
            modeChangedListener = modeListener
        }
    }

    /**
     * Returns all devices currently available for communication audio routing (API 31+).
     */
    fun getAvailableCommunicationDevices(): List<DeviceInfoSummary> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.availableCommunicationDevices.map { mapDeviceInfo(it) }
        } else emptyList()
    }

    /**
     * Queries audio output devices suitable for the given [AudioAttributes] usage and content type (API 33+).
     */
    fun getAudioDevicesForAttributes(
        usage: Int = AudioAttributes.USAGE_MEDIA,
        contentType: Int = AudioAttributes.CONTENT_TYPE_MUSIC
    ): List<DeviceInfoSummary> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptyList()
        val attributes = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(contentType)
            .build()
        return try {
            audioManager.getAudioDevicesForAttributes(attributes).map { mapDeviceInfo(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Mutes or unmutes the system microphone.
     */
    fun setMicrophoneMute(mute: Boolean) {
        audioManager.isMicrophoneMute = mute
        _routingState.value = _routingState.value.copy(isMicrophoneMute = audioManager.isMicrophoneMute)
    }

    /**
     * Sets the allowed audio playback capture policy for this app (API 29+).
     * Pass [AudioAttributes.ALLOW_CAPTURE_BY_ALL], [AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM],
     * or [AudioAttributes.ALLOW_CAPTURE_BY_NONE].
     */
    fun setAllowedCapturePolicy(policy: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            audioManager.allowedCapturePolicy = policy
            _routingState.value = _routingState.value.copy(allowedCapturePolicy = audioManager.allowedCapturePolicy)
        }
    }

    /**
     * Returns the stream volume in dB for the specified stream, volume index, and device type (API 28+).
     * Returns 0f on API < 28 or if unsupported.
     */
    fun getStreamVolumeDb(
        streamType: Int = AudioManager.STREAM_MUSIC,
        index: Int = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
        deviceType: Int = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    ): Float {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                audioManager.getStreamVolumeDb(streamType, index, deviceType)
            } catch (e: Exception) {
                0f
            }
        } else 0f
    }

    /**
     * Generates a new unique audio session ID from the platform.
     */
    fun generateAudioSessionId(): Int {
        return audioManager.generateAudioSessionId()
    }

    /**
     * Returns the count of currently active audio playback configurations (API 26+).
     */
    fun getActivePlaybackCount(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.activePlaybackConfigurations.size
        } else 0
    }

    /**
     * Returns the count of currently active audio recording configurations (API 24+).
     */
    fun getActiveRecordingCount(): Int {
        return audioManager.activeRecordingConfigurations.size
    }

    /**
     * Requests routing of communication audio to a specific device (API 31+).
     */
    fun setCommunicationDevice(device: AudioDeviceInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val success = audioManager.setCommunicationDevice(device)
            refreshDevices()
            success
        } else {
            false
        }
    }

    /**
     * Clears the active communication device, resetting back to system default (API 31+).
     */
    fun clearCommunicationDevice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
            refreshDevices()
        }
    }

    /**
     * Controls speakerphone toggle for communications.
     */
    fun setSpeakerphoneOn(on: Boolean) {
        audioManager.isSpeakerphoneOn = on
        _routingState.value = _routingState.value.copy(isSpeakerphoneOn = on)
    }

    /**
     * Controls Bluetooth SCO toggle for telephony / voice communications.
     */
    fun setBluetoothScoOn(on: Boolean) {
        if (on) {
            audioManager.startBluetoothSco()
            audioManager.isBluetoothScoOn = true
        } else {
            audioManager.stopBluetoothSco()
            audioManager.isBluetoothScoOn = false
        }
        _routingState.value = _routingState.value.copy(isBluetoothScoOn = on)
    }

    /**
     * Sets the platform audio mode (e.g. MODE_NORMAL, MODE_IN_COMMUNICATION, MODE_IN_CALL).
     */
    fun setAudioMode(mode: Int) {
        audioManager.mode = mode
        _routingState.value = _routingState.value.copy(audioMode = mode)
    }

    /**
     * Requests Audio Focus with specified gain type (e.g. AUDIOFOCUS_GAIN, AUDIOFOCUS_GAIN_TRANSIENT).
     */
    fun requestAudioFocus(
        focusGain: Int = AudioManager.AUDIOFOCUS_GAIN,
        usage: Int = AudioAttributes.USAGE_MEDIA,
        contentType: Int = AudioAttributes.CONTENT_TYPE_MUSIC
    ): Int {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(contentType)
                .build()

            val focusRequest = AudioFocusRequest.Builder(focusGain)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener { focusChange ->
                    _routingState.value = _routingState.value.copy(audioFocusState = focusChange)
                }
                .build()

            activeFocusRequest = focusRequest
            audioManager.requestAudioFocus(focusRequest)
        } else {
            @Suppress("DEPRECATION")
            val listener = AudioManager.OnAudioFocusChangeListener { focusChange ->
                _routingState.value = _routingState.value.copy(audioFocusState = focusChange)
            }
            legacyFocusChangeListener = listener
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                listener,
                AudioManager.STREAM_MUSIC,
                focusGain
            )
        }

        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            _routingState.value = _routingState.value.copy(audioFocusState = focusGain)
        }
        return result
    }

    /**
     * Abandons active audio focus.
     */
    fun abandonAudioFocus(): Int {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) } ?: AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            legacyFocusChangeListener?.let { audioManager.abandonAudioFocus(it) } ?: AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        _routingState.value = _routingState.value.copy(audioFocusState = AudioManager.AUDIOFOCUS_NONE)
        return result
    }

    /**
     * Unregisters listeners and releases resources.
     */
    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioDeviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
            audioDeviceCallback = null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (communicationDeviceListener as? AudioManager.OnCommunicationDeviceChangedListener)?.let {
                audioManager.removeOnCommunicationDeviceChangedListener(it)
            }
            communicationDeviceListener = null
            (modeChangedListener as? AudioManager.OnModeChangedListener)?.let {
                audioManager.removeOnModeChangedListener(it)
            }
            modeChangedListener = null
        }
        abandonAudioFocus()
    }

    companion object {
        fun mapDeviceInfo(info: AudioDeviceInfo): DeviceInfoSummary {
            val channelCounts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                info.channelCounts.toList()
            } else emptyList()

            val sampleRates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                info.sampleRates.toList()
            } else emptyList()

            val encodings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                info.encodings.toList()
            } else emptyList()

            val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                info.productName?.toString().takeIf { !it.isNullOrBlank() } ?: "Device #${info.id}"
            } else "Device #${info.id}"

            val typeName = getDeviceTypeName(info.type)
            val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.address.ifBlank { "none" } else "API 28+"
            val channelMasks = info.channelMasks.toList()
            val channelIndexMasks = info.channelIndexMasks.toList()
            val encModes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) info.encapsulationModes.toList() else emptyList()
            val encMeta = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) info.encapsulationMetadataTypes.toList() else emptyList()
            val profilesSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                info.audioProfiles.take(3).joinToString("; ") { p ->
                    val enc = when (p.encapsulationType) {
                        AudioProfile.AUDIO_ENCAPSULATION_TYPE_PCM -> "PCM"
                        AudioProfile.AUDIO_ENCAPSULATION_TYPE_IEC61937 -> "IEC61937"
                        AudioProfile.AUDIO_ENCAPSULATION_TYPE_NONE -> "NONE"
                        else -> "${p.encapsulationType}"
                    }
                    "fmt=${p.format}/$enc/ch=${p.channelMasks.size}/idx=${p.channelIndexMasks.size}"
                }.ifBlank { "none" }
            } else {
                "API 31+"
            }
            val descriptorsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.audioDescriptors.size else 0
            val speakerLayout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                "0x${info.speakerLayoutChannelMask.toString(16)}"
            } else {
                "API 34+"
            }

            return DeviceInfoSummary(
                id = info.id,
                productName = name,
                type = info.type,
                typeName = typeName,
                isSource = info.isSource,
                isSink = info.isSink,
                channelCounts = channelCounts,
                sampleRates = sampleRates,
                encodings = encodings,
                address = address,
                channelMasks = channelMasks,
                channelIndexMasks = channelIndexMasks,
                encapsulationModes = encModes,
                encapsulationMetadataTypes = encMeta,
                profilesSummary = profilesSummary,
                descriptorsCount = descriptorsCount,
                speakerLayoutMask = speakerLayout,
                rawDevice = info
            )
        }

        fun getDeviceTypeName(type: Int): String {
            return when (type) {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Built-in Earpiece"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in Speaker"
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset (Mic+Spk)"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
                AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line Analog"
                AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Digital"
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO (Voice)"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP (Media)"
                AudioDeviceInfo.TYPE_HDMI -> "HDMI"
                AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI Audio Return Channel"
                AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio Device"
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Audio Accessory"
                AudioDeviceInfo.TYPE_DOCK -> "Audio Dock"
                AudioDeviceInfo.TYPE_FM -> "FM Broadcast"
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Microphone"
                AudioDeviceInfo.TYPE_FM_TUNER -> "FM Tuner"
                AudioDeviceInfo.TYPE_TV_TUNER -> "TV Tuner"
                AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony Network"
                AudioDeviceInfo.TYPE_AUX_LINE -> "Auxiliary Line"
                AudioDeviceInfo.TYPE_IP -> "IP Audio Stream"
                AudioDeviceInfo.TYPE_BUS -> "System Bus Audio"
                AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
                AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing Aid"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Built-in Speaker (Safe)"
                AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE Headset"
                AudioDeviceInfo.TYPE_BLE_SPEAKER -> "BLE Speaker"
                AudioDeviceInfo.TYPE_BLE_BROADCAST -> "BLE Broadcast"
                AudioDeviceInfo.TYPE_DOCK_ANALOG -> "Dock Analog"
                AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> "Remote Submix"
                AudioDeviceInfo.TYPE_UNKNOWN -> "Unknown"
                else -> when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && type == AudioDeviceInfo.TYPE_MULTICHANNEL_GROUP -> "Multichannel Group"
                    else -> "Audio Device ($type)"
                }
            }
        }
    }
}
