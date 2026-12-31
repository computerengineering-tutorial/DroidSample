package com.example.droidsample.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCas
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.metrics.LogSessionId
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * Media pipeline processing engine using MediaMetadataRetriever, MediaExtractor, and MediaMuxer.
 */
class MediaPipelineProcessor(private val context: Context) {

    data class TrackDetailInfo(
        val trackIndex: Int,
        val mimeType: String?,
        val isVideo: Boolean,
        val isAudio: Boolean,
        val width: Int = 0,
        val height: Int = 0,
        val frameRate: Int = 0,
        val channelCount: Int = 0,
        val sampleRate: Int = 0,
        val bitrate: Long = 0,
        val durationUs: Long = 0,
        val language: String? = null,
        val colorRange: String? = null,
        val colorStandard: String? = null,
        val colorTransfer: String? = null,
        val rotationDegrees: Int = 0,
        val codecsString: String? = null,
        val hasHdrStaticInfo: Boolean = false,
        val hasHdr10PlusInfo: Boolean = false,
        val formatKeyCount: Int = 0,
        val enabledFeatures: List<String> = emptyList(),
        val audioPresentationCount: Int = 0
    )

    data class MediaFileInfo(
        val title: String?,
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val rotation: Int,
        val bitrate: Long,
        val mimeType: String?,
        val date: String?,
        val location: String?,
        val hasVideo: Boolean,
        val hasAudio: Boolean,
        val fileSizeBytes: Long,
        val cachedDurationUs: Long = -1L,
        val hasCacheReachedEndOfStream: Boolean = false,
        val hasDrmInitData: Boolean = false,
        val psshEntryCount: Int = 0,
        val logSessionId: String? = null,
        val extractorMetricsCount: Int = 0,
        val tracks: List<TrackDetailInfo>
    )

    /**
     * Snapshot of a single demuxed sample inspected after seeking in [MediaExtractor].
     */
    data class SampleTimelineReport(
        val trackIndex: Int,
        val sampleTimeUs: Long,
        val sampleSizeBytes: Long,
        val isSyncFrame: Boolean,
        val isEncrypted: Boolean,
        val isPartialFrame: Boolean,
        val hasCryptoInfo: Boolean
    )

    /**
     * Inspects media file by extracting metadata and tracks.
     */
    suspend fun inspectMediaFile(uri: Uri): Result<MediaFileInfo> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: run {
                return@withContext Result.failure(IllegalArgumentException("Could not open file descriptor for URI: $uri"))
            }

            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            val date = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
            val location = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != null
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null

            // Inspect tracks using MediaExtractor
            val trackCount = extractor.trackCount
            val tracks = mutableListOf<TrackDetailInfo>()

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME)
                val isVideoTrack = trackMime?.startsWith("video/") == true
                val isAudioTrack = trackMime?.startsWith("audio/") == true

                val trackWidth = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
                val trackHeight = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
                val frameRate = when {
                    format.containsKey(MediaFormat.KEY_FRAME_RATE) -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            format.getNumber(MediaFormat.KEY_FRAME_RATE, 0).toInt()
                        } else {
                            format.getInteger(MediaFormat.KEY_FRAME_RATE)
                        }
                    }
                    else -> 0
                }
                val channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
                val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
                val trackBitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) format.getInteger(MediaFormat.KEY_BIT_RATE).toLong() else 0L
                val trackDuration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                val language = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) format.getString(MediaFormat.KEY_LANGUAGE) else null

                val colorRange = if (format.containsKey(MediaFormat.KEY_COLOR_RANGE)) {
                    resolveColorRangeName(format.getInteger(MediaFormat.KEY_COLOR_RANGE))
                } else null
                val colorStandard = if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) {
                    resolveColorStandardName(format.getInteger(MediaFormat.KEY_COLOR_STANDARD))
                } else null
                val colorTransfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                    resolveColorTransferName(format.getInteger(MediaFormat.KEY_COLOR_TRANSFER))
                } else null
                val trackRotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                    format.getInteger(MediaFormat.KEY_ROTATION)
                } else 0
                val codecsString = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && format.containsKey(MediaFormat.KEY_CODECS_STRING)) {
                    format.getString(MediaFormat.KEY_CODECS_STRING)
                } else null
                val hasHdrStatic = format.containsKey(MediaFormat.KEY_HDR_STATIC_INFO) &&
                    format.getByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO) != null
                val hasHdr10Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    format.containsKey(MediaFormat.KEY_HDR10_PLUS_INFO) &&
                    format.getByteBuffer(MediaFormat.KEY_HDR10_PLUS_INFO) != null

                val formatKeyCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    format.keys.size
                } else 0

                val enabledFeatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    format.features.filter { feature ->
                        format.containsFeature(feature) && format.getFeatureEnabled(feature)
                    }
                } else emptyList()

                val audioPresentations = if (isAudioTrack && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching { extractor.getAudioPresentations(i).size }.getOrDefault(0)
                } else 0

                tracks.add(
                    TrackDetailInfo(
                        trackIndex = i,
                        mimeType = trackMime,
                        isVideo = isVideoTrack,
                        isAudio = isAudioTrack,
                        width = trackWidth,
                        height = trackHeight,
                        frameRate = frameRate,
                        channelCount = channelCount,
                        sampleRate = sampleRate,
                        bitrate = trackBitrate,
                        durationUs = trackDuration,
                        language = language,
                        colorRange = colorRange,
                        colorStandard = colorStandard,
                        colorTransfer = colorTransfer,
                        rotationDegrees = trackRotation,
                        codecsString = codecsString,
                        hasHdrStaticInfo = hasHdrStatic,
                        hasHdr10PlusInfo = hasHdr10Plus,
                        formatKeyCount = formatKeyCount,
                        enabledFeatures = enabledFeatures,
                        audioPresentationCount = audioPresentations
                    )
                )
            }

            val cachedDurationUs = extractor.cachedDuration
            val cacheEos = extractor.hasCacheReachedEndOfStream()
            val hasDrmInit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                extractor.drmInitData != null
            } else false
            val psshCount = runCatching { extractor.psshInfo?.size ?: 0 }.getOrDefault(0)
            val logSessionId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val id = extractor.logSessionId
                if (id != LogSessionId.LOG_SESSION_ID_NONE) id.stringId else null
            } else null
            val metricsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { extractor.metrics.size() }.getOrDefault(0)
            } else 0

            val fileSize = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.statSize ?: 0L
            }.getOrDefault(0L)

            Result.success(
                MediaFileInfo(
                    title = title,
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    rotation = rotation,
                    bitrate = bitrate,
                    mimeType = mimeType,
                    date = date,
                    location = location,
                    hasVideo = hasVideo,
                    hasAudio = hasAudio,
                    fileSizeBytes = fileSize,
                    cachedDurationUs = cachedDurationUs,
                    hasCacheReachedEndOfStream = cacheEos,
                    hasDrmInitData = hasDrmInit,
                    psshEntryCount = psshCount,
                    logSessionId = logSessionId,
                    extractorMetricsCount = metricsCount,
                    tracks = tracks
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            retriever.release()
            extractor.release()
        }
    }

    /**
     * Extracts a video frame thumbnail at a given time in microseconds.
     */
    suspend fun extractThumbnailAtTime(
        uri: Uri,
        timeUs: Long,
        option: Int = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                val bitmap = retriever.getFrameAtTime(timeUs, option)
                if (bitmap != null) {
                    Result.success(bitmap)
                } else {
                    Result.failure(IllegalStateException("No frame decoded at timestamp $timeUs us"))
                }
            } ?: Result.failure(IllegalArgumentException("Could not open file descriptor for URI: $uri"))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            retriever.release()
        }
    }

    /**
     * Demuxes and remuxes a video to strip its audio track or create a video-only MP4 container.
     * Optionally applies [orientationHint] (0, 90, 180, 270) and GPS [location] (latitude, longitude).
     */
    suspend fun extractVideoTrackOnly(
        inputUri: Uri,
        outputFile: File,
        orientationHint: Int = 0,
        location: Pair<Float, Float>? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            context.contentResolver.openFileDescriptor(inputUri, "r")?.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to read $inputUri"))

            val trackCount = extractor.trackCount
            var videoTrackIndex = -1
            var videoFormat: MediaFormat? = null

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("video/") == true) {
                    videoTrackIndex = i
                    videoFormat = format
                    break
                }
            }

            if (videoTrackIndex == -1 || videoFormat == null) {
                return@withContext Result.failure(IllegalStateException("No video track found in input media"))
            }

            extractor.selectTrack(videoTrackIndex)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply {
                if (orientationHint in setOf(0, 90, 180, 270)) {
                    setOrientationHint(orientationHint)
                }
                if (location != null) {
                    setLocation(location.first, location.second)
                }
            }
            val muxerVideoTrack = muxer.addTrack(videoFormat)
            muxer.start()

            val maxBufferSize = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1024 * 1024)
            } else {
                1024 * 1024
            }

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    break
                }
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerVideoTrack, buffer, bufferInfo)
                extractor.advance()
            }

            muxer.stop()
            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            extractor.release()
            try {
                muxer?.release()
            } catch (_: Exception) {}
        }
    }

    /**
     * Extracts the audio track from an MP4 file into an M4A/AAC file container.
     */
    suspend fun extractAudioTrackOnly(
        inputUri: Uri,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            context.contentResolver.openFileDescriptor(inputUri, "r")?.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to read $inputUri"))

            val trackCount = extractor.trackCount
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || audioFormat == null) {
                return@withContext Result.failure(IllegalStateException("No audio track found in input media"))
            }

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val maxBufferSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
            } else {
                256 * 1024
            }

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    break
                }
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerAudioTrack, buffer, bufferInfo)
                extractor.advance()
            }

            muxer.stop()
            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            extractor.release()
            try {
                muxer?.release()
            } catch (_: Exception) {}
        }
    }

    /**
     * Seeks to [seekTimeUs] in the primary video (or first) track using [seekMode]
     * (e.g. [MediaExtractor.SEEK_TO_CLOSEST_SYNC], [MediaExtractor.SEEK_TO_NEXT_SYNC],
     * or [MediaExtractor.SEEK_TO_PREVIOUS_SYNC]) and inspects sample flags and crypto metadata.
     */
    suspend fun inspectSampleTimeline(
        inputUri: Uri,
        seekTimeUs: Long,
        seekMode: Int = MediaExtractor.SEEK_TO_CLOSEST_SYNC
    ): Result<SampleTimelineReport> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            context.contentResolver.openFileDescriptor(inputUri, "r")?.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to read $inputUri"))

            if (extractor.trackCount == 0) {
                return@withContext Result.failure(IllegalStateException("No tracks found in input media"))
            }

            var targetTrack = 0
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("video/") == true) {
                    targetTrack = i
                    break
                }
            }

            extractor.selectTrack(targetTrack)
            val validMode = when (seekMode) {
                MediaExtractor.SEEK_TO_NEXT_SYNC,
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC,
                MediaExtractor.SEEK_TO_CLOSEST_SYNC -> seekMode
                else -> MediaExtractor.SEEK_TO_CLOSEST_SYNC
            }
            extractor.seekTo(seekTimeUs, validMode)

            val trackIndex = extractor.sampleTrackIndex
            val sampleTime = extractor.sampleTime
            val sampleFlags = extractor.sampleFlags
            val sampleSize = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                extractor.sampleSize
            } else {
                -1L
            }

            val cryptoInfo = MediaCodec.CryptoInfo()
            val hasCryptoInfo = extractor.getSampleCryptoInfo(cryptoInfo)

            extractor.unselectTrack(targetTrack)

            Result.success(
                SampleTimelineReport(
                    trackIndex = trackIndex,
                    sampleTimeUs = sampleTime,
                    sampleSizeBytes = sampleSize,
                    isSyncFrame = (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0,
                    isEncrypted = (sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0,
                    isPartialFrame = (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0,
                    hasCryptoInfo = hasCryptoInfo
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            extractor.release()
        }
    }

    /**
     * Exercises advanced [MediaMetadataRetriever] frame/image/metadata APIs (`getScaledFrameAtTime`,
     * `getFrameAtIndex`, `getFramesAtIndex`, `getImageAtIndex`, `getPrimaryImage`, `getEmbeddedPicture`,
     * `close()`, color/EXIF/XMP/frame-count keys) and [MediaExtractor.getCasInfo] / `setMediaCas`.
     */
    suspend fun inspectAdvancedRetrieverAndCas(uri: Uri): String = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        val parts = mutableListOf<String>()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: return@withContext "Unable to open URI: $uri"

            val embeddedPic = retriever.getEmbeddedPicture()
            parts.add("EmbeddedPic=${embeddedPic?.size ?: 0}B")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val scaled = runCatching {
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST, 160, 90)
                }.getOrNull()
                val nextSync = runCatching {
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_NEXT_SYNC, 160, 90)
                }.getOrNull()
                val prevSync = runCatching {
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC, 160, 90)
                }.getOrNull()
                parts.add("ScaledFrames=[closest=${scaled != null}, nextSync=${nextSync != null}, prevSync=${prevSync != null}]")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val frame0 = runCatching { retriever.getFrameAtIndex(0) }.getOrNull()
                val frames = runCatching { retriever.getFramesAtIndex(0, 2) }.getOrNull()
                val image0 = runCatching { retriever.getImageAtIndex(0) }.getOrNull()
                val primary = runCatching { retriever.getPrimaryImage() }.getOrNull()
                parts.add("Indexed=[frame0=${frame0 != null}, batch=${frames?.size ?: 0}, img0=${image0 != null}, primary=${primary != null}]")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val colorStd = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_STANDARD)
                val colorTr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)
                val colorRng = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_RANGE)
                val frameCnt = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                val imgCnt = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_IMAGE_COUNT)
                val exifOff = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_EXIF_OFFSET)
                val exifLen = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_EXIF_LENGTH)
                val xmpOff = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_XMP_OFFSET)
                val xmpLen = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_XMP_LENGTH)
                parts.add("Meta=[std=$colorStd, tr=$colorTr, rng=$colorRng, frames=$frameCnt, imgs=$imgCnt, exif=$exifOff+$exifLen, xmp=$xmpOff+$xmpLen]")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val trackCount = extractor.trackCount
                val casInfos = (0 until trackCount).mapNotNull { idx -> extractor.getCasInfo(idx) }
                parts.add("MediaExtractor.casInfoCount=${casInfos.size}")
                val firstSystemId = casInfos.firstOrNull()?.systemId
                if (firstSystemId != null) {
                    runCatching {
                        MediaCas(firstSystemId).use { cas ->
                            @Suppress("DEPRECATION")
                            extractor.setMediaCas(cas)
                        }
                        parts.add("setMediaCas=applied(sysId=$firstSystemId)")
                    }.onFailure {
                        parts.add("setMediaCas=${it.javaClass.simpleName}")
                    }
                }
            }
            parts.joinToString(" | ")
        } catch (t: Throwable) {
            "Retriever/CAS probe error: ${t.javaClass.simpleName}: ${t.localizedMessage}"
        } finally {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { retriever.close() }
            } else {
                runCatching { retriever.release() }
            }
            runCatching { extractor.release() }
        }
    }

    companion object {
        fun resolveColorRangeName(colorRange: Int): String = when (colorRange) {
            MediaFormat.COLOR_RANGE_FULL -> "Full"
            MediaFormat.COLOR_RANGE_LIMITED -> "Limited"
            else -> "Unknown ($colorRange)"
        }

        fun resolveColorStandardName(colorStandard: Int): String = when (colorStandard) {
            MediaFormat.COLOR_STANDARD_BT2020 -> "BT.2020"
            MediaFormat.COLOR_STANDARD_BT709 -> "BT.709"
            MediaFormat.COLOR_STANDARD_BT601_NTSC -> "BT.601 NTSC"
            MediaFormat.COLOR_STANDARD_BT601_PAL -> "BT.601 PAL"
            else -> "Unknown ($colorStandard)"
        }

        fun resolveColorTransferName(colorTransfer: Int): String = when (colorTransfer) {
            MediaFormat.COLOR_TRANSFER_HLG -> "HLG"
            MediaFormat.COLOR_TRANSFER_ST2084 -> "ST2084 (PQ)"
            MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> "SDR Video"
            MediaFormat.COLOR_TRANSFER_LINEAR -> "Linear"
            else -> "Unknown ($colorTransfer)"
        }
    }
}
