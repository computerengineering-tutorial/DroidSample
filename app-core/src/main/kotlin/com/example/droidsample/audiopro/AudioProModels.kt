package com.example.droidsample.audiopro

/**
 * Configuration for a single parametric EQ band in PreEQ or PostEQ stages.
 */
data class EqBandConfig(
    val index: Int,
    val enabled: Boolean = true,
    val cutoffFrequencyHz: Float,
    val gainDb: Float = 0f,
)

/**
 * Configuration for a single Multi-Band Compressor (MBC) band.
 */
data class MbcBandConfig(
    val index: Int,
    val enabled: Boolean = true,
    val cutoffFrequencyHz: Float,
    val attackTimeMs: Float = 10f,
    val releaseTimeMs: Float = 100f,
    val ratio: Float = 2f,
    val thresholdDb: Float = -20f,
    val kneeWidthDb: Float = 4f,
    val noiseGateThresholdDb: Float = -90f,
    val expanderRatio: Float = 1f,
    val preGainDb: Float = 0f,
    val postGainDb: Float = 0f,
)

/**
 * Configuration for the output Limiter stage.
 */
data class LimiterConfig(
    val enabled: Boolean = true,
    val linkGroup: Int = 0,
    val attackTimeMs: Float = 1f,
    val releaseTimeMs: Float = 60f,
    val ratio: Float = 10f,
    val thresholdDb: Float = -2f,
    val postGainDb: Float = 0f,
)

/**
 * Full configuration snapshot for [DynamicsProcessingEngine].
 */
data class DynamicsStageConfig(
    val inGainDb: Float = 0f,
    val preEqBands: List<EqBandConfig> = defaultEqBands(),
    val mbcBands: List<MbcBandConfig> = defaultMbcBands(),
    val postEqBands: List<EqBandConfig> = defaultEqBands(),
    val limiterConfig: LimiterConfig = LimiterConfig(),
) {
    companion object {
        val DEFAULT_EQ_CUTOFFS_HZ = listOf(120f, 400f, 1200f, 4000f, 12000f)
        val DEFAULT_MBC_CUTOFFS_HZ = listOf(250f, 2500f, 16000f)

        fun defaultEqBands(): List<EqBandConfig> = DEFAULT_EQ_CUTOFFS_HZ.mapIndexed { index, cutoff ->
            EqBandConfig(index = index, enabled = true, cutoffFrequencyHz = cutoff, gainDb = 0f)
        }

        fun defaultMbcBands(): List<MbcBandConfig> = DEFAULT_MBC_CUTOFFS_HZ.mapIndexed { index, cutoff ->
            MbcBandConfig(index = index, enabled = true, cutoffFrequencyHz = cutoff)
        }
    }
}

/**
 * Diagnostic snapshot of the live [android.media.audiofx.DynamicsProcessing.Config] and channel 0 stages.
 */
data class DynamicsConfigSnapshot(
    val variant: Int,
    val preferredFrameDurationMs: Float,
    val channelInputGainDb: Float,
    val isPreEqInUse: Boolean,
    val preEqBandCount: Int,
    val isMbcInUse: Boolean,
    val mbcBandCount: Int,
    val isPostEqInUse: Boolean,
    val postEqBandCount: Int,
    val isLimiterInUse: Boolean,
    val channelPreEqEnabled: Boolean,
    val channelMbcEnabled: Boolean,
    val channelPostEqEnabled: Boolean,
    val channelLimiterEnabled: Boolean,
)

/**
 * Built-in presets for [DynamicsProcessingEngine].
 */
enum class DynamicsPreset(val label: String) {
    FLAT("Flat"),
    BASS_BOOST("Bass Boost"),
    PODCAST_VOICE("Podcast Voice"),
}

/**
 * Lifecycle state of [DynamicsProcessingEngine].
 */
sealed interface DynamicsEngineState {
    data object Idle : DynamicsEngineState
    data class Unsupported(val reason: String) : DynamicsEngineState
    data class Active(
        val audioSessionId: Int,
        val enabled: Boolean,
        val config: DynamicsStageConfig,
        val activePreset: DynamicsPreset? = null,
    ) : DynamicsEngineState
    data class Error(val message: String) : DynamicsEngineState
}

/**
 * Immersive audio capability levels reported by Android's Spatializer.
 */
enum class ImmersiveLevel(val label: String) {
    NONE("None"),
    MULTICHANNEL("Multichannel"),
    MCHAN_BED_PLUS_OBJECTS("Multichannel Bed + Objects"),
    OTHER("Other"),
}

/**
 * Spatialization check result for a specific [android.media.AudioFormat] and [android.media.AudioAttributes] pair.
 */
data class SpatialFormatCapability(
    val label: String,
    val sampleRateHz: Int,
    val channelMask: Int,
    val encoding: Int,
    val canBeSpatialized: Boolean,
)

/**
 * Snapshot of [android.media.Spatializer] capabilities and runtime state.
 */
data class SpatializerStatus(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val headTrackerAvailable: Boolean = false,
    val immersiveLevel: ImmersiveLevel = ImmersiveLevel.NONE,
    val spatializedChannelMasks: List<Int> = emptyList(),
    val compatibleFormats: List<SpatialFormatCapability> = emptyList(),
)

/**
 * State exposed by [SpatialAudioController].
 */
sealed interface SpatializerState {
    data class Unsupported(val reason: String) : SpatializerState
    data class Ready(val status: SpatializerStatus) : SpatializerState
    data class Error(val message: String) : SpatializerState
}

/**
 * Transport type for a discovered MIDI device.
 */
enum class MidiDeviceType(val label: String) {
    USB("USB"),
    VIRTUAL("Virtual"),
    BLUETOOTH("Bluetooth"),
    UNKNOWN("Unknown"),
}

/**
 * Immutable metadata for an enumerated [android.media.midi.MidiDeviceInfo].
 */
data class MidiEndpointInfo(
    val deviceId: Int,
    val name: String,
    val manufacturer: String,
    val product: String,
    val type: MidiDeviceType,
    val inputPortCount: Int,
    val outputPortCount: Int,
    val isPrivate: Boolean,
)

/**
 * Direction of a logged MIDI packet relative to this application.
 */
enum class MidiDirection {
    INCOMING,
    OUTGOING,
}

/**
 * Parsed MIDI channel voice message category.
 */
enum class MidiMessageType(val label: String) {
    NOTE_ON("Note On"),
    NOTE_OFF("Note Off"),
    CONTROL_CHANGE("Control Change"),
    PITCH_BEND("Pitch Bend"),
    PROGRAM_CHANGE("Program Change"),
    OTHER("Other"),
}

/**
 * Parsed representation of a sent or received MIDI message.
 */
data class MidiPacketLog(
    val id: Long,
    val timestampMs: Long,
    val direction: MidiDirection,
    val deviceName: String,
    val portIndex: Int,
    val channel: Int,
    val messageType: MidiMessageType,
    val data1: Int,
    val data2: Int,
    val summary: String,
    val rawHex: String,
)

/**
 * State exposed by [MidiDeviceLab].
 */
sealed interface MidiLabState {
    data class Unsupported(val reason: String) : MidiLabState
    data class Ready(
        val devices: List<MidiEndpointInfo> = emptyList(),
        val activeDeviceId: Int? = null,
        val isInputPortOpen: Boolean = false,
        val isOutputPortOpen: Boolean = false,
    ) : MidiLabState
    data class Error(val message: String) : MidiLabState
}

/**
 * Waveform types supported by [PcmSynthGenerator].
 */
enum class SynthWaveform(val label: String) {
    SINE("Sine"),
    SQUARE("Square"),
    SAWTOOTH("Sawtooth"),
    TRIANGLE("Triangle"),
    WHITE_NOISE("White Noise"),
}

/**
 * ADSR amplitude envelope parameters for [PcmSynthGenerator].
 */
data class AdsrEnvelope(
    val attackMs: Float = 15f,
    val decayMs: Float = 80f,
    val sustainLevel: Float = 0.75f,
    val releaseMs: Float = 150f,
)

/**
 * Observable runtime state of [PcmSynthGenerator].
 */
data class SynthState(
    val isPlaying: Boolean = false,
    val waveform: SynthWaveform = SynthWaveform.SINE,
    val frequencyHz: Float = 440f,
    val amplitude: Float = 0.5f,
    val envelope: AdsrEnvelope = AdsrEnvelope(),
    val audioSessionId: Int = 0,
    val sampleRateHz: Int = 48000,
    val errorMessage: String? = null,
)
