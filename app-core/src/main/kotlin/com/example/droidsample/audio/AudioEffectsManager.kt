@file:Suppress("DEPRECATION")

package com.example.droidsample.audio

import android.media.AudioFormat
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.NoiseSuppressor
import android.media.audiofx.Virtualizer
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages audio hardware and software DSP effects:
 * - Capture preprocessing: AcousticEchoCanceler (AEC), NoiseSuppressor (NS), AutomaticGainControl (AGC).
 * - Output processing: Equalizer (EQ), BassBoost, Virtualizer, LoudnessEnhancer, DynamicsProcessing.
 */
@Suppress("DEPRECATION")
class AudioEffectsManager {

    data class EffectDescriptor(
        val type: String,
        val uuid: String,
        val connectMode: String,
        val name: String,
        val implementor: String
    )

    data class EffectRuntimeInfo(
        val effectId: Int,
        val descriptor: EffectDescriptor,
        val enabled: Boolean,
        val hasControl: Boolean
    )

    data class EqualizerBandInfo(
        val bandIndex: Short,
        val centerFreqHz: Int,
        val minLevelMb: Short,
        val maxLevelMb: Short,
        val currentLevelMb: Short
    )

    data class EffectsState(
        val isAecAvailable: Boolean = false,
        val isAecEnabled: Boolean = false,
        val isNsAvailable: Boolean = false,
        val isNsEnabled: Boolean = false,
        val isAgcAvailable: Boolean = false,
        val isAgcEnabled: Boolean = false,
        val isEqualizerAvailable: Boolean = false,
        val isEqualizerEnabled: Boolean = false,
        val equalizerBands: List<EqualizerBandInfo> = emptyList(),
        val equalizerPresets: List<String> = emptyList(),
        val currentPresetIndex: Short = -1,
        val isBassBoostAvailable: Boolean = false,
        val isBassBoostEnabled: Boolean = false,
        val bassBoostStrength: Short = 0,
        val isVirtualizerAvailable: Boolean = false,
        val isVirtualizerEnabled: Boolean = false,
        val virtualizerStrength: Short = 0,
        val isLoudnessEnhancerAvailable: Boolean = false,
        val isLoudnessEnhancerEnabled: Boolean = false,
        val loudnessGainMb: Int = 0,
        val isDynamicsProcessingAvailable: Boolean = false,
        val isDynamicsProcessingEnabled: Boolean = false,
        val hasEqualizerControl: Boolean = false,
        val attachedEffectsInfo: List<EffectRuntimeInfo> = emptyList(),
        val availableSystemEffects: List<EffectDescriptor> = emptyList(),
        val diagnosticSummary: String = "",
        val lastErrorMessage: String? = null
    )

    private val _effectsState = MutableStateFlow(EffectsState())
    val effectsState: StateFlow<EffectsState> = _effectsState.asStateFlow()

    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

    init {
        scanSystemEffects()
    }

    /**
     * Scans all system-registered audio effect descriptors.
     */
    fun scanSystemEffects() {
        val descriptors = try {
            AudioEffect.queryEffects()?.map { desc ->
                EffectDescriptor(
                    type = desc.type?.toString() ?: "",
                    uuid = desc.uuid?.toString() ?: "",
                    connectMode = desc.connectMode ?: "",
                    name = desc.name ?: "Unknown Effect",
                    implementor = desc.implementor ?: "OEM"
                )
            } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }

        val aecAvailable = try { AcousticEchoCanceler.isAvailable() } catch (e: Exception) { false }
        val nsAvailable = try { NoiseSuppressor.isAvailable() } catch (e: Exception) { false }
        val agcAvailable = try { AutomaticGainControl.isAvailable() } catch (e: Exception) { false }
        val dpAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        _effectsState.value = _effectsState.value.copy(
            isAecAvailable = aecAvailable,
            isNsAvailable = nsAvailable,
            isAgcAvailable = agcAvailable,
            isDynamicsProcessingAvailable = dpAvailable,
            availableSystemEffects = descriptors
        )
    }

    /**
     * Attaches effects to a specific audio session ID (e.g. from AudioRecord or MediaPlayer).
     * Pass 0 for system-wide/output mix if supported.
     */
    fun attachToSession(sessionId: Int) {
        release()

        // 1. Acoustic Echo Canceler
        if (_effectsState.value.isAecAvailable && sessionId > 0) {
            try {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = true
                }
                _effectsState.value = _effectsState.value.copy(isAecEnabled = echoCanceler?.enabled == true)
            } catch (e: Exception) {
                // Not supported on this OEM session
            }
        }

        // 2. Noise Suppressor
        if (_effectsState.value.isNsAvailable && sessionId > 0) {
            try {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = true
                }
                _effectsState.value = _effectsState.value.copy(isNsEnabled = noiseSuppressor?.enabled == true)
            } catch (e: Exception) {
                // Not supported on this OEM session
            }
        }

        // 3. Automatic Gain Control
        if (_effectsState.value.isAgcAvailable && sessionId > 0) {
            try {
                gainControl = AutomaticGainControl.create(sessionId)?.apply {
                    enabled = true
                }
                _effectsState.value = _effectsState.value.copy(isAgcEnabled = gainControl?.enabled == true)
            } catch (e: Exception) {
                // Not supported on this OEM session
            }
        }

        // 4. Equalizer
        try {
            val eq = Equalizer(0, sessionId).apply {
                setControlStatusListener { _, controlGranted ->
                    _effectsState.value = _effectsState.value.copy(hasEqualizerControl = controlGranted)
                    refreshAttachedEffectMetadata()
                }
                setEnableStatusListener { _, isEnabled ->
                    _effectsState.value = _effectsState.value.copy(isEqualizerEnabled = isEnabled)
                    refreshAttachedEffectMetadata()
                }
                setParameterListener { _, _, param1, _, _ ->
                    _effectsState.value = _effectsState.value.copy(
                        diagnosticSummary = "EQ param changed (p1=$param1)"
                    )
                }
                enabled = true
            }
            equalizer = eq

            val bands = mutableListOf<EqualizerBandInfo>()
            val numBands = eq.numberOfBands
            val levelRange = eq.bandLevelRange // [minMb, maxMb]

            for (b in 0 until numBands) {
                val bandIndex = b.toShort()
                val centerFreq = eq.getCenterFreq(bandIndex) / 1000 // Convert mHz to Hz
                val currentLevel = eq.getBandLevel(bandIndex)
                bands.add(
                    EqualizerBandInfo(
                        bandIndex = bandIndex,
                        centerFreqHz = centerFreq,
                        minLevelMb = levelRange[0],
                        maxLevelMb = levelRange[1],
                        currentLevelMb = currentLevel
                    )
                )
            }

            val presets = mutableListOf<String>()
            val numPresets = eq.numberOfPresets
            for (p in 0 until numPresets) {
                presets.add(eq.getPresetName(p.toShort()))
            }

            _effectsState.value = _effectsState.value.copy(
                isEqualizerAvailable = true,
                isEqualizerEnabled = eq.enabled,
                hasEqualizerControl = eq.hasControl(),
                equalizerBands = bands,
                equalizerPresets = presets,
                currentPresetIndex = eq.currentPreset
            )
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(isEqualizerAvailable = false)
        }

        // 5. Bass Boost
        try {
            val bb = BassBoost(0, sessionId).apply {
                setParameterListener { _, _, param, value ->
                    _effectsState.value = _effectsState.value.copy(
                        diagnosticSummary = "BassBoost param=$param val=$value"
                    )
                }
                if (strengthSupported) {
                    setStrength(500.toShort()) // 50%
                }
                enabled = true
            }
            bassBoost = bb
            _effectsState.value = _effectsState.value.copy(
                isBassBoostAvailable = bb.strengthSupported,
                isBassBoostEnabled = bb.enabled,
                bassBoostStrength = bb.roundedStrength
            )
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(isBassBoostAvailable = false)
        }

        // 6. Virtualizer
        try {
            val virt = Virtualizer(0, sessionId).apply {
                setParameterListener { _, _, param, value ->
                    _effectsState.value = _effectsState.value.copy(
                        diagnosticSummary = "Virtualizer param=$param val=$value"
                    )
                }
                if (strengthSupported) {
                    setStrength(500.toShort())
                }
                enabled = true
            }
            virtualizer = virt
            _effectsState.value = _effectsState.value.copy(
                isVirtualizerAvailable = virt.strengthSupported,
                isVirtualizerEnabled = virt.enabled,
                virtualizerStrength = virt.roundedStrength
            )
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(isVirtualizerAvailable = false)
        }

        // 7. Loudness Enhancer
        try {
            val le = LoudnessEnhancer(sessionId).apply {
                setTargetGain(100) // 1 dB
                enabled = true
            }
            loudnessEnhancer = le
            _effectsState.value = _effectsState.value.copy(
                isLoudnessEnhancerAvailable = true,
                isLoudnessEnhancerEnabled = le.enabled,
                loudnessGainMb = 100
            )
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(isLoudnessEnhancerAvailable = false)
        }

        // 8. Dynamics Processing (API 28+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val dp = DynamicsProcessing(sessionId).apply {
                    enabled = true
                }
                dynamicsProcessing = dp
                _effectsState.value = _effectsState.value.copy(
                    isDynamicsProcessingEnabled = dp.enabled
                )
            } catch (e: Exception) {
                // Not supported
            }
        }

        refreshAttachedEffectMetadata()
    }

    /**
     * Inspects runtime metadata (`id`, `descriptor`, `enabled`, `hasControl`) for a single [AudioEffect].
     */
    fun getEffectRuntimeInfo(effect: AudioEffect?): EffectRuntimeInfo? {
        if (effect == null) return null
        return try {
            val desc = effect.descriptor
            EffectRuntimeInfo(
                effectId = effect.id,
                descriptor = EffectDescriptor(
                    type = desc.type?.toString() ?: "",
                    uuid = desc.uuid?.toString() ?: "",
                    connectMode = desc.connectMode ?: "",
                    name = desc.name ?: "Unknown Effect",
                    implementor = desc.implementor ?: "OEM"
                ),
                enabled = effect.enabled,
                hasControl = effect.hasControl()
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Refreshes runtime metadata for all currently attached [AudioEffect] instances.
     */
    fun refreshAttachedEffectMetadata() {
        val attached = listOfNotNull(
            echoCanceler,
            noiseSuppressor,
            gainControl,
            equalizer,
            bassBoost,
            virtualizer,
            loudnessEnhancer,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) dynamicsProcessing else null
        ).mapNotNull { getEffectRuntimeInfo(it) }

        _effectsState.value = _effectsState.value.copy(
            attachedEffectsInfo = attached,
            hasEqualizerControl = equalizer?.let {
                try { it.hasControl() } catch (e: Exception) { false }
            } ?: false
        )
    }

    fun setAecEnabled(enabled: Boolean) {
        try {
            echoCanceler?.enabled = enabled
            _effectsState.value = _effectsState.value.copy(isAecEnabled = echoCanceler?.enabled ?: false)
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setNsEnabled(enabled: Boolean) {
        try {
            noiseSuppressor?.enabled = enabled
            _effectsState.value = _effectsState.value.copy(isNsEnabled = noiseSuppressor?.enabled ?: false)
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setAgcEnabled(enabled: Boolean) {
        try {
            gainControl?.enabled = enabled
            _effectsState.value = _effectsState.value.copy(isAgcEnabled = gainControl?.enabled ?: false)
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setEqualizerBandLevel(bandIndex: Short, levelMb: Short) {
        try {
            equalizer?.setBandLevel(bandIndex, levelMb)
            val updatedBands = _effectsState.value.equalizerBands.map {
                if (it.bandIndex == bandIndex) it.copy(currentLevelMb = levelMb) else it
            }
            _effectsState.value = _effectsState.value.copy(
                equalizerBands = updatedBands,
                currentPresetIndex = -1 // custom
            )
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setEqualizerPreset(presetIndex: Short) {
        try {
            equalizer?.usePreset(presetIndex)
            val bands = _effectsState.value.equalizerBands.map {
                val lvl = equalizer?.getBandLevel(it.bandIndex) ?: it.currentLevelMb
                it.copy(currentLevelMb = lvl)
            }
            _effectsState.value = _effectsState.value.copy(
                equalizerBands = bands,
                currentPresetIndex = presetIndex
            )
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setBassBoostStrength(strength: Short) {
        try {
            bassBoost?.setStrength(strength)
            _effectsState.value = _effectsState.value.copy(bassBoostStrength = bassBoost?.roundedStrength ?: strength)
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setVirtualizerStrength(strength: Short) {
        try {
            virtualizer?.setStrength(strength)
            _effectsState.value = _effectsState.value.copy(virtualizerStrength = virtualizer?.roundedStrength ?: strength)
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    fun setLoudnessGainMb(gainMb: Int) {
        try {
            loudnessEnhancer?.setTargetGain(gainMb)
            _effectsState.value = _effectsState.value.copy(loudnessGainMb = gainMb)
        } catch (e: Exception) {
            _effectsState.value = _effectsState.value.copy(lastErrorMessage = e.message)
        }
    }

    /**
     * Inspects and round-trips [Equalizer.Settings], [BassBoost.Settings], [Virtualizer.Settings],
     * [Equalizer.getBand], [Equalizer.getBandFreqRange], [Virtualizer.canVirtualize],
     * [Virtualizer.getSpeakerAngles], [Virtualizer.getVirtualizationMode], and [LoudnessEnhancer.getTargetGain].
     */
    fun runEffectsDiagnostics(forceBinaural: Boolean = false): String {
        val parts = mutableListOf<String>()
        equalizer?.let { eq ->
            runCatching {
                val band1k = eq.getBand(1_000_000)
                val range = eq.getBandFreqRange(0)
                val props = eq.properties
                eq.properties = props
                parts.add("EQ(band@1kHz=$band1k, b0=${range.firstOrNull()}..${range.lastOrNull()}mHz, preset=${props.curPreset})")
            }
        }
        bassBoost?.let { bb ->
            runCatching {
                val props = bb.properties
                bb.properties = props
                parts.add("BassBoost(str=${props.strength})")
            }
        }
        virtualizer?.let { virt ->
            runCatching {
                val mode = virt.virtualizationMode
                val canVirt = virt.canVirtualize(AudioFormat.CHANNEL_OUT_STEREO, Virtualizer.VIRTUALIZATION_MODE_BINAURAL)
                val angles = IntArray(6)
                val hasAngles = virt.getSpeakerAngles(AudioFormat.CHANNEL_OUT_STEREO, Virtualizer.VIRTUALIZATION_MODE_BINAURAL, angles)
                if (forceBinaural) {
                    virt.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_BINAURAL)
                }
                val props = virt.properties
                virt.properties = props
                parts.add("Virt(mode=$mode, canBinaural=$canVirt, angles=$hasAngles, str=${props.strength})")
            }
        }
        loudnessEnhancer?.let { le ->
            runCatching {
                val target = le.targetGain
                parts.add("Loudness(gain=${target}mB, param=${LoudnessEnhancer.PARAM_TARGET_GAIN_MB})")
            }
        }
        val summary = if (parts.isEmpty()) "No active effects attached" else parts.joinToString(" • ")
        _effectsState.value = _effectsState.value.copy(diagnosticSummary = summary)
        return summary
    }

    fun release() {
        try { echoCanceler?.release() } catch (e: Exception) {}
        try { noiseSuppressor?.release() } catch (e: Exception) {}
        try { gainControl?.release() } catch (e: Exception) {}
        try { equalizer?.release() } catch (e: Exception) {}
        try { bassBoost?.release() } catch (e: Exception) {}
        try { virtualizer?.release() } catch (e: Exception) {}
        try { loudnessEnhancer?.release() } catch (e: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { dynamicsProcessing?.release() } catch (e: Exception) {}
        }
        echoCanceler = null
        noiseSuppressor = null
        gainControl = null
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        dynamicsProcessing = null
        _effectsState.value = _effectsState.value.copy(
            attachedEffectsInfo = emptyList(),
            hasEqualizerControl = false
        )
    }

    companion object {
        /**
         * Maps an [AudioEffect] type UUID string to a human-readable effect category.
         */
        fun classifyEffectType(typeUuid: String): String {
            val normalized = typeUuid.lowercase()
            return when {
                normalized == AudioEffect.EFFECT_TYPE_AEC.toString() -> "Acoustic Echo Canceler"
                normalized == AudioEffect.EFFECT_TYPE_AGC.toString() -> "Automatic Gain Control"
                normalized == AudioEffect.EFFECT_TYPE_NS.toString() -> "Noise Suppressor"
                normalized == AudioEffect.EFFECT_TYPE_EQUALIZER.toString() -> "Equalizer"
                normalized == AudioEffect.EFFECT_TYPE_BASS_BOOST.toString() -> "Bass Boost"
                normalized == AudioEffect.EFFECT_TYPE_VIRTUALIZER.toString() -> "Virtualizer"
                normalized == AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER.toString() -> "Loudness Enhancer"
                normalized == AudioEffect.EFFECT_TYPE_ENV_REVERB.toString() -> "Environmental Reverb"
                normalized == AudioEffect.EFFECT_TYPE_PRESET_REVERB.toString() -> "Preset Reverb"
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    normalized == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING.toString() -> "Dynamics Processing"
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    normalized == AudioEffect.EFFECT_TYPE_HAPTIC_GENERATOR.toString() -> "Haptic Generator"
                else -> "Custom Effect ($typeUuid)"
            }
        }

        /**
         * Maps an [AudioEffect] connect mode constant to a readable label.
         */
        fun classifyConnectMode(connectMode: String): String {
            return when (connectMode) {
                AudioEffect.EFFECT_INSERT -> "Insert"
                AudioEffect.EFFECT_AUXILIARY -> "Auxiliary"
                AudioEffect.EFFECT_PRE_PROCESSING -> "Pre-Processing"
                AudioEffect.EFFECT_POST_PROCESSING -> "Post-Processing"
                else -> connectMode.ifBlank { "Unknown" }
            }
        }

        /**
         * Translates an [AudioEffect] status code to a diagnostic string.
         */
        fun formatEffectStatus(statusCode: Int): String {
            return when (statusCode) {
                AudioEffect.SUCCESS -> "SUCCESS"
                AudioEffect.ALREADY_EXISTS -> "ALREADY_EXISTS"
                AudioEffect.ERROR_NO_INIT -> "ERROR_NO_INIT"
                AudioEffect.ERROR_BAD_VALUE -> "ERROR_BAD_VALUE"
                AudioEffect.ERROR_INVALID_OPERATION -> "ERROR_INVALID_OPERATION"
                AudioEffect.ERROR_NO_MEMORY -> "ERROR_NO_MEMORY"
                AudioEffect.ERROR_DEAD_OBJECT -> "ERROR_DEAD_OBJECT"
                AudioEffect.ERROR -> "ERROR"
                else -> "UNKNOWN ($statusCode)"
            }
        }
    }
}
