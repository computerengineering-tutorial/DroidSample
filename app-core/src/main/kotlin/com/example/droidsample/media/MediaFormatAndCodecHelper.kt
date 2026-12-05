package com.example.droidsample.media

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import java.nio.ByteBuffer

/**
 * Helper for constructing [MediaFormat] configurations (SDR/HDR video, audio, subtitle)
 * and probing/driving [MediaCodec] encoder and decoder instances with API-level guards.
 */
object MediaFormatAndCodecHelper {

    /**
     * Configuration parameters for building a video [MediaFormat].
     */
    data class VideoFormatConfig(
        val mimeType: String = MediaFormat.MIMETYPE_VIDEO_AVC,
        val width: Int = 1920,
        val height: Int = 1080,
        val bitrate: Int = 8_000_000,
        val frameRate: Float = 30f,
        val iFrameIntervalSeconds: Int = 1,
        val colorFormat: Int = MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
        val bitrateMode: Int = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR,
        val colorRange: Int = MediaFormat.COLOR_RANGE_LIMITED,
        val colorStandard: Int = MediaFormat.COLOR_STANDARD_BT709,
        val colorTransfer: Int = MediaFormat.COLOR_TRANSFER_SDR_VIDEO,
        val hdrStaticInfo: ByteArray? = null,
        val lowLatency: Boolean = false,
        val allowFrameDrop: Boolean? = null,
        val colorTransferRequest: Int? = null,
        val requireMemorySafeSecurityModel: Boolean = false
    )

    /**
     * Summary of a [MediaFormat] instance's keys, types, and enabled codec features.
     */
    data class FormatInspectionSummary(
        val mimeType: String?,
        val keyCount: Int,
        val keyValueTypes: Map<String, Int>,
        val features: Map<String, Boolean>,
        val formattedString: String
    )

    /**
     * Result of probing a [MediaCodec] configuration on the current device.
     */
    data class CodecProbeReport(
        val codecName: String,
        val canonicalName: String,
        val isEncoder: Boolean,
        val inputMime: String?,
        val outputMime: String?,
        val metricsCount: Int,
        val hasInputSurface: Boolean
    )

    /**
     * Builds a video [MediaFormat] using [MediaFormat.createVideoFormat] with optional HDR
     * color space metadata, low-latency tuning, and security model flags.
     */
    fun buildVideoFormat(config: VideoFormatConfig): MediaFormat {
        val format = MediaFormat.createVideoFormat(config.mimeType, config.width, config.height)
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, config.colorFormat)
        format.setInteger(MediaFormat.KEY_BIT_RATE, config.bitrate)
        format.setFloat(MediaFormat.KEY_FRAME_RATE, config.frameRate)
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, config.iFrameIntervalSeconds)
        format.setInteger(MediaFormat.KEY_BITRATE_MODE, config.bitrateMode)
        format.setInteger(MediaFormat.KEY_COLOR_RANGE, config.colorRange)
        format.setInteger(MediaFormat.KEY_COLOR_STANDARD, config.colorStandard)
        format.setInteger(MediaFormat.KEY_COLOR_TRANSFER, config.colorTransfer)

        config.hdrStaticInfo?.let { info ->
            format.setByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO, ByteBuffer.wrap(info))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && config.lowLatency) {
            format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            config.allowFrameDrop?.let { allowDrop ->
                format.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, if (allowDrop) 1 else 0)
            }
            config.colorTransferRequest?.let { request ->
                format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, request)
            }
        }

        if (Build.VERSION.SDK_INT >= 36 && config.requireMemorySafeSecurityModel) {
            format.setInteger(
                MediaFormat.KEY_SECURITY_MODEL,
                MediaFormat.FLAG_SECURITY_MODEL_MEMORY_SAFE
            )
        }

        return format
    }

    /**
     * Builds a 10-bit HLG BT.2020 HDR video [MediaFormat] preset.
     */
    fun buildHdrHlgVideoFormat(
        width: Int = 3840,
        height: Int = 2160,
        bitrate: Int = 20_000_000,
        frameRate: Float = 60f
    ): MediaFormat {
        return buildVideoFormat(
            VideoFormatConfig(
                mimeType = MediaFormat.MIMETYPE_VIDEO_HEVC,
                width = width,
                height = height,
                bitrate = bitrate,
                frameRate = frameRate,
                colorRange = MediaFormat.COLOR_RANGE_FULL,
                colorStandard = MediaFormat.COLOR_STANDARD_BT2020,
                colorTransfer = MediaFormat.COLOR_TRANSFER_HLG
            )
        )
    }

    /**
     * Builds an audio [MediaFormat] using [MediaFormat.createAudioFormat].
     */
    fun buildAudioFormat(
        mimeType: String = MediaFormat.MIMETYPE_AUDIO_AAC,
        sampleRate: Int = 48_000,
        channelCount: Int = 2,
        bitrate: Int = 128_000,
        aacProfile: Int = MediaCodecInfo.CodecProfileLevel.AACObjectLC,
        maxInputSize: Int = 16_384,
        channelMask: Int? = null
    ): MediaFormat {
        val format = MediaFormat.createAudioFormat(mimeType, sampleRate, channelCount)
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, maxInputSize)
        if (mimeType == MediaFormat.MIMETYPE_AUDIO_AAC) {
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, aacProfile)
        }
        if (channelMask != null) {
            format.setInteger(MediaFormat.KEY_CHANNEL_MASK, channelMask)
        }
        return format
    }

    /**
     * Builds a subtitle/caption [MediaFormat] using [MediaFormat.createSubtitleFormat].
     */
    fun buildSubtitleFormat(
        mimeType: String = MediaFormat.MIMETYPE_TEXT_VTT,
        language: String = "en",
        captionServiceNumber: Int? = null
    ): MediaFormat {
        val format = MediaFormat.createSubtitleFormat(mimeType, language)
        format.setString(MediaFormat.KEY_LANGUAGE, language)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && captionServiceNumber != null) {
            format.setInteger(MediaFormat.KEY_CAPTION_SERVICE_NUMBER, captionServiceNumber)
        }
        return format
    }

    /**
     * Toggles a codec feature flag on [format] and optionally removes a deprecated key.
     */
    fun configureFormatFeature(
        format: MediaFormat,
        feature: String,
        enabled: Boolean,
        removeKeyIfPresent: String? = null
    ) {
        if (enabled) {
            format.setFeatureEnabled(feature, true)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && format.containsFeature(feature)) {
            format.removeFeature(feature)
        } else {
            format.setFeatureEnabled(feature, false)
        }
        if (removeKeyIfPresent != null && format.containsKey(removeKeyIfPresent)) {
            format.removeKey(removeKeyIfPresent)
        }
    }

    /**
     * Inspects all keys, value types, and feature flags on a [MediaFormat].
     */
    fun inspectFormatSummary(format: MediaFormat): FormatInspectionSummary {
        val mime = if (format.containsKey(MediaFormat.KEY_MIME)) {
            format.getString(MediaFormat.KEY_MIME)
        } else null

        val keyTypes = linkedMapOf<String, Int>()
        val featureMap = linkedMapOf<String, Boolean>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            for (key in format.keys) {
                keyTypes[key] = format.getValueTypeForKey(key)
            }
            for (feature in format.features) {
                if (format.containsFeature(feature)) {
                    featureMap[feature] = format.getFeatureEnabled(feature)
                }
            }
        }

        return FormatInspectionSummary(
            mimeType = mime,
            keyCount = keyTypes.size,
            keyValueTypes = keyTypes,
            features = featureMap,
            formattedString = format.toString()
        )
    }

    /**
     * Probes configuring and starting a [MediaCodec] encoder or decoder for [format].
     * Gracefully handles missing hardware codecs or unsupported configurations.
     */
    fun probeCodecConfiguration(
        mimeType: String,
        format: MediaFormat,
        isEncoder: Boolean,
        useSurfaceInput: Boolean = false
    ): Result<CodecProbeReport> {
        var codec: MediaCodec? = null
        return try {
            val regularList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val matchedName = if (isEncoder) {
                regularList.findEncoderForFormat(format)
            } else {
                regularList.findDecoderForFormat(format)
            }

            codec = when {
                matchedName != null -> MediaCodec.createByCodecName(matchedName)
                isEncoder -> MediaCodec.createEncoderByType(mimeType)
                else -> MediaCodec.createDecoderByType(mimeType)
            }

            val flags = if (isEncoder) MediaCodec.CONFIGURE_FLAG_ENCODE else 0
            codec.configure(format, null, null, flags)

            if (!isEncoder && mimeType.startsWith("video/")) {
                codec.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            }

            var hasInputSurface = false
            if (isEncoder && useSurfaceInput) {
                val surface = codec.createInputSurface()
                hasInputSurface = true
                surface.release()
            }

            codec.start()

            if (isEncoder) {
                val params = Bundle().apply {
                    putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, 4_000_000)
                    putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        putInt(MediaCodec.PARAMETER_KEY_LOW_LATENCY, 1)
                    }
                }
                runCatching { codec.setParameters(params) }
            }

            val codecName = codec.name
            val isEncoderCodec = codec.codecInfo.isEncoder
            val inputMime = runCatching { codec.inputFormat.getString(MediaFormat.KEY_MIME) }.getOrNull()
            val outputMime = runCatching { codec.outputFormat.getString(MediaFormat.KEY_MIME) }.getOrNull()
            val canonicalName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                codec.canonicalName
            } else {
                codecName
            }
            val metricsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { codec.metrics.size() }.getOrDefault(0)
            } else 0

            codec.flush()
            codec.stop()
            codec.reset()

            Result.success(
                CodecProbeReport(
                    codecName = codecName,
                    canonicalName = canonicalName,
                    isEncoder = isEncoderCodec,
                    inputMime = inputMime,
                    outputMime = outputMime,
                    metricsCount = metricsCount,
                    hasInputSurface = hasInputSurface
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { codec?.release() }
        }
    }

    /**
     * Feeds a single input buffer (or signals end-of-stream) into a started [MediaCodec].
     */
    fun feedInputBuffer(
        codec: MediaCodec,
        data: ByteArray?,
        presentationTimeUs: Long,
        flags: Int = 0,
        timeoutUs: Long = 10_000L
    ): Boolean {
        if (data == null && (flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
            return runCatching {
                codec.signalEndOfInputStream()
                true
            }.getOrDefault(false)
        }

        val index = codec.dequeueInputBuffer(timeoutUs)
        if (index < 0) return false

        val buffer = codec.getInputBuffer(index) ?: return false
        buffer.clear()
        val payload = data ?: ByteArray(0)
        val writeSize = payload.size.coerceAtMost(buffer.remaining())
        buffer.put(payload, 0, writeSize)
        codec.queueInputBuffer(index, 0, writeSize, presentationTimeUs, flags)
        return true
    }

    /**
     * Drains available output buffers from a started [MediaCodec] and returns observed buffer flags.
     */
    fun drainCodecBuffers(
        codec: MediaCodec,
        timeoutUs: Long = 10_000L
    ): List<Int> {
        val observedFlags = mutableListOf<Int>()
        val info = MediaCodec.BufferInfo()

        @Suppress("DEPRECATION")
        val infoOutputBuffersChanged = MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED

        while (true) {
            val outIndex = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    // Caller may inspect codec.outputFormat
                }
                outIndex == infoOutputBuffersChanged -> {
                    // Legacy notification; getOutputBuffer(index) remains valid
                }
                outIndex >= 0 -> {
                    codec.getOutputBuffer(outIndex)
                    observedFlags.add(info.flags)
                    val isDecodeOnly = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        (info.flags and MediaCodec.BUFFER_FLAG_DECODE_ONLY) != 0
                    codec.releaseOutputBuffer(outIndex, !isDecodeOnly && info.size > 0)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
                else -> break
            }
        }
        return observedFlags
    }
}
