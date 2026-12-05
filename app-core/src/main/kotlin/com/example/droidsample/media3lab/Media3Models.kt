package com.example.droidsample.media3lab

import androidx.media3.common.MimeTypes
import androidx.media3.common.Player

/**
 * Supported adaptive and progressive stream types for [Media3PlaybackEngine].
 */
enum class StreamSourceType {
    AUTO,
    PROGRESSIVE,
    HLS,
    DASH
}

/**
 * Immutable snapshot of the current Media3 [Player] state for UI observation.
 */
data class PlaybackStateSnapshot(
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPercentage: Int = 0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val audioFormatSummary: String = "",
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val mediaTitle: String? = null,
    val errorMessage: String? = null
)

/**
 * Parameters describing a Media3 [androidx.media3.transformer.Transformer] transcode/trim job.
 */
data class TranscodeRequest(
    val inputUri: String,
    val outputPath: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null,
    val targetVideoMimeType: String = MimeTypes.VIDEO_H264,
    val targetHeight: Int? = null,
    val removeAudio: Boolean = false
)

/**
 * Live progress states emitted during a Media3 transcode operation.
 */
sealed interface TranscodeProgress {
    data object Idle : TranscodeProgress
    data object Preparing : TranscodeProgress
    data class Running(val progressPercent: Int) : TranscodeProgress
    data class Completed(
        val outputPath: String,
        val durationMs: Long,
        val fileSizeBytes: Long
    ) : TranscodeProgress

    data object Cancelled : TranscodeProgress
    data class Failed(
        val message: String,
        val errorCode: Int? = null
    ) : TranscodeProgress
}

/**
 * Capability summary for a single DRM scheme inspected via [android.media.MediaDrm].
 */
data class DrmSchemeCapability(
    val schemeName: String,
    val schemeUuid: String,
    val isSupported: Boolean,
    val securityLevel: String? = null,
    val maxHdcpLevel: String? = null,
    val connectedHdcpLevel: String? = null,
    val maxSessionCount: Int? = null,
    val openSessionCount: Int? = null,
    val vendor: String? = null,
    val version: String? = null,
    val errorMessage: String? = null
)

/**
 * Result of inspecting platform [android.media.metrics.MediaMetricsManager] playback session support.
 */
data class PlaybackSessionMetricsInfo(
    val isSupported: Boolean,
    val logSessionId: String? = null,
    val note: String? = null
)

/**
 * Structured result returned by interactive [MediaDrmInspector] operations.
 */
data class DrmOperationResult(
    val operation: String,
    val success: Boolean,
    val summary: String,
    val details: List<Pair<String, String>> = emptyList()
)
