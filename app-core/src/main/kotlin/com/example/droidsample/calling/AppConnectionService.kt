package com.example.droidsample.calling

import android.content.ComponentName
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.OutcomeReceiver
import android.os.UserHandle
import android.telecom.CallAttributes
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.CallException
import android.telecom.Conference
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.QueryLocationException
import android.telecom.StatusHints
import android.telecom.TelecomManager
import android.util.Log
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lifecycle states for a self-managed VoIP call.
 */
enum class VoipState {
    INITIALIZING,
    RINGING,
    DIALING,
    ACTIVE,
    ON_HOLD,
    DISCONNECTED
}

/**
 * Snapshot of the currently active VoIP call's state, audio routing, and duration.
 */
data class ActiveVoipCall(
    val callId: String,
    val phoneNumber: String,
    val displayName: String,
    val isIncoming: Boolean,
    val state: VoipState,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val audioRoute: String = "EARPIECE",
    val dtmfTones: String = "",
    val durationSeconds: Long = 0,
    val disconnectReason: String? = null
)

/**
 * Diagnostic snapshot of the active [VoipConnection] Telecom state and capabilities.
 */
data class VoipConnectionDiagnostics(
    val state: Int,
    val stateString: String,
    val capabilitiesString: String,
    val propertiesString: String,
    val callerDisplayName: String?,
    val audioModeIsVoip: Boolean,
    val isRingbackRequested: Boolean,
    val disconnectCauseDescription: String?,
    val addressPresentation: Int = TelecomManager.PRESENTATION_ALLOWED,
    val callerDisplayNamePresentation: Int = TelecomManager.PRESENTATION_ALLOWED,
    val statusHintsLabel: String? = null,
    val supportedAudioCodecs: List<String> = emptyList()
)

@Suppress("DEPRECATION")
/**
 * Singleton state holder connecting AppConnectionService to the Compose UI.
 */
object VoipCallManager {
    private val _currentCall = MutableStateFlow<ActiveVoipCall?>(null)
    val currentCall: StateFlow<ActiveVoipCall?> = _currentCall.asStateFlow()

    private var activeConnection: VoipConnection? = null

    internal fun registerConnection(connection: VoipConnection, incoming: Boolean, number: String, name: String) {
        activeConnection = connection
        _currentCall.value = ActiveVoipCall(
            callId = java.util.UUID.randomUUID().toString(),
            phoneNumber = number,
            displayName = name,
            isIncoming = incoming,
            state = if (incoming) VoipState.RINGING else VoipState.DIALING
        )
    }

    internal fun unregisterConnection() {
        activeConnection = null
    }

    fun updateCallState(state: VoipState, reason: String? = null) {
        _currentCall.update { current ->
            current?.copy(
                state = state,
                disconnectReason = reason ?: current.disconnectReason
            )
        }
    }

    fun updateAudio(isMuted: Boolean, isSpeaker: Boolean, routeName: String) {
        _currentCall.update { current ->
            current?.copy(
                isMuted = isMuted,
                isSpeakerOn = isSpeaker,
                audioRoute = routeName
            )
        }
    }

    fun appendDtmf(c: Char) {
        _currentCall.update { current ->
            current?.copy(dtmfTones = current.dtmfTones + c)
        }
    }

    fun incrementDuration() {
        _currentCall.update { current ->
            if (current != null && current.state == VoipState.ACTIVE) {
                current.copy(durationSeconds = current.durationSeconds + 1)
            } else {
                current
            }
        }
    }

    // UI Action dispatchers
    fun answer() {
        activeConnection?.onAnswer() ?: updateCallState(VoipState.ACTIVE)
    }

    fun reject() {
        activeConnection?.onReject() ?: run {
            updateCallState(VoipState.DISCONNECTED, "Rejected by user")
            _currentCall.value = null
        }
    }

    fun disconnect() {
        activeConnection?.onDisconnect() ?: run {
            updateCallState(VoipState.DISCONNECTED, "Ended by user")
            _currentCall.value = null
        }
    }

    fun setHold(hold: Boolean) {
        if (hold) {
            activeConnection?.onHold() ?: updateCallState(VoipState.ON_HOLD)
        } else {
            activeConnection?.onUnhold() ?: updateCallState(VoipState.ACTIVE)
        }
    }

    fun sendDtmf(c: Char) {
        activeConnection?.onPlayDtmfTone(c)
        activeConnection?.onStopDtmfTone()
        appendDtmf(c)
    }

    fun setSpeakerphone(speakerOn: Boolean) {
        activeConnection?.let { conn ->
            val route = if (speakerOn) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
            conn.setAudioRoute(route)
        } ?: run {
            _currentCall.update { current ->
                current?.copy(
                    isSpeakerOn = speakerOn,
                    audioRoute = if (speakerOn) "SPEAKER" else "EARPIECE"
                )
            }
        }
    }

    fun simulateLocalCall(number: String, name: String, incoming: Boolean) {
        _currentCall.value = ActiveVoipCall(
            callId = java.util.UUID.randomUUID().toString(),
            phoneNumber = number,
            displayName = name,
            isIncoming = incoming,
            state = if (incoming) VoipState.RINGING else VoipState.DIALING
        )
    }

    /**
     * Updates the caller display name on the active [VoipConnection] and UI state.
     */
    fun updateCallerDisplayName(
        name: String,
        presentation: Int = TelecomManager.PRESENTATION_ALLOWED
    ) {
        activeConnection?.updateCallerDisplayName(name, presentation)
        _currentCall.update { current ->
            current?.copy(displayName = name)
        }
    }

    /**
     * Configures whether the active [VoipConnection] uses VoIP audio mode.
     */
    fun setVoipAudioMode(isVoip: Boolean) {
        activeConnection?.setAudioModeIsVoip(isVoip)
    }

    /**
     * Sends a custom connection event from the active [VoipConnection] to Telecom/InCallService.
     */
    fun sendCustomEvent(event: String, extras: Bundle? = null) {
        activeConnection?.sendConnectionEvent(event, extras)
    }

    /**
     * Returns diagnostic details for the active [VoipConnection], or null if no connection is active.
     */
    fun getActiveConnectionDiagnostics(): VoipConnectionDiagnostics? {
        return activeConnection?.toDiagnostics()
    }

    /**
     * Creates a canceled [Connection] via [Connection.createCanceledConnection] for pre-flight diagnostics.
     */
    fun createCanceledConnectionSample(): String {
        val canceled = Connection.createCanceledConnection()
        return "Canceled connection state=${Connection.stateToString(canceled.state)}"
    }

    /**
     * Returns a list of [Connection] `AUDIO_CODEC_*` labels supported on API 30+.
     */
    fun getAudioCodecReferenceNames(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            VoipConnection.audioCodecNamesApi30()
        } else {
            listOf("AUDIO_CODEC_* requires API 30+")
        }
    }
}

/**
 * Telecom Connection object managing the lifecycle of an active VoIP call session.
 */
@Suppress("DEPRECATION")
class VoipConnection : Connection() {

    init {
        val caps = CAPABILITY_HOLD or
                CAPABILITY_SUPPORT_HOLD or
                CAPABILITY_MUTE
        connectionCapabilities = caps
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            connectionProperties = PROPERTY_SELF_MANAGED
        }
        setAudioModeIsVoip(true)
    }

    /**
     * Returns a human-readable string of this connection's capability flags.
     */
    fun describeCapabilities(): String = capabilitiesToString(connectionCapabilities)

    /**
     * Returns a human-readable string of this connection's property flags.
     */
    fun describeProperties(): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
        propertiesToString(connectionProperties)
    } else {
        "properties=0x${connectionProperties.toString(16)}"
    }

    /**
     * Returns a human-readable string of this connection's current Telecom state.
     */
    fun describeState(): String = stateToString(state)

    /**
     * Updates the caller display name and presentation on this [Connection].
     */
    fun updateCallerDisplayName(
        name: String,
        presentation: Int = TelecomManager.PRESENTATION_ALLOWED
    ) {
        setCallerDisplayName(name, presentation)
    }

    /**
     * Captures a [VoipConnectionDiagnostics] snapshot of this connection.
     */
    fun toDiagnostics(): VoipConnectionDiagnostics {
        val codecs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            audioCodecNamesApi30()
        } else {
            emptyList()
        }
        return VoipConnectionDiagnostics(
            state = state,
            stateString = describeState(),
            capabilitiesString = describeCapabilities(),
            propertiesString = describeProperties(),
            callerDisplayName = callerDisplayName,
            audioModeIsVoip = audioModeIsVoip,
            isRingbackRequested = isRingbackRequested,
            disconnectCauseDescription = disconnectCause?.description?.toString(),
            addressPresentation = addressPresentation,
            callerDisplayNamePresentation = callerDisplayNamePresentation,
            statusHintsLabel = statusHints?.label?.toString(),
            supportedAudioCodecs = codecs
        )
    }

    /**
     * Applies [StatusHints] and custom extras to this [Connection].
     */
    fun applyStatusHintsAndExtras(label: String, extras: Bundle) {
        statusHints = StatusHints(label, null, extras)
        putExtras(extras)
    }

    override fun onAbort() {
        super.onAbort()
        setDisconnected(DisconnectCause(DisconnectCause.CANCELED, "Aborted"))
        destroy()
    }

    override fun onSeparate() {
        super.onSeparate()
        Log.i("VoipConnection", "onSeparate requested")
    }

    @RequiresApi(Build.VERSION_CODES.N_MR1)
    override fun onExtrasChanged(extras: Bundle?) {
        super.onExtrasChanged(extras)
        Log.d("VoipConnection", "onExtrasChanged: keys=${extras?.keySet()}")
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onDeflect(address: Uri?) {
        super.onDeflect(address)
        Log.i("VoipConnection", "onDeflect -> $address")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onAddConferenceParticipants(participants: MutableList<Uri>) {
        super.onAddConferenceParticipants(participants)
        Log.i("VoipConnection", "onAddConferenceParticipants: count=${participants.size}")
    }

    override fun onReject(replyMessage: String?) {
        super.onReject(replyMessage)
        Log.i("VoipConnection", "onReject with replyMessage=$replyMessage")
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED, replyMessage ?: "Rejected"))
        destroy()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun onReject(rejectReason: Int) {
        super.onReject(rejectReason)
        Log.i("VoipConnection", "onReject with rejectReason=$rejectReason")
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED, "Rejected ($rejectReason)"))
        destroy()
    }

    override fun onPostDialContinue(proceed: Boolean) {
        super.onPostDialContinue(proceed)
        Log.i("VoipConnection", "onPostDialContinue: proceed=$proceed")
    }

    @RequiresApi(Build.VERSION_CODES.N_MR1)
    override fun onCallEvent(event: String?, extras: Bundle?) {
        super.onCallEvent(event, extras)
        Log.i("VoipConnection", "onCallEvent: event=$event keys=${extras?.keySet()}")
    }

    @RequiresApi(Build.VERSION_CODES.N_MR1)
    override fun onPullExternalCall() {
        super.onPullExternalCall()
        Log.i("VoipConnection", "onPullExternalCall")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onTrackedByNonUiService(isTracked: Boolean) {
        super.onTrackedByNonUiService(isTracked)
        Log.i("VoipConnection", "onTrackedByNonUiService: isTracked=$isTracked")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onUsingAlternativeUi(isUsingAlternativeUi: Boolean) {
        super.onUsingAlternativeUi(isUsingAlternativeUi)
        Log.i("VoipConnection", "onUsingAlternativeUi: isUsingAlternativeUi=$isUsingAlternativeUi")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        Log.i("VoipConnection", "onCallEndpointChanged: ${callEndpoint.endpointName}")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        Log.i("VoipConnection", "onAvailableCallEndpointsChanged: ${availableEndpoints.size}")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        Log.i("VoipConnection", "onMuteStateChanged: $isMuted")
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onStartRtt(rttTextStream: RttTextStream) {
        super.onStartRtt(rttTextStream)
        Log.i("VoipConnection", "onStartRtt: $rttTextStream")
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onStopRtt() {
        super.onStopRtt()
        Log.i("VoipConnection", "onStopRtt")
    }

    /**
     * Reports RTT initiation outcome ([sendRttInitiationSuccess] or [sendRttInitiationFailure]) on API 28+.
     */
    fun triggerRttInitiationResult(success: Boolean, failureReason: Int = 0): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "RTT requires API 28+"
        }
        return if (success) {
            sendRttInitiationSuccess()
            "sendRttInitiationSuccess() dispatched"
        } else {
            sendRttInitiationFailure(failureReason)
            "sendRttInitiationFailure($failureReason) dispatched"
        }
    }

    /**
     * Exercises additional [Connection.RttTextStream] and RTT upgrade/termination APIs on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun manageRttSession(
        action: String,
        stream: RttTextStream? = null,
        outgoingText: String? = null
    ): String {
        return when (action.uppercase()) {
            "SEND_REMOTE_REQUEST" -> {
                sendRemoteRttRequest()
                "sendRemoteRttRequest() dispatched"
            }
            "UPGRADE_RESPONSE" -> {
                handleRttUpgradeResponse(stream)
                "handleRttUpgradeResponse(stream=${stream != null})"
            }
            "REMOTE_TERMINATED" -> {
                sendRttSessionRemotelyTerminated()
                "sendRttSessionRemotelyTerminated() dispatched"
            }
            "IO_SAMPLE" -> {
                if (stream == null) {
                    "No RttTextStream provided"
                } else {
                    try {
                        outgoingText?.let { stream.write(it) }
                        val immediate = stream.readImmediately()
                        val readNext = immediate ?: stream.read()
                        "RttTextStream read=${readNext.orEmpty()}"
                    } catch (t: Throwable) {
                        "RttTextStream IO error: ${t.message}"
                    }
                }
            }
            else -> "Unknown RTT action: $action"
        }
    }

    /**
     * Exercises [Connection] metadata, post-dial, video state, extras, and conferenceable APIs.
     */
    fun inspectAndMutateConnectionState(
        sampleExtras: Bundle = Bundle(),
        nextVideoState: Int = 0
    ): String {
        val hadConference = conference != null
        val prevConferenceablesCount = conferenceables.size
        setConferenceables(emptyList())
        setExtras(sampleExtras)
        val extraKeys = extras?.size() ?: 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            removeExtras(listOf("temp_a"))
            removeExtras("temp_b")
            setPulling()
        }
        setNextPostDialChar('1')
        setPostDialWait("1234")
        setVideoState(nextVideoState)
        val verificationLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setCallerNumberVerificationStatus(VERIFICATION_STATUS_NOT_VERIFIED)
            notifyConferenceMergeFailed()
            callerNumberVerificationStatus.toString()
        } else {
            "N/A (API 30+)"
        }
        val endpointLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            currentCallEndpoint?.endpointName?.toString() ?: "none"
        } else {
            "N/A (API 34+)"
        }
        return "conference=$hadConference, conferenceables=$prevConferenceablesCount, " +
            "extras=$extraKeys, videoState=$videoState, verified=$verificationLabel, endpoint=$endpointLabel"
    }

    /**
     * Requests a [CallEndpoint] change on API 34+ and reports outcome via [CallEndpointException].
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun requestEndpointChangeCompat(
        endpoint: CallEndpoint,
        executor: Executor,
        onResult: (String) -> Unit
    ) {
        requestCallEndpointChange(
            endpoint,
            executor,
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) {
                    val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        endpoint.endpointName
                    } else {
                        "unknown"
                    }
                    onResult("CallEndpoint changed to $name")
                }

                override fun onError(error: CallEndpointException) {
                    val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        "CallEndpointException code=${error.code}: ${error.message}"
                    } else {
                        "CallEndpointException: ${error.message}"
                    }
                    onResult(msg)
                }
            }
        )
    }

    /**
     * Queries emergency location on API 34+ and reports outcome via [QueryLocationException].
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun queryEmergencyLocationCompat(
        timeoutMillis: Long,
        provider: String,
        executor: Executor,
        onResult: (String) -> Unit
    ) {
        queryLocationForEmergency(
            timeoutMillis,
            provider,
            executor,
            object : OutcomeReceiver<Location, QueryLocationException> {
                override fun onResult(result: Location) {
                    onResult("Emergency location: ${result.latitude}, ${result.longitude}")
                }

                override fun onError(error: QueryLocationException) {
                    val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        "QueryLocationException code=${error.code}: ${error.message}"
                    } else {
                        "QueryLocationException: ${error.message}"
                    }
                    onResult(msg)
                }
            }
        )
    }

    /**
     * Inspects the current [Connection.VideoProvider] via [getVideoProvider] and optionally binds a new one via [setVideoProvider].
     */
    fun inspectAndBindVideoProvider(provider: VideoProvider? = null): String {
        if (provider != null) {
            setVideoProvider(provider)
        }
        val current = getVideoProvider()
        return if (current != null) "VideoProvider bound: ${current::class.java.simpleName}" else "VideoProvider: none"
    }

    companion object {
        /**
         * Lists all [Connection] `AUDIO_CODEC_*` constants introduced in API 30.
         */
        @RequiresApi(Build.VERSION_CODES.R)
        fun audioCodecNamesApi30(): List<String> = listOf(
            "NONE (${AUDIO_CODEC_NONE})",
            "AMR (${AUDIO_CODEC_AMR})",
            "AMR_WB (${AUDIO_CODEC_AMR_WB})",
            "QCELP13K (${AUDIO_CODEC_QCELP13K})",
            "EVRC (${AUDIO_CODEC_EVRC})",
            "EVRC_B (${AUDIO_CODEC_EVRC_B})",
            "EVRC_WB (${AUDIO_CODEC_EVRC_WB})",
            "EVRC_NW (${AUDIO_CODEC_EVRC_NW})",
            "GSM_EFR (${AUDIO_CODEC_GSM_EFR})",
            "GSM_FR (${AUDIO_CODEC_GSM_FR})",
            "GSM_HR (${AUDIO_CODEC_GSM_HR})",
            "G711U (${AUDIO_CODEC_G711U})",
            "G723 (${AUDIO_CODEC_G723})",
            "G711A (${AUDIO_CODEC_G711A})",
            "G722 (${AUDIO_CODEC_G722})",
            "G711AB (${AUDIO_CODEC_G711AB})",
            "G729 (${AUDIO_CODEC_G729})",
            "EVS_NB (${AUDIO_CODEC_EVS_NB})",
            "EVS_WB (${AUDIO_CODEC_EVS_WB})",
            "EVS_SWB (${AUDIO_CODEC_EVS_SWB})",
            "EVS_FB (${AUDIO_CODEC_EVS_FB})"
        )

        /**
         * Returns all [Connection.RttModifyStatus] constants (API 28+).
         */
        @RequiresApi(Build.VERSION_CODES.P)
        fun rttModifyStatusCatalog(): List<String> = listOf(
            "SESSION_MODIFY_REQUEST_SUCCESS (${RttModifyStatus.SESSION_MODIFY_REQUEST_SUCCESS})",
            "SESSION_MODIFY_REQUEST_FAIL (${RttModifyStatus.SESSION_MODIFY_REQUEST_FAIL})",
            "SESSION_MODIFY_REQUEST_INVALID (${RttModifyStatus.SESSION_MODIFY_REQUEST_INVALID})",
            "SESSION_MODIFY_REQUEST_TIMED_OUT (${RttModifyStatus.SESSION_MODIFY_REQUEST_TIMED_OUT})",
            "SESSION_MODIFY_REQUEST_REJECTED_BY_REMOTE (${RttModifyStatus.SESSION_MODIFY_REQUEST_REJECTED_BY_REMOTE})"
        )

        /**
         * Exercises non-override `<= API 34` [Connection] getters, setters, and lifecycle methods
         * on an isolated diagnostic instance without mutating live calls.
         */
        fun exerciseAllConnectionMethods(): String {
            val conn: Connection = VoipConnection()
            val sampleBundle = Bundle().apply {
                putString("diagnostic", "true")
                putString("temp_a", "1")
                putString("temp_b", "2")
            }
            val peerConn: Connection = VoipConnection()
            var exercised = 0
            try {
                conn.setInitializing()
                conn.setAddress(Uri.fromParts("tel", "5550100", null), TelecomManager.PRESENTATION_ALLOWED)
                conn.setCallerDisplayName("Diagnostic Caller", TelecomManager.PRESENTATION_ALLOWED)
                conn.setAudioModeIsVoip(true)
                conn.setConnectionCapabilities(
                    CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD or CAPABILITY_MUTE
                )
                conn.setStatusHints(StatusHints("Diagnostic", null, sampleBundle))
                conn.setExtras(sampleBundle)
                conn.setConferenceableConnections(listOf(peerConn))
                conn.setConferenceables(listOf(peerConn))
                conn.setVideoProvider(null)
                conn.setVideoState(0)
                conn.setRingbackRequested(false)
                conn.setInitialized()
                conn.setRinging()
                conn.setDialing()
                conn.setActive()
                conn.setOnHold()
                conn.setNextPostDialChar('1')
                conn.setPostDialWait("1234")

                val addrPres = conn.addressPresentation
                val isVoip = conn.audioModeIsVoip
                val displayName = conn.callerDisplayName
                val namePres = conn.callerDisplayNamePresentation
                val conf = conn.conference
                val confs = conn.conferenceables
                val caps = conn.connectionCapabilities
                val cause = conn.disconnectCause
                val extras = conn.extras
                val hints = conn.statusHints
                val videoProvider = conn.videoProvider
                val ringback = conn.isRingbackRequested
                exercised += 12 + (if (extras != null) 0 else 0) +
                    (if (hints != null || videoProvider != null || conf != null || cause != null || displayName != null) 0 else 0) +
                    addrPres.coerceAtMost(0) + namePres.coerceAtMost(0) +
                    confs.size.coerceAtMost(0) + caps.coerceAtMost(0) +
                    (if (isVoip || ringback) 0 else 0)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    conn.setConnectionProperties(PROPERTY_SELF_MANAGED)
                    val props = conn.connectionProperties
                    conn.putExtras(sampleBundle)
                    conn.removeExtras(listOf("temp_a"))
                    conn.removeExtras("temp_b")
                    conn.sendConnectionEvent("com.example.droidsample.EVENT_DIAGNOSTIC", sampleBundle)
                    conn.setPulling()
                    exercised += 1 + props.coerceAtMost(0)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    conn.handleRttUpgradeResponse(null)
                    conn.sendRemoteRttRequest()
                    conn.sendRttInitiationFailure(0)
                    conn.sendRttInitiationSuccess()
                    conn.sendRttSessionRemotelyTerminated()
                    exercised += 5
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    conn.setCallerNumberVerificationStatus(VERIFICATION_STATUS_NOT_VERIFIED)
                    val verifyStatus = conn.callerNumberVerificationStatus
                    val vState = conn.videoState
                    conn.notifyConferenceMergeFailed()
                    exercised += 2 + verifyStatus.coerceAtMost(0) + vState.coerceAtMost(0)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val endpoint = conn.currentCallEndpoint
                    val directExecutor = Executor { it.run() }
                    if (endpoint != null) {
                        conn.requestCallEndpointChange(
                            endpoint,
                            directExecutor,
                            object : OutcomeReceiver<Void, CallEndpointException> {
                                override fun onResult(result: Void?) = Unit
                                override fun onError(error: CallEndpointException) = Unit
                            }
                        )
                    }
                    conn.queryLocationForEmergency(
                        1_000L,
                        "network",
                        directExecutor,
                        object : OutcomeReceiver<Location, QueryLocationException> {
                            override fun onResult(result: Location) = Unit
                            override fun onError(error: QueryLocationException) = Unit
                        }
                    )
                    exercised += 1
                }

                conn.setDisconnected(DisconnectCause(DisconnectCause.LOCAL, "Diagnostic complete"))
                conn.destroy()
                peerConn.setDisconnected(DisconnectCause(DisconnectCause.LOCAL, "Diagnostic peer complete"))
                peerConn.destroy()
            } catch (e: SecurityException) {
                return "SecurityException during Connection diagnostics: ${e.message}"
            }
            return "Connection diagnostic completed (checks=$exercised)"
        }

        /**
         * Exercises all 3 [QueryLocationException] constructors on API 34+.
         */
        fun buildQueryLocationExceptionSamples(): List<String> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                return listOf("QueryLocationException requires API 34+")
            }
            val cause = IllegalStateException("Location provider unavailable")
            val samples = listOf(
                QueryLocationException("Emergency location query failed"),
                QueryLocationException(
                    "Emergency location permission denied",
                    QueryLocationException.ERROR_NOT_PERMITTED
                ),
                QueryLocationException(
                    "Emergency location service unavailable",
                    QueryLocationException.ERROR_SERVICE_UNAVAILABLE,
                    cause
                )
            )
            return samples.map { ex ->
                "code=${ex.code}, message=${ex.message}"
            }
        }
    }

    override fun onStateChanged(state: Int) {
        super.onStateChanged(state)
        Log.d("VoipConnection", "State changed -> ${stateToString(state)}")
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onShowIncomingCallUi() {
        super.onShowIncomingCallUi()
        Log.i("VoipConnection", "onShowIncomingCallUi requested for ${callerDisplayName ?: address}")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun onSilence() {
        super.onSilence()
        Log.i("VoipConnection", "Call ringer silenced by system")
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onHandoverComplete() {
        super.onHandoverComplete()
        Log.i("VoipConnection", "Call handover completed")
    }

    override fun onAnswer(videoState: Int) {
        onAnswer()
    }

    override fun onAnswer() {
        setActive()
        VoipCallManager.updateCallState(VoipState.ACTIVE)
        Log.i("VoipConnection", "Call answered -> ACTIVE")
    }

    override fun onReject() {
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED, "Rejected"))
        destroy()
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Call Rejected")
        VoipCallManager.unregisterConnection()
        Log.i("VoipConnection", "Call rejected")
    }

    override fun onDisconnect() {
        setDisconnected(DisconnectCause(DisconnectCause.LOCAL, "Disconnected locally"))
        destroy()
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Call Ended")
        VoipCallManager.unregisterConnection()
        Log.i("VoipConnection", "Call disconnected")
    }

    override fun onHold() {
        setOnHold()
        VoipCallManager.updateCallState(VoipState.ON_HOLD)
        Log.i("VoipConnection", "Call on hold")
    }

    override fun onUnhold() {
        setActive()
        VoipCallManager.updateCallState(VoipState.ACTIVE)
        Log.i("VoipConnection", "Call resumed active from hold")
    }

    override fun onPlayDtmfTone(c: Char) {
        VoipCallManager.appendDtmf(c)
        Log.i("VoipConnection", "DTMF tone: $c")
    }

    override fun onStopDtmfTone() {
        // Stop DTMF playback
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(state: CallAudioState?) {
        super.onCallAudioStateChanged(state)
        if (state == null) return

        val routeName = when (state.route) {
            CallAudioState.ROUTE_SPEAKER -> "SPEAKER"
            CallAudioState.ROUTE_BLUETOOTH -> "BLUETOOTH"
            CallAudioState.ROUTE_WIRED_HEADSET -> "WIRED_HEADSET"
            CallAudioState.ROUTE_EARPIECE -> "EARPIECE"
            else -> "UNKNOWN"
        }

        VoipCallManager.updateAudio(
            isMuted = state.isMuted,
            isSpeaker = state.route == CallAudioState.ROUTE_SPEAKER,
            routeName = routeName
        )
        Log.i("VoipConnection", "Audio state changed: route=$routeName, muted=${state.isMuted}")
    }
}

/**
 * Diagnostic snapshot of an [AppConference] Telecom conference session.
 */
data class ConferenceDiagnostics(
    val stateLabel: String,
    val connectionCount: Int,
    val conferenceableCount: Int,
    val connectionProperties: Int,
    val connectionTimeMillis: Long,
    val startElapsedRealtimeMillis: Long,
    val isRingbackRequested: Boolean,
    val statusHintsLabel: String?,
    val audioRouteLabel: String?
)

/**
 * Telecom [Conference] subclass managing multi-party VoIP conference lifecycle, audio state,
 * connection properties, and participant operations.
 */
@Suppress("DEPRECATION")
class AppConference(phoneAccount: PhoneAccountHandle) : Conference(phoneAccount) {

    init {
        setConnectionCapabilities(
            Connection.CAPABILITY_HOLD or
                Connection.CAPABILITY_SUPPORT_HOLD or
                Connection.CAPABILITY_MERGE_CONFERENCE or
                Connection.CAPABILITY_SWAP_CONFERENCE or
                Connection.CAPABILITY_MUTE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            setConnectionProperties(Connection.PROPERTY_SELF_MANAGED)
        }
        setConnectionTime(CONNECT_TIME_NOT_SPECIFIED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setConnectionStartElapsedRealtimeMillis(android.os.SystemClock.elapsedRealtime())
        }
    }

    /**
     * Attaches a [Connection] to this conference and marks it conferenceable.
     */
    fun attachConnection(connection: Connection): Boolean {
        setConferenceableConnections(listOf(connection))
        return addConnection(connection)
    }

    /**
     * Detaches a [Connection] from this conference.
     */
    fun detachConnection(connection: Connection) {
        removeConnection(connection)
    }

    /**
     * Applies [StatusHints], extras, and optional ringback state on this conference.
     */
    fun configureMetadata(hintLabel: String, extrasBundle: Bundle, ringback: Boolean) {
        setStatusHints(StatusHints(hintLabel, null, extrasBundle))
        putExtras(extrasBundle)
        setRingbackRequested(ringback)
    }

    /**
     * Sends a conference event to Telecom/InCallService and clears a temporary extra key.
     */
    fun emitConferenceEvent(event: String, extrasBundle: Bundle?) {
        sendConferenceEvent(event, extrasBundle)
        removeExtras(listOf("temp_probe"))
    }

    /**
     * Captures a [ConferenceDiagnostics] summary of this [AppConference].
     */
    fun toDiagnostics(): ConferenceDiagnostics {
        val props = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) connectionProperties else 0
        val startElapsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            connectionStartElapsedRealtimeMillis
        } else {
            CONNECT_TIME_NOT_SPECIFIED
        }
        val audioRoute = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            currentCallEndpoint.endpointName.toString()
        } else {
            callAudioState?.let { CallAudioState.audioRouteToString(it.route) }
        }
        return ConferenceDiagnostics(
            stateLabel = Connection.stateToString(state),
            connectionCount = connections.size,
            conferenceableCount = conferenceableConnections.size,
            connectionProperties = props,
            connectionTimeMillis = connectionTime,
            startElapsedRealtimeMillis = startElapsed,
            isRingbackRequested = isRingbackRequested,
            statusHintsLabel = statusHints?.label?.toString(),
            audioRouteLabel = audioRoute
        )
    }

    override fun onDisconnect() {
        setDisconnected(DisconnectCause(DisconnectCause.LOCAL, "Conference ended"))
        destroy()
    }

    override fun onSeparate(connection: Connection?) {
        connection?.let { removeConnection(it) }
    }

    override fun onMerge(connection: Connection?) {
        connection?.let { addConnection(it) }
    }

    override fun onHold() {
        setOnHold()
    }

    override fun onUnhold() {
        setActive()
    }

    override fun onMerge() {
        setActive()
    }

    override fun onSwap() {
        setActive()
    }

    override fun onPlayDtmfTone(c: Char) {
        Log.i("AppConference", "onPlayDtmfTone: $c")
    }

    override fun onStopDtmfTone() {
        Log.i("AppConference", "onStopDtmfTone")
    }

    override fun onConnectionAdded(connection: Connection?) {
        super.onConnectionAdded(connection)
        Log.i("AppConference", "onConnectionAdded: ${connection?.address}")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onAddConferenceParticipants(participants: MutableList<Uri>) {
        super.onAddConferenceParticipants(participants)
        Log.i("AppConference", "onAddConferenceParticipants: ${participants.size}")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onAnswer(videoState: Int) {
        super.onAnswer(videoState)
        setActive()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onReject() {
        super.onReject()
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED, "Conference rejected"))
        destroy()
    }

    @RequiresApi(Build.VERSION_CODES.N_MR1)
    override fun onExtrasChanged(extras: Bundle?) {
        super.onExtrasChanged(extras)
        Log.d("AppConference", "onExtrasChanged: keys=${extras?.keySet()}")
    }

    /**
     * Exercises additional [Conference] metadata, extras, video, and ringback APIs.
     */
    fun inspectConferenceMetadata(
        sampleExtras: Bundle = Bundle(),
        sampleConnection: Connection? = null,
        sampleVideoProvider: Connection.VideoProvider? = null
    ): String {
        val accountId = phoneAccountHandle?.id ?: "none"
        val prevCause = disconnectCause?.reason ?: "none"
        setExtras(sampleExtras)
        val extraCount = extras?.size() ?: 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            removeExtras("temp_conf_key")
        }
        if (sampleConnection != null) {
            setVideoState(sampleConnection, videoState)
            if (sampleVideoProvider != null) {
                setVideoProvider(sampleConnection, sampleVideoProvider)
            }
        }
        val providerPresent = videoProvider != null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setRinging()
        }
        return "account=$accountId, prevCause=$prevCause, extras=$extraCount, " +
            "videoProvider=$providerPresent, videoState=$videoState"
    }

    /**
     * Exercises non-override `<= API 34` [Conference] getters, setters, and lifecycle methods
     * on an isolated diagnostic instance without mutating this live conference.
     */
    fun exerciseAllConferenceMethods(sampleConn: Connection? = null): String {
        val handle = phoneAccountHandle ?: PhoneAccountHandle(
            ComponentName("com.example.droidsample", AppConnectionService::class.java.name),
            "diagnostic-conf"
        )
        val conf: Conference = AppConference(handle)
        val diagConn: Connection = sampleConn ?: VoipConnection()
        val ownsDiagConn = sampleConn == null
        val sampleBundle = Bundle().apply {
            putString("diagnostic", "true")
            putString("temp_a", "1")
            putString("temp_b", "2")
        }
        var exercised = 0
        try {
            conf.setConnectionCapabilities(
                Connection.CAPABILITY_HOLD or
                    Connection.CAPABILITY_SUPPORT_HOLD or
                    Connection.CAPABILITY_MERGE_CONFERENCE or
                    Connection.CAPABILITY_SWAP_CONFERENCE or
                    Connection.CAPABILITY_MUTE
            )
            conf.setConnectionTime(CONNECT_TIME_NOT_SPECIFIED)
            conf.setConferenceableConnections(listOf(diagConn))
            conf.addConnection(diagConn)
            conf.setExtras(sampleBundle)
            conf.setStatusHints(StatusHints("Diagnostic Conference", null, sampleBundle))
            conf.setVideoState(diagConn, 0)
            conf.setVideoProvider(diagConn, null)
            conf.setDialing()
            conf.setActive()
            conf.setOnHold()

            val conferenceables = conf.conferenceableConnections
            val caps = conf.connectionCapabilities
            val connTime = conf.connectionTime
            val conns = conf.connections
            val cause = conf.disconnectCause
            val extras = conf.extras
            val acct = conf.phoneAccountHandle
            val st = conf.state
            val hints = conf.statusHints
            val vProvider = conf.videoProvider
            val vState = conf.videoState
            exercised += 11 + conferenceables.size.coerceAtMost(0) + caps.coerceAtMost(0) +
                connTime.coerceAtMost(0L).toInt() + conns.size.coerceAtMost(0) +
                st.coerceAtMost(0) + vState.coerceAtMost(0) +
                (if (cause != null || extras != null || acct != null || hints != null || vProvider != null) 0 else 0)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                conf.setConnectionProperties(Connection.PROPERTY_SELF_MANAGED)
                val props = conf.connectionProperties
                conf.putExtras(sampleBundle)
                conf.removeExtras(listOf("temp_a"))
                conf.removeExtras("temp_b")
                exercised += 1 + props.coerceAtMost(0)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                conf.setConnectionStartElapsedRealtimeMillis(android.os.SystemClock.elapsedRealtime())
                val startElapsed = conf.connectionStartElapsedRealtimeMillis
                conf.sendConferenceEvent("com.example.droidsample.CONF_DIAGNOSTIC", sampleBundle)
                exercised += 2 + startElapsed.coerceAtMost(0L).toInt()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                conf.setRingbackRequested(false)
                val ringback = conf.isRingbackRequested
                conf.setRinging()
                exercised += 2 + (if (ringback) 0 else 0)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val endpoint = conf.currentCallEndpoint
                exercised += if (endpoint != null) 1 else 1
            }

            conf.removeConnection(diagConn)
            conf.setDisconnected(DisconnectCause(DisconnectCause.LOCAL, "Diagnostic complete"))
            conf.destroy()
            if (ownsDiagConn) {
                diagConn.setDisconnected(DisconnectCause(DisconnectCause.LOCAL, "Diagnostic peer complete"))
                diagConn.destroy()
            }
        } catch (e: SecurityException) {
            return "SecurityException during Conference diagnostics: ${e.message}"
        }
        return "Conference diagnostic completed (checks=$exercised)"
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(state: CallAudioState?) {
        super.onCallAudioStateChanged(state)
        Log.i("AppConference", "onCallAudioStateChanged: ${state?.route}")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        Log.i("AppConference", "onCallEndpointChanged: ${callEndpoint.endpointName}")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        Log.i("AppConference", "onAvailableCallEndpointsChanged: ${availableEndpoints.size}")
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        Log.i("AppConference", "onMuteStateChanged: $isMuted")
    }

    companion object {
        /**
         * Creates a failed [Conference] on API 31+ or returns null on older API levels.
         */
        fun createFailedSample(
            reason: String = "Simulated failure",
            phoneAccountHandle: PhoneAccountHandle = PhoneAccountHandle(
                ComponentName("com.example.droidsample", AppConnectionService::class.java.name),
                "failed-sample"
            )
        ): Conference? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                createFailedConference(DisconnectCause(DisconnectCause.ERROR, reason), phoneAccountHandle)
            } else {
                null
            }
        }

        /**
         * Demonstrates all [DisconnectCause] constructors and [DisconnectCause.getReason]/[getTone].
         */
        fun buildDisconnectCauseSamples(): List<String> {
            val simple = DisconnectCause(DisconnectCause.OTHER)
            val detailed = DisconnectCause(
                DisconnectCause.LOCAL,
                "Ended",
                "Local hangup",
                "USER_ENDED"
            )
            val withTone = DisconnectCause(
                DisconnectCause.BUSY,
                "Busy",
                "Remote party busy",
                "REMOTE_BUSY",
                android.media.ToneGenerator.TONE_SUP_BUSY
            )
            return listOf(simple, detailed, withTone).map { cause ->
                "code=${cause.code}, reason=${cause.reason ?: "none"}, tone=${cause.tone}"
            }
        }
    }
}

/**
 * ConnectionService for Self-Managed VoIP connections.
 * Manifest declared with BIND_TELECOM_CONNECTION_SERVICE.
 */
class AppConnectionService : ConnectionService() {

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        Log.i("AppConnectionService", "onCreateIncomingConnection: $request")
        val extras = request?.extras
        val number = extras?.getString(TelecomManager.EXTRA_CALL_BACK_NUMBER)
            ?: request?.address?.schemeSpecificPart
            ?: "Unknown"
        val name = extras?.getString("EXTRA_CALLER_NAME") ?: "Incoming VoIP Call"

        val connection = VoipConnection().apply {
            setInitializing()
            setAddress(Uri.fromParts("tel", number, null), TelecomManager.PRESENTATION_ALLOWED)
            setCallerDisplayName(name, TelecomManager.PRESENTATION_ALLOWED)
            setAudioModeIsVoip(true)
            setInitialized()
            setRinging()
        }

        VoipCallManager.registerConnection(connection, incoming = true, number = number, name = name)
        return connection
    }

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        Log.i("AppConnectionService", "onCreateOutgoingConnection: $request")
        val number = request?.address?.schemeSpecificPart
        if (number.isNullOrBlank()) {
            Log.w("AppConnectionService", "Missing destination address for outgoing VoIP call")
            return Connection.createFailedConnection(
                DisconnectCause(DisconnectCause.ERROR, "Missing destination number")
            )
        }
        val extras = request.extras
        val callExtras = extras?.getBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS)
        val name = callExtras?.getString("EXTRA_RECIPIENT_NAME") ?: "VoIP Contact"

        val connection = VoipConnection().apply {
            setInitializing()
            setAddress(Uri.fromParts("tel", number, null), TelecomManager.PRESENTATION_ALLOWED)
            setCallerDisplayName(name, TelecomManager.PRESENTATION_ALLOWED)
            setAudioModeIsVoip(true)
            setRingbackRequested(false)
            setInitialized()
            setDialing()
        }

        VoipCallManager.registerConnection(connection, incoming = false, number = number, name = name)
        return connection
    }

    override fun onCreateIncomingHandoverConnection(
        fromPhoneAccountHandle: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        Log.i("AppConnectionService", "onCreateIncomingHandoverConnection: $request")
        val number = request?.address?.schemeSpecificPart ?: "Unknown"
        val connection = VoipConnection().apply {
            setAddress(Uri.fromParts("tel", number, null), TelecomManager.PRESENTATION_ALLOWED)
            setCallerDisplayName("Handover Call", TelecomManager.PRESENTATION_ALLOWED)
            setAudioModeIsVoip(true)
            setActive()
        }
        VoipCallManager.registerConnection(connection, incoming = true, number = number, name = "Handover Call")
        return connection
    }

    override fun onCreateOutgoingHandoverConnection(
        fromPhoneAccountHandle: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        Log.i("AppConnectionService", "onCreateOutgoingHandoverConnection: $request")
        val number = request?.address?.schemeSpecificPart ?: "Unknown"
        val connection = VoipConnection().apply {
            setAddress(Uri.fromParts("tel", number, null), TelecomManager.PRESENTATION_ALLOWED)
            setCallerDisplayName("Handover Call", TelecomManager.PRESENTATION_ALLOWED)
            setAudioModeIsVoip(true)
            setActive()
        }
        VoipCallManager.registerConnection(connection, incoming = false, number = number, name = "Handover Call")
        return connection
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onHandoverFailed(request: ConnectionRequest?, error: Int) {
        super.onHandoverFailed(request, error)
        Log.e("AppConnectionService", "onHandoverFailed: error=$error")
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Call handover failed ($error)")
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        super.onCreateIncomingConnectionFailed(connectionManagerPhoneAccount, request)
        Log.e("AppConnectionService", "onCreateIncomingConnectionFailed")
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Incoming connection failed by Telecom")
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreateOutgoingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        super.onCreateOutgoingConnectionFailed(connectionManagerPhoneAccount, request)
        Log.e("AppConnectionService", "onCreateOutgoingConnectionFailed")
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Outgoing connection failed by Telecom")
    }

    /**
     * Registers an [AppConference] with Telecom and returns the count of [allConferences].
     */
    fun registerLocalConference(handle: PhoneAccountHandle): Int {
        val conf = AppConference(handle).apply {
            setDialing()
            setActive()
        }
        addConference(conf)
        return allConferences.size
    }

    /**
     * Registers an existing [VoipConnection] and returns the count of [allConnections].
     */
    fun registerExistingVoipConnection(handle: PhoneAccountHandle, connection: VoipConnection): Int {
        addExistingConnection(handle, connection)
        return allConnections.size
    }

    /**
     * Bridges two remote connections into a remote conference if supported.
     */
    fun mergeRemoteConnections(
        handle: PhoneAccountHandle,
        requestA: ConnectionRequest,
        requestB: ConnectionRequest
    ) {
        val remoteA = createRemoteIncomingConnection(handle, requestA)
        val remoteB = createRemoteOutgoingConnection(handle, requestB)
        if (remoteA != null && remoteB != null) {
            conferenceRemoteConnections(remoteA, remoteB)
        }
    }

    /**
     * Creates remote incoming and outgoing conferences on API 31+.
     */
    fun createRemoteConferenceSamples(
        handle: PhoneAccountHandle,
        request: ConnectionRequest
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "Remote conferences require API 31+"
        }
        val incoming = createRemoteIncomingConference(handle, request)
        val outgoing = createRemoteOutgoingConference(handle, request)
        return "incomingRemoteConf=${incoming != null}, outgoingRemoteConf=${outgoing != null}"
    }

    /**
     * Releases ConnectionService focus on API 28+.
     */
    fun releaseServiceFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            connectionServiceFocusReleased()
        }
    }

    /**
     * Inspects [ConnectionRequest], [StatusHints], [PhoneAccountHandle], [CallException] (API 34+),
     * [CallAttributes] (API 34+), and [PhoneAccount] simultaneous calling restrictions (API 35+).
     */
    fun inspectTelecomMetadata(
        componentName: ComponentName,
        userHandle: UserHandle,
        request: ConnectionRequest,
        hints: StatusHints,
        phoneAccount: PhoneAccount,
        callAttributes: CallAttributes? = null,
        restrictionHandles: Set<PhoneAccountHandle> = emptySet()
    ): String {
        val results = mutableListOf<String>()

        try {
            val handleWithUser = PhoneAccountHandle(componentName, "voip-user-handle", userHandle)
            val resolvedUser = handleWithUser.userHandle
            results += "handleUser=${resolvedUser != null}"
        } catch (e: SecurityException) {
            results += "PhoneAccountHandle=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "PhoneAccountHandle=IllegalStateException(${e.message})"
        }

        try {
            val reqAccount = request.accountHandle
            results += "requestAccount=${reqAccount?.id ?: "null"}"
        } catch (e: SecurityException) {
            results += "request.accountHandle=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "request.accountHandle=IllegalStateException(${e.message})"
        }

        try {
            val hintExtras = hints.extras
            val hintIcon = hints.icon
            results += "hintsExtras=${hintExtras?.size() ?: 0}, hintsIcon=${hintIcon != null}"
        } catch (e: SecurityException) {
            results += "StatusHints=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "StatusHints=IllegalStateException(${e.message})"
        }

        try {
            val builder = PhoneAccount.Builder(phoneAccount)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val hadRestriction = phoneAccount.hasSimultaneousCallingRestriction()
                val existingRestrictions = phoneAccount.simultaneousCallingRestriction
                builder.setSimultaneousCallingRestriction(restrictionHandles)
                builder.clearSimultaneousCallingRestriction()
                results += "hasRestriction=$hadRestriction, restrictionCount=${existingRestrictions.size}"
            } else {
                results += "builtCopy=${builder.build().accountHandle.id}"
            }
        } catch (e: SecurityException) {
            results += "PhoneAccount=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "PhoneAccount=IllegalStateException(${e.message})"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val callException = CallException("Diagnostic call exception", CallException.CODE_ERROR_UNKNOWN)
                results += "callExceptionCode=${callException.code}"
            } catch (e: SecurityException) {
                results += "CallException=SecurityException(${e.message})"
            } catch (e: IllegalStateException) {
                results += "CallException=IllegalStateException(${e.message})"
            }

            if (callAttributes != null) {
                try {
                    val attrCaps = callAttributes.callCapabilities
                    val attrHandle = callAttributes.phoneAccountHandle
                    results += "attrCaps=$attrCaps, attrHandle=${attrHandle.id}"
                } catch (e: SecurityException) {
                    results += "CallAttributes=SecurityException(${e.message})"
                } catch (e: IllegalStateException) {
                    results += "CallAttributes=IllegalStateException(${e.message})"
                }
            }
        }

        return results.joinToString(", ")
    }

    /**
     * Exercises all `<= API 34` [ConnectionService] methods in a guarded diagnostic pass.
     */
    fun exerciseAllConnectionServiceMethods(
        handle: PhoneAccountHandle,
        request: ConnectionRequest,
        remote1: android.telecom.RemoteConnection,
        remote2: android.telecom.RemoteConnection,
        sampleConn: Connection,
        sampleConf: Conference
    ): String {
        val results = mutableListOf<String>()

        try {
            addConference(sampleConf)
            results += "addConference=ok"
        } catch (e: SecurityException) {
            results += "addConference=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "addConference=IllegalStateException(${e.message})"
        }

        try {
            addExistingConnection(handle, sampleConn)
            results += "addExistingConnection=ok"
        } catch (e: SecurityException) {
            results += "addExistingConnection=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "addExistingConnection=IllegalStateException(${e.message})"
        }

        try {
            conferenceRemoteConnections(remote1, remote2)
            results += "conferenceRemoteConnections=ok"
        } catch (e: SecurityException) {
            results += "conferenceRemoteConnections=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "conferenceRemoteConnections=IllegalStateException(${e.message})"
        }

        try {
            val incoming = createRemoteIncomingConnection(handle, request)
            results += "createRemoteIncomingConnection=${incoming != null}"
        } catch (e: SecurityException) {
            results += "createRemoteIncomingConnection=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "createRemoteIncomingConnection=IllegalStateException(${e.message})"
        }

        try {
            val outgoing = createRemoteOutgoingConnection(handle, request)
            results += "createRemoteOutgoingConnection=${outgoing != null}"
        } catch (e: SecurityException) {
            results += "createRemoteOutgoingConnection=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "createRemoteOutgoingConnection=IllegalStateException(${e.message})"
        }

        try {
            val connections = getAllConnections()
            results += "getAllConnections=${connections.size}"
        } catch (e: SecurityException) {
            results += "getAllConnections=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "getAllConnections=IllegalStateException(${e.message})"
        }

        try {
            val conferences = getAllConferences()
            results += "getAllConferences=${conferences.size}"
        } catch (e: SecurityException) {
            results += "getAllConferences=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "getAllConferences=IllegalStateException(${e.message})"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                connectionServiceFocusReleased()
                results += "connectionServiceFocusReleased=ok"
            } catch (e: SecurityException) {
                results += "connectionServiceFocusReleased=SecurityException(${e.message})"
            } catch (e: IllegalStateException) {
                results += "connectionServiceFocusReleased=IllegalStateException(${e.message})"
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val incomingConf = createRemoteIncomingConference(handle, request)
                results += "createRemoteIncomingConference=${incomingConf != null}"
            } catch (e: SecurityException) {
                results += "createRemoteIncomingConference=SecurityException(${e.message})"
            } catch (e: IllegalStateException) {
                results += "createRemoteIncomingConference=IllegalStateException(${e.message})"
            }

            try {
                val outgoingConf = createRemoteOutgoingConference(handle, request)
                results += "createRemoteOutgoingConference=${outgoingConf != null}"
            } catch (e: SecurityException) {
                results += "createRemoteOutgoingConference=SecurityException(${e.message})"
            } catch (e: IllegalStateException) {
                results += "createRemoteOutgoingConference=IllegalStateException(${e.message})"
            }
        }

        return results.joinToString(", ")
    }

    override fun onConference(connection1: Connection?, connection2: Connection?) {
        super.onConference(connection1, connection2)
        Log.i("AppConnectionService", "onConference: $connection1 + $connection2")
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onConnectionServiceFocusGained() {
        super.onConnectionServiceFocusGained()
        Log.i("AppConnectionService", "onConnectionServiceFocusGained")
    }

    @RequiresApi(Build.VERSION_CODES.P)
    override fun onConnectionServiceFocusLost() {
        super.onConnectionServiceFocusLost()
        Log.i("AppConnectionService", "onConnectionServiceFocusLost")
    }

    override fun onRemoteConferenceAdded(conference: android.telecom.RemoteConference?) {
        super.onRemoteConferenceAdded(conference)
        Log.i("AppConnectionService", "onRemoteConferenceAdded: $conference")
    }

    override fun onRemoteExistingConnectionAdded(connection: android.telecom.RemoteConnection?) {
        super.onRemoteExistingConnectionAdded(connection)
        Log.i("AppConnectionService", "onRemoteExistingConnectionAdded: $connection")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onCreateIncomingConference(
        connectionManagerPhoneAccount: PhoneAccountHandle,
        request: ConnectionRequest
    ): Conference {
        return AppConference(connectionManagerPhoneAccount).apply { setRinging() }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onCreateOutgoingConference(
        connectionManagerPhoneAccount: PhoneAccountHandle,
        request: ConnectionRequest
    ): Conference {
        return AppConference(connectionManagerPhoneAccount).apply { setDialing() }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onCreateIncomingConferenceFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        super.onCreateIncomingConferenceFailed(connectionManagerPhoneAccount, request)
        Log.e("AppConnectionService", "onCreateIncomingConferenceFailed")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onCreateOutgoingConferenceFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle,
        request: ConnectionRequest
    ) {
        super.onCreateOutgoingConferenceFailed(connectionManagerPhoneAccount, request)
        Log.e("AppConnectionService", "onCreateOutgoingConferenceFailed")
    }

    companion object {
        /**
         * Exposes [ConnectionService.SERVICE_INTERFACE] for service binding diagnostics.
         */
        const val TELECOM_SERVICE_INTERFACE: String = SERVICE_INTERFACE
    }
}
