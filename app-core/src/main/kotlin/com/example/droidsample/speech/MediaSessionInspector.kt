package com.example.droidsample.speech

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Transport control actions supported on an active [MediaController].
 */
enum class MediaTransportAction(val label: String) {
    PREVIOUS("Previous"),
    PLAY("Play"),
    PAUSE("Pause"),
    STOP("Stop"),
    NEXT("Next")
}

/**
 * Snapshot of a single [MediaController] returned by [MediaSessionManager.getActiveSessions].
 */
data class MediaControllerSnapshot(
    val packageName: String,
    val title: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val playbackStateCode: Int,
    val playbackStateLabel: String,
    val positionMs: Long,
    val playbackSpeed: Float,
    val queueTitle: String?,
    val flags: Long,
    val currentVolume: Int,
    val maxVolume: Int,
    val playbackTypeLabel: String
)

/**
 * Immutable UI state for [MediaSessionInspector].
 */
data class MediaSessionInspectorState(
    val hasAccess: Boolean = false,
    val accessError: String? = null,
    val mediaKeyEventPackageName: String? = null,
    val session2TokensCount: Int = 0,
    val session2TokenPackages: List<String> = emptyList(),
    val activeSessions: List<MediaControllerSnapshot> = emptyList(),
    val lastActionMessage: String? = null
)

/**
 * Inspects and controls active media sessions via [MediaSessionManager] and [MediaController].
 */
class MediaSessionInspector(context: Context) {

    private val appContext = context.applicationContext
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

    private val _state = MutableStateFlow(MediaSessionInspectorState())
    val state: StateFlow<MediaSessionInspectorState> = _state.asStateFlow()

    private var cachedControllers: List<MediaController> = emptyList()
    private var isObserving = false

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateControllers(controllers.orEmpty())
        }

    init {
        refresh()
    }

    /**
     * Refreshes media key event package, Session2 tokens, and active [MediaController] list.
     */
    fun refresh() {
        val manager = mediaSessionManager
        if (manager == null) {
            _state.update {
                it.copy(
                    hasAccess = false,
                    accessError = "MediaSessionManager service unavailable"
                )
            }
            return
        }

        val mediaKeyPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                manager.mediaKeyEventSessionPackageName
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }

        val session2Packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                manager.session2Tokens.map { it.packageName }
            } catch (_: SecurityException) {
                emptyList()
            }
        } else {
            emptyList()
        }

        try {
            val controllers = manager.getActiveSessions(null as ComponentName?)
            _state.update {
                it.copy(
                    hasAccess = true,
                    accessError = null,
                    mediaKeyEventPackageName = mediaKeyPkg,
                    session2TokensCount = session2Packages.size,
                    session2TokenPackages = session2Packages
                )
            }
            updateControllers(controllers)
        } catch (sec: SecurityException) {
            cachedControllers = emptyList()
            _state.update {
                it.copy(
                    hasAccess = false,
                    accessError = sec.message
                        ?: "Requires Notification Listener access or MEDIA_CONTENT_CONTROL permission",
                    mediaKeyEventPackageName = mediaKeyPkg,
                    session2TokensCount = session2Packages.size,
                    session2TokenPackages = session2Packages,
                    activeSessions = emptyList()
                )
            }
        }
    }

    /**
     * Registers [MediaSessionManager.OnActiveSessionsChangedListener] if access is available.
     */
    fun startObserving() {
        if (isObserving) return
        val manager = mediaSessionManager ?: return
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, null)
            isObserving = true
        } catch (_: SecurityException) {
            isObserving = false
        }
    }

    /**
     * Unregisters [MediaSessionManager.OnActiveSessionsChangedListener].
     */
    fun stopObserving() {
        if (!isObserving) return
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
            // Ignore cleanup errors
        } finally {
            isObserving = false
        }
    }

    /**
     * Dispatches a [MediaTransportAction] to the [MediaController] matching [packageName].
     */
    fun sendTransportAction(packageName: String, action: MediaTransportAction) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName }
        if (controller == null) {
            _state.update { it.copy(lastActionMessage = "Controller not found for $packageName") }
            return
        }
        val controls = controller.transportControls
        when (action) {
            MediaTransportAction.PREVIOUS -> controls.skipToPrevious()
            MediaTransportAction.PLAY -> controls.play()
            MediaTransportAction.PAUSE -> controls.pause()
            MediaTransportAction.STOP -> controls.stop()
            MediaTransportAction.NEXT -> controls.skipToNext()
        }
        _state.update {
            it.copy(lastActionMessage = "Sent ${action.label} to $packageName")
        }
        refresh()
    }

    /**
     * Adjusts volume for the [MediaController] matching [packageName].
     */
    fun adjustSessionVolume(packageName: String, direction: Int) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName }
        if (controller == null) {
            _state.update { it.copy(lastActionMessage = "Controller not found for $packageName") }
            return
        }
        controller.adjustVolume(direction, AudioManager.FLAG_SHOW_UI)
        val dirLabel = if (direction >= 0) "Raised" else "Lowered"
        _state.update { it.copy(lastActionMessage = "$dirLabel volume for $packageName") }
        refresh()
    }

    /**
     * Creates an [Intent] to open Notification Listener Settings so the user can grant access.
     */
    fun createNotificationListenerSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun updateControllers(controllers: List<MediaController>) {
        cachedControllers = controllers
        val snapshots = controllers.map { controller ->
            val metadata = controller.metadata
            val playbackState = controller.playbackState
            val playbackInfo = controller.playbackInfo

            val stateCode = playbackState?.state ?: PlaybackState.STATE_NONE
            val playbackTypeLabel = when (playbackInfo?.playbackType) {
                MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL -> "Local"
                MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE -> "Remote"
                else -> "Unknown"
            }

            MediaControllerSnapshot(
                packageName = controller.packageName,
                title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
                artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM),
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
                playbackStateCode = stateCode,
                playbackStateLabel = mapPlaybackState(stateCode),
                positionMs = playbackState?.position ?: 0L,
                playbackSpeed = playbackState?.playbackSpeed ?: 0f,
                queueTitle = controller.queueTitle?.toString(),
                flags = controller.flags,
                currentVolume = playbackInfo?.currentVolume ?: 0,
                maxVolume = playbackInfo?.maxVolume ?: 0,
                playbackTypeLabel = playbackTypeLabel
            )
        }
        _state.update { it.copy(activeSessions = snapshots) }
    }

    private fun mapPlaybackState(state: Int): String = when (state) {
        PlaybackState.STATE_PLAYING -> "Playing"
        PlaybackState.STATE_PAUSED -> "Paused"
        PlaybackState.STATE_STOPPED -> "Stopped"
        PlaybackState.STATE_BUFFERING -> "Buffering"
        PlaybackState.STATE_FAST_FORWARDING -> "Fast Forwarding"
        PlaybackState.STATE_REWINDING -> "Rewinding"
        PlaybackState.STATE_SKIPPING_TO_NEXT -> "Skipping Next"
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> "Skipping Previous"
        PlaybackState.STATE_CONNECTING -> "Connecting"
        PlaybackState.STATE_ERROR -> "Error"
        PlaybackState.STATE_NONE -> "None"
        else -> "State ($state)"
    }
}
