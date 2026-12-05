package com.example.droidsample.media3lab

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Wraps Jetpack Media3 [ExoPlayer] for progressive MP4, HLS, and DASH playback,
 * exposing a reactive [StateFlow] of [PlaybackStateSnapshot] for UI binding.
 */
class Media3PlaybackEngine(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val appContext = context.applicationContext

    private val _playbackState = MutableStateFlow(PlaybackStateSnapshot())
    val playbackState: StateFlow<PlaybackStateSnapshot> = _playbackState.asStateFlow()

    private var positionPollingJob: Job? = null

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateSnapshotFromPlayer()
            if (isPlaying) {
                startPositionPolling()
            } else {
                stopPositionPolling()
            }
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            _playbackState.update { it.copy(isLoading = isLoading) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            updateSnapshotFromPlayer()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _playbackState.update {
                it.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height
                )
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            _playbackState.update {
                it.copy(audioFormatSummary = extractAudioFormatSummary(tracks))
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _playbackState.update {
                it.copy(
                    playbackSpeed = playbackParameters.speed,
                    playbackPitch = playbackParameters.pitch
                )
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            _playbackState.update {
                it.copy(mediaTitle = mediaMetadata.title?.toString())
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPositionPolling()
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
                )
            }
        }
    }

    init {
        player.addListener(playerListener)
    }

    /**
     * Loads a media source (progressive MP4, HLS, DASH, or auto-detected) and optionally starts playback.
     */
    fun loadMedia(
        uri: String,
        sourceType: StreamSourceType = StreamSourceType.AUTO,
        title: String? = null,
        autoPlay: Boolean = true
    ) {
        val resolvedMimeType = resolveMimeType(uri, sourceType)
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(uri))

        if (resolvedMimeType != null) {
            mediaItemBuilder.setMimeType(resolvedMimeType)
        }
        if (title != null) {
            mediaItemBuilder.setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).build()
            )
        }

        _playbackState.update { it.copy(errorMessage = null, mediaTitle = title) }
        player.setMediaItem(mediaItemBuilder.build())
        player.prepare()
        player.playWhenReady = autoPlay
        updateSnapshotFromPlayer()
    }

    fun play() {
        player.play()
    }

    fun pause() {
        player.pause()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        updateSnapshotFromPlayer()
    }

    fun stop() {
        stopPositionPolling()
        player.stop()
        updateSnapshotFromPlayer()
    }

    /**
     * Adjusts playback speed and pitch within safe bounds.
     */
    fun setPlaybackParameters(speed: Float, pitch: Float = 1.0f) {
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        val safePitch = pitch.coerceIn(0.5f, 2.0f)
        player.playbackParameters = PlaybackParameters(safeSpeed, safePitch)
    }

    /**
     * Applies [TrackSelectionParameters] constraints for adaptive video size, preferred audio language,
     * and subtitle track visibility.
     */
    fun updateTrackSelection(
        maxVideoWidth: Int = Int.MAX_VALUE,
        maxVideoHeight: Int = Int.MAX_VALUE,
        preferredAudioLanguage: String? = null,
        subtitlesDisabled: Boolean = false
    ) {
        val builder = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(maxVideoWidth, maxVideoHeight)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitlesDisabled)

        if (preferredAudioLanguage.isNullOrBlank()) {
            builder.setPreferredAudioLanguages()
        } else {
            builder.setPreferredAudioLanguage(preferredAudioLanguage)
        }

        player.trackSelectionParameters = builder.build()
    }

    /**
     * Resets track selection constraints back to defaults.
     */
    fun resetTrackSelection() {
        player.trackSelectionParameters = TrackSelectionParameters.Builder(appContext).build()
    }

    /**
     * Releases the underlying [ExoPlayer] and cancels internal coroutines.
     */
    fun release() {
        stopPositionPolling()
        player.removeListener(playerListener)
        player.release()
        scope.cancel()
    }

    private fun startPositionPolling() {
        if (positionPollingJob?.isActive == true) return
        positionPollingJob = scope.launch {
            while (isActive) {
                updateSnapshotFromPlayer()
                delay(250L)
            }
        }
    }

    private fun stopPositionPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = null
    }

    private fun updateSnapshotFromPlayer() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it >= 0L } ?: 0L
        _playbackState.update { current ->
            current.copy(
                isPlaying = player.isPlaying,
                isLoading = player.isLoading,
                playbackState = player.playbackState,
                currentPositionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                bufferedPercentage = player.bufferedPercentage.coerceIn(0, 100),
                playbackSpeed = player.playbackParameters.speed,
                playbackPitch = player.playbackParameters.pitch
            )
        }
    }

    private fun resolveMimeType(uri: String, sourceType: StreamSourceType): String? {
        return when (sourceType) {
            StreamSourceType.PROGRESSIVE -> MimeTypes.VIDEO_MP4
            StreamSourceType.HLS -> MimeTypes.APPLICATION_M3U8
            StreamSourceType.DASH -> MimeTypes.APPLICATION_MPD
            StreamSourceType.AUTO -> {
                val lower = uri.lowercase()
                when {
                    lower.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
                    lower.contains(".mpd") -> MimeTypes.APPLICATION_MPD
                    lower.contains(".mp4") -> MimeTypes.VIDEO_MP4
                    else -> null
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun extractAudioFormatSummary(tracks: Tracks): String {
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        val format = group.getTrackFormat(i)
                        val codec = format.sampleMimeType ?: "audio"
                        val channels = format.channelCount.takeIf { it > 0 }?.let { "${it}ch" } ?: ""
                        val sampleRate = format.sampleRate.takeIf { it > 0 }?.let { "${it / 1000}kHz" } ?: ""
                        val lang = format.language?.takeIf { it.isNotBlank() } ?: ""
                        return listOf(codec, channels, sampleRate, lang)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                    }
                }
            }
        }
        return ""
    }
}
