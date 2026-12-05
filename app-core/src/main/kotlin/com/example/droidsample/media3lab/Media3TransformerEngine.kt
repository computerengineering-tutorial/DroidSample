package com.example.droidsample.media3lab

import android.content.Context
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Capability summary of a device video encoder discovered via [MediaCodecList].
 */
data class VideoEncoderCapability(
    val mimeType: String,
    val codecName: String,
    val isHardwareAccelerated: Boolean?
)

/**
 * Wraps Jetpack Media3 [Transformer], [EditedMediaItem], and [Effects] for trimming,
 * resolution scaling, and H.264/HEVC/AV1 transcoding with live [ProgressHolder] polling.
 */
@OptIn(UnstableApi::class)
class Media3TransformerEngine(context: Context) {

    private val appContext = context.applicationContext

    /**
     * Starts a transcode job for [request] and emits [TranscodeProgress] updates until
     * completion, failure, or cancellation of the collecting coroutine.
     */
    fun transcode(request: TranscodeRequest): Flow<TranscodeProgress> = callbackFlow {
        trySend(TranscodeProgress.Preparing)

        val clippingConfig = buildClippingConfiguration(request.trimStartMs, request.trimEndMs)
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(request.inputUri))
            .setClippingConfiguration(clippingConfig)
            .build()

        val videoEffects = mutableListOf<Effect>()
        request.targetHeight?.takeIf { it > 0 }?.let { height ->
            videoEffects += Presentation.createForHeight(height)
        }

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(request.removeAudio)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        var finished = false
        lateinit var transformer: Transformer

        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                finished = true
                val outFile = File(request.outputPath)
                val fileSize = if (exportResult.fileSizeBytes > 0L) {
                    exportResult.fileSizeBytes
                } else if (outFile.exists()) {
                    outFile.length()
                } else {
                    0L
                }
                trySend(
                    TranscodeProgress.Completed(
                        outputPath = request.outputPath,
                        durationMs = exportResult.durationMs,
                        fileSizeBytes = fileSize
                    )
                )
                close()
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                finished = true
                trySend(
                    TranscodeProgress.Failed(
                        message = exportException.localizedMessage ?: "Transcode failed",
                        errorCode = exportException.errorCode
                    )
                )
                close()
            }
        }

        transformer = Transformer.Builder(appContext)
            .setLooper(Looper.getMainLooper())
            .setVideoMimeType(normalizeVideoMimeType(request.targetVideoMimeType))
            .addListener(listener)
            .build()

        File(request.outputPath).parentFile?.mkdirs()
        transformer.start(editedMediaItem, request.outputPath)

        val progressHolder = ProgressHolder()
        val pollingJob = launch {
            while (isActive && !finished) {
                when (transformer.getProgress(progressHolder)) {
                    Transformer.PROGRESS_STATE_AVAILABLE -> {
                        trySend(TranscodeProgress.Running(progressHolder.progress.coerceIn(0, 100)))
                    }

                    Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY,
                    Transformer.PROGRESS_STATE_NOT_STARTED -> {
                        trySend(TranscodeProgress.Preparing)
                    }

                    Transformer.PROGRESS_STATE_UNAVAILABLE -> Unit
                }
                delay(100L)
            }
        }

        awaitClose {
            pollingJob.cancel()
            if (!finished) {
                transformer.cancel()
                trySend(TranscodeProgress.Cancelled)
            }
        }
    }.flowOn(Dispatchers.Main.immediate)

    /**
     * Inspects available [MediaCodecList] encoders for H.264, HEVC, and AV1.
     */
    fun querySupportedVideoEncoders(): List<VideoEncoderCapability> {
        val targetMimes = setOf(
            MimeTypes.VIDEO_H264,
            MimeTypes.VIDEO_H265,
            MimeTypes.VIDEO_AV1
        )
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val results = mutableListOf<VideoEncoderCapability>()

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            for (mime in info.supportedTypes) {
                val normalized = mime.lowercase()
                if (normalized in targetMimes) {
                    val isHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        info.isHardwareAccelerated
                    } else {
                        null
                    }
                    results += VideoEncoderCapability(
                        mimeType = normalized,
                        codecName = info.name,
                        isHardwareAccelerated = isHardware
                    )
                }
            }
        }
        return results
    }

    private fun buildClippingConfiguration(
        trimStartMs: Long,
        trimEndMs: Long?
    ): MediaItem.ClippingConfiguration {
        val builder = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(trimStartMs.coerceAtLeast(0L))
        if (trimEndMs != null && trimEndMs > trimStartMs) {
            builder.setEndPositionMs(trimEndMs)
        }
        return builder.build()
    }

    private fun normalizeVideoMimeType(mimeType: String): String {
        return when (mimeType.lowercase()) {
            MimeTypes.VIDEO_H265, "hevc", "h265" -> MimeTypes.VIDEO_H265
            MimeTypes.VIDEO_AV1, "av1", "av01" -> MimeTypes.VIDEO_AV1
            else -> MimeTypes.VIDEO_H264
        }
    }
}
