package com.example.droidsample.audio

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioPlaybackConfiguration
import android.media.AudioProfile
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Provides comprehensive coverage of additional [AudioManager] platform APIs across volume control,
 * volume groups, ringer/vibration/sound effects, legacy routing, surround sound, offload/direct
 * playback capability queries, preferred mixer attributes, and playback/recording/media-button
 * callbacks.
 */
@Suppress("DEPRECATION")
class AudioExtendedManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    data class ExtendedAudioState(
        val lastActionStatus: String = "Ready",
        val isVolumeFixed: Boolean = false,
        val isStreamMute: Boolean = false,
        val isBluetoothA2dpOn: Boolean = false,
        val isBluetoothScoAvailableOffCall: Boolean = false,
        val isWiredHeadsetOn: Boolean = false,
        val isCallScreeningModeSupported: Boolean = false,
        val isRampingRingerEnabled: Boolean = false,
        val encodedSurroundMode: Int = -1,
        val isAc3SurroundEnabled: Boolean = false,
        val playbackCallbackRegistered: Boolean = false,
        val recordingCallbackRegistered: Boolean = false,
        val mixerListenerRegistered: Boolean = false,
        val mediaButtonReceiverRegistered: Boolean = false,
        val remoteControlClientRegistered: Boolean = false,
        val remoteControllerRegistered: Boolean = false,
        val activePlaybackEvents: Int = 0,
        val activeRecordingEvents: Int = 0,
        val lastMixerChangeSummary: String = "No mixer attribute changes observed",
        val supportedInputDeviceTypes: Set<Int> = emptySet(),
        val supportedOutputDeviceTypes: Set<Int> = emptySet(),
        val directProfilesSummary: List<String> = emptyList(),
        val supportedMixerAttributesSummary: List<String> = emptyList()
    )

    private val _state = MutableStateFlow(ExtendedAudioState())
    val state: StateFlow<ExtendedAudioState> = _state.asStateFlow()

    private var playbackCallback: Any? = null
    private var recordingCallback: Any? = null
    private var preferredMixerListener: Any? = null
    private var mediaButtonReceiverComponent: ComponentName? = null
    @Suppress("DEPRECATION")
    private var remoteControlClient: android.media.RemoteControlClient? = null
    @Suppress("DEPRECATION")
    private var remoteController: android.media.RemoteController? = null

    init {
        refreshStatus()
    }

    /**
     * Refreshes snapshot flags and capability queries from [AudioManager].
     */
    fun refreshStatus() {
        _state.value = _state.value.copy(
            isVolumeFixed = isVolumeFixed(),
            isStreamMute = isStreamMute(AudioManager.STREAM_MUSIC),
            isBluetoothA2dpOn = isBluetoothA2dpOn(),
            isBluetoothScoAvailableOffCall = isBluetoothScoAvailableOffCall(),
            isWiredHeadsetOn = isWiredHeadsetOn(),
            isCallScreeningModeSupported = isCallScreeningModeSupported(),
            isRampingRingerEnabled = isRampingRingerEnabled(),
            encodedSurroundMode = getEncodedSurroundMode(),
            isAc3SurroundEnabled = isSurroundFormatEnabled(AudioFormat.ENCODING_AC3),
            supportedInputDeviceTypes = getSupportedDeviceTypes(AudioManager.GET_DEVICES_INPUTS),
            supportedOutputDeviceTypes = getSupportedDeviceTypes(AudioManager.GET_DEVICES_OUTPUTS)
        )
    }

    // -------------------------------------------------------------------------
    // Volume & Stream Control
    // -------------------------------------------------------------------------

    /**
     * Adjusts the volume of a specific [streamType] by one step in [direction].
     */
    fun adjustStreamVolume(
        streamType: Int = AudioManager.STREAM_MUSIC,
        direction: Int = AudioManager.ADJUST_SAME,
        flags: Int = AudioManager.FLAG_SHOW_UI
    ) {
        runAction("adjustStreamVolume(stream=$streamType, dir=$direction)") {
            audioManager.adjustStreamVolume(streamType, direction, flags)
            refreshStatus()
        }
    }

    /**
     * Adjusts the volume of the most relevant stream or falls back to [suggestedStreamType].
     */
    fun adjustSuggestedStreamVolume(
        direction: Int = AudioManager.ADJUST_SAME,
        suggestedStreamType: Int = AudioManager.STREAM_MUSIC,
        flags: Int = AudioManager.FLAG_SHOW_UI
    ) {
        runAction("adjustSuggestedStreamVolume(dir=$direction, stream=$suggestedStreamType)") {
            audioManager.adjustSuggestedStreamVolume(direction, suggestedStreamType, flags)
            refreshStatus()
        }
    }

    /**
     * Adjusts the volume of the currently active stream in [direction].
     */
    fun adjustVolume(
        direction: Int = AudioManager.ADJUST_SAME,
        flags: Int = AudioManager.FLAG_SHOW_UI
    ) {
        runAction("adjustVolume(dir=$direction)") {
            audioManager.adjustVolume(direction, flags)
            refreshStatus()
        }
    }

    /**
     * Sets the volume index for [streamType] directly.
     */
    fun setStreamVolume(
        streamType: Int = AudioManager.STREAM_MUSIC,
        index: Int,
        flags: Int = AudioManager.FLAG_SHOW_UI
    ) {
        runAction("setStreamVolume(stream=$streamType, index=$index)") {
            audioManager.setStreamVolume(streamType, index, flags)
            refreshStatus()
        }
    }

    /**
     * Returns true if the device implements a fixed volume policy.
     */
    fun isVolumeFixed(): Boolean {
        return try {
            audioManager.isVolumeFixed
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Returns true if the given [streamType] is currently muted (API 23+).
     */
    fun isStreamMute(streamType: Int = AudioManager.STREAM_MUSIC): Boolean {
        return try {
            audioManager.isStreamMute(streamType)
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Legacy stream mute toggle (deprecated in API 23).
     */
    fun setStreamMute(streamType: Int = AudioManager.STREAM_MUSIC, state: Boolean) {
        runAction("setStreamMute(stream=$streamType, state=$state)") {
            audioManager.setStreamMute(streamType, state)
            refreshStatus()
        }
    }

    /**
     * Legacy stream solo toggle (deprecated in API 23).
     */
    fun setStreamSolo(streamType: Int = AudioManager.STREAM_MUSIC, state: Boolean) {
        runAction("setStreamSolo(stream=$streamType, state=$state)") {
            audioManager.setStreamSolo(streamType, state)
        }
    }

    /**
     * Returns the volume group ID for the given [AudioAttributes] (API 34+).
     */
    fun getVolumeGroupIdForAttributes(
        usage: Int = AudioAttributes.USAGE_MEDIA,
        contentType: Int = AudioAttributes.CONTENT_TYPE_MUSIC
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return -1
        return try {
            val attrs = buildAudioAttributes(usage, contentType)
            audioManager.getVolumeGroupIdForAttributes(attrs)
        } catch (t: Throwable) {
            -1
        }
    }

    /**
     * Adjusts the volume of a volume group by [groupId] in [direction] (API 34+).
     */
    fun adjustVolumeGroupVolume(
        groupId: Int,
        direction: Int = AudioManager.ADJUST_SAME,
        flags: Int = AudioManager.FLAG_SHOW_UI
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            updateStatus("adjustVolumeGroupVolume requires API 34+")
            return
        }
        runAction("adjustVolumeGroupVolume(group=$groupId, dir=$direction)") {
            audioManager.adjustVolumeGroupVolume(groupId, direction, flags)
        }
    }

    /**
     * Returns whether the volume group identified by [groupId] is muted (API 34+).
     */
    fun isVolumeGroupMuted(groupId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return try {
            audioManager.isVolumeGroupMuted(groupId)
        } catch (t: Throwable) {
            false
        }
    }

    // -------------------------------------------------------------------------
    // Ringer, Vibrate & Sound Effects
    // -------------------------------------------------------------------------

    /**
     * Returns the legacy vibrate setting for [vibrateType] (deprecated in API 16).
     */
    fun getVibrateSetting(vibrateType: Int = AudioManager.VIBRATE_TYPE_RINGER): Int {
        return try {
            audioManager.getVibrateSetting(vibrateType)
        } catch (t: Throwable) {
            AudioManager.VIBRATE_SETTING_OFF
        }
    }

    /**
     * Sets the legacy vibrate setting for [vibrateType] (deprecated in API 16).
     */
    fun setVibrateSetting(
        vibrateType: Int = AudioManager.VIBRATE_TYPE_RINGER,
        vibrateSetting: Int = AudioManager.VIBRATE_SETTING_ON
    ) {
        runAction("setVibrateSetting(type=$vibrateType, setting=$vibrateSetting)") {
            audioManager.setVibrateSetting(vibrateType, vibrateSetting)
        }
    }

    /**
     * Returns whether the device should vibrate for [vibrateType] (deprecated in API 16).
     */
    fun shouldVibrate(vibrateType: Int = AudioManager.VIBRATE_TYPE_RINGER): Boolean {
        return try {
            audioManager.shouldVibrate(vibrateType)
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Returns true if ramping ringer is enabled for incoming calls (API 33+).
     */
    fun isRampingRingerEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return try {
            audioManager.isRampingRingerEnabled
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Preloads system UI sound effects into memory.
     */
    fun loadSoundEffects() {
        runAction("loadSoundEffects()") {
            audioManager.loadSoundEffects()
        }
    }

    /**
     * Unloads system UI sound effects to free memory.
     */
    fun unloadSoundEffects() {
        runAction("unloadSoundEffects()") {
            audioManager.unloadSoundEffects()
        }
    }

    /**
     * Plays a system UI sound effect (e.g. [AudioManager.FX_KEY_CLICK]).
     */
    fun playSoundEffect(effectType: Int = AudioManager.FX_KEY_CLICK, volume: Float? = null) {
        runAction("playSoundEffect(effect=$effectType, vol=${volume ?: "default"})") {
            if (volume != null) {
                audioManager.playSoundEffect(effectType, volume)
            } else {
                audioManager.playSoundEffect(effectType)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Legacy Routing, Bluetooth, Headset & Call Screening
    // -------------------------------------------------------------------------

    /**
     * Legacy audio routing bitmask query for [mode] (deprecated in API 5).
     */
    fun getRouting(mode: Int = AudioManager.MODE_NORMAL): Int {
        return try {
            audioManager.getRouting(mode)
        } catch (t: Throwable) {
            0
        }
    }

    /**
     * Legacy audio routing configuration for [mode] (deprecated in API 5).
     */
    fun setRouting(mode: Int = AudioManager.MODE_NORMAL, routes: Int, mask: Int) {
        runAction("setRouting(mode=$mode, routes=$routes, mask=$mask)") {
            audioManager.setRouting(mode, routes, mask)
        }
    }

    /**
     * Returns true if A2DP Bluetooth audio routing is active (deprecated in API 26).
     */
    fun isBluetoothA2dpOn(): Boolean {
        return try {
            audioManager.isBluetoothA2dpOn
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Legacy toggle for Bluetooth A2DP routing (deprecated in API 8).
     */
    fun setBluetoothA2dpOn(on: Boolean) {
        runAction("setBluetoothA2dpOn($on)") {
            audioManager.setBluetoothA2dpOn(on)
            refreshStatus()
        }
    }

    /**
     * Returns true if the platform supports using Bluetooth SCO outside of phone calls.
     */
    fun isBluetoothScoAvailableOffCall(): Boolean {
        return try {
            audioManager.isBluetoothScoAvailableOffCall
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Returns true if a wired headset is plugged in (deprecated in API 15).
     */
    fun isWiredHeadsetOn(): Boolean {
        return try {
            audioManager.isWiredHeadsetOn
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Legacy toggle for wired headset routing (deprecated in API 15).
     */
    fun setWiredHeadsetOn(on: Boolean) {
        runAction("setWiredHeadsetOn($on)") {
            audioManager.setWiredHeadsetOn(on)
            refreshStatus()
        }
    }

    /**
     * Returns true if call screening audio mode is supported on this device (API 30+).
     */
    fun isCallScreeningModeSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            audioManager.isCallScreeningModeSupported
        } catch (t: Throwable) {
            false
        }
    }

    // -------------------------------------------------------------------------
    // Parameters, Properties & Hardware Sync
    // -------------------------------------------------------------------------

    /**
     * Queries audio hardware/HAL parameters by semicolon-delimited [keys] (deprecated).
     */
    fun getParameters(keys: String): String {
        return try {
            audioManager.getParameters(keys) ?: ""
        } catch (t: Throwable) {
            "Error: ${t.message}"
        }
    }

    /**
     * Sets audio hardware/HAL parameters using semicolon-delimited [keyValuePairs] (deprecated).
     */
    fun setParameters(keyValuePairs: String) {
        runAction("setParameters($keyValuePairs)") {
            audioManager.setParameters(keyValuePairs)
        }
    }

    /**
     * Returns the value of an [AudioManager] property such as
     * [AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE] or [AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER].
     */
    fun getProperty(propertyName: String): String? {
        return try {
            audioManager.getProperty(propertyName)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * Returns the hardware A/V sync ID for [sessionId] (API 31+).
     */
    fun getAudioHwSyncForSession(sessionId: Int): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0
        return try {
            audioManager.getAudioHwSyncForSession(sessionId)
        } catch (t: Throwable) {
            0
        }
    }

    // -------------------------------------------------------------------------
    // Direct Playback, Offload, Surround & Supported Device Types
    // -------------------------------------------------------------------------

    /**
     * Queries direct playback support for [format] and [attributes] on the active route (API 33+).
     */
    fun getDirectPlaybackSupport(
        encoding: Int = AudioFormat.ENCODING_PCM_16BIT,
        sampleRate: Int = 48000,
        channelMask: Int = AudioFormat.CHANNEL_OUT_STEREO,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return 0
        }
        return try {
            val format = buildAudioFormat(encoding, sampleRate, channelMask)
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            AudioManager.getDirectPlaybackSupport(format, attrs)
        } catch (t: Throwable) {
            0
        }
    }

    /**
     * Queries direct playback [AudioProfile]s for the given [usage] (API 33+).
     */
    fun getDirectProfilesForAttributes(usage: Int = AudioAttributes.USAGE_MEDIA): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptyList()
        return try {
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            val profiles: List<AudioProfile> = audioManager.getDirectProfilesForAttributes(attrs)
            val summaries = profiles.map { profile ->
                "fmt=${profile.format}, rates=${profile.sampleRates.joinToString()}, encap=${profile.encapsulationType}"
            }
            _state.value = _state.value.copy(directProfilesSummary = summaries)
            summaries
        } catch (t: Throwable) {
            emptyList()
        }
    }

    /**
     * Queries offload playback support level for [encoding], [sampleRate], and [usage] (API 31+, deprecated in API 33).
     */
    fun getPlaybackOffloadSupport(
        encoding: Int = AudioFormat.ENCODING_MP3,
        sampleRate: Int = 44100,
        channelMask: Int = AudioFormat.CHANNEL_OUT_STEREO,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0
        return try {
            val format = buildAudioFormat(encoding, sampleRate, channelMask)
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            AudioManager.getPlaybackOffloadSupport(format, attrs)
        } catch (t: Throwable) {
            0
        }
    }

    /**
     * Static offload playback support check (API 29+, deprecated in API 31).
     */
    fun isOffloadedPlaybackSupported(
        encoding: Int = AudioFormat.ENCODING_MP3,
        sampleRate: Int = 44100,
        channelMask: Int = AudioFormat.CHANNEL_OUT_STEREO,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val format = buildAudioFormat(encoding, sampleRate, channelMask)
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            AudioManager.isOffloadedPlaybackSupported(format, attrs)
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Returns the encoded surround sound mode (API 32+).
     */
    fun getEncodedSurroundMode(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) return -1
        return try {
            audioManager.encodedSurroundMode
        } catch (t: Throwable) {
            -1
        }
    }

    /**
     * Sets the encoded surround sound mode (API 32+).
     */
    fun setEncodedSurroundMode(mode: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
            updateStatus("setEncodedSurroundMode requires API 32+")
            return false
        }
        return try {
            val ok = audioManager.setEncodedSurroundMode(mode)
            updateStatus("setEncodedSurroundMode($mode) -> $ok")
            refreshStatus()
            ok
        } catch (t: Throwable) {
            updateStatus("setEncodedSurroundMode error: ${t.message}")
            false
        }
    }

    /**
     * Returns whether a specific surround [audioFormat] is enabled (API 32+).
     */
    fun isSurroundFormatEnabled(audioFormat: Int = AudioFormat.ENCODING_AC3): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) return false
        return try {
            audioManager.isSurroundFormatEnabled(audioFormat)
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Enables or disables a specific surround [audioFormat] (API 32+).
     */
    fun setSurroundFormatEnabled(
        audioFormat: Int = AudioFormat.ENCODING_AC3,
        enabled: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
            updateStatus("setSurroundFormatEnabled requires API 32+")
            return false
        }
        return try {
            val ok = audioManager.setSurroundFormatEnabled(audioFormat, enabled)
            updateStatus("setSurroundFormatEnabled($audioFormat, $enabled) -> $ok")
            refreshStatus()
            ok
        } catch (t: Throwable) {
            updateStatus("setSurroundFormatEnabled error: ${t.message}")
            false
        }
    }

    /**
     * Returns the set of [AudioDeviceInfo] types potentially supported by the hardware
     * for [direction] ([AudioManager.GET_DEVICES_INPUTS] or [AudioManager.GET_DEVICES_OUTPUTS]) (API 35+).
     */
    fun getSupportedDeviceTypes(direction: Int): Set<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return emptySet()
        return try {
            audioManager.getSupportedDeviceTypes(direction)
        } catch (t: Throwable) {
            emptySet()
        }
    }

    // -------------------------------------------------------------------------
    // Preferred Mixer Attributes (API 34+)
    // -------------------------------------------------------------------------

    /**
     * Returns supported [AudioMixerAttributes] for the given output [device] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun getSupportedMixerAttributes(device: AudioDeviceInfo): List<AudioMixerAttributes> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return emptyList()
        return try {
            val attrs = audioManager.getSupportedMixerAttributes(device)
            _state.value = _state.value.copy(
                supportedMixerAttributesSummary = attrs.map {
                    "rate=${it.format.sampleRate}, enc=${it.format.encoding}, behavior=${it.mixerBehavior}"
                }
            )
            attrs
        } catch (t: Throwable) {
            emptyList()
        }
    }

    /**
     * Returns the currently preferred [AudioMixerAttributes] for [usage] and [device] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun getPreferredMixerAttributes(
        device: AudioDeviceInfo,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ): AudioMixerAttributes? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return try {
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            audioManager.getPreferredMixerAttributes(attrs, device)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * Sets [mixerAttributes] as preferred for [usage] and [device] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun setPreferredMixerAttributes(
        device: AudioDeviceInfo,
        mixerAttributes: AudioMixerAttributes,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            updateStatus("setPreferredMixerAttributes requires API 34+")
            return false
        }
        return try {
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            val ok = audioManager.setPreferredMixerAttributes(attrs, device, mixerAttributes)
            updateStatus("setPreferredMixerAttributes -> $ok")
            ok
        } catch (t: Throwable) {
            updateStatus("setPreferredMixerAttributes error: ${t.message}")
            false
        }
    }

    /**
     * Clears preferred mixer attributes for [usage] and [device] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun clearPreferredMixerAttributes(
        device: AudioDeviceInfo,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            updateStatus("clearPreferredMixerAttributes requires API 34+")
            return false
        }
        return try {
            val attrs = buildAudioAttributes(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            val ok = audioManager.clearPreferredMixerAttributes(attrs, device)
            updateStatus("clearPreferredMixerAttributes -> $ok")
            ok
        } catch (t: Throwable) {
            updateStatus("clearPreferredMixerAttributes error: ${t.message}")
            false
        }
    }

    /**
     * Registers an [AudioManager.OnPreferredMixerAttributesChangedListener] (API 34+).
     */
    fun addOnPreferredMixerAttributesChangedListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            updateStatus("OnPreferredMixerAttributesChangedListener requires API 34+")
            return
        }
        if (preferredMixerListener != null) return
        try {
            val listener = AudioManager.OnPreferredMixerAttributesChangedListener { attrs, device, mixer ->
                _state.value = _state.value.copy(
                    lastMixerChangeSummary = "Changed: usage=${attrs.usage}, dev=${device.productName}, mixer=${mixer?.mixerBehavior}"
                )
            }
            audioManager.addOnPreferredMixerAttributesChangedListener(
                ContextCompat.getMainExecutor(context),
                listener
            )
            preferredMixerListener = listener
            _state.value = _state.value.copy(mixerListenerRegistered = true)
            updateStatus("Registered OnPreferredMixerAttributesChangedListener")
        } catch (t: Throwable) {
            updateStatus("addOnPreferredMixerAttributesChangedListener error: ${t.message}")
        }
    }

    /**
     * Unregisters the [AudioManager.OnPreferredMixerAttributesChangedListener] (API 34+).
     */
    fun removeOnPreferredMixerAttributesChangedListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        try {
            (preferredMixerListener as? AudioManager.OnPreferredMixerAttributesChangedListener)?.let {
                audioManager.removeOnPreferredMixerAttributesChangedListener(it)
            }
            preferredMixerListener = null
            _state.value = _state.value.copy(mixerListenerRegistered = false)
            updateStatus("Unregistered OnPreferredMixerAttributesChangedListener")
        } catch (t: Throwable) {
            updateStatus("removeOnPreferredMixerAttributesChangedListener error: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // Playback, Recording & Media Button / Remote Control Callbacks
    // -------------------------------------------------------------------------

    /**
     * Registers an [AudioManager.AudioPlaybackCallback] (API 26+).
     */
    fun registerAudioPlaybackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            updateStatus("AudioPlaybackCallback requires API 26+")
            return
        }
        if (playbackCallback != null) return
        try {
            val cb = object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    _state.value = _state.value.copy(
                        activePlaybackEvents = configs?.size ?: 0
                    )
                }
            }
            audioManager.registerAudioPlaybackCallback(cb, mainHandler)
            playbackCallback = cb
            _state.value = _state.value.copy(playbackCallbackRegistered = true)
            updateStatus("Registered AudioPlaybackCallback")
        } catch (t: Throwable) {
            updateStatus("registerAudioPlaybackCallback error: ${t.message}")
        }
    }

    /**
     * Unregisters the [AudioManager.AudioPlaybackCallback] (API 26+).
     */
    fun unregisterAudioPlaybackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            (playbackCallback as? AudioManager.AudioPlaybackCallback)?.let {
                audioManager.unregisterAudioPlaybackCallback(it)
            }
            playbackCallback = null
            _state.value = _state.value.copy(playbackCallbackRegistered = false)
            updateStatus("Unregistered AudioPlaybackCallback")
        } catch (t: Throwable) {
            updateStatus("unregisterAudioPlaybackCallback error: ${t.message}")
        }
    }

    /**
     * Registers an [AudioManager.AudioRecordingCallback] (API 24+).
     */
    fun registerAudioRecordingCallback() {
        if (recordingCallback != null) return
        try {
            val cb = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                    _state.value = _state.value.copy(
                        activeRecordingEvents = configs?.size ?: 0
                    )
                }
            }
            audioManager.registerAudioRecordingCallback(cb, mainHandler)
            recordingCallback = cb
            _state.value = _state.value.copy(recordingCallbackRegistered = true)
            updateStatus("Registered AudioRecordingCallback")
        } catch (t: Throwable) {
            updateStatus("registerAudioRecordingCallback error: ${t.message}")
        }
    }

    /**
     * Unregisters the [AudioManager.AudioRecordingCallback] (API 24+).
     */
    fun unregisterAudioRecordingCallback() {
        try {
            (recordingCallback as? AudioManager.AudioRecordingCallback)?.let {
                audioManager.unregisterAudioRecordingCallback(it)
            }
            recordingCallback = null
            _state.value = _state.value.copy(recordingCallbackRegistered = false)
            updateStatus("Unregistered AudioRecordingCallback")
        } catch (t: Throwable) {
            updateStatus("unregisterAudioRecordingCallback error: ${t.message}")
        }
    }

    /**
     * Dispatches a media [KeyEvent] (e.g. [KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE]) to [AudioManager].
     */
    fun dispatchMediaKeyEvent(keyCode: Int = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
        runAction("dispatchMediaKeyEvent(keyCode=$keyCode)") {
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }

    /**
     * Registers a legacy media button event receiver [ComponentName] (deprecated in API 21).
     */
    fun registerMediaButtonEventReceiver() {
        runAction("registerMediaButtonEventReceiver()") {
            val component = ComponentName(context.packageName, "${context.packageName}.MediaButtonReceiver")
            audioManager.registerMediaButtonEventReceiver(component)
            mediaButtonReceiverComponent = component
            _state.value = _state.value.copy(mediaButtonReceiverRegistered = true)
        }
    }

    /**
     * Unregisters the legacy media button event receiver [ComponentName] (deprecated in API 21).
     */
    fun unregisterMediaButtonEventReceiver() {
        runAction("unregisterMediaButtonEventReceiver()") {
            val component = mediaButtonReceiverComponent
                ?: ComponentName(context.packageName, "${context.packageName}.MediaButtonReceiver")
            audioManager.unregisterMediaButtonEventReceiver(component)
            mediaButtonReceiverComponent = null
            _state.value = _state.value.copy(mediaButtonReceiverRegistered = false)
        }
    }

    /**
     * Registers a legacy [android.media.RemoteControlClient] (deprecated in API 21).
     */
    @Suppress("DEPRECATION")
    fun registerRemoteControlClient() {
        runAction("registerRemoteControlClient()") {
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE
            )
            val client = android.media.RemoteControlClient(pendingIntent)
            audioManager.registerRemoteControlClient(client)
            remoteControlClient = client
            _state.value = _state.value.copy(remoteControlClientRegistered = true)
        }
    }

    /**
     * Unregisters the legacy [android.media.RemoteControlClient] (deprecated in API 21).
     */
    @Suppress("DEPRECATION")
    fun unregisterRemoteControlClient() {
        runAction("unregisterRemoteControlClient()") {
            remoteControlClient?.let { audioManager.unregisterRemoteControlClient(it) }
            remoteControlClient = null
            _state.value = _state.value.copy(remoteControlClientRegistered = false)
        }
    }

    /**
     * Registers a legacy [android.media.RemoteController] (deprecated in API 21).
     */
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    fun registerRemoteController(): Boolean {
        return try {
            val controller = android.media.RemoteController(
                context,
                object : android.media.RemoteController.OnClientUpdateListener {
                    override fun onClientChange(clearing: Boolean) {}
                    override fun onClientPlaybackStateUpdate(state: Int) {}
                    override fun onClientPlaybackStateUpdate(
                        state: Int,
                        stateChangeTimeMs: Long,
                        currentPosMs: Long,
                        speed: Float
                    ) {}
                    override fun onClientTransportControlUpdate(transportControlFlags: Int) {}
                    override fun onClientMetadataUpdate(metadataEditor: android.media.RemoteController.MetadataEditor?) {}
                }
            )
            val ok = audioManager.registerRemoteController(controller)
            remoteController = if (ok) controller else null
            _state.value = _state.value.copy(remoteControllerRegistered = ok)
            updateStatus("registerRemoteController() -> $ok")
            ok
        } catch (t: Throwable) {
            updateStatus("registerRemoteController error: ${t.message}")
            false
        }
    }

    /**
     * Unregisters the legacy [android.media.RemoteController] (deprecated in API 21).
     */
    @Suppress("DEPRECATION")
    fun unregisterRemoteController() {
        runAction("unregisterRemoteController()") {
            remoteController?.let { audioManager.unregisterRemoteController(it) }
            remoteController = null
            _state.value = _state.value.copy(remoteControllerRegistered = false)
        }
    }

    /**
     * Releases all registered callbacks and legacy receivers.
     */
    fun release() {
        unregisterAudioPlaybackCallback()
        unregisterAudioRecordingCallback()
        removeOnPreferredMixerAttributesChangedListener()
        unregisterMediaButtonEventReceiver()
        unregisterRemoteControlClient()
        unregisterRemoteController()
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun buildAudioAttributes(usage: Int, contentType: Int): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(contentType)
            .build()
    }

    private fun buildAudioFormat(encoding: Int, sampleRate: Int, channelMask: Int): AudioFormat {
        return AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .build()
    }

    private inline fun runAction(label: String, block: () -> Unit) {
        try {
            block()
            updateStatus("$label -> OK")
        } catch (t: Throwable) {
            updateStatus("$label -> Error: ${t.message}")
        }
    }

    private fun updateStatus(message: String) {
        _state.value = _state.value.copy(lastActionStatus = message)
    }
}
