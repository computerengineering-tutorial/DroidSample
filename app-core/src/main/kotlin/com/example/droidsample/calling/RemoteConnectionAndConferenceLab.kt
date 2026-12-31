package com.example.droidsample.calling

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.DisconnectCause
import android.telecom.RemoteConference
import android.telecom.RemoteConnection
import android.telecom.StatusHints
import android.telecom.VideoProfile
import android.util.Log
import android.view.Surface
import androidx.annotation.RequiresApi

/**
 * Comprehensive lab covering [RemoteConnection], [RemoteConnection.Callback],
 * [RemoteConnection.VideoProvider] + [RemoteConnection.VideoProvider.Callback],
 * [RemoteConference], [RemoteConference.Callback], and a concrete [Connection.VideoProvider]
 * subclass implementation.
 */
object RemoteConnectionAndConferenceLab {

    private const val TAG = "RemoteConnConfLab"

    /**
     * Inspects and optionally dispatches control actions on a [RemoteConnection].
     */
    fun inspectAndControlRemoteConnection(
        remoteConnection: RemoteConnection,
        action: String,
        participantUris: List<Uri> = emptyList(),
        extras: Bundle = Bundle.EMPTY,
        audioState: CallAudioState? = null
    ): String {
        when (action.uppercase()) {
            "ANSWER" -> remoteConnection.answer()
            "ABORT" -> remoteConnection.abort()
            "HOLD" -> remoteConnection.hold()
            "UNHOLD" -> remoteConnection.unhold()
            "DISCONNECT" -> remoteConnection.disconnect()
            "REJECT" -> remoteConnection.reject()
            "DTMF" -> {
                remoteConnection.playDtmfTone('1')
                remoteConnection.stopDtmfTone()
            }
            "POST_DIAL_CONTINUE" -> remoteConnection.postDialContinue(true)
            "PULL" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                remoteConnection.pullExternalCall()
            }
            "ADD_PARTICIPANTS" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && participantUris.isNotEmpty()) {
                remoteConnection.addConferenceParticipants(participantUris)
            }
            "SET_AUDIO_STATE" -> audioState?.let { remoteConnection.setCallAudioState(it) }
            "EXTRAS" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                val _currentExtras = remoteConnection.extras
                val _incomingCount = extras.size()
            }
        }
        val props = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            remoteConnection.connectionProperties
        } else {
            0
        }
        return "RemoteConnection(state=${remoteConnection.state}, " +
            "addr=${remoteConnection.address}, addrPres=${remoteConnection.addressPresentation}, " +
            "name=${remoteConnection.callerDisplayName}, namePres=${remoteConnection.callerDisplayNamePresentation}, " +
            "caps=${remoteConnection.connectionCapabilities}, props=$props, " +
            "voip=${remoteConnection.isVoipAudioMode}, ringback=${remoteConnection.isRingbackRequested}, " +
            "conf=${remoteConnection.conference != null}, cause=${remoteConnection.disconnectCause?.code}, " +
            "confable=${remoteConnection.conferenceableConnections.size}, " +
            "hints=${remoteConnection.statusHints?.label}, extras=${remoteConnection.extras?.size() ?: 0}, " +
            "videoState=${remoteConnection.videoState}, hasVideoProvider=${remoteConnection.videoProvider != null})"
    }

    /**
     * Registers a comprehensive [RemoteConnection.Callback] and returns it for later unregistration.
     */
    fun attachRemoteConnectionCallback(
        remoteConnection: RemoteConnection,
        handler: Handler? = null,
        onEvent: (String) -> Unit
    ): RemoteConnection.Callback {
        val callback = object : RemoteConnection.Callback() {
            override fun onStateChanged(connection: RemoteConnection, state: Int) {
                onEvent("onStateChanged: $state")
            }

            override fun onDisconnected(connection: RemoteConnection, disconnectCause: DisconnectCause) {
                onEvent("onDisconnected: ${disconnectCause.code}")
            }

            override fun onRingbackRequested(connection: RemoteConnection, ringback: Boolean) {
                onEvent("onRingbackRequested: $ringback")
            }

            override fun onConnectionCapabilitiesChanged(connection: RemoteConnection, connectionCapabilities: Int) {
                onEvent("onConnectionCapabilitiesChanged: $connectionCapabilities")
            }

            @RequiresApi(Build.VERSION_CODES.N_MR1)
            override fun onConnectionPropertiesChanged(connection: RemoteConnection, connectionProperties: Int) {
                onEvent("onConnectionPropertiesChanged: $connectionProperties")
            }

            override fun onPostDialWait(connection: RemoteConnection, remainingPostDialSequence: String) {
                onEvent("onPostDialWait: $remainingPostDialSequence")
            }

            override fun onPostDialChar(connection: RemoteConnection, nextChar: Char) {
                onEvent("onPostDialChar: $nextChar")
            }

            override fun onVoipAudioChanged(connection: RemoteConnection, isVoip: Boolean) {
                onEvent("onVoipAudioChanged: $isVoip")
            }

            override fun onStatusHintsChanged(connection: RemoteConnection, statusHints: StatusHints) {
                onEvent("onStatusHintsChanged: ${statusHints.label}")
            }

            override fun onAddressChanged(connection: RemoteConnection, address: Uri, presentation: Int) {
                onEvent("onAddressChanged: $address ($presentation)")
            }

            override fun onCallerDisplayNameChanged(
                connection: RemoteConnection,
                callerDisplayName: String,
                presentation: Int
            ) {
                onEvent("onCallerDisplayNameChanged: $callerDisplayName ($presentation)")
            }

            override fun onDestroyed(connection: RemoteConnection) {
                onEvent("onDestroyed")
            }

            override fun onConferenceableConnectionsChanged(
                connection: RemoteConnection,
                conferenceableConnections: MutableList<RemoteConnection>
            ) {
                onEvent("onConferenceableConnectionsChanged: ${conferenceableConnections.size}")
            }

            override fun onVideoStateChanged(connection: RemoteConnection, videoState: Int) {
                onEvent("onVideoStateChanged: $videoState")
            }

            override fun onVideoProviderChanged(
                connection: RemoteConnection,
                videoProvider: RemoteConnection.VideoProvider?
            ) {
                onEvent("onVideoProviderChanged: ${videoProvider != null}")
            }

            override fun onConferenceChanged(connection: RemoteConnection, conference: RemoteConference?) {
                onEvent("onConferenceChanged: ${conference != null}")
            }

            override fun onExtrasChanged(connection: RemoteConnection, extras: Bundle?) {
                onEvent("onExtrasChanged: ${extras?.size() ?: 0}")
            }

            @RequiresApi(Build.VERSION_CODES.N_MR1)
            override fun onConnectionEvent(connection: RemoteConnection, event: String, extras: Bundle?) {
                onEvent("onConnectionEvent: $event")
            }
        }
        if (handler != null) {
            remoteConnection.registerCallback(callback, handler)
        } else {
            remoteConnection.registerCallback(callback)
        }
        return callback
    }

    /**
     * Attaches a [RemoteConnection.VideoProvider.Callback] and exercises [RemoteConnection.VideoProvider].
     */
    fun attachAndProbeRemoteVideoProvider(
        provider: RemoteConnection.VideoProvider,
        cameraId: String? = null,
        previewSurface: Surface? = null,
        displaySurface: Surface? = null,
        pauseImageUri: Uri? = null,
        onEvent: (String) -> Unit
    ): RemoteConnection.VideoProvider.Callback {
        val callback = object : RemoteConnection.VideoProvider.Callback() {
            override fun onSessionModifyRequestReceived(
                videoProvider: RemoteConnection.VideoProvider,
                videoProfile: VideoProfile
            ) {
                onEvent("onSessionModifyRequestReceived: ${VideoProfile.videoStateToString(videoProfile.videoState)}")
            }

            override fun onSessionModifyResponseReceived(
                videoProvider: RemoteConnection.VideoProvider,
                status: Int,
                requestedProfile: VideoProfile,
                responseProfile: VideoProfile
            ) {
                onEvent("onSessionModifyResponseReceived: status=$status")
            }

            override fun onCallSessionEvent(videoProvider: RemoteConnection.VideoProvider, event: Int) {
                onEvent("onCallSessionEvent: $event")
            }

            override fun onPeerDimensionsChanged(
                videoProvider: RemoteConnection.VideoProvider,
                width: Int,
                height: Int
            ) {
                onEvent("onPeerDimensionsChanged: ${width}x$height")
            }

            override fun onCallDataUsageChanged(videoProvider: RemoteConnection.VideoProvider, dataUsage: Long) {
                onEvent("onCallDataUsageChanged: $dataUsage")
            }

            override fun onCameraCapabilitiesChanged(
                videoProvider: RemoteConnection.VideoProvider,
                cameraCapabilities: VideoProfile.CameraCapabilities
            ) {
                onEvent(
                    "onCameraCapabilitiesChanged: ${cameraCapabilities.width}x${cameraCapabilities.height}"
                )
            }

            override fun onVideoQualityChanged(videoProvider: RemoteConnection.VideoProvider, videoQuality: Int) {
                onEvent("onVideoQualityChanged: $videoQuality")
            }
        }
        provider.registerCallback(callback)
        provider.setCamera(cameraId)
        provider.setPreviewSurface(previewSurface)
        provider.setDisplaySurface(displaySurface)
        provider.setDeviceOrientation(0)
        provider.setZoom(1.0f)
        provider.requestCameraCapabilities()
        provider.requestCallDataUsage()
        provider.setPauseImage(pauseImageUri)
        val profile = VideoProfile(VideoProfile.STATE_BIDIRECTIONAL, VideoProfile.QUALITY_DEFAULT)
        provider.sendSessionModifyRequest(profile, profile)
        provider.sendSessionModifyResponse(profile)
        return callback
    }

    /**
     * Unregisters a [RemoteConnection.VideoProvider.Callback].
     */
    fun detachRemoteVideoProviderCallback(
        provider: RemoteConnection.VideoProvider,
        callback: RemoteConnection.VideoProvider.Callback
    ) {
        provider.unregisterCallback(callback)
    }

    /**
     * Inspects and controls a [RemoteConference] including state, capabilities, and audio state.
     */
    fun inspectAndControlRemoteConference(
        remoteConference: RemoteConference,
        action: String,
        audioState: CallAudioState? = null
    ): String {
        when (action.uppercase()) {
            "HOLD" -> remoteConference.hold()
            "UNHOLD" -> remoteConference.unhold()
            "MERGE" -> remoteConference.merge()
            "SWAP" -> remoteConference.swap()
            "DISCONNECT" -> remoteConference.disconnect()
            "DTMF" -> {
                remoteConference.playDtmfTone('1')
                remoteConference.stopDtmfTone()
            }
            "SEPARATE" -> remoteConference.conferenceableConnections.firstOrNull()?.let {
                remoteConference.separate(it)
            }
            "SET_AUDIO_STATE" -> audioState?.let { remoteConference.setCallAudioState(it) }
        }
        val state = remoteConference.state
        val caps = remoteConference.connectionCapabilities
        val props = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            remoteConference.connectionProperties
        } else {
            0
        }
        return "RemoteConference(state=$state, caps=$caps, props=$props, " +
            "conns=${remoteConference.connections.size}, " +
            "confable=${remoteConference.conferenceableConnections.size}, " +
            "cause=${remoteConference.disconnectCause?.code}, extras=${remoteConference.extras?.size() ?: 0})"
    }

    /**
     * Registers a comprehensive [RemoteConference.Callback] covering all callback overrides.
     */
    fun attachRemoteConferenceCallback(
        remoteConference: RemoteConference,
        handler: Handler? = null,
        onEvent: (String) -> Unit
    ): RemoteConference.Callback {
        val callback = object : RemoteConference.Callback() {
            override fun onStateChanged(conference: RemoteConference, oldState: Int, newState: Int) {
                onEvent("onStateChanged: $oldState -> $newState")
            }

            override fun onDisconnected(conference: RemoteConference, disconnectCause: DisconnectCause) {
                onEvent("onDisconnected: ${disconnectCause.code}")
            }

            override fun onConnectionAdded(conference: RemoteConference, connection: RemoteConnection) {
                onEvent("onConnectionAdded: ${connection.address}")
            }

            override fun onConnectionRemoved(conference: RemoteConference, connection: RemoteConnection) {
                onEvent("onConnectionRemoved: ${connection.address}")
            }

            override fun onConnectionCapabilitiesChanged(
                conference: RemoteConference,
                connectionCapabilities: Int
            ) {
                onEvent("onConnectionCapabilitiesChanged: $connectionCapabilities")
            }

            @RequiresApi(Build.VERSION_CODES.N_MR1)
            override fun onConnectionPropertiesChanged(
                conference: RemoteConference,
                connectionProperties: Int
            ) {
                onEvent("onConnectionPropertiesChanged: $connectionProperties")
            }

            override fun onConferenceableConnectionsChanged(
                conference: RemoteConference,
                conferenceableConnections: MutableList<RemoteConnection>
            ) {
                onEvent("onConferenceableConnectionsChanged: ${conferenceableConnections.size}")
            }

            override fun onDestroyed(conference: RemoteConference) {
                onEvent("onDestroyed")
            }

            override fun onExtrasChanged(conference: RemoteConference, extras: Bundle?) {
                onEvent("onExtrasChanged: ${extras?.size() ?: 0}")
            }
        }
        if (handler != null) {
            remoteConference.registerCallback(callback, handler)
        } else {
            remoteConference.registerCallback(callback)
        }
        return callback
    }

    /**
     * Concrete [Connection.VideoProvider] subclass implementing all abstract callbacks and
     * exposing helper triggers for Telecom video session notifications.
     */
    class AppConnectionVideoProvider(
        private val onLog: (String) -> Unit = { Log.d(TAG, it) }
    ) : Connection.VideoProvider() {

        override fun onSetCamera(cameraId: String?) {
            onLog("onSetCamera: $cameraId")
        }

        override fun onSetPreviewSurface(surface: Surface?) {
            onLog("onSetPreviewSurface: ${surface != null}")
        }

        override fun onSetDisplaySurface(surface: Surface?) {
            onLog("onSetDisplaySurface: ${surface != null}")
        }

        override fun onSetDeviceOrientation(rotation: Int) {
            onLog("onSetDeviceOrientation: $rotation")
        }

        override fun onSetZoom(value: Float) {
            onLog("onSetZoom: $value")
        }

        override fun onSendSessionModifyRequest(fromProfile: VideoProfile, toProfile: VideoProfile) {
            onLog("onSendSessionModifyRequest: ${fromProfile.videoState} -> ${toProfile.videoState}")
        }

        override fun onSendSessionModifyResponse(responseProfile: VideoProfile) {
            onLog("onSendSessionModifyResponse: ${responseProfile.videoState}")
        }

        override fun onRequestCameraCapabilities() {
            onLog("onRequestCameraCapabilities")
            val caps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VideoProfile.CameraCapabilities(1280, 720, true, 4.0f)
            } else {
                VideoProfile.CameraCapabilities(1280, 720)
            }
            changeCameraCapabilities(caps)
        }

        override fun onRequestConnectionDataUsage() {
            onLog("onRequestConnectionDataUsage")
            setCallDataUsage(0L)
        }

        override fun onSetPauseImage(uri: Uri?) {
            onLog("onSetPauseImage: $uri")
        }

        /**
         * Dispatches sample upstream notifications to attached InCallService VideoCall callbacks.
         */
        fun emitSampleNotifications() {
            val profile = VideoProfile(VideoProfile.STATE_BIDIRECTIONAL, VideoProfile.QUALITY_HIGH)
            receiveSessionModifyRequest(profile)
            receiveSessionModifyResponse(SESSION_MODIFY_REQUEST_SUCCESS, profile, profile)
            handleCallSessionEvent(SESSION_EVENT_CAMERA_READY)
            changePeerDimensions(1280, 720)
            changeVideoQuality(VideoProfile.QUALITY_HIGH)
            val caps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VideoProfile.CameraCapabilities(1280, 720, true, 4.0f)
            } else {
                VideoProfile.CameraCapabilities(1280, 720)
            }
            changeCameraCapabilities(caps)
            setCallDataUsage(1024L)
        }
    }
}
