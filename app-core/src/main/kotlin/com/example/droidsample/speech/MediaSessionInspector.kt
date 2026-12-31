package com.example.droidsample.speech

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Transport control actions supported on an active [MediaController].
 */
enum class MediaTransportAction(val label: String) {
    PREVIOUS("Previous"),
    REWIND("Rewind"),
    PLAY("Play"),
    PAUSE("Pause"),
    STOP("Stop"),
    FAST_FORWARD("Fast Forward"),
    NEXT("Next")
}

/**
 * Summary of a browsed [MediaBrowser.MediaItem].
 */
data class MediaBrowserItemSummary(
    val mediaId: String,
    val title: String,
    val subtitle: String?,
    val isBrowsable: Boolean,
    val isPlayable: Boolean
)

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
    val playbackTypeLabel: String,
    val sessionTag: String?,
    val ratingType: Int,
    val queueSize: Int,
    val hasSessionActivity: Boolean,
    val sessionInfoSummary: String?,
    val bufferedPositionMs: Long,
    val activeQueueItemId: Long,
    val playbackErrorMessage: String?,
    val isPlaybackActive: Boolean,
    val customActions: List<String>,
    val metadataKeysCount: Int,
    val metadataDescription: String?,
    val bitmapDimensionLimit: Int?
)

/**
 * Immutable UI state for [MediaSessionInspector].
 */
data class MediaSessionInspectorState(
    val hasAccess: Boolean = false,
    val accessError: String? = null,
    val mediaKeyEventPackageName: String? = null,
    val mediaKeyEventSessionActive: Boolean = false,
    val isTrustedSelf: Boolean = false,
    val session2TokensCount: Int = 0,
    val session2TokenPackages: List<String> = emptyList(),
    val activeSessions: List<MediaControllerSnapshot> = emptyList(),
    val browserStatus: String = "Disconnected",
    val browserRootId: String? = null,
    val browserItems: List<MediaBrowserItemSummary> = emptyList(),
    val mediaEventLog: List<String> = emptyList(),
    val lastActionMessage: String? = null
)

/**
 * Inspects and controls active media sessions via [MediaSessionManager], [MediaController],
 * and [MediaBrowser].
 */
class MediaSessionInspector(context: Context) {

    private val appContext = context.applicationContext
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

    private val _state = MutableStateFlow(MediaSessionInspectorState())
    val state: StateFlow<MediaSessionInspectorState> = _state.asStateFlow()

    private var cachedControllers: List<MediaController> = emptyList()
    private val registeredCallbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private var mediaBrowser: MediaBrowser? = null
    private var isObserving = false

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateControllers(controllers.orEmpty())
        }

    private val mediaKeySessionListener: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MediaSessionManager.OnMediaKeyEventSessionChangedListener { packageName, token ->
                appendLog("MediaKeyEventSession changed: pkg=$packageName, token=${token != null}")
                _state.update {
                    it.copy(
                        mediaKeyEventPackageName = packageName,
                        mediaKeyEventSessionActive = token != null
                    )
                }
            }
        } else {
            null
        }

    private val session2TokensListener: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaSessionManager.OnSession2TokensChangedListener { tokens ->
                val pkgs = tokens.map { it.packageName }
                appendLog("Session2Tokens changed: ${pkgs.size} tokens")
                _state.update {
                    it.copy(session2TokensCount = pkgs.size, session2TokenPackages = pkgs)
                }
            }
        } else {
            null
        }

    init {
        refresh()
    }

    /**
     * Refreshes media key event package, Session2 tokens, trust status, and active [MediaController] list.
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

        val mediaKeyTokenActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                manager.mediaKeyEventSession != null
            } catch (_: SecurityException) {
                false
            }
        } else {
            mediaKeyPkg != null
        }

        val trustedSelf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val info = MediaSessionManager.RemoteUserInfo(
                    appContext.packageName,
                    Process.myPid(),
                    Process.myUid()
                )
                manager.isTrustedForMediaControl(info)
            } catch (_: Exception) {
                false
            }
        } else {
            false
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
                    mediaKeyEventSessionActive = mediaKeyTokenActive,
                    isTrustedSelf = trustedSelf,
                    session2TokensCount = session2Packages.size,
                    session2TokenPackages = session2Packages
                )
            }
            updateControllers(controllers)
        } catch (sec: SecurityException) {
            unregisterControllerCallbacks()
            cachedControllers = emptyList()
            _state.update {
                it.copy(
                    hasAccess = false,
                    accessError = sec.message
                        ?: "Requires Notification Listener access or MEDIA_CONTENT_CONTROL permission",
                    mediaKeyEventPackageName = mediaKeyPkg,
                    mediaKeyEventSessionActive = mediaKeyTokenActive,
                    isTrustedSelf = trustedSelf,
                    session2TokensCount = session2Packages.size,
                    session2TokenPackages = session2Packages,
                    activeSessions = emptyList()
                )
            }
        }
    }

    /**
     * Registers [MediaSessionManager] active session, media key session, and Session2 listeners.
     */
    fun startObserving() {
        if (isObserving) return
        val manager = mediaSessionManager ?: return
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                (mediaKeySessionListener as? MediaSessionManager.OnMediaKeyEventSessionChangedListener)?.let {
                    manager.addOnMediaKeyEventSessionChangedListener(
                        ContextCompat.getMainExecutor(appContext),
                        it
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (session2TokensListener as? MediaSessionManager.OnSession2TokensChangedListener)?.let {
                    manager.addOnSession2TokensChangedListener(it)
                }
            }
            isObserving = true
            appendLog("Started MediaSessionManager observation")
        } catch (_: SecurityException) {
            isObserving = false
        }
    }

    /**
     * Unregisters [MediaSessionManager] listeners, [MediaController.Callback]s, and [MediaBrowser].
     */
    fun stopObserving() {
        unregisterControllerCallbacks()
        disconnectMediaBrowser()
        if (!isObserving) return
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                (mediaKeySessionListener as? MediaSessionManager.OnMediaKeyEventSessionChangedListener)?.let {
                    mediaSessionManager?.removeOnMediaKeyEventSessionChangedListener(it)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (session2TokensListener as? MediaSessionManager.OnSession2TokensChangedListener)?.let {
                    mediaSessionManager?.removeOnSession2TokensChangedListener(it)
                }
            }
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
            MediaTransportAction.REWIND -> controls.rewind()
            MediaTransportAction.PLAY -> controls.play()
            MediaTransportAction.PAUSE -> controls.pause()
            MediaTransportAction.STOP -> controls.stop()
            MediaTransportAction.FAST_FORWARD -> controls.fastForward()
            MediaTransportAction.NEXT -> controls.skipToNext()
        }
        appendLog("Sent ${action.label} to $packageName")
        _state.update {
            it.copy(lastActionMessage = "Sent ${action.label} to $packageName")
        }
        refresh()
    }

    /**
     * Sets playback speed via [MediaController.TransportControls.setPlaybackSpeed] (API 29+).
     */
    fun setPlaybackSpeed(packageName: String, speed: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _state.update { it.copy(lastActionMessage = "setPlaybackSpeed requires API 29+") }
            return
        }
        val controller = cachedControllers.firstOrNull { it.packageName == packageName } ?: return
        controller.transportControls.setPlaybackSpeed(speed)
        appendLog("Set speed ${speed}x for $packageName")
        _state.update { it.copy(lastActionMessage = "Set speed ${speed}x for $packageName") }
        refresh()
    }

    /**
     * Seeks playback by [deltaMs] relative to the current position via [MediaController.TransportControls.seekTo].
     */
    fun seekRelative(packageName: String, deltaMs: Long) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName } ?: return
        val currentPos = controller.playbackState?.position ?: 0L
        val targetPos = (currentPos + deltaMs).coerceAtLeast(0L)
        controller.transportControls.seekTo(targetPos)
        appendLog("Seek $packageName -> ${targetPos}ms")
        _state.update { it.copy(lastActionMessage = "Seeked $packageName to ${targetPos}ms") }
        refresh()
    }

    /**
     * Sends a custom action string to [MediaController.TransportControls.sendCustomAction].
     */
    fun sendCustomAction(packageName: String, action: String) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName } ?: return
        controller.transportControls.sendCustomAction(action, Bundle())
        appendLog("Sent custom action '$action' to $packageName")
        _state.update { it.copy(lastActionMessage = "Custom action '$action' -> $packageName") }
    }

    /**
     * Sends a session command via [MediaController.sendCommand].
     */
    fun sendControllerCommand(packageName: String, command: String) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName } ?: return
        controller.sendCommand(command, Bundle(), null)
        appendLog("Sent command '$command' to $packageName")
        _state.update { it.copy(lastActionMessage = "Command '$command' -> $packageName") }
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
     * Sets explicit session volume via [MediaController.setVolumeTo].
     */
    fun setSessionVolume(packageName: String, volume: Int) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName } ?: return
        controller.setVolumeTo(volume, AudioManager.FLAG_SHOW_UI)
        appendLog("setVolumeTo($volume) for $packageName")
        _state.update { it.copy(lastActionMessage = "Volume set to $volume for $packageName") }
        refresh()
    }

    /**
     * Dispatches a [KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE] button event via [MediaController.dispatchMediaButtonEvent].
     */
    fun dispatchPlayPauseKeyEvent(packageName: String) {
        val controller = cachedControllers.firstOrNull { it.packageName == packageName } ?: return
        val downHandled = controller.dispatchMediaButtonEvent(
            KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        )
        val upHandled = controller.dispatchMediaButtonEvent(
            KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        )
        val msg = "dispatchMediaButtonEvent(PLAY_PAUSE): down=$downHandled, up=$upHandled"
        appendLog("$packageName -> $msg")
        _state.update { it.copy(lastActionMessage = msg) }
    }

    /**
     * Connects a [MediaBrowser] client to [packageName]/[serviceClassName] and subscribes to its root.
     */
    fun connectMediaBrowser(packageName: String, serviceClassName: String) {
        disconnectMediaBrowser()
        val pkg = packageName.trim()
        val cls = serviceClassName.trim()
        if (pkg.isEmpty() || cls.isEmpty()) {
            _state.update { it.copy(browserStatus = "Enter package and service class name") }
            return
        }
        val component = ComponentName(pkg, cls)
        _state.update {
            it.copy(
                browserStatus = "Connecting to ${component.flattenToShortString()}...",
                browserRootId = null,
                browserItems = emptyList()
            )
        }
        val callback = object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                val browser = mediaBrowser ?: return
                val root = browser.root
                val connected = browser.isConnected
                val svc = browser.serviceComponent.flattenToShortString()
                val tokenPresent = runCatching { browser.sessionToken }.isSuccess
                appendLog("MediaBrowser connected ($svc, root=$root, token=$tokenPresent)")
                _state.update {
                    it.copy(
                        browserStatus = if (connected) "Connected ($svc)" else "Connected (inactive)",
                        browserRootId = root
                    )
                }
                browser.subscribe(root, object : MediaBrowser.SubscriptionCallback() {
                    override fun onChildrenLoaded(
                        parentId: String,
                        children: MutableList<MediaBrowser.MediaItem>
                    ) {
                        val summaries = children.map { item ->
                            MediaBrowserItemSummary(
                                mediaId = item.mediaId ?: item.description.mediaId.orEmpty(),
                                title = item.description.title?.toString() ?: "Untitled",
                                subtitle = item.description.subtitle?.toString(),
                                isBrowsable = item.isBrowsable,
                                isPlayable = item.isPlayable
                            )
                        }
                        appendLog("MediaBrowser loaded ${summaries.size} children for '$parentId'")
                        _state.update { it.copy(browserItems = summaries) }
                        summaries.firstOrNull()?.mediaId?.let { firstId ->
                            browser.getItem(firstId, object : MediaBrowser.ItemCallback() {
                                override fun onItemLoaded(item: MediaBrowser.MediaItem?) {
                                    appendLog("MediaBrowser.getItem('$firstId') -> flags=${item?.flags}")
                                }

                                override fun onError(itemId: String) {
                                    appendLog("MediaBrowser.getItem('$itemId') error")
                                }
                            })
                        }
                    }

                    override fun onError(parentId: String) {
                        appendLog("MediaBrowser.subscribe('$parentId') error")
                        _state.update { it.copy(browserStatus = "Subscription error for '$parentId'") }
                    }
                })
            }

            override fun onConnectionSuspended() {
                appendLog("MediaBrowser connection suspended")
                _state.update { it.copy(browserStatus = "Connection suspended") }
            }

            override fun onConnectionFailed() {
                appendLog("MediaBrowser connection failed for ${component.flattenToShortString()}")
                _state.update {
                    it.copy(browserStatus = "Connection failed (service not exported or unavailable)")
                }
            }
        }
        try {
            val browser = MediaBrowser(appContext, component, callback, Bundle())
            mediaBrowser = browser
            browser.connect()
        } catch (ex: Exception) {
            _state.update { it.copy(browserStatus = "Error: ${ex.message}") }
        }
    }

    /**
     * Disconnects the active [MediaBrowser] probe if connected.
     */
    fun disconnectMediaBrowser() {
        val browser = mediaBrowser ?: return
        try {
            _state.value.browserRootId?.let { root ->
                if (browser.isConnected) {
                    browser.unsubscribe(root)
                }
            }
            if (browser.isConnected) {
                browser.disconnect()
            }
        } catch (_: Exception) {
            // Ignore cleanup errors
        } finally {
            mediaBrowser = null
            _state.update {
                it.copy(
                    browserStatus = "Disconnected",
                    browserRootId = null,
                    browserItems = emptyList()
                )
            }
        }
    }

    /**
     * Clears the media session and browser event log.
     */
    fun clearMediaEventLog() {
        _state.update { it.copy(mediaEventLog = emptyList()) }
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
        unregisterControllerCallbacks()
        cachedControllers = controllers
        val snapshots = controllers.map { controller ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    appendLog("${controller.packageName} state -> ${mapPlaybackState(state?.state ?: PlaybackState.STATE_NONE)}")
                    refresh()
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "unknown"
                    appendLog("${controller.packageName} metadata -> $title")
                    refresh()
                }
            }
            controller.registerCallback(cb)
            registeredCallbacks[controller] = cb

            val metadata = controller.metadata
            val playbackState = controller.playbackState
            val playbackInfo = controller.playbackInfo

            val stateCode = playbackState?.state ?: PlaybackState.STATE_NONE
            val playbackTypeLabel = when (playbackInfo.playbackType) {
                MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL -> "Local"
                MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE -> "Remote"
                else -> "Unknown"
            }
            val sessionInfoStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                controller.sessionInfo.keySet().joinToString().ifBlank { "empty" }
            } else {
                controller.extras?.keySet()?.joinToString()?.ifBlank { "empty" }
            }
            val isPlaybackActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                playbackState?.isActive ?: false
            } else {
                stateCode == PlaybackState.STATE_PLAYING
            }
            val customActionLabels = playbackState?.customActions
                ?.map { "${it.name} (${it.action})" }
                .orEmpty()
            val bitmapLimit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                metadata?.bitmapDimensionLimit
            } else {
                null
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
                currentVolume = playbackInfo.currentVolume,
                maxVolume = playbackInfo.maxVolume,
                playbackTypeLabel = playbackTypeLabel,
                sessionTag = controller.tag,
                ratingType = controller.ratingType,
                queueSize = controller.queue?.size ?: 0,
                hasSessionActivity = controller.sessionActivity != null,
                sessionInfoSummary = sessionInfoStr,
                bufferedPositionMs = playbackState?.bufferedPosition ?: 0L,
                activeQueueItemId = playbackState?.activeQueueItemId ?: -1L,
                playbackErrorMessage = playbackState?.errorMessage?.toString(),
                isPlaybackActive = isPlaybackActive,
                customActions = customActionLabels,
                metadataKeysCount = metadata?.size() ?: 0,
                metadataDescription = metadata?.description?.title?.toString(),
                bitmapDimensionLimit = bitmapLimit
            )
        }
        _state.update { it.copy(activeSessions = snapshots) }
    }

    private fun unregisterControllerCallbacks() {
        registeredCallbacks.forEach { (controller, cb) ->
            try {
                controller.unregisterCallback(cb)
            } catch (_: Exception) {
                // Ignore cleanup errors
            }
        }
        registeredCallbacks.clear()
    }

    private fun appendLog(entry: String) {
        _state.update { current ->
            current.copy(mediaEventLog = (current.mediaEventLog + entry).takeLast(60))
        }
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
