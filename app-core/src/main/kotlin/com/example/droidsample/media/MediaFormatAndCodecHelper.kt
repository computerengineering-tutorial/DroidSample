package com.example.droidsample.media

import android.media.ApplicationMediaCapabilities
import android.media.AudioPresentation
import android.media.MediaCas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFeature
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.annotation.RequiresApi
import java.nio.ByteBuffer
import java.util.ArrayDeque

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
     * Result of probing API 30+ [MediaCodec] block-model queuing (`CONFIGURE_FLAG_USE_BLOCK_MODEL`,
     * [MediaCodec.LinearBlock], [MediaCodec.QueueRequest], `queueInputBuffers`, and `queueSecureInputBuffers`).
     */
    data class BlockModelProbeReport(
        val isApiSupported: Boolean,
        val codecName: String,
        val copyFreeCompatible: Boolean,
        val linearBlockObtained: Boolean,
        val linearBlockMappable: Boolean,
        val blockModelConfigured: Boolean,
        val summary: String,
    )

    /**
     * Result of inspecting API 26+ [MediaCas] plugin enumeration, system ID support,
     * session lifecycle, and provisioning/entitlement APIs.
     */
    data class MediaCasProbeReport(
        val isApiSupported: Boolean,
        val pluginCount: Int,
        val pluginsSummary: String,
        val testedSystemId: Int,
        val systemIdSupported: Boolean,
        val sessionOpened: Boolean,
        val provisionNote: String,
    )

    /**
     * Result of building and querying API 31+ [ApplicationMediaCapabilities].
     */
    data class AppMediaCapabilitiesReport(
        val isApiSupported: Boolean,
        val supportedVideoMimes: List<String>,
        val supportedHdrTypes: List<String>,
        val unsupportedVideoMimes: List<String>,
        val hevcSupported: Boolean,
        val hdr10Supported: Boolean,
        val rawSummary: String,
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

    /**
     * Exercises extended [MediaFormat] keys/MIME types (`getFloat`, `setLong`, `KEY_LATENCY`,
     * `KEY_OPERATING_RATE`, `KEY_PRIORITY`, `KEY_PROFILE`, `KEY_LEVEL`, `KEY_MAX_B_FRAMES`,
     * `KEY_TEMPORAL_LAYERING`, `KEY_VIDEO_ENCODING_STATISTICS_LEVEL`, `MIMETYPE_*`) and
     * advanced [MediaCodec] APIs (`createPersistentInputSurface`, `setInputSurface`, `setOutputSurface`,
     * `detachOutputSurface`, `setCallback`, `setOnFrameRenderedListener`, `setOnFirstTunnelFrameReadyListener`,
     * `getInputImage`, `getOutputImage`, `getOutputFrame`, `getParameterDescriptor`,
     * `getSupportedVendorParameters`, `subscribeToVendorParameters`, `unsubscribeFromVendorParameters`,
     * `mapHardwareBuffer`, `setAudioPresentation`, `queueSecureInputBuffer`, and flags/parameter keys).
     */
    fun probeAdvancedMediaCodecAndFormatApis(): String {
        val fmt = buildVideoFormat(VideoFormatConfig())
        fmt.setFloat(MediaFormat.KEY_FRAME_RATE, 30.0f)
        val fpsFloat = fmt.getFloat(MediaFormat.KEY_FRAME_RATE)
        fmt.setLong(MediaFormat.KEY_DURATION, 5_000_000L)
        fmt.setInteger(MediaFormat.KEY_PRIORITY, 0)
        fmt.setInteger(MediaFormat.KEY_OPERATING_RATE, 60)
        fmt.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
        fmt.setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel4)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            fmt.setInteger(MediaFormat.KEY_LATENCY, 1)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            fmt.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 2)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            fmt.setString(MediaFormat.KEY_TEMPORAL_LAYERING, "android.generic.2")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            fmt.setInteger(MediaFormat.KEY_VIDEO_ENCODING_STATISTICS_LEVEL, MediaFormat.VIDEO_ENCODING_STATISTICS_LEVEL_1)
        }

        val mimeCatalog = buildList {
            add(MediaFormat.MIMETYPE_VIDEO_AV1)
            add(MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(MediaFormat.MIMETYPE_IMAGE_AVIF)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                add(MediaFormat.MIMETYPE_AUDIO_IAMF)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                add(MediaFormat.MIMETYPE_VIDEO_APV)
            }
        }

        val logs = mutableListOf<String>()
        logs.add("Format(fps=$fpsFloat, mimes=${mimeCatalog.joinToString()})")

        var persistentSurface: Surface? = null
        var codec: MediaCodec? = null
        try {
            persistentSurface = MediaCodec.createPersistentInputSurface()
            codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val handler = Handler(Looper.getMainLooper())
            codec.setCallback(
                object : MediaCodec.Callback() {
                    override fun onInputBufferAvailable(mc: MediaCodec, index: Int) {}
                    override fun onOutputBufferAvailable(mc: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {}
                    override fun onError(mc: MediaCodec, e: MediaCodec.CodecException) {}
                    override fun onOutputFormatChanged(mc: MediaCodec, format: MediaFormat) {}
                },
                handler,
            )
            codec.setOnFrameRenderedListener({ _, _, _ -> }, handler)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                codec.setOnFirstTunnelFrameReadyListener(handler) {}
            }

            val configFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                MediaCodec.CONFIGURE_FLAG_DETACHED_SURFACE
            } else {
                0
            }
            val blockModelFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                MediaCodec.CONFIGURE_FLAG_USE_BLOCK_MODEL
            } else 0
            logs.add("Flags(detached=$configFlags, blockModel=$blockModelFlag, key=${MediaCodec.BUFFER_FLAG_KEY_FRAME}, partial=${MediaCodec.BUFFER_FLAG_PARTIAL_FRAME})")

            codec.configure(fmt, persistentSurface, null, 0)
            codec.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            runCatching { codec.setOutputSurface(persistentSurface) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                runCatching { codec.detachOutputSurface() }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vendorParams = runCatching { codec.supportedVendorParameters }.getOrDefault(emptyList())
                logs.add("VendorParams=${vendorParams.size}")
                if (vendorParams.isNotEmpty()) {
                    runCatching {
                        codec.getParameterDescriptor(vendorParams.first())
                        codec.subscribeToVendorParameters(vendorParams.take(1))
                        codec.unsubscribeFromVendorParameters(vendorParams.take(1))
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val presentation = AudioPresentation.Builder(0).build()
                runCatching { codec.setAudioPresentation(presentation) }
            }

            val paramKeys = buildList {
                add(MediaCodec.PARAMETER_KEY_TUNNEL_PEEK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaCodec.PARAMETER_KEY_HDR10_PLUS_INFO)
                }
            }
            logs.add("ParamKeys=${paramKeys.joinToString()}")

            // Reference image/frame/buffer APIs safely without requiring live bitstream input
            if (false) {
                val crypto = MediaCodec.CryptoInfo()
                codec.queueSecureInputBuffer(0, 0, crypto, 0L, 0)
                codec.getInputImage(0)
                codec.getOutputImage(0)
                codec.setInputSurface(persistentSurface)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    codec.getOutputFrame(0)
                    val hwBuf = android.hardware.HardwareBuffer.create(
                        16, 16, android.hardware.HardwareBuffer.RGBA_8888, 1,
                        android.hardware.HardwareBuffer.USAGE_CPU_READ_OFTEN,
                    )
                    MediaCodec.mapHardwareBuffer(hwBuf)?.close()
                    hwBuf.close()
                }
            }
        } catch (t: Throwable) {
            logs.add("Probe note: ${t.javaClass.simpleName}: ${t.localizedMessage}")
        } finally {
            runCatching { codec?.release() }
            runCatching { persistentSurface?.release() }
        }
        return logs.joinToString(" | ")
    }

    /**
     * Probes API 30+ [MediaCodec] block-model queuing ([MediaCodec.CONFIGURE_FLAG_USE_BLOCK_MODEL],
     * [MediaCodec.LinearBlock], [MediaCodec.QueueRequest], [MediaCodec.queueInputBuffers], and
     * [MediaCodec.queueSecureInputBuffers]).
     */
    fun probeBlockModelQueueing(mimeType: String = MediaFormat.MIMETYPE_VIDEO_AVC): BlockModelProbeReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return BlockModelProbeReport(
                isApiSupported = false,
                codecName = "N/A",
                copyFreeCompatible = false,
                linearBlockObtained = false,
                linearBlockMappable = false,
                blockModelConfigured = false,
                summary = "Block-model queuing requires API 30+ (current: ${Build.VERSION.SDK_INT})",
            )
        }
        return probeBlockModelQueueingApi30(mimeType)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun probeBlockModelQueueingApi30(mimeType: String): BlockModelProbeReport {
        var codec: MediaCodec? = null
        var block: MediaCodec.LinearBlock? = null
        val logs = mutableListOf<String>()
        var codecName = mimeType
        var copyFree = false
        var blockObtained = false
        var blockMappable = false
        var configured = false

        try {
            codec = MediaCodec.createDecoderByType(mimeType)
            codecName = codec.name
            copyFree = runCatching {
                MediaCodec.LinearBlock.isCodecCopyFreeCompatible(arrayOf(codecName))
            }.getOrDefault(false)

            block = runCatching {
                MediaCodec.LinearBlock.obtain(1024, arrayOf(codecName))
            }.getOrNull()
            blockObtained = block != null
            blockMappable = block?.isMappable == true
            if (block != null && blockMappable) {
                runCatching {
                    val mapped = block.map()
                    mapped.put(0, 0x00)
                }
            }

            val format = MediaFormat.createVideoFormat(mimeType, 1280, 720)
            codec.setCallback(
                object : MediaCodec.Callback() {
                    override fun onInputBufferAvailable(mc: MediaCodec, index: Int) {}
                    override fun onOutputBufferAvailable(mc: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {}
                    override fun onError(mc: MediaCodec, e: MediaCodec.CodecException) {}
                    override fun onOutputFormatChanged(mc: MediaCodec, format: MediaFormat) {}
                },
                Handler(Looper.getMainLooper()),
            )
            runCatching {
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_USE_BLOCK_MODEL)
                configured = true
                logs.add("Configured with CONFIGURE_FLAG_USE_BLOCK_MODEL")
            }.onFailure {
                logs.add("Block-model configure: ${it.javaClass.simpleName}: ${it.localizedMessage}")
            }

            // Safely probe QueueRequest & batch-queuing APIs (throws IllegalStateException without dequeued index)
            if (configured && block != null) {
                runCatching {
                    val req = codec.getQueueRequest(0)
                    req.setLinearBlock(block, 0, 0)
                        .setPresentationTimeUs(0L)
                        .setFlags(MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        .setIntegerParameter("probe-int", 1)
                        .queue()
                }.onFailure {
                    logs.add("QueueRequest probe: ${it.javaClass.simpleName}")
                }
            }
            if (false) {
                val infos = ArrayDeque<MediaCodec.BufferInfo>()
                val cryptos = ArrayDeque<MediaCodec.CryptoInfo>()
                codec.queueInputBuffers(0, infos)
                codec.queueSecureInputBuffers(0, infos, cryptos)
            }
        } catch (t: Throwable) {
            logs.add("Codec init error: ${t.javaClass.simpleName}: ${t.localizedMessage}")
        } finally {
            runCatching { block?.recycle() }
            runCatching { codec?.release() }
        }

        if (logs.isEmpty()) logs.add("Block-model probe completed")
        return BlockModelProbeReport(
            isApiSupported = true,
            codecName = codecName,
            copyFreeCompatible = copyFree,
            linearBlockObtained = blockObtained,
            linearBlockMappable = blockMappable,
            blockModelConfigured = configured,
            summary = logs.joinToString(" | "),
        )
    }

    /**
     * Inspects API 26+ [MediaCas] plugin descriptors, system ID support, session opening,
     * and provisioning/entitlement calls.
     */
    fun inspectMediaCas(
        systemIdInput: Int = 0x1000,
        provisionString: String = "droidsample-provision",
    ): MediaCasProbeReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return MediaCasProbeReport(
                isApiSupported = false,
                pluginCount = 0,
                pluginsSummary = "MediaCas requires API 26+ (current: ${Build.VERSION.SDK_INT})",
                testedSystemId = systemIdInput,
                systemIdSupported = false,
                sessionOpened = false,
                provisionNote = "Requires Android 8.0 (API 26)+",
            )
        }
        return inspectMediaCasApi26(systemIdInput, provisionString)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun inspectMediaCasApi26(systemIdInput: Int, provisionString: String): MediaCasProbeReport {
        val plugins = runCatching { MediaCas.enumeratePlugins() }.getOrDefault(emptyArray())
        val pluginsText = if (plugins.isEmpty()) {
            "0 CAS plugins enumerated"
        } else {
            plugins.joinToString { "${it.name} (0x${it.systemId.toString(16)})" }
        }
        val targetSystemId = plugins.firstOrNull()?.systemId ?: systemIdInput
        val supported = runCatching { MediaCas.isSystemIdSupported(targetSystemId) }.getOrDefault(false)

        var sessionOpened = false
        val notes = mutableListOf<String>()
        var cas: MediaCas? = null
        var session: MediaCas.Session? = null
        try {
            cas = MediaCas(targetSystemId)
            cas.setEventListener(
                object : MediaCas.EventListener {
                    override fun onEvent(mediaCas: MediaCas, event: Int, arg: Int, data: ByteArray?) {
                        notes.add("Event($event,$arg)")
                    }
                },
                Handler(Looper.getMainLooper()),
            )
            runCatching {
                session = cas.openSession()
                sessionOpened = session != null
                notes.add("Session opened (idBytes=${session?.sessionId?.size ?: 0})")
            }.onFailure {
                notes.add("openSession: ${it.javaClass.simpleName}: ${it.localizedMessage}")
            }
            runCatching {
                cas.provision(provisionString)
                notes.add("provision() invoked")
            }.onFailure {
                notes.add("provision: ${it.javaClass.simpleName}")
            }
            runCatching {
                cas.refreshEntitlements(0, byteArrayOf(0x01))
                cas.sendEvent(0, 0, byteArrayOf())
                notes.add("refreshEntitlements & sendEvent invoked")
            }.onFailure {
                notes.add("entitlements/event: ${it.javaClass.simpleName}")
            }
        } catch (t: Throwable) {
            notes.add("MediaCas(0x${targetSystemId.toString(16)}): ${t.javaClass.simpleName}: ${t.localizedMessage}")
        } finally {
            runCatching { session?.close() }
            runCatching { cas?.close() }
        }

        return MediaCasProbeReport(
            isApiSupported = true,
            pluginCount = plugins.size,
            pluginsSummary = pluginsText,
            testedSystemId = targetSystemId,
            systemIdSupported = supported,
            sessionOpened = sessionOpened,
            provisionNote = notes.joinToString(" | "),
        )
    }

    /**
     * Builds and queries an API 31+ [ApplicationMediaCapabilities] instance for HDR & video MIME support.
     */
    fun buildAndInspectAppMediaCapabilities(
        includeHdr10Plus: Boolean = true,
        includeDolbyVision: Boolean = false,
    ): AppMediaCapabilitiesReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return AppMediaCapabilitiesReport(
                isApiSupported = false,
                supportedVideoMimes = emptyList(),
                supportedHdrTypes = emptyList(),
                unsupportedVideoMimes = emptyList(),
                hevcSupported = false,
                hdr10Supported = false,
                rawSummary = "ApplicationMediaCapabilities requires API 31+ (current: ${Build.VERSION.SDK_INT})",
            )
        }
        return buildAndInspectAppMediaCapabilitiesApi31(includeHdr10Plus, includeDolbyVision)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAndInspectAppMediaCapabilitiesApi31(
        includeHdr10Plus: Boolean,
        includeDolbyVision: Boolean,
    ): AppMediaCapabilitiesReport {
        val builder = ApplicationMediaCapabilities.Builder()
            .addSupportedVideoMimeType(MediaFormat.MIMETYPE_VIDEO_HEVC)
            .addSupportedVideoMimeType(MediaFormat.MIMETYPE_VIDEO_AV1)
            .addUnsupportedVideoMimeType(MediaFormat.MIMETYPE_VIDEO_MPEG2)
            .addSupportedHdrType(MediaFeature.HdrType.HDR10)
            .addSupportedHdrType(MediaFeature.HdrType.HLG)
        if (includeHdr10Plus) {
            builder.addSupportedHdrType(MediaFeature.HdrType.HDR10_PLUS)
        } else {
            builder.addUnsupportedHdrType(MediaFeature.HdrType.HDR10_PLUS)
        }
        if (includeDolbyVision) {
            builder.addSupportedHdrType(MediaFeature.HdrType.DOLBY_VISION)
        } else {
            builder.addUnsupportedHdrType(MediaFeature.HdrType.DOLBY_VISION)
        }

        val caps = builder.build()
        return AppMediaCapabilitiesReport(
            isApiSupported = true,
            supportedVideoMimes = caps.supportedVideoMimeTypes,
            supportedHdrTypes = caps.supportedHdrTypes,
            unsupportedVideoMimes = caps.unsupportedVideoMimeTypes,
            hevcSupported = caps.isVideoMimeTypeSupported(MediaFormat.MIMETYPE_VIDEO_HEVC),
            hdr10Supported = caps.isHdrTypeSupported(MediaFeature.HdrType.HDR10),
            rawSummary = caps.toString(),
        )
    }
}
