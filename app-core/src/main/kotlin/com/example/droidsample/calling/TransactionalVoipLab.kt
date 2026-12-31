package com.example.droidsample.calling

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.OutcomeReceiver
import android.os.ParcelUuid
import android.telecom.CallAttributes
import android.telecom.CallControl
import android.telecom.CallControlCallback
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.CallEventCallback
import android.telecom.CallException
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.QueryLocationException
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.annotation.RequiresApi
import java.util.UUID
import java.util.function.Consumer

/**
 * Decoded summary of a [VideoProfile] video state bitmask and quality level.
 */
data class VideoProfileDecoded(
    val stateString: String,
    val isAudioOnly: Boolean,
    val isBidirectional: Boolean,
    val isPaused: Boolean,
    val isRxEnabled: Boolean,
    val isTxEnabled: Boolean,
    val qualityLabel: String
)

/**
 * Snapshot of a built [CallAttributes] and [PhoneAccount] for API 34+ transactional VoIP.
 */
data class TransactionalCallPreview(
    val accountId: String,
    val capabilitiesMask: Int,
    val directionLabel: String,
    val callTypeLabel: String,
    val displayName: String,
    val address: String,
    val sampleEndpointSummary: String
)

/**
 * Demonstrates Android 14+ (API 34+) transactional VoIP via [TelecomManager.addCall],
 * [CallAttributes.Builder], [CallControl], [CallControlCallback], [CallEventCallback],
 * [CallEndpoint], [PhoneAccount.Builder] capabilities, and [VideoProfile] decoding.
 */
class TransactionalVoipLab(private val context: Context) {

    private val telecomManager: TelecomManager? =
        context.getSystemService(TelecomManager::class.java)

    private var activeCallControl: CallControl? = null
    private var latestEndpoints: List<CallEndpoint> = emptyList()

    /**
     * Builds a [PhoneAccountHandle] and [PhoneAccount] with transactional VoIP and call composer
     * capabilities, plus a [CallAttributes] and [CallEndpoint] preview on API 34+.
     */
    fun buildTransactionalPreview(
        displayName: String = "Alice (Transactional)",
        address: String = "sip:alice@example.com",
        isOutgoing: Boolean = true,
        isVideo: Boolean = false
    ): Result<TransactionalCallPreview> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(
                UnsupportedOperationException(
                    "Transactional VoIP (CallAttributes, CallControl, CallEndpoint) requires Android 14 (API 34+)."
                )
            )
        }
        return Result.success(buildTransactionalPreviewApi34(displayName, address, isOutgoing, isVideo))
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun buildTransactionalPreviewApi34(
        displayName: String,
        address: String,
        isOutgoing: Boolean,
        isVideo: Boolean
    ): TransactionalCallPreview {
        val handle = createTransactionalHandle("droidsample_transactional_voip")
        val account = buildTransactionalPhoneAccountApi34(handle, "DroidSample Transactional VoIP")
        val direction = if (isOutgoing) CallAttributes.DIRECTION_OUTGOING else CallAttributes.DIRECTION_INCOMING
        val callType = if (isVideo) CallAttributes.VIDEO_CALL else CallAttributes.AUDIO_CALL
        val attrs = CallAttributes.Builder(handle, direction, displayName, Uri.parse(address))
            .setCallType(callType)
            .setCallCapabilities(
                CallAttributes.SUPPORTS_SET_INACTIVE or
                    CallAttributes.SUPPORTS_STREAM or
                    CallAttributes.SUPPORTS_TRANSFER or
                    CallAttributes.SUPPORTS_VIDEO_CALLING
            )
            .build()
        val sampleEndpoint = CallEndpoint(
            "Sample Speaker",
            CallEndpoint.TYPE_SPEAKER,
            ParcelUuid(UUID.randomUUID())
        )
        return TransactionalCallPreview(
            accountId = account.accountHandle.id,
            capabilitiesMask = account.capabilities,
            directionLabel = if (attrs.direction == CallAttributes.DIRECTION_OUTGOING) "OUTGOING" else "INCOMING",
            callTypeLabel = if (attrs.callType == CallAttributes.VIDEO_CALL) "VIDEO_CALL" else "AUDIO_CALL",
            displayName = attrs.displayName.toString(),
            address = attrs.address.toString(),
            sampleEndpointSummary = "${sampleEndpoint.endpointName} (type=${sampleEndpoint.endpointType}, id=${sampleEndpoint.identifier})"
        )
    }

    /**
     * Registers a transactional [PhoneAccount] and invokes [TelecomManager.addCall] on API 34+.
     * Reports lifecycle events from [OutcomeReceiver], [CallControlCallback], and [CallEventCallback]
     * via [onEvent].
     */
    fun startTransactionalCall(
        displayName: String = "Alice (Transactional)",
        address: String = "sip:alice@example.com",
        isOutgoing: Boolean = true,
        isVideo: Boolean = false,
        onEvent: (String) -> Unit
    ) {
        val tm = telecomManager
        if (tm == null) {
            onEvent("TelecomManager unavailable on this device.")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onEvent("TelecomManager.addCall requires Android 14 (API 34+).")
            return
        }
        startTransactionalCallApi34(tm, displayName, address, isOutgoing, isVideo, onEvent)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun startTransactionalCallApi34(
        tm: TelecomManager,
        displayName: String,
        address: String,
        isOutgoing: Boolean,
        isVideo: Boolean,
        onEvent: (String) -> Unit
    ) {
        val handle = createTransactionalHandle("droidsample_transactional_voip")
        val account = buildTransactionalPhoneAccountApi34(handle, "DroidSample Transactional VoIP")
        try {
            tm.registerPhoneAccount(account)
        } catch (t: Throwable) {
            onEvent("registerPhoneAccount failed: ${t.javaClass.simpleName}: ${t.message}")
            return
        }

        val direction = if (isOutgoing) CallAttributes.DIRECTION_OUTGOING else CallAttributes.DIRECTION_INCOMING
        val callType = if (isVideo) CallAttributes.VIDEO_CALL else CallAttributes.AUDIO_CALL
        val attributes = CallAttributes.Builder(handle, direction, displayName, Uri.parse(address))
            .setCallType(callType)
            .setCallCapabilities(
                CallAttributes.SUPPORTS_SET_INACTIVE or
                    CallAttributes.SUPPORTS_STREAM or
                    CallAttributes.SUPPORTS_VIDEO_CALLING
            )
            .build()

        val outcomeReceiver = @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        object : OutcomeReceiver<CallControl, CallException> {
            override fun onResult(control: CallControl) {
                activeCallControl = control
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    onEvent("addCall succeeded: callId=${control.callId}")
                }
            }

            override fun onError(error: CallException) {
                activeCallControl = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    onEvent("addCall rejected (code=${error.code}): ${error.message}")
                }
            }
        }

        val controlCallback = object : CallControlCallback {
            override fun onSetActive(wasCompleted: Consumer<Boolean>) {
                wasCompleted.accept(true)
                onEvent("CallControlCallback.onSetActive -> accepted")
            }

            override fun onSetInactive(wasCompleted: Consumer<Boolean>) {
                wasCompleted.accept(true)
                onEvent("CallControlCallback.onSetInactive -> accepted")
            }

            override fun onAnswer(videoState: Int, wasCompleted: Consumer<Boolean>) {
                wasCompleted.accept(true)
                onEvent("CallControlCallback.onAnswer(videoState=$videoState) -> accepted")
            }

            override fun onDisconnect(cause: DisconnectCause, wasCompleted: Consumer<Boolean>) {
                wasCompleted.accept(true)
                activeCallControl = null
                onEvent("CallControlCallback.onDisconnect(code=${cause.code}) -> accepted")
            }

            override fun onCallStreamingStarted(wasCompleted: Consumer<Boolean>) {
                wasCompleted.accept(true)
                onEvent("CallControlCallback.onCallStreamingStarted -> accepted")
            }
        }

        val eventCallback = @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        object : CallEventCallback {
            override fun onCallEndpointChanged(newCallEndpoint: CallEndpoint) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    onEvent("Endpoint changed: ${newCallEndpoint.endpointName} (type=${newCallEndpoint.endpointType})")
                }
            }

            override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
                latestEndpoints = availableEndpoints
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    onEvent("Available endpoints: ${availableEndpoints.joinToString { it.endpointName.toString() }}")
                }
            }

            override fun onMuteStateChanged(isMuted: Boolean) {
                onEvent("Mute state changed: isMuted=$isMuted")
            }

            override fun onVideoStateChanged(videoState: Int) {
                onEvent("Video state changed: ${VideoProfile.videoStateToString(videoState)}")
            }

            override fun onCallStreamingFailed(reason: Int) {
                onEvent("Call streaming failed: reason=$reason")
            }

            override fun onEvent(event: String, extras: Bundle) {
                onEvent("CallEventCallback.onEvent($event)")
            }
        }

        try {
            tm.addCall(attributes, context.mainExecutor, outcomeReceiver, controlCallback, eventCallback)
        } catch (t: Throwable) {
            onEvent("addCall threw ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Requests the active transactional call to transition to active state via [CallControl.setActive] (API 34+).
     */
    fun setActiveCall(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("CallControl requires API 34+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.setActive(context.mainExecutor, simpleOutcome(onResult, "setActive"))
    }

    /**
     * Requests the active transactional call to disconnect via [CallControl.disconnect] (API 34+).
     */
    fun disconnectActiveCall(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("CallControl requires API 34+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.disconnect(
            DisconnectCause(DisconnectCause.LOCAL, "Ended from TransactionalVoipLab"),
            context.mainExecutor,
            object : OutcomeReceiver<Void, CallException> {
                override fun onResult(result: Void?) {
                    activeCallControl = null
                    onResult("CallControl.disconnect succeeded")
                }

                override fun onError(error: CallException) {
                    onResult("CallControl.disconnect failed (${error.code}): ${error.message}")
                }
            }
        )
    }

    /**
     * Requests mute state change on the active transactional call via [CallControl.requestMuteState] (API 35+).
     */
    fun requestMute(muted: Boolean, onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            onResult("CallControl.requestMuteState requires API 35+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.requestMuteState(muted, context.mainExecutor, simpleOutcome(onResult, "requestMuteState($muted)"))
    }

    /**
     * Answers an incoming transactional call with [videoState] via [CallControl.answer] (API 34+).
     */
    fun answerCall(videoState: Int = VideoProfile.STATE_AUDIO_ONLY, onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("CallControl requires API 34+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.answer(videoState, context.mainExecutor, simpleOutcome(onResult, "answer($videoState)"))
    }

    /**
     * Places the active transactional call on hold/inactive via [CallControl.setInactive] (API 34+).
     */
    fun setInactiveCall(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("CallControl requires API 34+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.setInactive(context.mainExecutor, simpleOutcome(onResult, "setInactive"))
    }

    /**
     * Requests an audio endpoint change via [CallControl.requestCallEndpointChange] (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun requestCallEndpointChange(endpoint: CallEndpoint? = null, onResult: (String) -> Unit) {
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        val target = endpoint ?: latestEndpoints.firstOrNull() ?: run {
            onResult("No CallEndpoint available")
            return
        }
        control.requestCallEndpointChange(
            target,
            context.mainExecutor,
            simpleOutcome(onResult, "requestCallEndpointChange(${target.endpointName})")
        )
    }

    /**
     * Requests a video state transition via [CallControl.requestVideoState] (API 35+).
     */
    fun requestVideoState(videoState: Int, onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            onResult("CallControl.requestVideoState requires API 35+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.requestVideoState(videoState, context.mainExecutor, simpleOutcome(onResult, "requestVideoState($videoState)"))
    }

    /**
     * Sends a custom event on the active transactional call via [CallControl.sendEvent] (API 34+).
     */
    fun sendCallEvent(event: String, extras: Bundle = Bundle.EMPTY, onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("CallControl requires API 34+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.sendEvent(event, extras)
        onResult("CallControl.sendEvent($event) dispatched")
    }

    /**
     * Starts call streaming on the active transactional call via [CallControl.startCallStreaming] (API 34+).
     */
    fun startCallStreaming(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("CallControl requires API 34+")
            return
        }
        val control = activeCallControl ?: run {
            onResult("No active transactional CallControl")
            return
        }
        control.startCallStreaming(context.mainExecutor, simpleOutcome(onResult, "startCallStreaming"))
    }

    /**
     * Decodes a [VideoProfile] state bitmask and quality constant into [VideoProfileDecoded].
     */
    fun decodeVideoProfile(videoState: Int, quality: Int = VideoProfile.QUALITY_DEFAULT): VideoProfileDecoded {
        val qualityLabel = when (quality) {
            VideoProfile.QUALITY_HIGH -> "QUALITY_HIGH"
            VideoProfile.QUALITY_MEDIUM -> "QUALITY_MEDIUM"
            VideoProfile.QUALITY_LOW -> "QUALITY_LOW"
            VideoProfile.QUALITY_DEFAULT -> "QUALITY_DEFAULT"
            else -> "QUALITY_$quality"
        }
        return VideoProfileDecoded(
            stateString = VideoProfile.videoStateToString(videoState),
            isAudioOnly = VideoProfile.isAudioOnly(videoState),
            isBidirectional = VideoProfile.isBidirectional(videoState),
            isPaused = VideoProfile.isPaused(videoState),
            isRxEnabled = VideoProfile.isReceptionEnabled(videoState),
            isTxEnabled = VideoProfile.isTransmissionEnabled(videoState),
            qualityLabel = qualityLabel
        )
    }

    private fun createTransactionalHandle(id: String): PhoneAccountHandle {
        val component = ComponentName(context, AppConnectionService::class.java)
        return PhoneAccountHandle(component, id)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun buildTransactionalPhoneAccountApi34(
        handle: PhoneAccountHandle,
        label: String
    ): PhoneAccount {
        val capabilities = PhoneAccount.CAPABILITY_SUPPORTS_TRANSACTIONAL_OPERATIONS or
            PhoneAccount.CAPABILITY_CALL_COMPOSER or
            PhoneAccount.CAPABILITY_VIDEO_CALLING
        return PhoneAccount.Builder(handle, label)
            .setCapabilities(capabilities)
            .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
            .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
            .build()
    }

    /**
     * Describes a [CallEndpointException] code on API 34+.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun describeCallEndpointException(error: CallEndpointException): String {
        val label = when (error.code) {
            CallEndpointException.ERROR_ENDPOINT_DOES_NOT_EXIST -> "ERROR_ENDPOINT_DOES_NOT_EXIST"
            CallEndpointException.ERROR_REQUEST_TIME_OUT -> "ERROR_REQUEST_TIME_OUT"
            CallEndpointException.ERROR_ANOTHER_REQUEST -> "ERROR_ANOTHER_REQUEST"
            CallEndpointException.ERROR_UNSPECIFIED -> "ERROR_UNSPECIFIED"
            else -> "CODE_${error.code}"
        }
        return "$label: ${error.message.orEmpty()}"
    }

    /**
     * Describes a [QueryLocationException] code on API 34+.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun describeQueryLocationException(error: QueryLocationException): String {
        val label = when (error.code) {
            QueryLocationException.ERROR_REQUEST_TIME_OUT -> "ERROR_REQUEST_TIME_OUT"
            QueryLocationException.ERROR_PREVIOUS_REQUEST_EXISTS -> "ERROR_PREVIOUS_REQUEST_EXISTS"
            QueryLocationException.ERROR_NOT_PERMITTED -> "ERROR_NOT_PERMITTED"
            QueryLocationException.ERROR_NOT_ALLOWED_FOR_NON_EMERGENCY_CONNECTIONS ->
                "ERROR_NOT_ALLOWED_FOR_NON_EMERGENCY_CONNECTIONS"
            QueryLocationException.ERROR_SERVICE_UNAVAILABLE -> "ERROR_SERVICE_UNAVAILABLE"
            QueryLocationException.ERROR_UNSPECIFIED -> "ERROR_UNSPECIFIED"
            else -> "CODE_${error.code}"
        }
        return "$label: ${error.message.orEmpty()}"
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun simpleOutcome(
        onResult: (String) -> Unit,
        actionName: String
    ): OutcomeReceiver<Void, CallException> = object : OutcomeReceiver<Void, CallException> {
        override fun onResult(result: Void?) {
            onResult("$actionName succeeded")
        }

        override fun onError(error: CallException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                onResult("$actionName failed (${error.code}): ${error.message}")
            }
        }
    }
}
