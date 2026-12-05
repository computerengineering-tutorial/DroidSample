package com.example.droidsample.audiopro

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time [AudioTrack] low-latency PCM synthesizer generating [SynthWaveform] tones
 * with an ADSR amplitude envelope and exposed `audioSessionId` for [DynamicsProcessingEngine].
 */
class PcmSynthGenerator(
    private val sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
) {
    private enum class EnvelopeStage {
        IDLE,
        ATTACK,
        DECAY,
        SUSTAIN,
        RELEASE,
    }

    private val _state = MutableStateFlow(SynthState(sampleRateHz = sampleRateHz))
    val state: StateFlow<SynthState> = _state.asStateFlow()

    @Volatile
    private var currentWaveform: SynthWaveform = SynthWaveform.SINE

    @Volatile
    private var currentFrequencyHz: Float = 440f

    @Volatile
    private var currentAmplitude: Float = 0.5f

    @Volatile
    private var currentEnvelope: AdsrEnvelope = AdsrEnvelope()

    @Volatile
    private var gateOpen: Boolean = false

    @Volatile
    private var envelopeStage: EnvelopeStage = EnvelopeStage.IDLE

    private val isRunning = AtomicBoolean(false)
    private var audioTrack: AudioTrack? = null
    private var renderThread: Thread? = null

    /**
     * Current [AudioTrack.getAudioSessionId] or `0` if the track has not been initialized yet.
     */
    val audioSessionId: Int
        get() = audioTrack?.audioSessionId ?: _state.value.audioSessionId

    /**
     * Ensures the underlying [AudioTrack] is allocated so callers can inspect [audioSessionId]
     * and attach [DynamicsProcessingEngine] even before playback begins.
     */
    fun prepare(): Result<Int> = runCatching {
        val track = ensureAudioTrack()
        track.audioSessionId
    }.onFailure { throwable ->
        _state.value = _state.value.copy(
            errorMessage = throwable.message ?: "Failed to prepare AudioTrack",
        )
    }

    /**
     * Starts continuous synthesis with the specified parameters.
     */
    fun startTone(
        waveform: SynthWaveform = currentWaveform,
        frequencyHz: Float = currentFrequencyHz,
        amplitude: Float = currentAmplitude,
        envelope: AdsrEnvelope = currentEnvelope,
    ): Result<Int> {
        currentWaveform = waveform
        currentFrequencyHz = frequencyHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        currentAmplitude = amplitude.coerceIn(0f, 1f)
        currentEnvelope = envelope
        gateOpen = true
        envelopeStage = EnvelopeStage.ATTACK

        return startEngineIfNeeded()
    }

    /**
     * Triggers a note-on event at [frequencyHz] using the current waveform and ADSR envelope.
     */
    fun noteOn(
        frequencyHz: Float,
        amplitude: Float = currentAmplitude,
    ): Result<Int> {
        currentFrequencyHz = frequencyHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        currentAmplitude = amplitude.coerceIn(0f, 1f)
        gateOpen = true
        envelopeStage = EnvelopeStage.ATTACK
        return startEngineIfNeeded()
    }

    /**
     * Triggers the ADSR release phase; playback stays smooth until the envelope reaches zero.
     */
    fun noteOff() {
        gateOpen = false
        if (envelopeStage != EnvelopeStage.IDLE) {
            envelopeStage = EnvelopeStage.RELEASE
        }
        _state.value = _state.value.copy(isPlaying = false)
    }

    /**
     * Updates the active [SynthWaveform] in real time.
     */
    fun setWaveform(waveform: SynthWaveform) {
        currentWaveform = waveform
        _state.value = _state.value.copy(waveform = waveform)
    }

    /**
     * Updates the oscillator frequency in Hz in real time without phase reset clicks.
     */
    fun setFrequency(frequencyHz: Float) {
        val clamped = frequencyHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        currentFrequencyHz = clamped
        _state.value = _state.value.copy(frequencyHz = clamped)
    }

    /**
     * Updates the output amplitude in `[0f, 1f]` in real time.
     */
    fun setAmplitude(amplitude: Float) {
        val clamped = amplitude.coerceIn(0f, 1f)
        currentAmplitude = clamped
        _state.value = _state.value.copy(amplitude = clamped)
    }

    /**
     * Updates the ADSR envelope parameters in real time.
     */
    fun setEnvelope(envelope: AdsrEnvelope) {
        currentEnvelope = envelope
        _state.value = _state.value.copy(envelope = envelope)
    }

    /**
     * Immediately halts the synthesis thread and pauses/flushes the [AudioTrack].
     */
    fun stop() {
        gateOpen = false
        envelopeStage = EnvelopeStage.IDLE
        isRunning.set(false)
        renderThread?.join(500)
        renderThread = null

        runCatching {
            audioTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
                track.flush()
            }
        }
        _state.value = _state.value.copy(isPlaying = false)
    }

    /**
     * Stops playback and releases the underlying [AudioTrack].
     */
    fun release() {
        stop()
        runCatching { audioTrack?.release() }
        audioTrack = null
        _state.value = _state.value.copy(isPlaying = false, audioSessionId = 0)
    }

    private fun startEngineIfNeeded(): Result<Int> = runCatching {
        val track = ensureAudioTrack()
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
            track.play()
        }

        if (isRunning.compareAndSet(false, true)) {
            val thread = Thread(
                { runRenderLoop(track) },
                "PcmSynthRenderThread",
            )
            renderThread = thread
            thread.start()
        }

        _state.value = SynthState(
            isPlaying = true,
            waveform = currentWaveform,
            frequencyHz = currentFrequencyHz,
            amplitude = currentAmplitude,
            envelope = currentEnvelope,
            audioSessionId = track.audioSessionId,
            sampleRateHz = sampleRateHz,
            errorMessage = null,
        )
        track.audioSessionId
    }.onFailure { throwable ->
        isRunning.set(false)
        _state.value = _state.value.copy(
            isPlaying = false,
            errorMessage = throwable.message ?: "Failed to start PcmSynthGenerator",
        )
    }

    private fun ensureAudioTrack(): AudioTrack {
        audioTrack?.let { return it }

        val minBufferBytes = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(DEFAULT_FRAME_COUNT * 2)

        val bufferSizeBytes = (minBufferBytes * 2).coerceAtLeast(DEFAULT_FRAME_COUNT * 4)

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRateHz)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val builder = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSizeBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val track = builder.build()
        audioTrack = track
        _state.value = _state.value.copy(audioSessionId = track.audioSessionId)
        return track
    }

    private fun runRenderLoop(track: AudioTrack) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)

        val buffer = ShortArray(DEFAULT_FRAME_COUNT)
        var phase = 0.0
        var envLevel = 0.0f
        val random = Random.Default

        while (isRunning.get()) {
            val waveform = currentWaveform
            val freq = currentFrequencyHz
            val amp = currentAmplitude
            val env = currentEnvelope
            val phaseIncrement = freq.toDouble() / sampleRateHz.toDouble()

            val attackStep = stepForMs(env.attackMs)
            val decayStep = stepForMs(env.decayMs)
            val releaseStep = stepForMs(env.releaseMs)
            val sustain = env.sustainLevel.coerceIn(0f, 1f)

            for (i in buffer.indices) {
                if (gateOpen && envelopeStage == EnvelopeStage.IDLE) {
                    envelopeStage = EnvelopeStage.ATTACK
                } else if (!gateOpen && envelopeStage != EnvelopeStage.IDLE && envelopeStage != EnvelopeStage.RELEASE) {
                    envelopeStage = EnvelopeStage.RELEASE
                }

                envLevel = when (envelopeStage) {
                    EnvelopeStage.IDLE -> 0f
                    EnvelopeStage.ATTACK -> {
                        val next = envLevel + attackStep
                        if (next >= 1f) {
                            envelopeStage = EnvelopeStage.DECAY
                            1f
                        } else {
                            next
                        }
                    }
                    EnvelopeStage.DECAY -> {
                        val next = envLevel - decayStep * (1f - sustain).coerceAtLeast(0.001f)
                        if (next <= sustain) {
                            envelopeStage = EnvelopeStage.SUSTAIN
                            sustain
                        } else {
                            next
                        }
                    }
                    EnvelopeStage.SUSTAIN -> sustain
                    EnvelopeStage.RELEASE -> {
                        val next = envLevel - releaseStep
                        if (next <= 0f) {
                            envelopeStage = EnvelopeStage.IDLE
                            0f
                        } else {
                            next
                        }
                    }
                }

                val rawSample = sampleOscillator(waveform, phase, random)
                val scaled = (rawSample * amp * envLevel * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                buffer[i] = scaled.toShort()

                phase += phaseIncrement
                if (phase >= 1.0) {
                    phase -= 1.0
                }
            }

            val written = track.write(buffer, 0, buffer.size)
            if (written < 0) {
                break
            }
        }
    }

    private fun stepForMs(durationMs: Float): Float {
        val clampedMs = durationMs.coerceAtLeast(1f)
        val totalSamples = (clampedMs / 1000f) * sampleRateHz.toFloat()
        return (1f / totalSamples).coerceIn(0.00001f, 1f)
    }

    private fun sampleOscillator(
        waveform: SynthWaveform,
        phase: Double,
        random: Random,
    ): Double = when (waveform) {
        SynthWaveform.SINE -> sin(TWO_PI * phase)
        SynthWaveform.SQUARE -> if (phase < 0.5) 1.0 else -1.0
        SynthWaveform.SAWTOOTH -> 2.0 * phase - 1.0
        SynthWaveform.TRIANGLE -> 1.0 - 4.0 * abs(phase - 0.5)
        SynthWaveform.WHITE_NOISE -> random.nextDouble(-1.0, 1.0)
    }

    companion object {
        private const val DEFAULT_SAMPLE_RATE_HZ = 48_000
        private const val DEFAULT_FRAME_COUNT = 256
        private const val MIN_FREQ_HZ = 20f
        private const val MAX_FREQ_HZ = 20_000f
        private const val TWO_PI = 2.0 * PI
    }
}
