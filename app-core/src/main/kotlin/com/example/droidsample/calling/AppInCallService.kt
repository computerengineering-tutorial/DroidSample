package com.example.droidsample.calling

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import android.util.Log
import android.view.Surface
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Simplified call states exposed to the in-call UI.
 */
enum class InCallSessionState {
    IDLE,
    CONNECTING,
    RINGING,
    DIALING,
    ACTIVE,
    ON_HOLD,
    DISCONNECTED
}

/**
 * UI state model describing the active or incoming call managed by [InCallManager].
 */
data class CurrentInCallInfo(
    val callId: String,
    val number: String,
    val displayName: String,
    val state: InCallSessionState,
    val isIncoming: Boolean,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val durationSeconds: Long = 0,
    val disconnectCause: String? = null
)

/**
 * Snapshot of [InCallService] and [Call] conference/endpoint diagnostics.
 */
data class InCallDiagnostics(
    val canAddCall: Boolean = false,
    val totalCallsCount: Int = 0,
    val currentEndpointName: String? = null,
    val availableEndpointNames: List<String> = emptyList(),
    val cannedResponses: List<String> = emptyList(),
    val childrenCount: Int = 0,
    val conferenceableCount: Int = 0,
    val hasParentConference: Boolean = false,
    val remainingPostDialSequence: String? = null,
    val serviceInterface: String = InCallService.SERVICE_INTERFACE
)

@Suppress("DEPRECATION")
/**
 * Singleton state holder connecting [AppInCallService] to the Compose in-call UI.
 */
object InCallManager {
    private const val TAG = "InCallManager"
    private var activeCall: Call? = null
    private var inCallService: AppInCallService? = null
    private var activeCallback: Call.Callback? = null

    private val _currentCall = MutableStateFlow<CurrentInCallInfo?>(null)
    val currentCall: StateFlow<CurrentInCallInfo?> = _currentCall.asStateFlow()

    private val _diagnostics = MutableStateFlow(InCallDiagnostics())
    val diagnostics: StateFlow<InCallDiagnostics> = _diagnostics.asStateFlow()

    internal fun registerService(service: AppInCallService) {
        inCallService = service
    }

    internal fun unregisterService() {
        inCallService = null
    }

    internal fun onCallAdded(call: Call) {
        activeCall = call
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        val name = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: number.ifBlank { "Unknown Caller" }
        val isIncoming = call.state == Call.STATE_RINGING

        _currentCall.value = CurrentInCallInfo(
            callId = System.currentTimeMillis().toString(),
            number = number,
            displayName = name,
            state = mapCallState(call.state),
            isIncoming = isIncoming
        )

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                _currentCall.update { current ->
                    current?.copy(state = mapCallState(state))
                }
                if (state == Call.STATE_DISCONNECTED) {
                    val cause = call.details?.disconnectCause?.description?.toString()
                    _currentCall.update { it?.copy(disconnectCause = cause) }
                }
                refreshDiagnostics()
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                val updatedNumber = details.handle?.schemeSpecificPart.orEmpty()
                val updatedName = details.callerDisplayName?.takeIf { it.isNotBlank() }
                    ?: updatedNumber.ifBlank { "Unknown Caller" }
                _currentCall.update { current ->
                    current?.copy(
                        number = updatedNumber.ifBlank { current.number },
                        displayName = updatedName
                    )
                }
                refreshDiagnostics()
            }
        }
        activeCallback = callback
        call.registerCallback(callback)
        refreshDiagnostics()
    }

    internal fun onCallRemoved(call: Call) {
        activeCallback?.let { call.unregisterCallback(it) }
        activeCallback = null
        if (activeCall == call) {
            activeCall = null
            _currentCall.value = null
        }
        refreshDiagnostics()
    }

    internal fun updateEndpoints(current: CallEndpoint?, available: List<CallEndpoint>?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        _diagnostics.update { diag ->
            diag.copy(
                currentEndpointName = current?.endpointName?.toString() ?: diag.currentEndpointName,
                availableEndpointNames = available?.map { it.endpointName.toString() } ?: diag.availableEndpointNames
            )
        }
    }

    /**
     * Refreshes [InCallDiagnostics] from the bound [AppInCallService] and active [Call].
     */
    fun refreshDiagnostics() {
        val svc = inCallService
        val call = activeCall
        val currentEndpoint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            svc?.currentCallEndpoint?.endpointName?.toString()
        } else {
            null
        }
        _diagnostics.update { prev ->
            prev.copy(
                canAddCall = svc?.canAddCall() ?: false,
                totalCallsCount = svc?.calls?.size ?: 0,
                currentEndpointName = currentEndpoint ?: prev.currentEndpointName,
                cannedResponses = call?.cannedTextResponses ?: emptyList(),
                childrenCount = call?.children?.size ?: 0,
                conferenceableCount = call?.conferenceableCalls?.size ?: 0,
                hasParentConference = call?.parent != null,
                remainingPostDialSequence = call?.remainingPostDialSequence
            )
        }
    }

    /**
     * Rejects the active call with a specific reason on API 30+, or standard reject on older APIs.
     */
    fun rejectWithReason(declined: Boolean) {
        val call = activeCall ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val reason = if (declined) Call.REJECT_REASON_DECLINED else Call.REJECT_REASON_UNWANTED
            call.reject(reason)
        } else {
            call.reject(false, null)
        }
    }

    /**
     * Deflects the active ringing call to [targetUri] on API 28+.
     */
    fun deflectCall(targetUri: Uri): Boolean {
        val call = activeCall ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            call.deflect(targetUri)
            true
        } else {
            false
        }
    }

    /**
     * Conferences the active call with the first conferenceable call, or merges/swaps/splits.
     */
    fun performConferenceAction(action: String) {
        val call = activeCall ?: return
        when (action) {
            "CONFERENCE" -> call.conferenceableCalls.firstOrNull()?.let { call.conference(it) }
            "MERGE" -> call.mergeConference()
            "SWAP" -> call.swapConference()
            "SPLIT" -> call.splitFromConference()
            "PULL" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                call.pullExternalCall()
            }
            "POST_DIAL_CONTINUE" -> call.postDialContinue(true)
        }
        refreshDiagnostics()
    }

    /**
     * Adds conference participants on API 31+.
     */
    fun addConferenceParticipants(uris: List<Uri>): Boolean {
        val call = activeCall ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.addConferenceParticipants(uris)
            true
        } else {
            false
        }
    }

    /**
     * Sends a custom event and updates extras on the active [Call].
     */
    fun sendCallEventAndExtras(event: String, extras: Bundle) {
        val call = activeCall ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            call.putExtras(extras)
            call.sendCallEvent(event, extras)
            call.removeExtras(listOf("temp_probe"))
            call.removeExtras("temp_probe_2")
        }
    }

    /**
     * Registers a [Call.Callback] on a specific [Handler].
     */
    fun registerCallbackOnHandler(call: Call, callback: Call.Callback, handler: Handler) {
        call.registerCallback(callback, handler)
    }

    /**
     * Selects a [PhoneAccountHandle] for a call awaiting account selection.
     */
    fun selectPhoneAccount(handle: PhoneAccountHandle, setDefault: Boolean = false) {
        activeCall?.phoneAccountSelected(handle, setDefault)
    }

    /**
     * Initiates a handover of the active call to [toHandle] on API 28+.
     */
    fun handoverActiveCall(
        toHandle: PhoneAccountHandle,
        videoState: Int = VideoProfile.STATE_AUDIO_ONLY,
        extras: Bundle = Bundle.EMPTY
    ): Boolean {
        val call = activeCall ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            call.handoverTo(toHandle, videoState, extras)
            true
        } else {
            false
        }
    }

    /**
     * Returns the generic conference active child call on API 30+, or null.
     */
    fun getActiveConferenceChild(): Call? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activeCall?.genericConferenceActiveChildCall
        } else {
            null
        }
    }

    /**
     * Inspects all [Call.Details] fields and capability/property helpers.
     */
    fun inspectCallDetails(details: Call.Details): String {
        val caps = details.callCapabilities
        val props = details.callProperties
        val canHold = details.can(Call.Details.CAPABILITY_HOLD) &&
            Call.Details.can(caps, Call.Details.CAPABILITY_HOLD)
        val hasHd = details.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO) &&
            Call.Details.hasProperty(props, Call.Details.PROPERTY_HIGH_DEF_AUDIO)
        val creationTime = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            details.creationTimeMillis
        } else {
            0L
        }
        val contactName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            details.contactDisplayName ?: "none"
        } else {
            "N/A (API 30+)"
        }
        val stateLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            details.state.toString()
        } else {
            "N/A (API 31+)"
        }
        val contactPhotoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            details.contactPhotoUri?.toString() ?: "none"
        } else {
            "N/A (API 34+)"
        }
        val detailsId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            details.id
        } else {
            "N/A (API 35+)"
        }
        val capsStr = Call.Details.capabilitiesToString(caps)
        val propsStr = Call.Details.propertiesToString(props)
        return "id=$detailsId, account=${details.accountHandle?.id}, caps=$capsStr, props=$propsStr, " +
            "canHold=$canHold, hasHd=$hasHd, callerPres=${details.callerDisplayNamePresentation}, " +
            "handlePres=${details.handlePresentation}, connectTime=${details.connectTimeMillis}, " +
            "creationTime=$creationTime, contact=$contactName, photo=$contactPhotoUri, state=$stateLabel, " +
            "gateway=${details.gatewayInfo?.gatewayProviderPackageName}, " +
            "extras=${details.extras?.size() ?: 0}, intentExtras=${details.intentExtras?.size() ?: 0}, " +
            "statusHints=${details.statusHints?.label}, videoState=${details.videoState}"
    }

    /**
     * Inspects a [CallAudioState] including Bluetooth device info on API 28+.
     */
    fun describeCallAudioState(state: CallAudioState? = null): String {
        val audioState = state ?: CallAudioState(false, CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_WIRED_OR_EARPIECE)
        val btInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            "activeBt=${audioState.activeBluetoothDevice?.name}, btCount=${audioState.supportedBluetoothDevices.size}"
        } else {
            "bt=N/A (API 28+)"
        }
        return "muted=${audioState.isMuted}, route=${CallAudioState.audioRouteToString(audioState.route)}, " +
            "supportedMask=${audioState.supportedRouteMask}, $btInfo"
    }

    /**
     * Inspects a [Call.RttCall] on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun inspectRttCall(
        rttCall: Call.RttCall,
        outgoingText: String? = null,
        rttMode: Int? = null
    ): String {
        return try {
            rttMode?.let { rttCall.setRttMode(it) }
            outgoingText?.let { rttCall.write(it) }
            val immediate = rttCall.readImmediately()
            val text = immediate ?: rttCall.read()
            "rttAudioMode=${rttCall.rttAudioMode}, read=${text.orEmpty()}"
        } catch (t: Throwable) {
            "RttCall error: ${t.message}"
        }
    }

    /**
     * Creates a comprehensive [Call.Callback] covering call state, conference, RTT, handover,
     * post-dial, video, and connection events.
     */
    fun createComprehensiveCallCallback(onLog: (String) -> Unit): Call.Callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            onLog("onStateChanged: $state")
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            onLog("onDetailsChanged: ${inspectCallDetails(details)}")
        }

        override fun onCallDestroyed(call: Call) {
            onLog("onCallDestroyed")
        }

        override fun onChildrenChanged(call: Call, children: MutableList<Call>) {
            onLog("onChildrenChanged: ${children.size}")
        }

        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) {
            onLog("onConferenceableCallsChanged: ${conferenceableCalls.size}")
        }

        override fun onParentChanged(call: Call, parent: Call?) {
            onLog("onParentChanged: ${parent != null}")
        }

        override fun onPostDialWait(call: Call, remainingPostDialSequence: String) {
            onLog("onPostDialWait: $remainingPostDialSequence")
        }

        override fun onVideoCallChanged(call: Call, videoCall: InCallService.VideoCall?) {
            onLog("onVideoCallChanged: ${videoCall != null}")
        }

        override fun onCannedTextResponsesLoaded(call: Call, cannedTextResponses: MutableList<String>) {
            onLog("onCannedTextResponsesLoaded: ${cannedTextResponses.size}")
        }

        @RequiresApi(Build.VERSION_CODES.N_MR1)
        override fun onConnectionEvent(call: Call, event: String, extras: Bundle?) {
            onLog("onConnectionEvent: $event")
        }

        @RequiresApi(Build.VERSION_CODES.P)
        override fun onRttInitiationFailure(call: Call, reason: Int) {
            onLog("onRttInitiationFailure: $reason")
        }

        @RequiresApi(Build.VERSION_CODES.P)
        override fun onRttRequest(call: Call, id: Int) {
            onLog("onRttRequest: $id")
        }

        @RequiresApi(Build.VERSION_CODES.P)
        override fun onRttStatusChanged(call: Call, enabled: Boolean, rttCall: Call.RttCall?) {
            onLog("onRttStatusChanged: enabled=$enabled, hasRttCall=${rttCall != null}")
        }

        @RequiresApi(Build.VERSION_CODES.P)
        override fun onRttModeChanged(call: Call, mode: Int) {
            onLog("onRttModeChanged: $mode")
        }

        @RequiresApi(Build.VERSION_CODES.P)
        override fun onHandoverComplete(call: Call) {
            onLog("onHandoverComplete")
        }

        @RequiresApi(Build.VERSION_CODES.P)
        override fun onHandoverFailed(call: Call, failureReason: Int) {
            onLog("onHandoverFailed: $failureReason")
        }
    }

    /**
     * Requests a [CallEndpoint] change on API 34+ via the bound [AppInCallService].
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun requestEndpointChange(endpoint: CallEndpoint) {
        val svc = inCallService ?: return
        svc.requestCallEndpointChange(endpoint, svc.mainExecutor) { }
    }

    /**
     * Dispatches RTT actions ([Call.sendRttRequest], [Call.respondToRttRequest], [Call.stopRtt])
     * and inspects [Call.isRttActive] / [Call.getRttCall] on API 28+.
     */
    fun manageRtt(action: String, requestId: Int = 0, accept: Boolean = true): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "RTT requires API 28+"
        }
        val call = activeCall ?: return "No active Telecom Call for RTT ($action)"
        when (action) {
            "SEND_REQUEST" -> call.sendRttRequest()
            "RESPOND" -> call.respondToRttRequest(requestId, accept)
            "STOP" -> call.stopRtt()
        }
        return "RTT action=$action • isRttActive=${call.isRttActive} • rttCall=${call.rttCall != null}"
    }

    /**
     * Inspects the active [Call.getVideoCall] ([InCallService.VideoCall]) if available.
     */
    fun inspectVideoCall(): String {
        val call = activeCall ?: return "No active Telecom Call for VideoCall"
        val videoCall = call.videoCall
        return if (videoCall != null) {
            "VideoCall active: ${videoCall::class.java.simpleName}"
        } else {
            "VideoCall: null (audio-only or unsupported)"
        }
    }

    fun answerCall() {
        activeCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
            ?: run {
                // If demo/simulation mode
                _currentCall.update { it?.copy(state = InCallSessionState.ACTIVE) }
            }
    }

    fun rejectCall() {
        activeCall?.reject(false, null)
            ?: run {
                _currentCall.update { it?.copy(state = InCallSessionState.DISCONNECTED, disconnectCause = "Call Declined") }
            }
    }

    fun disconnectCall() {
        activeCall?.disconnect()
            ?: run {
                _currentCall.update { it?.copy(state = InCallSessionState.DISCONNECTED, disconnectCause = "Call Ended") }
            }
    }

    fun toggleHold() {
        val call = activeCall
        if (call != null) {
            if (call.state == Call.STATE_HOLDING) {
                call.unhold()
            } else if (call.state == Call.STATE_ACTIVE) {
                call.hold()
            }
        } else {
            _currentCall.update { current ->
                if (current != null) {
                    val nextState = if (current.state == InCallSessionState.ON_HOLD) InCallSessionState.ACTIVE else InCallSessionState.ON_HOLD
                    current.copy(state = nextState)
                } else null
            }
        }
    }

    fun setMute(muted: Boolean) {
        inCallService?.setMuted(muted)
        _currentCall.update { it?.copy(isMuted = muted) }
    }

    fun setSpeakerphone(speakerOn: Boolean) {
        val route = if (speakerOn) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
        inCallService?.setAudioRoute(route)
        _currentCall.update { it?.copy(isSpeakerOn = speakerOn) }
    }

    fun playDtmf(digit: Char) {
        activeCall?.playDtmfTone(digit)
        activeCall?.stopDtmfTone()
    }

    fun incrementDuration() {
        _currentCall.update { current ->
            if (current != null && current.state == InCallSessionState.ACTIVE) {
                current.copy(durationSeconds = current.durationSeconds + 1)
            } else {
                current
            }
        }
    }

    /**
     * Simulates an in-call session to test the custom in-call phone screen without network/cellular.
     */
    fun startSimulatedCall(context: Context, number: String, name: String, incoming: Boolean) {
        _currentCall.value = CurrentInCallInfo(
            callId = "SIM_${System.currentTimeMillis()}",
            number = number,
            displayName = name,
            state = if (incoming) InCallSessionState.RINGING else InCallSessionState.DIALING,
            isIncoming = incoming
        )
        val intent = Intent(context, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        context.startActivity(intent)
    }

    fun clearCall() {
        activeCall = null
        _currentCall.value = null
    }

    private fun mapCallState(state: Int): InCallSessionState = when (state) {
        Call.STATE_NEW -> InCallSessionState.IDLE
        Call.STATE_RINGING -> InCallSessionState.RINGING
        Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> InCallSessionState.DIALING
        Call.STATE_ACTIVE -> InCallSessionState.ACTIVE
        Call.STATE_HOLDING -> InCallSessionState.ON_HOLD
        Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> InCallSessionState.DISCONNECTED
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && state == Call.STATE_PULLING_CALL) {
                InCallSessionState.CONNECTING
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                (state == Call.STATE_AUDIO_PROCESSING || state == Call.STATE_SIMULATED_RINGING)
            ) {
                InCallSessionState.CONNECTING
            } else {
                InCallSessionState.CONNECTING
            }
        }
    }
}

/**
 * Android Telecom InCallService implementation.
 * Bound by the OS when this app is the Default Phone / Dialer app.
 */
@Suppress("DEPRECATION")
class AppInCallService : InCallService() {
    private val tag = "AppInCallService"

    override fun onCreate() {
        super.onCreate()
        InCallManager.registerService(this)
    }

    override fun onDestroy() {
        InCallManager.unregisterService()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Log.i(tag, "onCallAdded: state=${call.state}, details=${call.details}")
        InCallManager.onCallAdded(call)

        // Launch custom in-call phone screen
        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Log.i(tag, "onCallRemoved: $call")
        InCallManager.onCallRemoved(call)
    }

    override fun onCanAddCallChanged(canAddCall: Boolean) {
        super.onCanAddCallChanged(canAddCall)
        Log.i(tag, "onCanAddCallChanged: $canAddCall")
        InCallManager.refreshDiagnostics()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        Log.i(tag, "onBringToForeground: showDialpad=$showDialpad")
    }

    override fun onSilenceRinger() {
        super.onSilenceRinger()
        Log.i(tag, "onSilenceRinger")
    }

    @RequiresApi(Build.VERSION_CODES.N_MR1)
    override fun onConnectionEvent(call: Call, event: String, extras: Bundle?) {
        super.onConnectionEvent(call, event, extras)
        Log.i(tag, "onConnectionEvent: $event")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        Log.i(tag, "onCallEndpointChanged: ${callEndpoint.endpointName}")
        InCallManager.updateEndpoints(current = callEndpoint, available = null)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        Log.i(tag, "onAvailableCallEndpointsChanged: ${availableEndpoints.size}")
        InCallManager.updateEndpoints(current = null, available = availableEndpoints)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        Log.i(tag, "onMuteStateChanged: $isMuted")
    }

    /**
     * Exercises all `<= API 34` [InCallService] methods in a guarded diagnostic pass.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun exerciseAllInCallServiceMethods(
        endpoint: CallEndpoint,
        executor: Executor,
        onResult: (String) -> Unit
    ): String {
        val results = mutableListOf<String>()

        try {
            val addable = canAddCall()
            results += "canAddCall=$addable"
        } catch (e: SecurityException) {
            results += "canAddCall=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "canAddCall=IllegalStateException(${e.message})"
        }

        try {
            val currentCalls = getCalls()
            results += "getCalls=${currentCalls.size}"
        } catch (e: SecurityException) {
            results += "getCalls=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "getCalls=IllegalStateException(${e.message})"
        }

        try {
            setMuted(false)
            results += "setMuted=ok"
        } catch (e: SecurityException) {
            results += "setMuted=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "setMuted=IllegalStateException(${e.message})"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val currentEndpoint = getCurrentCallEndpoint()
                results += "getCurrentCallEndpoint=${currentEndpoint?.endpointName ?: "null"}"
            } catch (e: SecurityException) {
                results += "getCurrentCallEndpoint=SecurityException(${e.message})"
            } catch (e: IllegalStateException) {
                results += "getCurrentCallEndpoint=IllegalStateException(${e.message})"
            }

            try {
                val receiver = object : OutcomeReceiver<Void, CallEndpointException> {
                    override fun onResult(result: Void?) {
                        onResult("requestCallEndpointChange: success (${endpoint.endpointName})")
                    }

                    override fun onError(error: CallEndpointException) {
                        onResult("requestCallEndpointChange: error code=${error.code}: ${error.message}")
                    }
                }
                requestCallEndpointChange(endpoint, executor, receiver)
                results += "requestCallEndpointChange=dispatched"
            } catch (e: SecurityException) {
                results += "requestCallEndpointChange=SecurityException(${e.message})"
            } catch (e: IllegalStateException) {
                results += "requestCallEndpointChange=IllegalStateException(${e.message})"
            }
        }

        return results.joinToString(", ")
    }
}

/**
 * Helper covering [InCallService.VideoCall], [InCallService.VideoCall.Callback],
 * [VideoProfile], and [VideoProfile.CameraCapabilities].
 */
object VideoCallLab {

    /**
     * Constructs [VideoProfile] samples and decodes quality, video state, and [VideoProfile.isVideo].
     */
    fun describeVideoProfiles(): List<String> {
        val audio = VideoProfile(VideoProfile.STATE_AUDIO_ONLY)
        val bidirHigh = VideoProfile(VideoProfile.STATE_BIDIRECTIONAL, VideoProfile.QUALITY_HIGH)
        val txMed = VideoProfile(VideoProfile.STATE_TX_ENABLED, VideoProfile.QUALITY_MEDIUM)
        val rxLow = VideoProfile(VideoProfile.STATE_RX_ENABLED, VideoProfile.QUALITY_LOW)
        return listOf(audio, bidirHigh, txMed, rxLow).map { profile ->
            "state=${VideoProfile.videoStateToString(profile.videoState)}, " +
                "quality=${profile.quality}, isVideo=${VideoProfile.isVideo(profile.videoState)}"
        }
    }

    /**
     * Registers a [InCallService.VideoCall.Callback] and exercises [InCallService.VideoCall] controls.
     */
    fun attachAndConfigureVideoCall(
        videoCall: InCallService.VideoCall,
        cameraId: String? = null,
        previewSurface: Surface? = null,
        displaySurface: Surface? = null,
        pauseImageUri: Uri? = null,
        handler: Handler? = null,
        onEvent: (String) -> Unit
    ): InCallService.VideoCall.Callback {
        val callback = object : InCallService.VideoCall.Callback() {
            override fun onSessionModifyRequestReceived(videoProfile: VideoProfile) {
                onEvent("onSessionModifyRequestReceived: ${VideoProfile.videoStateToString(videoProfile.videoState)}")
            }

            override fun onSessionModifyResponseReceived(
                status: Int,
                requestedProfile: VideoProfile,
                responseProfile: VideoProfile
            ) {
                onEvent("onSessionModifyResponseReceived: status=$status")
            }

            override fun onCallSessionEvent(event: Int) {
                onEvent("onCallSessionEvent: $event")
            }

            override fun onPeerDimensionsChanged(width: Int, height: Int) {
                onEvent("onPeerDimensionsChanged: ${width}x$height")
            }

            override fun onCallDataUsageChanged(dataUsage: Long) {
                onEvent("onCallDataUsageChanged: $dataUsage")
            }

            override fun onCameraCapabilitiesChanged(cameraCapabilities: VideoProfile.CameraCapabilities) {
                val zoomInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    "zoom=${cameraCapabilities.isZoomSupported} max=${cameraCapabilities.maxZoom}"
                } else {
                    "zoom=N/A (API 29+)"
                }
                onEvent(
                    "onCameraCapabilitiesChanged: ${cameraCapabilities.width}x${cameraCapabilities.height} $zoomInfo"
                )
            }

            override fun onVideoQualityChanged(videoQuality: Int) {
                onEvent("onVideoQualityChanged: $videoQuality")
            }
        }
        if (handler != null) {
            videoCall.registerCallback(callback, handler)
        } else {
            videoCall.registerCallback(callback)
        }
        videoCall.setCamera(cameraId)
        videoCall.setPreviewSurface(previewSurface)
        videoCall.setDisplaySurface(displaySurface)
        videoCall.setDeviceOrientation(0)
        videoCall.setZoom(1.0f)
        videoCall.requestCameraCapabilities()
        videoCall.requestCallDataUsage()
        videoCall.setPauseImage(pauseImageUri)
        val reqProfile = VideoProfile(VideoProfile.STATE_BIDIRECTIONAL, VideoProfile.QUALITY_DEFAULT)
        videoCall.sendSessionModifyRequest(reqProfile)
        videoCall.sendSessionModifyResponse(reqProfile)
        return callback
    }

    /**
     * Unregisters a previously registered [InCallService.VideoCall.Callback].
     */
    fun detachVideoCallCallback(
        videoCall: InCallService.VideoCall,
        callback: InCallService.VideoCall.Callback
    ) {
        videoCall.unregisterCallback(callback)
    }
}
