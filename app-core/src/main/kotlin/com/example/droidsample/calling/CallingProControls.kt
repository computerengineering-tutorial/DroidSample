package com.example.droidsample.calling

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.Conference
import android.telecom.Conferenceable
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.DisconnectCause
import android.telecom.GatewayInfo
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.PhoneAccountSuggestion
import android.telecom.RemoteConference
import android.telecom.RemoteConnection
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.annotation.RequiresApi

/**
 * Snapshot of TelecomManager state, TTY configuration, and dialer packages.
 */
data class TelecomStateSnapshot(
    val isInCall: Boolean = false,
    val isInManagedCall: Boolean? = null,
    val isTtySupported: Boolean = false,
    val currentTtyMode: Int? = null,
    val currentTtyModeLabel: String = "Unknown",
    val defaultDialerPackage: String? = null,
    val systemDialerPackage: String? = null,
    val userSelectedOutgoingAccountId: String? = null,
    val callCapableAccountCount: Int = 0,
    val selfManagedAccountCount: Int = 0,
    val permissionError: String? = null
)

/**
 * Inspected summary of a [PhoneAccount] and its decoded capability flags.
 */
data class PhoneAccountInfo(
    val id: String,
    val label: String,
    val shortDescription: String,
    val address: String,
    val subscriptionAddress: String = "N/A",
    val isEnabled: Boolean,
    val isSelfManaged: Boolean = false,
    val highlightColor: Int = 0,
    val hasVideoCalling: Boolean = false,
    val extrasCount: Int = 0,
    val supportsTelScheme: Boolean = false,
    val supportsSipScheme: Boolean = false,
    val capabilitiesBitmask: Int,
    val capabilityLabels: List<String>,
    val supportedUriSchemes: List<String>
)

/**
 * Inspected output of building a [PhoneAccount] via [PhoneAccount.Builder] and reading back
 * address, subscription address, short description, icon, highlight color, extras, schemes, and capabilities.
 */
data class PhoneAccountBuilderSummary(
    val accountId: String,
    val label: String,
    val address: String,
    val subscriptionAddress: String,
    val shortDescription: String,
    val hasIcon: Boolean,
    val highlightColorHex: String,
    val extrasSummary: String,
    val supportedUriSchemes: List<String>,
    val supportsTelAndSip: String,
    val hasCallProviderCap: Boolean,
    val isSelfManaged: Boolean,
    val isEnabled: Boolean
)

/**
 * Decoded [PhoneAccountSuggestion] metadata for API 29+ outgoing account selection.
 */
data class PhoneAccountSuggestionInfo(
    val accountId: String,
    val reasonCode: Int,
    val reasonLabel: String,
    val shouldAutoSelect: Boolean
)

/**
 * Summary of [GatewayInfo], [ConnectionRequest], [Conference], [RemoteConference], and
 * [Conferenceable] inspection metadata.
 */
data class GatewayAndConferenceSummary(
    val gatewayPackageName: String,
    val gatewayAddress: String,
    val originalAddress: String,
    val isGatewayEmpty: Boolean,
    val connectionRequestAddress: String,
    val connectionRequestVideoState: String,
    val connectionRequestExtrasCount: Int = 0,
    val connectionRequestRttSummary: String = "N/A",
    val connectionRequestParticipantsSummary: String = "N/A",
    val conferenceStateLabel: String,
    val conferenceCapabilitiesSummary: String,
    val conferenceableTypeSummary: String,
    val remoteConferenceContract: String
)

/**
 * Decoded [CallAudioState] route information.
 */
data class AudioRouteOption(
    val routeMask: Int,
    val routeName: String,
    val systemLabel: String
)

/**
 * Reference entry for [DisconnectCause] codes.
 */
data class DisconnectCauseReference(
    val code: Int,
    val name: String,
    val description: String
)

/**
 * Reference entry for [TelecomManager] presentation constants.
 */
data class PresentationReference(
    val code: Int,
    val name: String,
    val description: String
)

/**
 * Provides extended [TelecomManager], [CallAudioState], [PhoneAccount], and [DisconnectCause]
 * inspection and control utilities.
 */
class CallingProControls(private val context: Context) {

    private val telecomManager: TelecomManager?
        get() = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager

    /**
     * Reads current [TelecomManager] call, TTY, dialer, and account counts.
     */
    fun getTelecomStateSnapshot(): TelecomStateSnapshot {
        val tm = telecomManager ?: return TelecomStateSnapshot(
            permissionError = "TelecomManager unavailable on this device"
        )

        var errorMsg: String? = null

        val inCall = try {
            tm.isInCall
        } catch (se: SecurityException) {
            errorMsg = se.message ?: "Missing READ_PHONE_STATE permission"
            false
        }

        val inManagedCall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                tm.isInManagedCall
            } catch (se: SecurityException) {
                errorMsg = errorMsg ?: se.message
                null
            }
        } else {
            null
        }

        val ttySupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                tm.isTtySupported
            } catch (se: SecurityException) {
                errorMsg = errorMsg ?: se.message
                false
            }
        } else {
            false
        }

        val ttyMode = readCurrentTtyMode(tm)
        val defaultDialer = try {
            tm.defaultDialerPackage
        } catch (_: SecurityException) {
            null
        }

        val systemDialer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                tm.systemDialerPackage
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }

        val outgoingHandle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                tm.userSelectedOutgoingPhoneAccount
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }

        val callCapableCount = try {
            tm.callCapablePhoneAccounts.size
        } catch (se: SecurityException) {
            errorMsg = errorMsg ?: se.message
            0
        }

        val selfManagedCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                tm.selfManagedPhoneAccounts.size
            } catch (_: SecurityException) {
                0
            }
        } else {
            0
        }

        return TelecomStateSnapshot(
            isInCall = inCall,
            isInManagedCall = inManagedCall,
            isTtySupported = ttySupported,
            currentTtyMode = ttyMode,
            currentTtyModeLabel = formatTtyMode(ttyMode),
            defaultDialerPackage = defaultDialer,
            systemDialerPackage = systemDialer,
            userSelectedOutgoingAccountId = outgoingHandle?.id,
            callCapableAccountCount = callCapableCount,
            selfManagedAccountCount = selfManagedCount,
            permissionError = errorMsg
        )
    }

    /**
     * Inspects all call-capable and self-managed [PhoneAccount] entries available via [TelecomManager].
     */
    fun getPhoneAccountsInfo(): Result<List<PhoneAccountInfo>> {
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return try {
            val handles = linkedSetOf<PhoneAccountHandle>()
            handles.addAll(tm.callCapablePhoneAccounts)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    handles.addAll(tm.selfManagedPhoneAccounts)
                } catch (_: SecurityException) {
                    // Self-managed query may be restricted without MANAGE_OWN_CALLS
                }
            }

            val accounts = handles.mapNotNull { handle ->
                val account = try {
                    tm.getPhoneAccount(handle)
                } catch (_: SecurityException) {
                    null
                }
                if (account != null) {
                    val isSelfManaged = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        account.hasCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                    } else {
                        false
                    }
                    PhoneAccountInfo(
                        id = handle.id,
                        label = account.label?.toString()?.ifBlank { "Unnamed Account" } ?: "Unnamed Account",
                        shortDescription = account.shortDescription?.toString().orEmpty(),
                        address = account.address?.toString() ?: "N/A",
                        subscriptionAddress = account.subscriptionAddress?.toString() ?: "N/A",
                        isEnabled = account.isEnabled,
                        isSelfManaged = isSelfManaged,
                        highlightColor = account.highlightColor,
                        hasVideoCalling = account.hasCapabilities(PhoneAccount.CAPABILITY_VIDEO_CALLING),
                        extrasCount = account.extras?.size() ?: 0,
                        supportsTelScheme = account.supportsUriScheme(PhoneAccount.SCHEME_TEL),
                        supportsSipScheme = account.supportsUriScheme(PhoneAccount.SCHEME_SIP),
                        capabilitiesBitmask = account.capabilities,
                        capabilityLabels = decodePhoneAccountCapabilities(account.capabilities),
                        supportedUriSchemes = account.supportedUriSchemes ?: emptyList()
                    )
                } else {
                    PhoneAccountInfo(
                        id = handle.id,
                        label = handle.componentName.shortClassName,
                        shortDescription = handle.componentName.packageName,
                        address = "N/A",
                        isEnabled = true,
                        capabilitiesBitmask = 0,
                        capabilityLabels = listOf("Metadata restricted"),
                        supportedUriSchemes = emptyList()
                    )
                }
            }
            Result.success(accounts)
        } catch (se: SecurityException) {
            Result.failure(se)
        }
    }

    /**
     * Builds a sample [PhoneAccount] using [PhoneAccount.Builder] and inspects all address,
     * subscription address, short description, icon, highlight color, extras, URI schemes, and capability APIs.
     */
    fun inspectPhoneAccountBuilderMetadata(): PhoneAccountBuilderSummary {
        val handle = PhoneAccountHandle(
            ComponentName(context, AppConnectionService::class.java),
            "droidsample_builder_probe"
        )
        val extras = Bundle().apply {
            putString("carrier_tag", "droidsample")
            putBoolean("hd_voice", true)
        }
        val capabilities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PhoneAccount.CAPABILITY_SELF_MANAGED or PhoneAccount.CAPABILITY_VIDEO_CALLING
        } else {
            PhoneAccount.CAPABILITY_CALL_PROVIDER or PhoneAccount.CAPABILITY_VIDEO_CALLING
        }
        val built = PhoneAccount.Builder(handle, "DroidSample VoIP")
            .setAddress(Uri.parse("tel:+18005550155"))
            .setSubscriptionAddress(Uri.parse("tel:+18005550100"))
            .setShortDescription("DroidSample VoIP & SIP Account")
            .setIcon(Icon.createWithResource(context, android.R.drawable.sym_call_outgoing))
            .setHighlightColor(0xFF1565C0.toInt())
            .setExtras(extras)
            .setSupportedUriSchemes(listOf(PhoneAccount.SCHEME_TEL))
            .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
            .setCapabilities(capabilities)
            .build()
        val roundTrip = built.toBuilder().build()
        val selfManaged = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            roundTrip.hasCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
        } else {
            false
        }
        val readExtras = roundTrip.extras
        val extrasSummary = if (readExtras != null) {
            "keys=${readExtras.size()} (carrier=${readExtras.getString("carrier_tag")})"
        } else {
            "none"
        }
        return PhoneAccountBuilderSummary(
            accountId = roundTrip.accountHandle.id,
            label = roundTrip.label?.toString().orEmpty(),
            address = roundTrip.address?.toString() ?: "N/A",
            subscriptionAddress = roundTrip.subscriptionAddress?.toString() ?: "N/A",
            shortDescription = roundTrip.shortDescription?.toString().orEmpty(),
            hasIcon = roundTrip.icon != null,
            highlightColorHex = "0x${Integer.toHexString(roundTrip.highlightColor)}",
            extrasSummary = extrasSummary,
            supportedUriSchemes = roundTrip.supportedUriSchemes ?: emptyList(),
            supportsTelAndSip = "tel=${roundTrip.supportsUriScheme(PhoneAccount.SCHEME_TEL)}, " +
                "sip=${roundTrip.supportsUriScheme(PhoneAccount.SCHEME_SIP)}",
            hasCallProviderCap = roundTrip.hasCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER),
            isSelfManaged = selfManaged,
            isEnabled = roundTrip.isEnabled
        )
    }

    /**
     * Checks whether [number] is a voicemail number on the user-selected outgoing account (or default).
     */
    fun checkIsVoiceMailNumber(number: String): Result<Boolean> {
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return try {
            val accountHandle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    tm.userSelectedOutgoingPhoneAccount
                } catch (_: SecurityException) {
                    null
                }
            } else {
                null
            }
            Result.success(tm.isVoiceMailNumber(accountHandle, number))
        } catch (se: SecurityException) {
            Result.failure(se)
        }
    }

    /**
     * Silences the ringer if permitted (requires default dialer or system privilege).
     */
    fun silenceRinger(): Result<Unit> {
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return try {
            @Suppress("DEPRECATION")
            tm.silenceRinger()
            Result.success(Unit)
        } catch (se: SecurityException) {
            Result.failure(se)
        }
    }

    /**
     * Decodes a [PhoneAccount] capability bitmask into human-readable capability names.
     */
    fun decodePhoneAccountCapabilities(capabilities: Int): List<String> {
        val labels = mutableListOf<String>()
        if (capabilities and PhoneAccount.CAPABILITY_CALL_PROVIDER != 0) {
            labels.add("CALL_PROVIDER")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            capabilities and PhoneAccount.CAPABILITY_SELF_MANAGED != 0
        ) {
            labels.add("SELF_MANAGED")
        }
        if (capabilities and PhoneAccount.CAPABILITY_VIDEO_CALLING != 0) {
            labels.add("VIDEO_CALLING")
        }
        if (capabilities and PhoneAccount.CAPABILITY_SUPPORTS_VIDEO_CALLING != 0) {
            labels.add("SUPPORTS_VIDEO_CALLING")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            capabilities and PhoneAccount.CAPABILITY_ADHOC_CONFERENCE_CALLING != 0
        ) {
            labels.add("ADHOC_CONFERENCE_CALLING")
        }
        if (capabilities and PhoneAccount.CAPABILITY_CONNECTION_MANAGER != 0) {
            labels.add("CONNECTION_MANAGER")
        }
        if (capabilities and PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION != 0) {
            labels.add("SIM_SUBSCRIPTION")
        }
        if (labels.isEmpty()) {
            labels.add("NONE (0x${capabilities.toString(16)})")
        }
        return labels
    }

    /**
     * Returns all [CallAudioState] audio route constants decoded via [CallAudioState.audioRouteToString].
     */
    fun getCallAudioRouteOptions(): List<AudioRouteOption> {
        val routes = mutableListOf(
            CallAudioState.ROUTE_EARPIECE to "ROUTE_EARPIECE",
            CallAudioState.ROUTE_BLUETOOTH to "ROUTE_BLUETOOTH",
            CallAudioState.ROUTE_WIRED_HEADSET to "ROUTE_WIRED_HEADSET",
            CallAudioState.ROUTE_SPEAKER to "ROUTE_SPEAKER",
            CallAudioState.ROUTE_WIRED_OR_EARPIECE to "ROUTE_WIRED_OR_EARPIECE"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            routes.add(getStreamingRouteConstant() to "ROUTE_STREAMING")
        } else {
            routes.add(16 to "ROUTE_STREAMING (API 34+)")
        }

        return routes.map { (mask, name) ->
            AudioRouteOption(
                routeMask = mask,
                routeName = name,
                systemLabel = CallAudioState.audioRouteToString(mask)
            )
        }
    }

    /**
     * Decodes a combined [CallAudioState] route bitmask using [CallAudioState.audioRouteToString].
     */
    fun decodeAudioRouteMask(routeMask: Int): String = CallAudioState.audioRouteToString(routeMask)

    /**
     * Returns reference entries for standard [DisconnectCause] codes.
     */
    fun getDisconnectCauseReferences(): List<DisconnectCauseReference> = listOf(
        DisconnectCauseReference(DisconnectCause.LOCAL, "LOCAL", "Disconnected by the local user."),
        DisconnectCauseReference(DisconnectCause.REMOTE, "REMOTE", "Disconnected by the remote party."),
        DisconnectCauseReference(DisconnectCause.MISSED, "MISSED", "Incoming call was not answered."),
        DisconnectCauseReference(DisconnectCause.REJECTED, "REJECTED", "Incoming call was explicitly rejected."),
        DisconnectCauseReference(DisconnectCause.BUSY, "BUSY", "Remote party was busy on another call."),
        DisconnectCauseReference(DisconnectCause.ERROR, "ERROR", "Call ended due to an unexpected error."),
        DisconnectCauseReference(DisconnectCause.CANCELED, "CANCELED", "Outgoing call canceled before connecting.")
    )

    /**
     * Formats a [DisconnectCause] instance into a concise summary string.
     */
    fun formatDisconnectCause(cause: DisconnectCause): String {
        val name = getDisconnectCauseReferences().firstOrNull { it.code == cause.code }?.name
            ?: "CODE_${cause.code}"
        val label = cause.label?.toString()?.takeIf { it.isNotBlank() }
        return if (label != null) "$name ($label)" else name
    }

    /**
     * Returns reference entries for [TelecomManager] caller presentation constants.
     */
    fun getPresentationReferences(): List<PresentationReference> = listOf(
        PresentationReference(TelecomManager.PRESENTATION_ALLOWED, "PRESENTATION_ALLOWED", "Caller number is shown normally."),
        PresentationReference(TelecomManager.PRESENTATION_RESTRICTED, "PRESENTATION_RESTRICTED", "Caller withheld / private number."),
        PresentationReference(TelecomManager.PRESENTATION_UNKNOWN, "PRESENTATION_UNKNOWN", "Caller number unavailable from network."),
        PresentationReference(TelecomManager.PRESENTATION_PAYPHONE, "PRESENTATION_PAYPHONE", "Call originated from a payphone.")
    )

    /**
     * Builds and inspects [PhoneAccountSuggestion] entries (API 29+) for registered or fallback
     * [PhoneAccountHandle]s.
     */
    fun inspectPhoneAccountSuggestions(): Result<List<PhoneAccountSuggestionInfo>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("PhoneAccountSuggestion requires API 29+"))
        }
        return Result.success(inspectPhoneAccountSuggestionsApi29())
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun inspectPhoneAccountSuggestionsApi29(): List<PhoneAccountSuggestionInfo> {
        val tm = telecomManager
        val handles = try {
            tm?.callCapablePhoneAccounts.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }.ifEmpty {
            listOf(
                PhoneAccountHandle(
                    ComponentName(context, AppConnectionService::class.java),
                    "droidsample_voip_default"
                )
            )
        }
        val reasons = listOf(
            PhoneAccountSuggestion.REASON_INTRA_CARRIER,
            PhoneAccountSuggestion.REASON_FREQUENT,
            PhoneAccountSuggestion.REASON_USER_SET,
            PhoneAccountSuggestion.REASON_OTHER,
            PhoneAccountSuggestion.REASON_NONE
        )
        return handles.mapIndexed { index, handle ->
            val reason = reasons[index % reasons.size]
            val suggestion = PhoneAccountSuggestion(
                handle,
                reason,
                reason == PhoneAccountSuggestion.REASON_USER_SET || reason == PhoneAccountSuggestion.REASON_INTRA_CARRIER
            )
            PhoneAccountSuggestionInfo(
                accountId = suggestion.phoneAccountHandle.id,
                reasonCode = suggestion.reason,
                reasonLabel = decodeSuggestionReason(suggestion.reason),
                shouldAutoSelect = suggestion.shouldAutoSelect()
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun decodeSuggestionReason(reason: Int): String = when (reason) {
        PhoneAccountSuggestion.REASON_NONE -> "REASON_NONE"
        PhoneAccountSuggestion.REASON_INTRA_CARRIER -> "REASON_INTRA_CARRIER"
        PhoneAccountSuggestion.REASON_FREQUENT -> "REASON_FREQUENT"
        PhoneAccountSuggestion.REASON_USER_SET -> "REASON_USER_SET"
        PhoneAccountSuggestion.REASON_OTHER -> "REASON_OTHER"
        else -> "REASON_$reason"
    }

    /**
     * Inspects [GatewayInfo], [ConnectionRequest], [Conference], [Conferenceable], and
     * [RemoteConference] metadata and capability/state decoders.
     */
    fun inspectGatewayAndConferenceMetadata(
        gatewayPackage: String = context.packageName,
        gatewayAddress: String = "tel:+18005550199",
        originalAddress: String = "tel:+18005550100"
    ): GatewayAndConferenceSummary {
        val gwUri = Uri.parse(gatewayAddress)
        val origUri = Uri.parse(originalAddress)
        val gatewayInfo = GatewayInfo(gatewayPackage, gwUri, origUri)

        val handle = PhoneAccountHandle(
            ComponentName(context, AppConnectionService::class.java),
            "droidsample_conf_account"
        )
        val extras = Bundle().apply { putBoolean("droidsample_conference_probe", true) }
        val request = ConnectionRequest(handle, origUri, extras, VideoProfile.STATE_AUDIO_ONLY)
        val reqExtrasCount = request.extras?.size() ?: 0
        val reqRttSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            "isRequestingRtt=${request.isRequestingRtt}, rttStream=${request.rttTextStream != null}"
        } else {
            "Requires API 28+"
        }
        val reqParticipantsSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val count = request.participants?.size ?: 0
            "participants=$count, adhoc=${request.isAdhocConferenceCall}"
        } else {
            "Requires API 30+"
        }

        val conference = AppConference(handle).apply {
            setActive()
            configureMetadata("Active VoIP Conference", extras, ringback = false)
        }
        val confDiag = conference.toDiagnostics()
        val failedSample = AppConference.createFailedSample("Probe failed conference")
        val asConferenceable: Conferenceable = conference
        val confStateLabel = Connection.stateToString(conference.state)
        val confCaps = Connection.capabilitiesToString(conference.connectionCapabilities)
        val callStateSample = "Call.STATE_ACTIVE=${Call.STATE_ACTIVE}"
        val remoteContract = describeRemoteConferenceContract(null)

        return GatewayAndConferenceSummary(
            gatewayPackageName = gatewayInfo.gatewayProviderPackageName ?: "N/A",
            gatewayAddress = gatewayInfo.gatewayAddress?.toString() ?: "N/A",
            originalAddress = gatewayInfo.originalAddress?.toString() ?: "N/A",
            isGatewayEmpty = gatewayInfo.isEmpty,
            connectionRequestAddress = request.address?.toString() ?: "N/A",
            connectionRequestVideoState = VideoProfile.videoStateToString(request.videoState),
            connectionRequestExtrasCount = reqExtrasCount,
            connectionRequestRttSummary = reqRttSummary,
            connectionRequestParticipantsSummary = reqParticipantsSummary,
            conferenceStateLabel = "$confStateLabel ($callStateSample, elapsed=${confDiag.startElapsedRealtimeMillis}, failedSample=${failedSample != null})",
            conferenceCapabilitiesSummary = confCaps,
            conferenceableTypeSummary = "${asConferenceable::class.java.superclass?.simpleName ?: "Conference"} : Conferenceable (props=${confDiag.connectionProperties})",
            remoteConferenceContract = remoteContract
        )
    }

    /**
     * Executes a control action or callback probe on a [RemoteConference] if active, or returns
     * a contract summary of available [RemoteConference] operations.
     */
    fun controlRemoteConference(
        remoteConference: RemoteConference?,
        action: String,
        dtmfDigit: Char = '1'
    ): String {
        if (remoteConference == null) {
            return describeRemoteConferenceContract(null)
        }
        val callback = object : RemoteConference.Callback() {
            override fun onStateChanged(conference: RemoteConference, oldState: Int, newState: Int) {}
        }
        remoteConference.registerCallback(callback)
        when (action.uppercase()) {
            "HOLD" -> remoteConference.hold()
            "UNHOLD" -> remoteConference.unhold()
            "MERGE" -> remoteConference.merge()
            "SWAP" -> remoteConference.swap()
            "DISCONNECT" -> remoteConference.disconnect()
            "DTMF" -> {
                remoteConference.playDtmfTone(dtmfDigit)
                remoteConference.stopDtmfTone()
            }
            "SEPARATE" -> remoteConference.conferenceableConnections.firstOrNull()?.let {
                remoteConference.separate(it)
            }
        }
        val summary = describeRemoteConferenceContract(remoteConference)
        remoteConference.unregisterCallback(callback)
        return summary
    }

    /**
     * Describes the live state or API contract of a [RemoteConference].
     */
    fun describeRemoteConferenceContract(remoteConference: RemoteConference?): String {
        if (remoteConference == null) {
            return "${RemoteConference::class.java.simpleName} (disconnect/hold/unhold/merge/swap/separate/playDtmfTone/registerCallback)"
        }
        val props = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            remoteConference.connectionProperties
        } else {
            0
        }
        val count = remoteConference.connections.size
        val confCount = remoteConference.conferenceableConnections.size
        val cause = remoteConference.disconnectCause?.description?.toString() ?: "none"
        val extrasCount = remoteConference.extras?.size() ?: 0
        return "RemoteConference(conns=$count, confable=$confCount, props=$props, cause=$cause, extras=$extrasCount)"
    }

    /**
     * Executes a control action on a [RemoteConnection] if active, or returns a contract summary
     * covering answer, hold, unhold, disconnect, reject, DTMF, pullExternalCall, and addConferenceParticipants.
     */
    fun controlRemoteConnection(
        remoteConnection: RemoteConnection?,
        action: String,
        participantUris: List<Uri> = emptyList()
    ): String {
        if (remoteConnection == null) {
            return "RemoteConnection (answer/hold/unhold/disconnect/reject/playDtmfTone/stopDtmfTone/pullExternalCall/addConferenceParticipants)"
        }
        val callback = object : RemoteConnection.Callback() {
            override fun onStateChanged(connection: RemoteConnection, state: Int) {}
        }
        remoteConnection.registerCallback(callback)
        when (action) {
            "ANSWER" -> remoteConnection.answer()
            "HOLD" -> remoteConnection.hold()
            "UNHOLD" -> remoteConnection.unhold()
            "DISCONNECT" -> remoteConnection.disconnect()
            "REJECT" -> remoteConnection.reject()
            "DTMF" -> {
                remoteConnection.playDtmfTone('1')
                remoteConnection.stopDtmfTone()
            }
            "PULL" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                remoteConnection.pullExternalCall()
            }
            "ADD_PARTICIPANTS" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && participantUris.isNotEmpty()) {
                remoteConnection.addConferenceParticipants(participantUris)
            }
        }
        remoteConnection.unregisterCallback(callback)
        return "RemoteConnection(state=${remoteConnection.state}, action=$action)"
    }

    /**
     * Accepts a ringing call via [TelecomManager.acceptRingingCall] (API 26+).
     */
    @Suppress("DEPRECATION", "MissingPermission")
    fun acceptRingingCallCompat(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("acceptRingingCall requires API 26+"))
        }
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return runCatching {
            tm.acceptRingingCall()
            "TelecomManager.acceptRingingCall() dispatched"
        }
    }

    /**
     * Ends the foreground call via [TelecomManager.endCall] (API 28+).
     */
    @Suppress("DEPRECATION", "MissingPermission")
    fun endCallCompat(): Result<Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(UnsupportedOperationException("endCall requires API 28+"))
        }
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return runCatching { tm.endCall() }
    }

    /**
     * Starts an outgoing conference call via [TelecomManager.startConference] (API 31+).
     */
    @Suppress("MissingPermission")
    fun startConferenceCompat(participants: List<Uri>, extras: Bundle = Bundle.EMPTY): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("startConference requires API 31+"))
        }
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return runCatching {
            tm.startConference(participants, extras)
            "TelecomManager.startConference(${participants.size} participants) dispatched"
        }
    }

    /**
     * Registers a new incoming conference via [TelecomManager.addNewIncomingConference] (API 31+).
     */
    fun addNewIncomingConferenceCompat(handle: PhoneAccountHandle, extras: Bundle = Bundle.EMPTY): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("addNewIncomingConference requires API 31+"))
        }
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return runCatching {
            tm.addNewIncomingConference(handle, extras)
            "TelecomManager.addNewIncomingConference(${handle.id}) dispatched"
        }
    }

    /**
     * Handles an MMI dial string via [TelecomManager.handleMmi].
     */
    @Suppress("MissingPermission")
    fun handleMmiCode(dialString: String, handle: PhoneAccountHandle? = null): Result<Boolean> {
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return runCatching {
            if (handle != null) tm.handleMmi(dialString, handle) else tm.handleMmi(dialString)
        }
    }

    /**
     * Returns the current SIM call manager [PhoneAccountHandle] via [TelecomManager.getSimCallManager].
     */
    fun getSimCallManagerHandle(): PhoneAccountHandle? {
        return runCatching { telecomManager?.simCallManager }.getOrNull()
    }

    /**
     * Formats a [TelecomManager] TTY mode integer into a human-readable label.
     */
    fun formatTtyMode(mode: Int?): String = when (mode) {
        0 -> "TTY_MODE_OFF (0)"
        1 -> "TTY_MODE_FULL (1)"
        2 -> "TTY_MODE_HCO (2)"
        3 -> "TTY_MODE_VCO (3)"
        null -> "Unavailable"
        else -> "Unknown ($mode)"
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun getStreamingRouteConstant(): Int = CallAudioState.ROUTE_STREAMING

    private fun readCurrentTtyMode(tm: TelecomManager): Int? {
        return try {
            val method = TelecomManager::class.java.getMethod("getCurrentTtyMode")
            method.invoke(tm) as? Int
        } catch (_: Exception) {
            null
        }
    }
}
