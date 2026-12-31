package com.example.droidsample.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioRouting
import android.media.MediaDrm
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.SyncParams
import android.media.VolumeShaper
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Surface
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Robust controller wrapping Android MediaPlayer with reactive state streams.
 */
class MediaPlayerController(private val context: Context) {

    sealed interface PlayerState {
        data object Idle : PlayerState
        data object Preparing : PlayerState
        data class Ready(val durationMs: Int) : PlayerState
        data class Playing(val positionMs: Int, val durationMs: Int) : PlayerState
        data class Paused(val positionMs: Int, val durationMs: Int) : PlayerState
        data class Completed(val durationMs: Int) : PlayerState
        data class Error(val what: Int, val extra: Int, val message: String) : PlayerState
    }

    data class TrackSummary(
        val index: Int,
        val trackType: Int,
        val typeLabel: String,
        val language: String,
        val mimeType: String?
    )

    data class PlaybackParamsSummary(
        val speed: Float,
        val pitch: Float,
        val audioFallbackMode: Int
    )

    data class SyncParamsSummary(
        val syncSource: Int,
        val audioAdjustMode: Int,
        val tolerance: Float,
        val frameRate: Float
    )

    private var mediaPlayer: MediaPlayer? = null
    private var nextMediaPlayer: MediaPlayer? = null
    private var volumeShaper: VolumeShaper? = null
    private var progressJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _playerState = MutableStateFlow<PlayerState>(PlayerState.Idle)
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0)
    val currentPositionMs: StateFlow<Int> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0)
    val durationMs: StateFlow<Int> = _durationMs.asStateFlow()

    private val _isLooping = MutableStateFlow(false)
    val isLooping: StateFlow<Boolean> = _isLooping.asStateFlow()

    private val _volume = MutableStateFlow(1.0f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _eventLog = MutableStateFlow<List<String>>(emptyList())
    val eventLog: StateFlow<List<String>> = _eventLog.asStateFlow()

    private val _bufferingPercent = MutableStateFlow(0)
    val bufferingPercent: StateFlow<Int> = _bufferingPercent.asStateFlow()

    private val _videoSize = MutableStateFlow(0 to 0)
    val videoSize: StateFlow<Pair<Int, Int>> = _videoSize.asStateFlow()

    private val _routedDevices = MutableStateFlow<List<String>>(emptyList())
    val routedDevices: StateFlow<List<String>> = _routedDevices.asStateFlow()

    private val _trackList = MutableStateFlow<List<TrackSummary>>(emptyList())
    val trackList: StateFlow<List<TrackSummary>> = _trackList.asStateFlow()

    private var pendingSurfaceHolder: SurfaceHolder? = null
    private var pendingSurface: Surface? = null

    private val routingChangedListener: AudioRouting.OnRoutingChangedListener? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            AudioRouting.OnRoutingChangedListener { routing ->
                val deviceName = routing?.routedDevice?.productName?.toString() ?: "Unknown"
                appendEvent("Routing changed -> $deviceName")
                refreshRoutedDevices()
            }
        } else {
            null
        }

    private fun appendEvent(message: String) {
        _eventLog.value = (_eventLog.value + message).takeLast(30)
    }

    /** Clears the diagnostic event log. */
    fun clearEventLog() {
        _eventLog.value = emptyList()
    }

    /**
     * Prepares and loads the media source from a given Uri.
     */
    fun loadMedia(uri: Uri) {
        release()
        _playerState.value = PlayerState.Preparing

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, uri)
                setLooping(_isLooping.value)
                setVolume(_volume.value, _volume.value)

                pendingSurfaceHolder?.let { setDisplay(it) }
                pendingSurface?.let { setSurface(it) }

                setOnPreparedListener { mp ->
                    val dur = mp.duration
                    _durationMs.value = dur
                    _playerState.value = PlayerState.Ready(dur)
                    _videoSize.value = getVideoWidth() to getVideoHeight()
                    refreshTrackInfo()
                    refreshRoutedDevices()
                    appendEvent("Prepared (duration=${dur}ms, ${getVideoWidth()}x${getVideoHeight()})")
                }

                setOnCompletionListener {
                    stopProgressTracking()
                    _currentPositionMs.value = _durationMs.value
                    _playerState.value = PlayerState.Completed(_durationMs.value)
                }

                setOnErrorListener { _, what, extra ->
                    stopProgressTracking()
                    _playerState.value = PlayerState.Error(
                        what = what,
                        extra = extra,
                        message = "Playback error (what: $what, extra: $extra)"
                    )
                    true
                }

                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            _playerState.value = PlayerState.Error(
                what = -1,
                extra = -1,
                message = "Initialization failed: ${e.message}"
            )
        }
    }

    /**
     * Binds display surface to the MediaPlayer.
     */
    fun attachSurface(surfaceHolder: SurfaceHolder?) {
        pendingSurfaceHolder = surfaceHolder
        mediaPlayer?.setDisplay(surfaceHolder)
    }

    fun play() {
        val player = mediaPlayer ?: return
        if (!player.isPlaying) {
            player.start()
            _playerState.value = PlayerState.Playing(player.currentPosition, player.duration)
            startProgressTracking()
        }
    }

    fun pause() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            player.pause()
            stopProgressTracking()
            _playerState.value = PlayerState.Paused(player.currentPosition, player.duration)
        }
    }

    fun seekTo(positionMs: Int) {
        mediaPlayer?.let { player ->
            player.seekTo(positionMs)
            _currentPositionMs.value = positionMs
            val cur = _playerState.value
            if (cur is PlayerState.Paused) {
                _playerState.value = PlayerState.Paused(positionMs, player.duration)
            } else if (cur is PlayerState.Playing) {
                _playerState.value = PlayerState.Playing(positionMs, player.duration)
            }
        }
    }

    fun setLooping(enabled: Boolean) {
        _isLooping.value = enabled
        try {
            mediaPlayer?.setLooping(enabled)
        } catch (_: Throwable) {}
    }

    /** Returns whether the active [MediaPlayer] is currently looping via [MediaPlayer.isLooping]. */
    fun isLooping(): Boolean = try {
        mediaPlayer?.isLooping ?: _isLooping.value
    } catch (_: Throwable) {
        _isLooping.value
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0.0f, 1.0f)
        _volume.value = clamped
        mediaPlayer?.setVolume(clamped, clamped)
    }

    // -------------------------------------------------------------------------
    // Factory, Surface, Power & Playback Configuration
    // -------------------------------------------------------------------------

    /** Creates and prepares a [MediaPlayer] directly using [MediaPlayer.create]. */
    fun createFromUri(uri: Uri): Boolean {
        release()
        _playerState.value = PlayerState.Preparing
        return try {
            val created = MediaPlayer.create(context, uri)
            if (created == null) {
                _playerState.value = PlayerState.Error(-1, -1, "MediaPlayer.create returned null")
                appendEvent("MediaPlayer.create returned null")
                false
            } else {
                mediaPlayer = created
                created.setLooping(_isLooping.value)
                created.setVolume(_volume.value, _volume.value)
                pendingSurfaceHolder?.let { created.setDisplay(it) }
                pendingSurface?.let { created.setSurface(it) }
                val dur = created.duration
                _durationMs.value = dur
                _playerState.value = PlayerState.Ready(dur)
                _videoSize.value = getVideoWidth() to getVideoHeight()
                refreshTrackInfo()
                refreshRoutedDevices()
                appendEvent("MediaPlayer.create succeeded (duration=${dur}ms)")
                true
            }
        } catch (t: Throwable) {
            _playerState.value = PlayerState.Error(-1, -1, "create failed: ${t.message}")
            appendEvent("MediaPlayer.create failed: ${t.message}")
            false
        }
    }

    /** Attaches a [Surface] directly to the active [MediaPlayer]. */
    fun setSurface(surface: Surface?) {
        pendingSurface = surface
        try {
            mediaPlayer?.setSurface(surface)
            appendEvent("setSurface(${if (surface != null) "Surface" else "null"})")
        } catch (t: Throwable) {
            appendEvent("setSurface error: ${t.message}")
        }
    }

    /** Controls whether the screen stays on while playing. */
    fun setScreenOnWhilePlaying(screenOn: Boolean) {
        try {
            mediaPlayer?.setScreenOnWhilePlaying(screenOn)
            appendEvent("setScreenOnWhilePlaying($screenOn)")
        } catch (t: Throwable) {
            appendEvent("setScreenOnWhilePlaying error: ${t.message}")
        }
    }

    /** Configures the wake lock mode for the [MediaPlayer]. */
    fun setWakeMode(mode: Int = PowerManager.PARTIAL_WAKE_LOCK) {
        try {
            mediaPlayer?.setWakeMode(context, mode)
            appendEvent("setWakeMode($mode)")
        } catch (t: Throwable) {
            appendEvent("setWakeMode error: ${t.message}")
        }
    }

    /** Sets the legacy audio stream type (deprecated on API 26+, guarded for compatibility). */
    @Suppress("DEPRECATION")
    fun setAudioStreamType(streamType: Int = AudioManager.STREAM_MUSIC) {
        try {
            mediaPlayer?.setAudioStreamType(streamType)
            appendEvent("setAudioStreamType($streamType)")
        } catch (t: Throwable) {
            appendEvent("setAudioStreamType error: ${t.message}")
        }
    }

    /** Sets the video scaling mode (e.g., [MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT]). */
    fun setVideoScalingMode(mode: Int) {
        try {
            mediaPlayer?.setVideoScalingMode(mode)
            appendEvent("setVideoScalingMode($mode)")
        } catch (t: Throwable) {
            appendEvent("setVideoScalingMode error: ${t.message}")
        }
    }

    /** Chains a next [MediaPlayer] to start automatically after current playback completes. */
    fun setNextMediaPlayer(nextUri: Uri?) {
        try {
            nextMediaPlayer?.release()
            nextMediaPlayer = null
            if (nextUri == null) {
                mediaPlayer?.setNextMediaPlayer(null)
                appendEvent("Cleared next MediaPlayer")
                return
            }
            val next = MediaPlayer.create(context, nextUri)
            nextMediaPlayer = next
            mediaPlayer?.setNextMediaPlayer(next)
            appendEvent("setNextMediaPlayer(${nextUri.lastPathSegment})")
        } catch (t: Throwable) {
            appendEvent("setNextMediaPlayer error: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // Video Dimensions, Track Info & Timed Text
    // -------------------------------------------------------------------------

    /** Returns the intrinsic video width in pixels, or 0 if unavailable. */
    fun getVideoWidth(): Int = try {
        mediaPlayer?.getVideoWidth() ?: 0
    } catch (_: Throwable) {
        0
    }

    /** Returns the intrinsic video height in pixels, or 0 if unavailable. */
    fun getVideoHeight(): Int = try {
        mediaPlayer?.getVideoHeight() ?: 0
    } catch (_: Throwable) {
        0
    }

    /** Queries [MediaPlayer.getTrackInfo] and updates [trackList]. */
    fun refreshTrackInfo(): List<TrackSummary> {
        val list = try {
            val infos = mediaPlayer?.getTrackInfo().orEmpty()
            infos.mapIndexed { idx, info ->
                val label = when (info.trackType) {
                    MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_VIDEO -> "Video"
                    MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO -> "Audio"
                    MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT -> "TimedText"
                    MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE -> "Subtitle"
                    MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_METADATA -> "Metadata"
                    else -> "Unknown"
                }
                TrackSummary(
                    index = idx,
                    trackType = info.trackType,
                    typeLabel = label,
                    language = info.language ?: "und",
                    mimeType = info.format?.getString(android.media.MediaFormat.KEY_MIME)
                )
            }
        } catch (t: Throwable) {
            appendEvent("getTrackInfo error: ${t.message}")
            emptyList()
        }
        _trackList.value = list
        return list
    }

    /** Returns the currently selected track index for [trackType], or -1 if none. */
    fun getSelectedTrack(trackType: Int): Int = try {
        mediaPlayer?.getSelectedTrack(trackType) ?: -1
    } catch (t: Throwable) {
        appendEvent("getSelectedTrack error: ${t.message}")
        -1
    }

    /** Selects the track at [index]. */
    fun selectTrack(index: Int) {
        try {
            mediaPlayer?.selectTrack(index)
            appendEvent("selectTrack($index)")
        } catch (t: Throwable) {
            appendEvent("selectTrack($index) error: ${t.message}")
        }
    }

    /** Deselects the track at [index]. */
    fun deselectTrack(index: Int) {
        try {
            mediaPlayer?.deselectTrack(index)
            appendEvent("deselectTrack($index)")
        } catch (t: Throwable) {
            appendEvent("deselectTrack($index) error: ${t.message}")
        }
    }

    /** Adds an external timed text source (e.g., SRT) to the active [MediaPlayer]. */
    @Suppress("DEPRECATION")
    fun addTimedTextSource(
        uri: Uri,
        mimeType: String = MediaPlayer.MEDIA_MIMETYPE_TEXT_SUBRIP
    ) {
        try {
            mediaPlayer?.addTimedTextSource(context, uri, mimeType)
            refreshTrackInfo()
            appendEvent("addTimedTextSource(${uri.lastPathSegment}, $mimeType)")
        } catch (t: Throwable) {
            appendEvent("addTimedTextSource error: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // PlaybackParams, SyncParams, VolumeShaper & Aux Effects
    // -------------------------------------------------------------------------

    /** Reads the current [PlaybackParams] from the [MediaPlayer]. */
    fun getPlaybackParams(): PlaybackParamsSummary? = try {
        mediaPlayer?.getPlaybackParams()?.let { params ->
            PlaybackParamsSummary(
                speed = params.speed,
                pitch = params.pitch,
                audioFallbackMode = params.audioFallbackMode
            )
        }
    } catch (t: Throwable) {
        appendEvent("getPlaybackParams error: ${t.message}")
        null
    }

    /** Applies playback speed and pitch via [MediaPlayer.setPlaybackParams]. */
    fun setPlaybackParams(speed: Float, pitch: Float) {
        try {
            val params = PlaybackParams()
                .allowDefaults()
                .setSpeed(speed.coerceIn(0.25f, 3.0f))
                .setPitch(pitch.coerceIn(0.25f, 2.0f))
            mediaPlayer?.setPlaybackParams(params)
            appendEvent("setPlaybackParams(speed=${"%.2f".format(speed)}, pitch=${"%.2f".format(pitch)})")
        } catch (t: Throwable) {
            appendEvent("setPlaybackParams error: ${t.message}")
        }
    }

    /** Reads the current [SyncParams] from the [MediaPlayer]. */
    fun getSyncParams(): SyncParamsSummary? = try {
        mediaPlayer?.getSyncParams()?.let { params ->
            SyncParamsSummary(
                syncSource = params.syncSource,
                audioAdjustMode = params.audioAdjustMode,
                tolerance = params.tolerance,
                frameRate = params.frameRate
            )
        }
    } catch (t: Throwable) {
        appendEvent("getSyncParams error: ${t.message}")
        null
    }

    /** Applies A/V sync parameters via [MediaPlayer.setSyncParams]. */
    fun setSyncParams(
        syncSource: Int = SyncParams.SYNC_SOURCE_DEFAULT,
        audioAdjustMode: Int = SyncParams.AUDIO_ADJUST_MODE_DEFAULT,
        tolerance: Float = 0.04f
    ) {
        try {
            val params = SyncParams()
                .allowDefaults()
                .setSyncSource(syncSource)
                .setAudioAdjustMode(audioAdjustMode)
                .setTolerance(tolerance)
            mediaPlayer?.setSyncParams(params)
            appendEvent("setSyncParams(source=$syncSource, adjust=$audioAdjustMode, tol=$tolerance)")
        } catch (t: Throwable) {
            appendEvent("setSyncParams error: ${t.message}")
        }
    }

    /** Queries [MediaPlayer.getMetrics] on API 26+ and returns a formatted summary. */
    fun getMetricsSummary(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return "MediaPlayer.getMetrics() requires API 26+"
        }
        val player = mediaPlayer ?: return "No active MediaPlayer"
        return try {
            val metrics = player.metrics
            val keys = metrics.keySet().sorted()
            if (keys.isEmpty()) {
                "Metrics bundle is empty"
            } else {
                keys.joinToString { k ->
                    @Suppress("DEPRECATION")
                    val value = metrics.get(k)
                    "$k=$value"
                }
            }
        } catch (t: Throwable) {
            "getMetrics error: ${t.message}"
        }
    }

    /** Seeks to [msec] using [MediaPlayer.SEEK_CLOSEST] or [MediaPlayer.SEEK_CLOSEST_SYNC] on API 26+. */
    fun seekToClosest(msec: Long, closestSync: Boolean = false) {
        val player = mediaPlayer ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mode = if (closestSync) MediaPlayer.SEEK_CLOSEST_SYNC else MediaPlayer.SEEK_CLOSEST
                player.seekTo(msec, mode)
                appendEvent("seekTo(${msec}ms, mode=${if (closestSync) "SEEK_CLOSEST_SYNC" else "SEEK_CLOSEST"})")
            } else {
                player.seekTo(msec.toInt())
                appendEvent("seekTo(${msec}ms)")
            }
        } catch (t: Throwable) {
            appendEvent("seekToClosest error: ${t.message}")
        }
    }

    /** Creates and applies a fade-in/out [VolumeShaper] (API 26+). */
    @RequiresApi(Build.VERSION_CODES.O)
    fun applyVolumeShaperFade(durationMs: Long = 1500L, targetVolume: Float = 0.25f): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            volumeShaper?.close()
            val clampedTarget = targetVolume.coerceIn(0.0f, 1.0f)
            val config = VolumeShaper.Configuration.Builder()
                .setDuration(durationMs.coerceAtLeast(100L))
                .setCurve(floatArrayOf(0f, 1f), floatArrayOf(1f, clampedTarget))
                .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
                .build()
            val shaper = mediaPlayer?.createVolumeShaper(config)
            volumeShaper = shaper
            shaper?.apply(VolumeShaper.Operation.PLAY)
            appendEvent("createVolumeShaper(duration=${durationMs}ms, target=$clampedTarget)")
            shaper != null
        } catch (t: Throwable) {
            appendEvent("createVolumeShaper error: ${t.message}")
            false
        }
    }

    /** Attaches an auxiliary audio effect by [effectId]. */
    fun attachAuxEffect(effectId: Int) {
        try {
            mediaPlayer?.attachAuxEffect(effectId)
            appendEvent("attachAuxEffect($effectId)")
        } catch (t: Throwable) {
            appendEvent("attachAuxEffect error: ${t.message}")
        }
    }

    /** Sets the send level [0.0..1.0] for the attached auxiliary audio effect. */
    fun setAuxEffectSendLevel(level: Float) {
        try {
            val clamped = level.coerceIn(0f, 1f)
            mediaPlayer?.setAuxEffectSendLevel(clamped)
            appendEvent("setAuxEffectSendLevel(${"%.2f".format(clamped)})")
        } catch (t: Throwable) {
            appendEvent("setAuxEffectSendLevel error: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // Audio Routing
    // -------------------------------------------------------------------------

    /** Queries routed audio output devices using [MediaPlayer.getRoutedDevices] on API 36+ or fallback. */
    fun refreshRoutedDevices(): List<String> {
        val devices = try {
            val player = mediaPlayer
            when {
                player == null -> emptyList()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> {
                    player.getRoutedDevices().map { "${it.productName} (type=${it.type})" }
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                    listOfNotNull(player.routedDevice?.let { "${it.productName} (type=${it.type})" })
                }
                else -> emptyList()
            }
        } catch (t: Throwable) {
            appendEvent("getRoutedDevices error: ${t.message}")
            emptyList()
        }
        _routedDevices.value = devices
        return devices
    }

    /** Registers the [AudioRouting.OnRoutingChangedListener] (API 24+). */
    fun addOnRoutingChangedListener() {
        val listener = routingChangedListener ?: return
        try {
            mediaPlayer?.addOnRoutingChangedListener(listener, Handler(Looper.getMainLooper()))
            appendEvent("addOnRoutingChangedListener registered")
        } catch (t: Throwable) {
            appendEvent("addOnRoutingChangedListener error: ${t.message}")
        }
    }

    /** Unregisters the [AudioRouting.OnRoutingChangedListener] (API 24+). */
    fun removeOnRoutingChangedListener() {
        val listener = routingChangedListener ?: return
        try {
            mediaPlayer?.removeOnRoutingChangedListener(listener)
            appendEvent("removeOnRoutingChangedListener removed")
        } catch (t: Throwable) {
            appendEvent("removeOnRoutingChangedListener error: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // Playback & Timed Data Listeners
    // -------------------------------------------------------------------------

    /** Attaches diagnostic listeners for buffering, info, seek complete, video size, timed text, and metadata. */
    fun attachDiagnosticListeners() {
        val player = mediaPlayer ?: run {
            appendEvent("No active MediaPlayer for listeners")
            return
        }
        try {
            player.setOnBufferingUpdateListener { _, percent ->
                _bufferingPercent.value = percent
            }
            player.setOnInfoListener { _, what, extra ->
                appendEvent("OnInfo(what=$what, extra=$extra)")
                false
            }
            player.setOnSeekCompleteListener {
                appendEvent("OnSeekComplete(pos=${it.currentPosition}ms)")
            }
            player.setOnVideoSizeChangedListener { _, width, height ->
                _videoSize.value = width to height
                appendEvent("OnVideoSizeChanged(${width}x$height)")
            }
            player.setOnTimedTextListener { _, text ->
                if (text != null) {
                    appendEvent("OnTimedText: ${text.text}")
                }
            }
            player.setOnTimedMetaDataAvailableListener { _, data ->
                appendEvent("OnTimedMetaData(${data.metaData?.size ?: 0} bytes @ ${data.timestamp}us)")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                player.setOnSubtitleDataListener(
                    MediaPlayer.OnSubtitleDataListener { _, data ->
                        appendEvent("OnSubtitleData(track=${data.trackIndex}, start=${data.startTimeUs}us)")
                    }
                )
                player.setOnMediaTimeDiscontinuityListener(
                    MediaPlayer.OnMediaTimeDiscontinuityListener { _, timestamp ->
                        appendEvent("OnMediaTimeDiscontinuity(mediaUs=${timestamp.anchorMediaTimeUs})")
                    }
                )
            }
            appendEvent("Diagnostic listeners attached")
        } catch (t: Throwable) {
            appendEvent("attachDiagnosticListeners error: ${t.message}")
        }
    }

    /** Clears subtitle and media time discontinuity listeners (API 28+). */
    fun clearExtendedListeners() {
        val player = mediaPlayer ?: return
        try {
            player.setOnBufferingUpdateListener(null)
            player.setOnInfoListener(null)
            player.setOnSeekCompleteListener(null)
            player.setOnVideoSizeChangedListener(null)
            player.setOnTimedTextListener(null)
            player.setOnTimedMetaDataAvailableListener(null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                player.clearOnSubtitleDataListener()
                player.clearOnMediaTimeDiscontinuityListener()
            }
            appendEvent("Diagnostic & extended listeners cleared")
        } catch (t: Throwable) {
            appendEvent("clearExtendedListeners error: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // DRM Lifecycle & Key Operations (API 26+)
    // -------------------------------------------------------------------------

    /** Attaches DRM config, info, and prepared listeners (API 26+). */
    fun attachDrmListeners() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val player = mediaPlayer ?: return
        try {
            player.setOnDrmConfigHelper(
                MediaPlayer.OnDrmConfigHelper { _ ->
                    appendEvent("OnDrmConfigHelper invoked")
                }
            )
            player.setOnDrmInfoListener(
                MediaPlayer.OnDrmInfoListener { _, drmInfo ->
                    appendEvent("OnDrmInfo(${drmInfo.supportedSchemes.size} schemes)")
                }
            )
            player.setOnDrmPreparedListener(
                MediaPlayer.OnDrmPreparedListener { _, status ->
                    appendEvent("OnDrmPrepared(status=$status)")
                }
            )
            appendEvent("DRM listeners attached")
        } catch (t: Throwable) {
            appendEvent("attachDrmListeners error: ${t.message}")
        }
    }

    /** Inspects [MediaPlayer.getDrmInfo] on API 26+. */
    fun getDrmInfoSummary(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Requires API 26+"
        return try {
            val info = mediaPlayer?.getDrmInfo()
            if (info == null) {
                "No DRM info on current source"
            } else {
                "Schemes: ${info.supportedSchemes.joinToString { it.toString() }}"
            }
        } catch (t: Throwable) {
            "getDrmInfo error: ${t.message}"
        }
    }

    /** Prepares DRM for the given [uuid] (defaults to Widevine UUID) on API 26+. */
    fun prepareDrm(
        uuid: UUID = UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            mediaPlayer?.prepareDrm(uuid)
            appendEvent("prepareDrm($uuid) succeeded")
            true
        } catch (t: Throwable) {
            appendEvent("prepareDrm error: ${t.message}")
            false
        }
    }

    /** Releases the active DRM session on API 26+. */
    fun releaseDrm() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            mediaPlayer?.releaseDrm()
            appendEvent("releaseDrm() succeeded")
        } catch (t: Throwable) {
            appendEvent("releaseDrm error: ${t.message}")
        }
    }

    /** Queries a DRM property string via [MediaPlayer.getDrmPropertyString] (API 26+). */
    fun getDrmPropertyString(propertyName: String = "vendor"): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Requires API 26+"
        return try {
            val value = mediaPlayer?.getDrmPropertyString(propertyName) ?: "null"
            appendEvent("getDrmPropertyString($propertyName) = $value")
            value
        } catch (t: Throwable) {
            val msg = "getDrmPropertyString error: ${t.message}"
            appendEvent(msg)
            msg
        }
    }

    /** Sets a DRM property string via [MediaPlayer.setDrmPropertyString] (API 26+). */
    fun setDrmPropertyString(propertyName: String, value: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            mediaPlayer?.setDrmPropertyString(propertyName, value)
            appendEvent("setDrmPropertyString($propertyName=$value)")
        } catch (t: Throwable) {
            appendEvent("setDrmPropertyString error: ${t.message}")
        }
    }

    /** Requests a DRM key request via [MediaPlayer.getKeyRequest] (API 26+). */
    fun getKeyRequest(
        mimeType: String = "video/mp4",
        keyType: Int = MediaDrm.KEY_TYPE_STREAMING
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Requires API 26+"
        return try {
            val req = mediaPlayer?.getKeyRequest(null, ByteArray(0), mimeType, keyType, null)
            val summary = if (req != null) {
                "KeyRequest(bytes=${req.data.size}, defaultUrl=${req.defaultUrl})"
            } else {
                "No KeyRequest returned"
            }
            appendEvent(summary)
            summary
        } catch (t: Throwable) {
            val msg = "getKeyRequest error: ${t.message}"
            appendEvent(msg)
            msg
        }
    }

    /** Provides a DRM key response via [MediaPlayer.provideKeyResponse] (API 26+). */
    fun provideKeyResponse(response: ByteArray = ByteArray(0)): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Requires API 26+"
        return try {
            val keySetId = mediaPlayer?.provideKeyResponse(null, response)
            val msg = "provideKeyResponse -> keySetId=${keySetId?.size ?: 0} bytes"
            appendEvent(msg)
            msg
        } catch (t: Throwable) {
            val msg = "provideKeyResponse error: ${t.message}"
            appendEvent(msg)
            msg
        }
    }

    /** Restores offline DRM keys via [MediaPlayer.restoreKeys] (API 26+). */
    fun restoreKeys(keySetId: ByteArray = ByteArray(0)) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            mediaPlayer?.restoreKeys(keySetId)
            appendEvent("restoreKeys(${keySetId.size} bytes)")
        } catch (t: Throwable) {
            appendEvent("restoreKeys error: ${t.message}")
        }
    }

    private fun startProgressTracking() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                mediaPlayer?.let { player ->
                    if (player.isPlaying) {
                        val pos = player.currentPosition
                        _currentPositionMs.value = pos
                        _playerState.value = PlayerState.Playing(pos, player.duration)
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTracking() {
        progressJob?.cancel()
        progressJob = null
    }

    fun release() {
        stopProgressTracking()
        try {
            volumeShaper?.close()
        } catch (_: Throwable) {}
        volumeShaper = null
        try {
            nextMediaPlayer?.release()
        } catch (_: Throwable) {}
        nextMediaPlayer = null
        try {
            mediaPlayer?.apply {
                if (isPlaying) {
                    stop()
                }
                reset()
                release()
            }
        } catch (_: Exception) {}
        mediaPlayer = null
        _playerState.value = PlayerState.Idle
        _currentPositionMs.value = 0
        _durationMs.value = 0
        _trackList.value = emptyList()
        _routedDevices.value = emptyList()
        _videoSize.value = 0 to 0
        _bufferingPercent.value = 0
    }
}
