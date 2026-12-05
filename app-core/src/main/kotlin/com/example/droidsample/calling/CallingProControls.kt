package com.example.droidsample.calling

import android.content.Context
import android.os.Build
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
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
    val isEnabled: Boolean,
    val capabilitiesBitmask: Int,
    val capabilityLabels: List<String>,
    val supportedUriSchemes: List<String>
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

        val ttySupported = try {
            tm.isTtySupported
        } catch (se: SecurityException) {
            errorMsg = errorMsg ?: se.message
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

        val outgoingHandle = try {
            tm.userSelectedOutgoingPhoneAccount
        } catch (_: SecurityException) {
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
                    PhoneAccountInfo(
                        id = handle.id,
                        label = account.label?.toString()?.ifBlank { "Unnamed Account" } ?: "Unnamed Account",
                        shortDescription = account.shortDescription?.toString().orEmpty(),
                        address = account.address?.toString() ?: "N/A",
                        isEnabled = account.isEnabled,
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
     * Checks whether [number] is a voicemail number on the user-selected outgoing account (or default).
     */
    fun checkIsVoiceMailNumber(number: String): Result<Boolean> {
        val tm = telecomManager ?: return Result.failure(IllegalStateException("TelecomManager unavailable"))
        return try {
            val accountHandle = try {
                tm.userSelectedOutgoingPhoneAccount
            } catch (_: SecurityException) {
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
