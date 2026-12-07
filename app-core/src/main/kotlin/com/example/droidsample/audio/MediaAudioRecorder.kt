package com.example.droidsample.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioRouting
import android.media.CamcorderProfile
import android.media.DrmInitData
import android.media.EncoderProfiles
import android.media.MediaExtractor
import android.media.MediaRecorder
import android.media.MicrophoneDirection
import android.os.Build
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * High-level audio recording manager built upon Android [MediaRecorder].
 * Supports all standard audio sources, container output formats, encoders,
 * dynamic audio routing, microphone directionality, and amplitude tracking.
 */
class MediaAudioRecorder(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
) {

    enum class State {
        IDLE,
        INITIALIZED,
        RECORDING,
        PAUSED,
        STOPPED,
        ERROR
    }

    data class Config(
        val audioSource: Int = MediaRecorder.AudioSource.MIC,
        val outputFormat: Int = MediaRecorder.OutputFormat.MPEG_4,
        val audioEncoder: Int = MediaRecorder.AudioEncoder.AAC,
        val sampleRate: Int = 44100,
        val bitRate: Int = 128000,
        val channels: Int = 1,
        val maxDurationMs: Int = 0, // 0 = unlimited
        val maxFileSizeBytes: Long = 0L // 0 = unlimited
    ) {
        val extension: String
            get() = when (outputFormat) {
                MediaRecorder.OutputFormat.MPEG_4 -> "m4a"
                MediaRecorder.OutputFormat.THREE_GPP -> "3gp"
                MediaRecorder.OutputFormat.AMR_NB -> "amr"
                MediaRecorder.OutputFormat.AMR_WB -> "awb"
                MediaRecorder.OutputFormat.AAC_ADTS -> "aac"
                MediaRecorder.OutputFormat.OGG -> "ogg"
                MediaRecorder.OutputFormat.WEBM -> "webm"
                else -> "m4a"
            }
    }

    data class ActiveRecordingSummary(
        val clientAudioSessionId: Int,
        val audioSource: Int,
        val clientAudioSource: Int,
        val isClientSilenced: Boolean,
        val sampleRate: Int,
        val channelCount: Int,
        val encoding: Int
    )

    data class RecordingStats(
        val state: State = State.IDLE,
        val durationMs: Long = 0L,
        val currentMaxAmplitude: Int = 0,
        val currentPeakDb: Float = AudioAnalyzer.MIN_DB,
        val outputFile: File? = null,
        val routedDeviceName: String? = null,
        val activeMicrophonesCount: Int = 0,
        val isPrivacySensitive: Boolean = false,
        val infoEventCode: Int? = null,
        val errorMessage: String? = null
    )

    /**
     * Snapshot of [EncoderProfiles] (API 31+) and [DrmInitData] / [DrmInitData.SchemeInitData] (API 24+/30+) diagnostics.
     *
     * @property encoderProfilesSupported Whether [EncoderProfiles] via [CamcorderProfile.getAll] is supported (API 31+).
     * @property drmInitDataCountSupported Whether [DrmInitData.getSchemeInitDataCount] and [DrmInitData.getSchemeInitDataAt] are supported (API 30+).
     * @property defaultDurationSeconds Default duration from [EncoderProfiles.getDefaultDurationSeconds], or `0`.
     * @property recommendedFileFormat Recommended file format from [EncoderProfiles.getRecommendedFileFormat], or `-1`.
     * @property videoProfilesSummary Formatted summary of [EncoderProfiles.VideoProfile] entries.
     * @property audioProfilesSummary Formatted summary of [EncoderProfiles.AudioProfile] entries.
     * @property drmSchemeCount Number of schemes reported by [DrmInitData.getSchemeInitDataCount].
     * @property drmSummary Formatted [DrmInitData.SchemeInitData] summary (`uuid`, `mimeType`, `data` size).
     */
    data class EncoderAndDrmSnapshot(
        val encoderProfilesSupported: Boolean,
        val drmInitDataCountSupported: Boolean,
        val defaultDurationSeconds: Int,
        val recommendedFileFormat: Int,
        val videoProfilesSummary: String,
        val audioProfilesSummary: String,
        val drmSchemeCount: Int,
        val drmSummary: String,
    )

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _stats = MutableStateFlow(RecordingStats())
    val stats: StateFlow<RecordingStats> = _stats.asStateFlow()

    private var mediaRecorder: MediaRecorder? = null
    private var routingChangedListener: AudioRouting.OnRoutingChangedListener? = null
    private var activeConfig: Config = Config()
    private var outputFile: File? = null
    private var pollingJob: Job? = null
    private var recordingStartTime = 0L
    private var totalPausedDuration = 0L
    private var pauseStartTime = 0L

    val routedDevice: AudioDeviceInfo?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            mediaRecorder?.routedDevice
        } else null

    /**
     * Initializes the [MediaRecorder] with the specified configuration and output file destination.
     */
    fun prepare(config: Config = Config(), destinationFile: File? = null): Boolean {
        release()
        activeConfig = config

        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.setAudioSource(config.audioSource)
            recorder.setOutputFormat(config.outputFormat)
            recorder.setAudioEncoder(config.audioEncoder)
            recorder.setAudioSamplingRate(config.sampleRate)
            recorder.setAudioEncodingBitRate(config.bitRate)
            recorder.setAudioChannels(config.channels)

            if (config.maxDurationMs > 0) {
                recorder.setMaxDuration(config.maxDurationMs)
            }
            if (config.maxFileSizeBytes > 0) {
                recorder.setMaxFileSize(config.maxFileSizeBytes)
            }

            val targetFile = destinationFile ?: File(
                context.cacheDir,
                "rec_${System.currentTimeMillis()}.${config.extension}"
            )
            outputFile = targetFile
            recorder.setOutputFile(targetFile.absolutePath)

            recorder.setOnInfoListener { _, what, extra ->
                _stats.value = _stats.value.copy(infoEventCode = what)
                when (what) {
                    MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED,
                    MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED -> {
                        stop()
                    }
                    MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING,
                    MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED,
                    MediaRecorder.MEDIA_RECORDER_INFO_UNKNOWN -> {
                        // Event code recorded in stats.infoEventCode for UI observers
                    }
                }
            }

            recorder.setOnErrorListener { _, what, extra ->
                val errorType = when (what) {
                    MediaRecorder.MEDIA_ERROR_SERVER_DIED -> "SERVER_DIED"
                    MediaRecorder.MEDIA_RECORDER_ERROR_UNKNOWN -> "ERROR_UNKNOWN"
                    else -> "CODE_$what"
                }
                _state.value = State.ERROR
                _stats.value = _stats.value.copy(
                    state = State.ERROR,
                    errorMessage = "MediaRecorder error ($errorType): extra=$extra"
                )
                stopPolling()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val listener = AudioRouting.OnRoutingChangedListener { routing ->
                    val device = routing?.routedDevice
                    _stats.value = _stats.value.copy(
                        routedDeviceName = device?.let { AudioRoutingManager.mapDeviceInfo(it).productName }
                    )
                }
                recorder.addOnRoutingChangedListener(listener, null)
                routingChangedListener = listener
            }

            recorder.prepare()
            mediaRecorder = recorder
            _state.value = State.INITIALIZED
            _stats.value = RecordingStats(
                state = State.INITIALIZED,
                outputFile = outputFile,
                isPrivacySensitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try { recorder.isPrivacySensitive } catch (e: Exception) { false }
                } else false
            )
            true
        } catch (e: Exception) {
            _state.value = State.ERROR
            _stats.value = _stats.value.copy(
                state = State.ERROR,
                errorMessage = "Failed to prepare MediaRecorder: ${e.message}"
            )
            release()
            false
        }
    }

    /**
     * Starts audio recording and launches coroutine to track elapsed time & peak amplitude.
     */
    fun start(): Boolean {
        if (_state.value != State.INITIALIZED) {
            if (!prepare(activeConfig, outputFile)) return false
        }

        return try {
            mediaRecorder?.start()
            recordingStartTime = System.currentTimeMillis()
            totalPausedDuration = 0L
            _state.value = State.RECORDING
            _stats.value = _stats.value.copy(state = State.RECORDING)
            startAmplitudePolling()
            true
        } catch (e: Exception) {
            _state.value = State.ERROR
            _stats.value = _stats.value.copy(
                state = State.ERROR,
                errorMessage = "Failed to start MediaRecorder: ${e.message}"
            )
            false
        }
    }

    /**
     * Pauses ongoing recording (API 24+).
     */
    fun pause(): Boolean {
        if (_state.value != State.RECORDING) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder?.pause()
                pauseStartTime = System.currentTimeMillis()
                _state.value = State.PAUSED
                _stats.value = _stats.value.copy(state = State.PAUSED)
                true
            } catch (e: Exception) {
                false
            }
        } else false
    }

    /**
     * Resumes a paused recording (API 24+).
     */
    fun resume(): Boolean {
        if (_state.value != State.PAUSED) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder?.resume()
                if (pauseStartTime > 0L) {
                    totalPausedDuration += System.currentTimeMillis() - pauseStartTime
                    pauseStartTime = 0L
                }
                _state.value = State.RECORDING
                _stats.value = _stats.value.copy(state = State.RECORDING)
                true
            } catch (e: Exception) {
                false
            }
        } else false
    }

    /**
     * Stops recording and returns the recorded [File].
     */
    fun stop(): File? {
        if (_state.value != State.RECORDING && _state.value != State.PAUSED) return outputFile
        stopPolling()

        try {
            mediaRecorder?.stop()
        } catch (e: Exception) {
            // Can throw if called immediately after start
        }

        val completedFile = outputFile
        _state.value = State.STOPPED
        _stats.value = _stats.value.copy(
            state = State.STOPPED,
            outputFile = completedFile
        )
        release()
        return completedFile
    }

    /**
     * Sets preferred audio input device (API 28+).
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun setPreferredDevice(device: AudioDeviceInfo?): Boolean {
        return mediaRecorder?.setPreferredDevice(device) ?: false
    }

    /**
     * Returns the preferred audio input device if set (API 28+).
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun getPreferredDevice(): AudioDeviceInfo? {
        return mediaRecorder?.preferredDevice
    }

    /**
     * Queries active microphones currently capturing audio for this [MediaRecorder] (API 28+).
     */
    fun getActiveMicrophones(): List<MicrophoneCharacteristicsManager.MicrophoneDetail> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        val recorder = mediaRecorder ?: return emptyList()
        return try {
            recorder.activeMicrophones.map { MicrophoneCharacteristicsManager.mapMicrophoneInfo(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Queries the active [android.media.AudioRecordingConfiguration] for this [MediaRecorder] (API 29+).
     */
    fun getActiveRecordingConfigurationSummary(): ActiveRecordingSummary? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val recorder = mediaRecorder ?: return null
        return try {
            val config = recorder.activeRecordingConfiguration ?: return null
            val format = config.format
            ActiveRecordingSummary(
                clientAudioSessionId = config.clientAudioSessionId,
                audioSource = config.audioSource,
                clientAudioSource = config.clientAudioSource,
                isClientSilenced = config.isClientSilenced,
                sampleRate = format.sampleRate,
                channelCount = format.channelCount,
                encoding = format.encoding
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Enables or disables privacy-sensitive capture mode (API 30+).
     */
    fun setPrivacySensitive(privacySensitive: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val recorder = mediaRecorder ?: return false
        return try {
            recorder.isPrivacySensitive = privacySensitive
            _stats.value = _stats.value.copy(isPrivacySensitive = recorder.isPrivacySensitive)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Returns whether privacy-sensitive capture mode is enabled (API 30+).
     */
    fun isPrivacySensitive(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            mediaRecorder?.isPrivacySensitive ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Returns platform metrics bundle for this [MediaRecorder] (API 26+).
     */
    fun getRecorderMetrics(): PersistableBundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            mediaRecorder?.metrics
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Returns the maximum audio source ID supported by [MediaRecorder].
     */
    fun getMaxAudioSourceId(): Int {
        return MediaRecorder.getAudioSourceMax()
    }

    /**
     * Sets preferred microphone directionality (API 29+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun setPreferredMicrophoneDirection(direction: Int): Boolean {
        return mediaRecorder?.setPreferredMicrophoneDirection(direction) ?: false
    }

    /**
     * Sets preferred microphone field dimension / zoom (API 29+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun setPreferredMicrophoneFieldDimension(zoom: Float): Boolean {
        return mediaRecorder?.setPreferredMicrophoneFieldDimension(zoom) ?: false
    }

    /**
     * Inspects [EncoderProfiles] via [CamcorderProfile.getAll] (API 31+) and [DrmInitData] /
     * [DrmInitData.SchemeInitData] (API 24+/30+).
     */
    fun inspectEncoderProfilesAndDrmInitData(): EncoderAndDrmSnapshot {
        val encoderSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val drmCountSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        val encoderSummary = if (encoderSupported) {
            inspectEncoderProfilesApi31()
        } else {
            EncoderProfileResult(
                defaultDuration = 0,
                recommendedFormat = -1,
                videoSummary = "EncoderProfiles requires API 31+",
                audioSummary = "EncoderProfiles requires API 31+",
            )
        }

        val (drmCount, drmSummary) = inspectDrmInitDataSummary()

        return EncoderAndDrmSnapshot(
            encoderProfilesSupported = encoderSupported,
            drmInitDataCountSupported = drmCountSupported,
            defaultDurationSeconds = encoderSummary.defaultDuration,
            recommendedFileFormat = encoderSummary.recommendedFormat,
            videoProfilesSummary = encoderSummary.videoSummary,
            audioProfilesSummary = encoderSummary.audioSummary,
            drmSchemeCount = drmCount,
            drmSummary = drmSummary,
        )
    }

    private data class EncoderProfileResult(
        val defaultDuration: Int,
        val recommendedFormat: Int,
        val videoSummary: String,
        val audioSummary: String,
    )

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectEncoderProfilesApi31(): EncoderProfileResult {
        val profiles: EncoderProfiles? = runCatching {
            CamcorderProfile.getAll("0", CamcorderProfile.QUALITY_HIGH)
                ?: CamcorderProfile.getAll("0", CamcorderProfile.QUALITY_LOW)
        }.getOrNull()

        if (profiles == null) {
            return EncoderProfileResult(
                defaultDuration = 0,
                recommendedFormat = -1,
                videoSummary = "No EncoderProfiles returned for camera 0",
                audioSummary = "No EncoderProfiles returned for camera 0",
            )
        }

        val videoLines = profiles.videoProfiles.mapIndexed { idx, vp: EncoderProfiles.VideoProfile ->
            val hdrName = when (vp.hdrFormat) {
                EncoderProfiles.VideoProfile.HDR_HLG -> "HLG"
                EncoderProfiles.VideoProfile.HDR_HDR10 -> "HDR10"
                EncoderProfiles.VideoProfile.HDR_HDR10PLUS -> "HDR10+"
                EncoderProfiles.VideoProfile.HDR_DOLBY_VISION -> "DolbyVision"
                else -> "SDR"
            }
            val chromaName = when (vp.chromaSubsampling) {
                EncoderProfiles.VideoProfile.YUV_422 -> "YUV_422"
                EncoderProfiles.VideoProfile.YUV_444 -> "YUV_444"
                else -> "YUV_420"
            }
            "V$idx: codec=${vp.codec} (${vp.mediaType}), ${vp.width}x${vp.height}@${vp.frameRate}fps, " +
                "${vp.bitrate / 1000}kbps, $chromaName, $hdrName, ${vp.bitDepth}bit, prof=${vp.profile}"
        }
        val audioLines = profiles.audioProfiles.mapIndexed { idx, ap: EncoderProfiles.AudioProfile ->
            "A$idx: codec=${ap.codec} (${ap.mediaType}), ${ap.channels}ch, ${ap.sampleRate}Hz, " +
                "${ap.bitrate / 1000}kbps, prof=${ap.profile}"
        }

        return EncoderProfileResult(
            defaultDuration = profiles.defaultDurationSeconds,
            recommendedFormat = profiles.recommendedFileFormat,
            videoSummary = videoLines.ifEmpty { listOf("None") }.joinToString("\n"),
            audioSummary = audioLines.ifEmpty { listOf("None") }.joinToString("\n"),
        )
    }

    private fun inspectDrmInitDataSummary(): Pair<Int, String> {
        val fileDrm = stats.value.outputFile?.takeIf { it.exists() }?.let { file ->
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                extractor.drmInitData
            } catch (_: Exception) {
                null
            } finally {
                runCatching { extractor.release() }
            }
        }

        val sampleScheme = DrmInitData.SchemeInitData(
            DrmInitData.SchemeInitData.UUID_NIL,
            "audio/mp4",
            byteArrayOf(0x01, 0x02, 0x03, 0x04),
        )
        val probeDrm = fileDrm ?: object : DrmInitData() {
            override fun get(schemeUuid: UUID): SchemeInitData? =
                if (schemeUuid == sampleScheme.uuid) sampleScheme else null
        }

        val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            probeDrm.schemeInitDataCount
        } else {
            0
        }
        val firstAt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && count > 0) {
            probeDrm.getSchemeInitDataAt(0)
        } else {
            probeDrm.get(DrmInitData.SchemeInitData.UUID_NIL) ?: sampleScheme
        }
        val sourceLabel = if (fileDrm != null) "MediaExtractor" else "SchemeInitData Probe"
        val summary = "$sourceLabel: uuid=${firstAt.uuid}, mime=${firstAt.mimeType}, dataSize=${firstAt.data.size}B"
        return count to summary
    }

    private fun startAmplitudePolling() {
        stopPolling()
        pollingJob = coroutineScope.launch {
            while (isActive && _state.value == State.RECORDING) {
                val maxAmp = try {
                    mediaRecorder?.maxAmplitude ?: 0
                } catch (e: Exception) {
                    0
                }

                val normalized = (maxAmp.toFloat() / 32767f).coerceIn(0f, 1f)
                val dbFs = AudioAnalyzer.amplitudeToDbFs(normalized)
                val duration = System.currentTimeMillis() - recordingStartTime - totalPausedDuration
                val micCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    try { mediaRecorder?.activeMicrophones?.size ?: 0 } catch (e: Exception) { 0 }
                } else 0

                _stats.value = _stats.value.copy(
                    durationMs = duration,
                    currentMaxAmplitude = maxAmp,
                    currentPeakDb = dbFs,
                    activeMicrophonesCount = micCount
                )
                delay(100L)
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun release() {
        stopPolling()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            routingChangedListener?.let { listener ->
                try {
                    mediaRecorder?.removeOnRoutingChangedListener(listener)
                } catch (e: Exception) {
                    // Ignore
                }
            }
            routingChangedListener = null
        }
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (e: Exception) {
            // Ignore
        }
        mediaRecorder = null
    }
}
