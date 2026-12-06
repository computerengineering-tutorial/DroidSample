package com.example.droidsample.calling

import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.Conference
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.StatusHints
import android.telecom.TelecomManager
import android.util.Log
import androidx.annotation.RequiresApi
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
    fun describeProperties(): String = propertiesToString(connectionProperties)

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

    override fun onExtrasChanged(extras: Bundle?) {
        super.onExtrasChanged(extras)
        Log.d("VoipConnection", "onExtrasChanged: keys=${extras?.keySet()}")
    }

    override fun onDeflect(address: Uri?) {
        super.onDeflect(address)
        Log.i("VoipConnection", "onDeflect -> $address")
    }

    override fun onAddConferenceParticipants(participants: MutableList<Uri>) {
        super.onAddConferenceParticipants(participants)
        Log.i("VoipConnection", "onAddConferenceParticipants: count=${participants.size}")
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
    }

    override fun onStateChanged(state: Int) {
        super.onStateChanged(state)
        Log.d("VoipConnection", "State changed -> ${stateToString(state)}")
    }

    override fun onShowIncomingCallUi() {
        super.onShowIncomingCallUi()
        Log.i("VoipConnection", "onShowIncomingCallUi requested for ${callerDisplayName ?: address}")
    }

    override fun onSilence() {
        super.onSilence()
        Log.i("VoipConnection", "Call ringer silenced by system")
    }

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
            currentCallEndpoint?.endpointName?.toString()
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

    override fun onAddConferenceParticipants(participants: MutableList<Uri>) {
        super.onAddConferenceParticipants(participants)
        Log.i("AppConference", "onAddConferenceParticipants: ${participants.size}")
    }

    override fun onAnswer(videoState: Int) {
        super.onAnswer(videoState)
        setActive()
    }

    override fun onReject() {
        super.onReject()
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED, "Conference rejected"))
        destroy()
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

    override fun onHandoverFailed(request: ConnectionRequest?, error: Int) {
        super.onHandoverFailed(request, error)
        Log.e("AppConnectionService", "onHandoverFailed: error=$error")
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Call handover failed ($error)")
    }

    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        super.onCreateIncomingConnectionFailed(connectionManagerPhoneAccount, request)
        Log.e("AppConnectionService", "onCreateIncomingConnectionFailed")
        VoipCallManager.updateCallState(VoipState.DISCONNECTED, "Incoming connection failed by Telecom")
    }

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
     * Releases ConnectionService focus on API 28+.
     */
    fun releaseServiceFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            connectionServiceFocusReleased()
        }
    }

    override fun onConference(connection1: Connection?, connection2: Connection?) {
        super.onConference(connection1, connection2)
        Log.i("AppConnectionService", "onConference: $connection1 + $connection2")
    }

    override fun onConnectionServiceFocusGained() {
        super.onConnectionServiceFocusGained()
        Log.i("AppConnectionService", "onConnectionServiceFocusGained")
    }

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
