package com.example.droidsample.audiopro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMetadataReadMap
import android.media.AudioPresentation
import android.media.AudioRouting
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.media.PlaybackParams
import android.media.VolumeShaper
import android.media.metrics.LogSessionId
import android.media.metrics.MediaMetricsManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import kotlin.math.PI
import kotlin.math.sin

/**
 * Snapshot of [AudioTrackExtendedLab] state, telemetry, and callback logs.
 */
data class AudioTrackLabState(
    val isInitialized: Boolean = false,
    val isStaticMode: Boolean = false,
    val playState: Int = AudioTrack.PLAYSTATE_STOPPED,
    val trackState: Int = AudioTrack.STATE_UNINITIALIZED,
    val sampleRateHz: Int = 48_000,
    val audioFormat: Int = AudioFormat.ENCODING_PCM_16BIT,
    val channelCount: Int = 1,
    val channelConfiguration: Int = AudioFormat.CHANNEL_OUT_MONO,
    val bufferSizeInFrames: Int = 0,
    val bufferCapacityInFrames: Int = 0,
    val playbackHeadPosition: Int = 0,
    val playbackRate: Int = 48_000,
    val underrunCount: Int = 0,
    val notificationMarkerPosition: Int = 0,
    val positionNotificationPeriod: Int = 0,
    val performanceMode: Int = -1,
    val streamType: Int = AudioManager.STREAM_MUSIC,
    val minVolume: Float = 0f,
    val maxVolume: Float = 1f,
    val nativeOutputSampleRate: Int = 48_000,
    val isDirectPlaybackSupported: Boolean = false,
    val isOffloadedPlayback: Boolean = false,
    val offloadDelay: Int = 0,
    val offloadPadding: Int = 0,
    val startThresholdInFrames: Int = 0,
    val dualMonoMode: Int = 0,
    val audioDescriptionMixLeveldB: Float = Float.NEGATIVE_INFINITY,
    val logSessionId: String = "none",
    val preferredDeviceName: String = "Default",
    val routedDeviceName: String = "Unknown",
    val routedDevicesSummary: String = "N/A",
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val timestampSummary: String = "Not queried",
    val metricsSummary: String = "Not queried",
    val audioAttributesSummary: String = "Not queried",
    val routingListenerRegistered: Boolean = false,
    val codecListenerRegistered: Boolean = false,
    val streamCallbackRegistered: Boolean = false,
    val positionListenerRegistered: Boolean = false,
    val lastResult: String = "Ready",
    val eventLogs: List<String> = emptyList(),
)

/**
 * Comprehensive lab wrapping [AudioTrack] inspection, configuration, volume shaping,
 * routing, offload, static buffer, and callback APIs across API levels 24..36.
 */
class AudioTrackExtendedLab(
    private val context: Context,
) {
    private val _state = MutableStateFlow(AudioTrackLabState())
    val state: StateFlow<AudioTrackLabState> = _state.asStateFlow()

    private var audioTrack: AudioTrack? = null
    private var volumeShaper: VolumeShaper? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }

    private val routingListener = AudioRouting.OnRoutingChangedListener { router ->
        val deviceName = router?.routedDevice?.productName?.toString() ?: "Unknown"
        appendLog("RoutingChanged -> $deviceName")
        refreshTelemetry()
    }

    private val positionUpdateListener = object : AudioTrack.OnPlaybackPositionUpdateListener {
        override fun onMarkerReached(track: AudioTrack?) {
            appendLog("MarkerReached @ ${track?.playbackHeadPosition ?: -1}")
        }

        override fun onPeriodicNotification(track: AudioTrack?) {
            appendLog("PeriodicNotification @ ${track?.playbackHeadPosition ?: -1}")
        }
    }

    private var codecFormatListener: AudioTrack.OnCodecFormatChangedListener? = null
    private var streamEventCallback: AudioTrack.StreamEventCallback? = null

    /**
     * Creates (or recreates) the managed [AudioTrack] in either [AudioTrack.MODE_STATIC]
     * or [AudioTrack.MODE_STREAM].
     */
    fun initializeTrack(staticMode: Boolean = false, sampleRateHz: Int = DEFAULT_SAMPLE_RATE): Result<String> =
        runCatching {
            releaseTrackOnly()

            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRateHz,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(DEFAULT_FRAME_COUNT * 2)

            val staticSamples = ShortArray(sampleRateHz) { index ->
                val phase = (2.0 * PI * 440.0 * index) / sampleRateHz
                (sin(phase) * 0.25 * Short.MAX_VALUE).toInt().toShort()
            }
            val bufferSizeBytes = if (staticMode) {
                staticSamples.size * 2
            } else {
                (minBufBytes * 2).coerceAtLeast(DEFAULT_FRAME_COUNT * 4)
            }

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
                .setTransferMode(if (staticMode) AudioTrack.MODE_STATIC else AudioTrack.MODE_STREAM)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }

            val track = builder.build()
            if (staticMode) {
                track.write(staticSamples, 0, staticSamples.size)
            }
            audioTrack = track
            _state.value = _state.value.copy(
                isInitialized = true,
                isStaticMode = staticMode,
                routingListenerRegistered = false,
                codecListenerRegistered = false,
                streamCallbackRegistered = false,
                positionListenerRegistered = false,
            )
            refreshTelemetry()
            val modeLabel = if (staticMode) "MODE_STATIC" else "MODE_STREAM"
            val msg = "Initialized AudioTrack ($modeLabel, session=${track.audioSessionId})"
            setResult(msg)
            msg
        }.onFailure { setResult("initializeTrack failed: ${it.message}") }

    /**
     * Starts or resumes playback on the managed [AudioTrack].
     */
    fun play(): Result<String> = withTrack { track ->
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
            track.play()
        }
        refreshTelemetry()
        "Playback started"
    }

    /**
     * Pauses playback on the managed [AudioTrack].
     */
    fun pause(): Result<String> = withTrack { track ->
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
            track.pause()
        }
        refreshTelemetry()
        "Playback paused"
    }

    /**
     * Stops playback on the managed [AudioTrack].
     */
    fun stop(): Result<String> = withTrack { track ->
        track.stop()
        refreshTelemetry()
        "Playback stopped"
    }

    /**
     * Reloads static PCM data when operating in [AudioTrack.MODE_STATIC].
     */
    fun reloadStaticData(): Result<Int> = withTrack { track ->
        val code = track.reloadStaticData()
        refreshTelemetry()
        setResult("reloadStaticData() -> $code")
        code
    }

    /**
     * Queries static and instance telemetry across all available [AudioTrack] getters.
     */
    fun refreshTelemetry(): Result<AudioTrackLabState> = runCatching {
        val minVol = getMinVolume()
        val maxVol = getMaxVolume()
        val nativeRate = getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
        val directSupported = isDirectPlaybackSupported()

        val track = audioTrack
        if (track == null) {
            val updated = _state.value.copy(
                isInitialized = false,
                minVolume = minVol,
                maxVolume = maxVol,
                nativeOutputSampleRate = nativeRate,
                isDirectPlaybackSupported = directSupported,
            )
            _state.value = updated
            return@runCatching updated
        }

        val params = runCatching { getPlaybackParams().getOrNull() }.getOrNull()
        val routed = getRoutedDevice().getOrNull()
        val preferred = getPreferredDevice().getOrNull()
        val routedList = getRoutedDevices().getOrNull().orEmpty()
        val attrs = getAudioAttributes().getOrNull()
        val attrsSummary = if (attrs != null) {
            "usage=${attrs.usage}, content=${attrs.contentType}"
        } else {
            "API < 29 or N/A"
        }

        val updated = _state.value.copy(
            isInitialized = true,
            playState = runCatching { track.playState }.getOrDefault(AudioTrack.PLAYSTATE_STOPPED),
            trackState = getState().getOrDefault(AudioTrack.STATE_UNINITIALIZED),
            sampleRateHz = getSampleRate().getOrDefault(0),
            audioFormat = getAudioFormat().getOrDefault(0),
            channelCount = getChannelCount().getOrDefault(0),
            channelConfiguration = getChannelConfiguration().getOrDefault(0),
            bufferSizeInFrames = getBufferSizeInFrames().getOrDefault(0),
            bufferCapacityInFrames = getBufferCapacityInFrames().getOrDefault(0),
            playbackHeadPosition = getPlaybackHeadPosition().getOrDefault(0),
            playbackRate = getPlaybackRate().getOrDefault(0),
            underrunCount = getUnderrunCount().getOrDefault(0),
            notificationMarkerPosition = getNotificationMarkerPosition().getOrDefault(0),
            positionNotificationPeriod = getPositionNotificationPeriod().getOrDefault(0),
            performanceMode = getPerformanceMode().getOrDefault(-1),
            streamType = getStreamType().getOrDefault(AudioManager.STREAM_MUSIC),
            minVolume = minVol,
            maxVolume = maxVol,
            nativeOutputSampleRate = nativeRate,
            isDirectPlaybackSupported = directSupported,
            isOffloadedPlayback = isOffloadedPlayback().getOrDefault(false),
            offloadDelay = getOffloadDelay().getOrDefault(0),
            offloadPadding = getOffloadPadding().getOrDefault(0),
            startThresholdInFrames = getStartThresholdInFrames().getOrDefault(0),
            dualMonoMode = getDualMonoMode().getOrDefault(0),
            audioDescriptionMixLeveldB = getAudioDescriptionMixLeveldB().getOrDefault(Float.NEGATIVE_INFINITY),
            logSessionId = getLogSessionIdSummary().getOrDefault("API < 31"),
            preferredDeviceName = preferred?.productName?.toString() ?: "Default",
            routedDeviceName = routed?.productName?.toString() ?: "None",
            routedDevicesSummary = if (routedList.isEmpty()) {
                "N/A (API < 36 or none)"
            } else {
                routedList.joinToString { it.productName.toString() }
            },
            playbackSpeed = params?.speed ?: 1.0f,
            playbackPitch = params?.pitch ?: 1.0f,
            audioAttributesSummary = attrsSummary,
        )
        _state.value = updated
        updated
    }

    // ---- Static AudioTrack Queries ----

    /** Returns [AudioTrack.getMinVolume]. */
    fun getMinVolume(): Float = runCatching { AudioTrack.getMinVolume() }.getOrDefault(0f)

    /** Returns [AudioTrack.getMaxVolume]. */
    fun getMaxVolume(): Float = runCatching { AudioTrack.getMaxVolume() }.getOrDefault(1f)

    /** Returns [AudioTrack.getNativeOutputSampleRate] for [streamType]. */
    fun getNativeOutputSampleRate(streamType: Int = AudioManager.STREAM_MUSIC): Int =
        runCatching { AudioTrack.getNativeOutputSampleRate(streamType) }.getOrDefault(DEFAULT_SAMPLE_RATE)

    /** Checks [AudioTrack.isDirectPlaybackSupported] (API 29+). */
    fun isDirectPlaybackSupported(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE,
        encoding: Int = AudioFormat.ENCODING_PCM_16BIT,
        channelMask: Int = AudioFormat.CHANNEL_OUT_STEREO,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRateHz)
                .setEncoding(encoding)
                .setChannelMask(channelMask)
                .build()
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            @Suppress("DEPRECATION")
            AudioTrack.isDirectPlaybackSupported(format, attributes)
        }.getOrDefault(false)
    }

    // ---- Instance Getters ----

    /** Returns [AudioTrack.getAudioAttributes] (API 29+). */
    fun getAudioAttributes(): Result<AudioAttributes?> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            track.audioAttributes
        } else {
            null
        }
    }

    /** Returns [AudioTrack.getAudioDescriptionMixLeveldB] (API 30+). */
    fun getAudioDescriptionMixLeveldB(): Result<Float> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            track.audioDescriptionMixLeveldB
        } else {
            Float.NEGATIVE_INFINITY
        }
    }

    /** Returns [AudioTrack.getAudioFormat]. */
    fun getAudioFormat(): Result<Int> = withTrack { it.audioFormat }

    /** Returns [AudioTrack.getBufferCapacityInFrames]. */
    fun getBufferCapacityInFrames(): Result<Int> = withTrack { it.bufferCapacityInFrames }

    /** Returns [AudioTrack.getBufferSizeInFrames]. */
    fun getBufferSizeInFrames(): Result<Int> = withTrack { it.bufferSizeInFrames }

    /** Returns [AudioTrack.getChannelConfiguration]. */
    fun getChannelConfiguration(): Result<Int> = withTrack { it.channelConfiguration }

    /** Returns [AudioTrack.getChannelCount]. */
    fun getChannelCount(): Result<Int> = withTrack { it.channelCount }

    /** Returns [AudioTrack.getDualMonoMode] (API 30+). */
    fun getDualMonoMode(): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) track.dualMonoMode else 0
    }

    /** Returns [AudioTrack.getLogSessionId] (API 31+). */
    @RequiresApi(Build.VERSION_CODES.S)
    fun getLogSessionId(): Result<LogSessionId> = withTrack { it.logSessionId }

    /** Returns a string summary of [AudioTrack.getLogSessionId] safely across all API levels. */
    fun getLogSessionIdSummary(): Result<String> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            track.logSessionId.stringId
        } else {
            "API < 31"
        }
    }

    /** Returns [AudioTrack.getMetrics] (API 28+) and updates [AudioTrackLabState.metricsSummary]. */
    fun getMetrics(): Result<PersistableBundle?> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val bundle = track.metrics
            @Suppress("DEPRECATION")
            val summary = bundle?.keySet()?.joinToString { key -> "$key=${bundle.get(key)}" } ?: "Empty"
            _state.value = _state.value.copy(metricsSummary = summary)
            setResult("getMetrics(): ${bundle?.size() ?: 0} keys")
            bundle
        } else {
            _state.value = _state.value.copy(metricsSummary = "Requires API 28+")
            setResult("getMetrics() requires API 28+")
            null
        }
    }

    /** Returns [AudioTrack.getNotificationMarkerPosition]. */
    fun getNotificationMarkerPosition(): Result<Int> = withTrack { it.notificationMarkerPosition }

    /** Returns [AudioTrack.getOffloadDelay] (API 29+). */
    fun getOffloadDelay(): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) track.offloadDelay else 0
    }

    /** Returns [AudioTrack.getOffloadPadding] (API 29+). */
    fun getOffloadPadding(): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) track.offloadPadding else 0
    }

    /** Returns [AudioTrack.getPerformanceMode] (API 26+). */
    fun getPerformanceMode(): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) track.performanceMode else -1
    }

    /** Returns [AudioTrack.getPlaybackHeadPosition]. */
    fun getPlaybackHeadPosition(): Result<Int> = withTrack { it.playbackHeadPosition }

    /** Returns [AudioTrack.getPlaybackParams]. */
    fun getPlaybackParams(): Result<PlaybackParams> = withTrack { it.playbackParams }

    /** Returns [AudioTrack.getPlaybackRate]. */
    fun getPlaybackRate(): Result<Int> = withTrack { it.playbackRate }

    /** Returns [AudioTrack.getPositionNotificationPeriod]. */
    fun getPositionNotificationPeriod(): Result<Int> = withTrack { it.positionNotificationPeriod }

    /** Returns [AudioTrack.getPreferredDevice]. */
    fun getPreferredDevice(): Result<AudioDeviceInfo?> = withTrack { it.preferredDevice }

    /** Returns [AudioTrack.getRoutedDevice]. */
    fun getRoutedDevice(): Result<AudioDeviceInfo?> = withTrack { it.routedDevice }

    /** Returns [AudioTrack.getRoutedDevices] (API 36+). */
    fun getRoutedDevices(): Result<List<AudioDeviceInfo>> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= 36) {
            track.routedDevices
        } else {
            emptyList()
        }
    }

    /** Returns [AudioTrack.getSampleRate]. */
    fun getSampleRate(): Result<Int> = withTrack { it.sampleRate }

    /** Returns [AudioTrack.getStartThresholdInFrames] (API 31+). */
    fun getStartThresholdInFrames(): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) track.startThresholdInFrames else 0
    }

    /** Returns [AudioTrack.getState]. */
    fun getState(): Result<Int> = withTrack { it.state }

    /** Returns [AudioTrack.getStreamType] (deprecated in API 26). */
    @Suppress("DEPRECATION")
    fun getStreamType(): Result<Int> = withTrack { it.streamType }

    /** Queries [AudioTrack.getTimestamp] and updates [AudioTrackLabState.timestampSummary]. */
    fun getTimestamp(): Result<Boolean> = withTrack { track ->
        val ts = AudioTimestamp()
        val ok = track.getTimestamp(ts)
        val summary = if (ok) {
            "frame=${ts.framePosition}, nanoTime=${ts.nanoTime}"
        } else {
            "Unavailable (not playing or unsupported)"
        }
        _state.value = _state.value.copy(timestampSummary = summary)
        setResult("getTimestamp() -> $ok ($summary)")
        ok
    }

    /** Returns [AudioTrack.getUnderrunCount]. */
    fun getUnderrunCount(): Result<Int> = withTrack { it.underrunCount }

    /** Returns [AudioTrack.isOffloadedPlayback] (API 29+). */
    fun isOffloadedPlayback(): Result<Boolean> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) track.isOffloadedPlayback else false
    }

    // ---- Volume, Effects & Shaping ----

    /** Calls [AudioTrack.setVolume]. */
    fun setVolume(gain: Float): Result<Int> = withTrack { track ->
        val code = track.setVolume(gain.coerceIn(getMinVolume(), getMaxVolume()))
        setResult("setVolume($gain) -> $code")
        code
    }

    /** Calls deprecated [AudioTrack.setStereoVolume]. */
    @Suppress("DEPRECATION")
    fun setStereoVolume(leftGain: Float, rightGain: Float): Result<Int> = withTrack { track ->
        val minV = getMinVolume()
        val maxV = getMaxVolume()
        val code = track.setStereoVolume(leftGain.coerceIn(minV, maxV), rightGain.coerceIn(minV, maxV))
        setResult("setStereoVolume($leftGain, $rightGain) -> $code")
        code
    }

    /** Calls [AudioTrack.attachAuxEffect]. */
    fun attachAuxEffect(effectId: Int): Result<Int> = withTrack { track ->
        val code = track.attachAuxEffect(effectId)
        setResult("attachAuxEffect($effectId) -> $code")
        code
    }

    /** Calls [AudioTrack.setAuxEffectSendLevel]. */
    fun setAuxEffectSendLevel(level: Float): Result<Int> = withTrack { track ->
        val code = track.setAuxEffectSendLevel(level.coerceIn(0f, 1f))
        setResult("setAuxEffectSendLevel($level) -> $code")
        code
    }

    /** Creates and applies a [VolumeShaper] via [AudioTrack.createVolumeShaper] (API 26+). */
    fun createAndApplyVolumeShaper(
        durationMs: Long = 600L,
        endGain: Float = 0.25f,
    ): Result<String> = withTrack { track ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val msg = "createVolumeShaper() requires API 26+"
            setResult(msg)
            return@withTrack msg
        }
        runCatching { volumeShaper?.close() }
        val config = VolumeShaper.Configuration.Builder()
            .setDuration(durationMs.coerceAtLeast(50L))
            .setCurve(floatArrayOf(0f, 1f), floatArrayOf(1f, endGain.coerceIn(0f, 1f)))
            .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
            .build()
        val shaper = track.createVolumeShaper(config)
        volumeShaper = shaper
        shaper.apply(VolumeShaper.Operation.PLAY)
        val currentVol = runCatching { shaper.volume }.getOrDefault(1f)
        val maxPts = VolumeShaper.Configuration.getMaximumCurvePoints()
        val msg = "VolumeShaper applied (vol=$currentVol, maxPts=$maxPts, ${durationMs}ms -> $endGain)"
        setResult(msg)
        msg
    }

    /**
     * Replaces the active [VolumeShaper] curve with a transformed preset ([VolumeShaper.Configuration.LINEAR_RAMP],
     * [VolumeShaper.Configuration.CUBIC_RAMP], [VolumeShaper.Configuration.SCURVE_RAMP], or
     * [VolumeShaper.Configuration.SINE_RAMP]) using [VolumeShaper.replace] (API 26+).
     */
    fun replaceVolumeShaperCurve(
        presetIndex: Int = 0,
        invert: Boolean = false,
        reflect: Boolean = false,
    ): Result<String> = withTrack { track ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val msg = "VolumeShaper.replace() requires API 26+"
            setResult(msg)
            return@withTrack msg
        }
        val base = when (presetIndex) {
            1 -> VolumeShaper.Configuration.CUBIC_RAMP
            2 -> VolumeShaper.Configuration.SCURVE_RAMP
            3 -> VolumeShaper.Configuration.SINE_RAMP
            else -> VolumeShaper.Configuration.LINEAR_RAMP
        }
        val builder = VolumeShaper.Configuration.Builder(base)
            .setDuration(500L)
            .scaleToStartVolume(0.2f)
            .scaleToEndVolume(1.0f)
        if (invert) builder.invertVolumes()
        if (reflect) builder.reflectTimes()
        val newConfig = builder.build()

        val shaper = volumeShaper ?: track.createVolumeShaper(base).also {
            volumeShaper = it
            it.apply(VolumeShaper.Operation.PLAY)
        }
        shaper.replace(newConfig, VolumeShaper.Operation.PLAY, true)
        val currentVol = runCatching { shaper.volume }.getOrDefault(1f)
        val msg = "VolumeShaper.replace(preset=$presetIndex, vol=$currentVol, maxPts=${VolumeShaper.Configuration.getMaximumCurvePoints()})"
        setResult(msg)
        msg
    }

    // ---- Buffer, PlaybackParams, Position & Static Loop Controls ----

    /** Calls [AudioTrack.setBufferSizeInFrames]. */
    fun setBufferSizeInFrames(bufferSizeInFrames: Int): Result<Int> = withTrack { track ->
        val applied = track.setBufferSizeInFrames(bufferSizeInFrames.coerceAtLeast(1))
        refreshTelemetry()
        setResult("setBufferSizeInFrames($bufferSizeInFrames) -> $applied")
        applied
    }

    /** Calls [AudioTrack.setStartThresholdInFrames] (API 31+). */
    fun setStartThresholdInFrames(startThresholdInFrames: Int): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val applied = track.setStartThresholdInFrames(startThresholdInFrames.coerceAtLeast(1))
            refreshTelemetry()
            setResult("setStartThresholdInFrames($startThresholdInFrames) -> $applied")
            applied
        } else {
            setResult("setStartThresholdInFrames() requires API 31+")
            -1
        }
    }

    /** Calls [AudioTrack.setPlaybackParams] with [PlaybackParams.allowDefaults] and [fallbackMode]. */
    fun setPlaybackParams(
        speed: Float,
        pitch: Float,
        fallbackMode: Int = PlaybackParams.AUDIO_FALLBACK_MODE_DEFAULT,
    ): Result<String> = withTrack { track ->
        val params = PlaybackParams()
            .allowDefaults()
            .setAudioFallbackMode(fallbackMode)
            .setSpeed(speed.coerceIn(0.5f, 2.0f))
            .setPitch(pitch.coerceIn(0.5f, 2.0f))
        track.setPlaybackParams(params)
        refreshTelemetry()
        val msg = "setPlaybackParams(speed=${params.speed}, pitch=${params.pitch}, fallback=$fallbackMode)"
        setResult(msg)
        msg
    }

    /** Returns [AudioTrack.getFormat] summary and encapsulation mode info. */
    fun getTrackFormatInfo(): Result<String> = withTrack { track ->
        val fmt = track.format
        val encapInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "elemStreamConst=${AudioTrack.ENCAPSULATION_MODE_ELEMENTARY_STREAM}, dualLR=${AudioTrack.DUAL_MONO_MODE_LR}, dualRR=${AudioTrack.DUAL_MONO_MODE_RR}"
        } else {
            "API 30+ constants"
        }
        val msg = "Format(${fmt.sampleRate}Hz, enc=${fmt.encoding}, ch=${fmt.channelCount}) • $encapInfo"
        setResult(msg)
        msg
    }

    /** Calls deprecated [AudioTrack.setPlaybackRate]. */
    @Suppress("DEPRECATION")
    fun setPlaybackRate(sampleRateInHz: Int): Result<Int> = withTrack { track ->
        val code = track.setPlaybackRate(sampleRateInHz.coerceIn(8_000, 192_000))
        refreshTelemetry()
        setResult("setPlaybackRate($sampleRateInHz) -> $code")
        code
    }

    /** Calls [AudioTrack.setPlaybackHeadPosition] (requires stopped/paused static track). */
    fun setPlaybackHeadPosition(positionInFrames: Int): Result<Int> = withTrack { track ->
        val code = track.setPlaybackHeadPosition(positionInFrames.coerceAtLeast(0))
        refreshTelemetry()
        setResult("setPlaybackHeadPosition($positionInFrames) -> $code")
        code
    }

    /** Calls [AudioTrack.setLoopPoints] (requires static track). */
    fun setLoopPoints(startInFrames: Int, endInFrames: Int, loopCount: Int): Result<Int> = withTrack { track ->
        val code = track.setLoopPoints(startInFrames, endInFrames, loopCount)
        setResult("setLoopPoints($startInFrames, $endInFrames, $loopCount) -> $code")
        code
    }

    /** Calls [AudioTrack.setNotificationMarkerPosition]. */
    fun setNotificationMarkerPosition(markerInFrames: Int): Result<Int> = withTrack { track ->
        val code = track.setNotificationMarkerPosition(markerInFrames.coerceAtLeast(0))
        refreshTelemetry()
        setResult("setNotificationMarkerPosition($markerInFrames) -> $code")
        code
    }

    /** Calls [AudioTrack.setPositionNotificationPeriod]. */
    fun setPositionNotificationPeriod(periodInFrames: Int): Result<Int> = withTrack { track ->
        val code = track.setPositionNotificationPeriod(periodInFrames.coerceAtLeast(0))
        refreshTelemetry()
        setResult("setPositionNotificationPeriod($periodInFrames) -> $code")
        code
    }

    // ---- Routing, Offload, DualMono, Presentation & LogSession ----

    /** Calls [AudioTrack.setPreferredDevice] with the first available output device or `null` for default. */
    fun setPreferredDevice(useFirstOutputDevice: Boolean): Result<Boolean> = withTrack { track ->
        val target: AudioDeviceInfo? = if (useFirstOutputDevice) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull()
        } else {
            null
        }
        val ok = track.setPreferredDevice(target)
        refreshTelemetry()
        setResult("setPreferredDevice(${target?.productName ?: "Default"}) -> $ok")
        ok
    }

    /** Calls [AudioTrack.setDualMonoMode] (API 30+). */
    fun setDualMonoMode(dualMonoMode: Int): Result<Boolean> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ok = track.setDualMonoMode(dualMonoMode)
            refreshTelemetry()
            setResult("setDualMonoMode($dualMonoMode) -> $ok")
            ok
        } else {
            setResult("setDualMonoMode() requires API 30+")
            false
        }
    }

    /** Calls [AudioTrack.setAudioDescriptionMixLeveldB] (API 30+). */
    fun setAudioDescriptionMixLeveldB(levelDb: Float): Result<Boolean> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ok = track.setAudioDescriptionMixLeveldB(levelDb)
            refreshTelemetry()
            setResult("setAudioDescriptionMixLeveldB($levelDb) -> $ok")
            ok
        } else {
            setResult("setAudioDescriptionMixLeveldB() requires API 30+")
            false
        }
    }

    /** Calls [AudioTrack.setOffloadDelayPadding] (API 29+). */
    fun setOffloadDelayPadding(delayInFrames: Int, paddingInFrames: Int): Result<String> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            track.setOffloadDelayPadding(delayInFrames.coerceAtLeast(0), paddingInFrames.coerceAtLeast(0))
            refreshTelemetry()
            val msg = "setOffloadDelayPadding($delayInFrames, $paddingInFrames)"
            setResult(msg)
            msg
        } else {
            val msg = "setOffloadDelayPadding() requires API 29+"
            setResult(msg)
            msg
        }
    }

    /** Calls [AudioTrack.setOffloadEndOfStream] (API 29+). */
    fun setOffloadEndOfStream(): Result<String> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            track.setOffloadEndOfStream()
            val msg = "setOffloadEndOfStream() called"
            setResult(msg)
            msg
        } else {
            val msg = "setOffloadEndOfStream() requires API 29+"
            setResult(msg)
            msg
        }
    }

    /** Calls [AudioTrack.setPresentation] (API 28+, builder API 29+). */
    fun setPresentation(presentationId: Int = 0): Result<Int> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val presentation = AudioPresentation.Builder(presentationId).build()
            val code = track.setPresentation(presentation)
            setResult("setPresentation(id=$presentationId) -> $code")
            code
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            setResult("AudioPresentation.Builder requires API 29+")
            -1
        } else {
            setResult("setPresentation() requires API 28+")
            -1
        }
    }

    /** Creates a playback [LogSessionId] if possible and calls [AudioTrack.setLogSessionId] (API 31+). */
    fun setLogSessionId(): Result<String> = withTrack { track ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val metricsManager = context.getSystemService(MediaMetricsManager::class.java)
            val sessionId = metricsManager?.createPlaybackSession()?.sessionId
                ?: LogSessionId.LOG_SESSION_ID_NONE
            track.setLogSessionId(sessionId)
            refreshTelemetry()
            val msg = "setLogSessionId(${sessionId.stringId})"
            setResult(msg)
            msg
        } else {
            val msg = "setLogSessionId() requires API 31+"
            setResult(msg)
            msg
        }
    }

    // ---- Listeners & Stream Callbacks ----

    /** Registers or unregisters [AudioTrack.setPlaybackPositionUpdateListener]. */
    fun togglePositionUpdateListener(enable: Boolean): Result<Boolean> = withTrack { track ->
        track.setPlaybackPositionUpdateListener(if (enable) positionUpdateListener else null)
        _state.value = _state.value.copy(positionListenerRegistered = enable)
        setResult("setPlaybackPositionUpdateListener(enable=$enable)")
        enable
    }

    /** Registers or unregisters [AudioRouting.OnRoutingChangedListener] via add/removeOnRoutingChangedListener. */
    fun toggleRoutingChangedListener(enable: Boolean): Result<Boolean> = withTrack { track ->
        if (enable) {
            track.addOnRoutingChangedListener(routingListener, mainHandler)
        } else {
            track.removeOnRoutingChangedListener(routingListener)
        }
        _state.value = _state.value.copy(routingListenerRegistered = enable)
        setResult(if (enable) "addOnRoutingChangedListener()" else "removeOnRoutingChangedListener()")
        enable
    }

    /** Registers or unregisters [AudioTrack.OnCodecFormatChangedListener] (API 30+). */
    fun toggleCodecFormatChangedListener(enable: Boolean): Result<Boolean> = withTrack { track ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            setResult("OnCodecFormatChangedListener requires API 30+")
            return@withTrack false
        }
        if (enable) {
            val listener = codecFormatListener ?: AudioTrack.OnCodecFormatChangedListener { _, info: AudioMetadataReadMap? ->
                appendLog("CodecFormatChanged -> keys=${info?.size() ?: 0}")
            }.also { codecFormatListener = it }
            track.addOnCodecFormatChangedListener(mainExecutor, listener)
        } else {
            codecFormatListener?.let { track.removeOnCodecFormatChangedListener(it) }
        }
        _state.value = _state.value.copy(codecListenerRegistered = enable)
        setResult(if (enable) "addOnCodecFormatChangedListener()" else "removeOnCodecFormatChangedListener()")
        enable
    }

    /** Registers or unregisters [AudioTrack.StreamEventCallback] (API 29+). */
    fun toggleStreamEventCallback(enable: Boolean): Result<Boolean> = withTrack { track ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            setResult("StreamEventCallback requires API 29+")
            return@withTrack false
        }
        if (enable) {
            val callback = streamEventCallback ?: object : AudioTrack.StreamEventCallback() {
                override fun onTearDown(track: AudioTrack) {
                    appendLog("StreamEvent: onTearDown")
                }

                override fun onPresentationEnded(track: AudioTrack) {
                    appendLog("StreamEvent: onPresentationEnded")
                }

                override fun onDataRequest(track: AudioTrack, sizeInFrames: Int) {
                    appendLog("StreamEvent: onDataRequest($sizeInFrames)")
                }
            }.also { streamEventCallback = it }
            track.registerStreamEventCallback(mainExecutor, callback)
        } else {
            streamEventCallback?.let { track.unregisterStreamEventCallback(it) }
        }
        _state.value = _state.value.copy(streamCallbackRegistered = enable)
        setResult(if (enable) "registerStreamEventCallback()" else "unregisterStreamEventCallback()")
        enable
    }

    /** Releases all callbacks, [VolumeShaper], and the managed [AudioTrack]. */
    fun release() {
        releaseTrackOnly()
        _state.value = AudioTrackLabState(lastResult = "Released")
    }

    private fun releaseTrackOnly() {
        val track = audioTrack ?: return
        runCatching { track.setPlaybackPositionUpdateListener(null) }
        runCatching { track.removeOnRoutingChangedListener(routingListener) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            codecFormatListener?.let { listener ->
                runCatching { track.removeOnCodecFormatChangedListener(listener) }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            streamEventCallback?.let { cb ->
                runCatching { track.unregisterStreamEventCallback(cb) }
            }
        }
        runCatching { volumeShaper?.close() }
        volumeShaper = null
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
            }
            track.flush()
            track.release()
        }
        audioTrack = null
    }

    private inline fun <T> withTrack(block: (AudioTrack) -> T): Result<T> {
        val track = audioTrack ?: return Result.failure<T>(
            IllegalStateException("AudioTrack not initialized. Tap Initialize first."),
        ).also { setResult("AudioTrack not initialized") }
        return runCatching { block(track) }
            .onFailure { setResult("Error: ${it.message}") }
    }

    private fun setResult(message: String) {
        _state.value = _state.value.copy(lastResult = message)
    }

    private fun appendLog(entry: String) {
        val current = _state.value.eventLogs
        _state.value = _state.value.copy(eventLogs = (listOf(entry) + current).take(MAX_LOG_ENTRIES))
    }

    companion object {
        private const val DEFAULT_SAMPLE_RATE = 48_000
        private const val DEFAULT_FRAME_COUNT = 256
        private const val MAX_LOG_ENTRIES = 25
    }
}
