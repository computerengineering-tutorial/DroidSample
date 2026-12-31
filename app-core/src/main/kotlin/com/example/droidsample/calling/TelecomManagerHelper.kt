package com.example.droidsample.calling

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.droidsample.R

/**
 * Diagnostic snapshot of device Telecom capabilities, active call flags, and account state.
 */
data class TelecomDiagnostics(
    val hasTelecomFeature: Boolean,
    val telecomServiceAvailable: Boolean,
    val isDefaultDialer: Boolean,
    val systemDialerPackage: String?,
    val isPhoneAccountRegistered: Boolean,
    val hasManageOwnCallsPermission: Boolean,
    val hasManageOngoingCallsPermission: Boolean,
    val isInCall: Boolean,
    val isInManagedCall: Boolean,
    val isTtySupported: Boolean,
    val isIncomingCallPermitted: Boolean,
    val isOutgoingCallPermitted: Boolean,
    val callCapableAccountCount: Int,
    val ownSelfManagedAccountCount: Int,
    val registeredPhoneAccountCount: Int,
    val simCallManagerForDefaultSub: String?,
    val line1Number: String?,
    val adnUri: String?
)

/**
 * TelecomManager helper for managing PhoneAccounts, PhoneAccountHandles,
 * self-managed VoIP call requests, and incoming/outgoing Telecom connections.
 */
object TelecomManagerHelper {

    private const val VOIP_ACCOUNT_ID = "DroidSample_VoIP_Account"
    private const val VOIP_LABEL = "DroidSample VoIP Service"

    fun getTelecomManager(context: Context): TelecomManager? {
        return context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    }

    /**
     * Creates the PhoneAccountHandle pointing to AppConnectionService.
     */
    fun getPhoneAccountHandle(context: Context): PhoneAccountHandle {
        val componentName = ComponentName(context, AppConnectionService::class.java)
        return PhoneAccountHandle(componentName, VOIP_ACCOUNT_ID)
    }

    /**
     * Checks if MANAGE_OWN_CALLS (Android 8.0+) is granted.
     */
    fun hasManageOwnCallsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.MANAGE_OWN_CALLS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Registers a self-managed PhoneAccount with TelecomManager.
     */
    fun registerVoipPhoneAccount(context: Context): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager is unavailable")

        val handle = getPhoneAccountHandle(context)

        val icon = Icon.createWithResource(context, R.mipmap.ic_launcher)

        var capabilities = PhoneAccount.CAPABILITY_CALL_PROVIDER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            capabilities = capabilities or PhoneAccount.CAPABILITY_SELF_MANAGED
        }

        val phoneAccount = PhoneAccount.builder(handle, VOIP_LABEL)
            .setAddress(Uri.fromParts("tel", "1000", null))
            .setSubscriptionAddress(Uri.fromParts("tel", "1000", null))
            .setCapabilities(capabilities)
            .setIcon(icon)
            .setShortDescription("In-app VoIP telecom connection provider")
            .setHighlightColor(0xFF0066CC.toInt())
            .build()

        telecomManager.registerPhoneAccount(phoneAccount)
    }

    /**
     * Unregisters the PhoneAccount.
     */
    fun unregisterVoipPhoneAccount(context: Context): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context) ?: return@runCatching
        val handle = getPhoneAccountHandle(context)
        telecomManager.unregisterPhoneAccount(handle)
    }

    /**
     * Verifies if the PhoneAccount is registered and enabled by the system.
     */
    fun isPhoneAccountRegistered(context: Context): Boolean {
        val telecomManager = getTelecomManager(context) ?: return false
        val handle = getPhoneAccountHandle(context)
        return try {
            val account = telecomManager.getPhoneAccount(handle)
            account != null && account.isEnabled
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Requests Telecom framework to inject an incoming call to our AppConnectionService.
     */
    fun simulateIncomingVoipCall(
        context: Context,
        callerNumber: String,
        callerName: String = "VoIP Test Caller"
    ): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager unavailable")

        if (!hasManageOwnCallsPermission(context)) {
            throw SecurityException("MANAGE_OWN_CALLS permission is required for self-managed VoIP calls.")
        }

        val handle = getPhoneAccountHandle(context)
        val extras = Bundle().apply {
            putParcelable(
                TelecomManager.EXTRA_INCOMING_CALL_ADDRESS,
                Uri.fromParts("tel", callerNumber, null)
            )
            putString(TelecomManager.EXTRA_CALL_BACK_NUMBER, callerNumber)
            putString("EXTRA_CALLER_NAME", callerName)
        }

        telecomManager.addNewIncomingCall(handle, extras)
    }

    /**
     * Requests Telecom framework to initiate a self-managed outgoing VoIP call.
     */
    fun startOutgoingVoipCall(
        context: Context,
        destinationNumber: String,
        recipientName: String = "Recipient"
    ): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager unavailable")

        if (!hasManageOwnCallsPermission(context)) {
            throw SecurityException("MANAGE_OWN_CALLS permission is required.")
        }

        val handle = getPhoneAccountHandle(context)
        val extras = Bundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, false)
            putBoolean(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, false)
            val callExtras = Bundle().apply {
                putString("EXTRA_RECIPIENT_NAME", recipientName)
                putString("EXTRA_PHONE_NUMBER", destinationNumber)
            }
            putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, callExtras)
        }

        telecomManager.placeCall(Uri.fromParts("tel", destinationNumber, null), extras)
    }

    /**
     * Checks if this application is currently the device's Default Phone (Dialer) app.
     */
    fun isDefaultDialer(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            val telecomManager = getTelecomManager(context) ?: return false
            @Suppress("DEPRECATION")
            telecomManager.defaultDialerPackage == context.packageName
        }
    }

    /**
     * Creates an Intent to prompt the user to set this app as the Default Phone app.
     */
    fun createDefaultDialerIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            @Suppress("DEPRECATION")
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }

    /**
     * Checks whether the device declares Telecom / ConnectionService hardware support.
     */
    @Suppress("DEPRECATION")
    fun hasTelecomFeature(context: Context): Boolean {
        val pm = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.hasSystemFeature(PackageManager.FEATURE_TELECOM) ||
                pm.hasSystemFeature(PackageManager.FEATURE_CONNECTION_SERVICE)
        } else {
            pm.hasSystemFeature(PackageManager.FEATURE_CONNECTION_SERVICE)
        }
    }

    /**
     * Checks if READ_PHONE_STATE is granted.
     */
    fun hasReadPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Checks if the app holds MANAGE_ONGOING_CALLS (Android 12 / API 31+).
     * Returns false on older Android versions.
     */
    fun hasManageOngoingCallsPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val telecomManager = getTelecomManager(context) ?: return false
        return try {
            telecomManager.hasManageOngoingCallsPermission()
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns all call-capable [PhoneAccountHandle]s on the device.
     * Requires READ_PHONE_STATE or Default Dialer role; returns empty list if unavailable or denied.
     */
    fun getCallCapablePhoneAccounts(context: Context): List<PhoneAccountHandle> {
        val telecomManager = getTelecomManager(context) ?: return emptyList()
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) {
            return emptyList()
        }
        return try {
            telecomManager.callCapablePhoneAccounts
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Returns self-managed [PhoneAccountHandle]s registered by this application (Android 13 / API 33+).
     * Falls back to checking [getPhoneAccountHandle] registration on older API levels.
     */
    fun getOwnSelfManagedPhoneAccounts(context: Context): List<PhoneAccountHandle> {
        val telecomManager = getTelecomManager(context) ?: return emptyList()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                telecomManager.ownSelfManagedPhoneAccounts
            } catch (_: SecurityException) {
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            val handle = getPhoneAccountHandle(context)
            if (isPhoneAccountRegistered(context)) listOf(handle) else emptyList()
        }
    }

    /**
     * Returns all self-managed [PhoneAccountHandle]s on the device (Android 8.0 / API 26+).
     * Requires READ_PHONE_STATE or MANAGE_OWN_CALLS depending on platform version.
     */
    fun getSelfManagedPhoneAccounts(context: Context): List<PhoneAccountHandle> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
        val telecomManager = getTelecomManager(context) ?: return emptyList()
        return try {
            telecomManager.selfManagedPhoneAccounts
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Returns the default outgoing [PhoneAccountHandle] for the given URI scheme (e.g., "tel").
     */
    fun getDefaultOutgoingPhoneAccount(
        context: Context,
        uriScheme: String = PhoneAccount.SCHEME_TEL
    ): PhoneAccountHandle? {
        val telecomManager = getTelecomManager(context) ?: return null
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) return null
        return try {
            telecomManager.getDefaultOutgoingPhoneAccount(uriScheme)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns the user-selected outgoing [PhoneAccountHandle], or null if the user chose "Ask every time"
     * or running below API 29.
     */
    fun getUserSelectedOutgoingPhoneAccount(context: Context): PhoneAccountHandle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val telecomManager = getTelecomManager(context) ?: return null
        return try {
            telecomManager.userSelectedOutgoingPhoneAccount
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns the package name of the system's built-in dialer app, or null if unavailable
     * or running below API 29.
     */
    fun getSystemDialerPackage(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val telecomManager = getTelecomManager(context) ?: return null
        return try {
            telecomManager.systemDialerPackage
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns true if there is an ongoing call (managed or self-managed) on the device.
     */
    fun isInCall(context: Context): Boolean {
        val telecomManager = getTelecomManager(context) ?: return false
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) return false
        return try {
            telecomManager.isInCall
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns true if there is an ongoing managed (non-self-managed) call (Android 8.0 / API 26+).
     */
    fun isInManagedCall(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val telecomManager = getTelecomManager(context) ?: return false
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) return false
        return try {
            telecomManager.isInManagedCall
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns true if the device supports TTY (Teletypewriter) for hearing-impaired users (API 28+).
     */
    fun isTtySupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val telecomManager = getTelecomManager(context) ?: return false
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) return false
        return try {
            telecomManager.isTtySupported
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks whether [number] is the voicemail number for [accountHandle].
     */
    fun isVoiceMailNumber(
        context: Context,
        accountHandle: PhoneAccountHandle?,
        number: String
    ): Boolean {
        val telecomManager = getTelecomManager(context) ?: return false
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) return false
        return try {
            telecomManager.isVoiceMailNumber(accountHandle, number)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Retrieves the voicemail number configured for [accountHandle], or null if unavailable.
     */
    fun getVoiceMailNumber(
        context: Context,
        accountHandle: PhoneAccountHandle?
    ): String? {
        val telecomManager = getTelecomManager(context) ?: return null
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) return null
        return try {
            telecomManager.getVoiceMailNumber(accountHandle)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Checks if Telecom permits adding an incoming call for [accountHandle] (Android 8.0 / API 26+).
     */
    fun isIncomingCallPermitted(
        context: Context,
        accountHandle: PhoneAccountHandle = getPhoneAccountHandle(context)
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val telecomManager = getTelecomManager(context) ?: return false
        return try {
            telecomManager.isIncomingCallPermitted(accountHandle)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks if Telecom permits placing an outgoing call for [accountHandle] (Android 8.0 / API 26+).
     */
    fun isOutgoingCallPermitted(
        context: Context,
        accountHandle: PhoneAccountHandle = getPhoneAccountHandle(context)
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val telecomManager = getTelecomManager(context) ?: return false
        return try {
            telecomManager.isOutgoingCallPermitted(accountHandle)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Creates an [Intent] to open the system's Manage Blocked Numbers screen (Android 7.0 / API 24+).
     * Returns null if TelecomManager is unavailable or the device does not support blocked numbers.
     */
    fun createManageBlockedNumbersIntent(context: Context): Intent? {
        val telecomManager = getTelecomManager(context) ?: return null
        return try {
            telecomManager.createManageBlockedNumbersIntent()
        } catch (_: SecurityException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Brings the current in-call UI to the foreground, optionally showing the dialpad.
     */
    fun showInCallScreen(context: Context, showDialpad: Boolean = false): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager is unavailable")
        if (!hasReadPhoneStatePermission(context) && !isDefaultDialer(context)) {
            throw SecurityException("READ_PHONE_STATE or Default Dialer role is required.")
        }
        telecomManager.showInCallScreen(showDialpad)
    }

    /**
     * Silences the ringer if a call is currently ringing.
     */
    fun silenceRinger(context: Context): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager is unavailable")
        telecomManager.silenceRinger()
    }

    /**
     * Cancels any active missed-call notifications (requires Default Dialer role).
     */
    fun cancelMissedCallsNotification(context: Context): Result<Unit> = runCatching {
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager is unavailable")
        telecomManager.cancelMissedCallsNotification()
    }

    /**
     * Requests handover of an ongoing call at [srcAddr] to [destAcct] (Android 9 / API 28+).
     */
    fun acceptHandover(
        context: Context,
        srcAddr: Uri,
        videoState: Int,
        destAcct: PhoneAccountHandle = getPhoneAccountHandle(context)
    ): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("acceptHandover requires Android 9 (API 28) or higher.")
        }
        val telecomManager = getTelecomManager(context)
            ?: throw IllegalStateException("TelecomManager is unavailable")
        telecomManager.acceptHandover(srcAddr, videoState, destAcct)
    }

    /**
     * Returns an [Intent] to open the system Phone Accounts settings screen.
     */
    fun createChangePhoneAccountsIntent(): Intent {
        return Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS)
    }

    /**
     * Returns an [Intent] to open the system Call Settings screen.
     */
    fun createShowCallSettingsIntent(): Intent {
        return Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)
    }

    /**
     * Returns an [Intent] to open the system Call Accessibility Settings screen.
     */
    fun createShowCallAccessibilitySettingsIntent(): Intent {
        return Intent(TelecomManager.ACTION_SHOW_CALL_ACCESSIBILITY_SETTINGS)
    }

    /**
     * Catalog of all [TelecomManager] `ACTION_*` constants for intent diagnostics and reference.
     */
    fun getAllTelecomActionsCatalog(): Map<String, String> {
        val actions = linkedMapOf(
            "ACTION_CHANGE_DEFAULT_DIALER" to TelecomManager.ACTION_CHANGE_DEFAULT_DIALER,
            "ACTION_CHANGE_PHONE_ACCOUNTS" to TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS,
            "ACTION_CONFIGURE_PHONE_ACCOUNT" to TelecomManager.ACTION_CONFIGURE_PHONE_ACCOUNT,
            "ACTION_DEFAULT_DIALER_CHANGED" to TelecomManager.ACTION_DEFAULT_DIALER_CHANGED,
            "ACTION_SHOW_CALL_ACCESSIBILITY_SETTINGS" to TelecomManager.ACTION_SHOW_CALL_ACCESSIBILITY_SETTINGS,
            "ACTION_SHOW_CALL_SETTINGS" to TelecomManager.ACTION_SHOW_CALL_SETTINGS,
            "ACTION_SHOW_MISSED_CALLS_NOTIFICATION" to TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION,
            "ACTION_SHOW_RESPOND_VIA_SMS_SETTINGS" to TelecomManager.ACTION_SHOW_RESPOND_VIA_SMS_SETTINGS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            actions["ACTION_PHONE_ACCOUNT_REGISTERED"] = TelecomManager.ACTION_PHONE_ACCOUNT_REGISTERED
            actions["ACTION_PHONE_ACCOUNT_UNREGISTERED"] = TelecomManager.ACTION_PHONE_ACCOUNT_UNREGISTERED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            actions["ACTION_DEFAULT_CALL_SCREENING_APP_CHANGED"] =
                TelecomManager.ACTION_DEFAULT_CALL_SCREENING_APP_CHANGED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            actions["ACTION_POST_CALL"] = TelecomManager.ACTION_POST_CALL
        }
        return actions
    }

    /**
     * Returns all [PhoneAccount]s registered by the calling package on Android 15 (API 35+).
     */
    fun getRegisteredPhoneAccounts(context: Context): List<PhoneAccount> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return emptyList()
        val telecomManager = getTelecomManager(context) ?: return emptyList()
        return getRegisteredPhoneAccountsApi35(telecomManager)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun getRegisteredPhoneAccountsApi35(telecomManager: TelecomManager): List<PhoneAccount> {
        return try {
            telecomManager.registeredPhoneAccounts
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Returns the SIM call manager [PhoneAccountHandle] for [subscriptionId] on Android 11 (API 30+).
     */
    fun getSimCallManagerForSubscription(
        context: Context,
        subscriptionId: Int = SubscriptionManager.getDefaultSubscriptionId(),
    ): PhoneAccountHandle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val telecomManager = getTelecomManager(context) ?: return null
        return getSimCallManagerForSubscriptionApi30(telecomManager, subscriptionId)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun getSimCallManagerForSubscriptionApi30(
        telecomManager: TelecomManager,
        subscriptionId: Int,
    ): PhoneAccountHandle? {
        return try {
            telecomManager.getSimCallManagerForSubscription(subscriptionId)
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Returns the line 1 phone number for [accountHandle] via [SubscriptionManager.getPhoneNumber]
     * on API 33+ or [TelecomManager.getLine1Number] on older API levels.
     */
    fun getLine1Number(
        context: Context,
        accountHandle: PhoneAccountHandle?,
    ): String? {
        val telecomManager = getTelecomManager(context) ?: return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val telephonyManager =
                    context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                val subscriptionManager =
                    context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                val subId = if (accountHandle != null && telephonyManager != null) {
                    telephonyManager.getSubscriptionId(accountHandle)
                } else {
                    SubscriptionManager.getDefaultSubscriptionId()
                }
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    subscriptionManager?.getPhoneNumber(subId)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            } else {
                @Suppress("DEPRECATION")
                telecomManager.getLine1Number(accountHandle)
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Returns the ADN (Abbreviated Dialing Number) content [Uri] for [accountHandle] via
     * [TelecomManager.getAdnUriForPhoneAccount].
     */
    fun getAdnUriForPhoneAccount(
        context: Context,
        accountHandle: PhoneAccountHandle?,
    ): Uri? {
        val telecomManager = getTelecomManager(context) ?: return null
        return try {
            telecomManager.getAdnUriForPhoneAccount(accountHandle)
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Collects a safe diagnostic snapshot of Telecom state, permissions, and account counts.
     */
    fun getTelecomDiagnostics(context: Context): TelecomDiagnostics {
        val telecomManager = getTelecomManager(context)
        val defaultSubId = SubscriptionManager.getDefaultSubscriptionId()
        val defaultOutgoing = getDefaultOutgoingPhoneAccount(context, PhoneAccount.SCHEME_TEL)
        return TelecomDiagnostics(
            hasTelecomFeature = hasTelecomFeature(context),
            telecomServiceAvailable = telecomManager != null,
            isDefaultDialer = isDefaultDialer(context),
            systemDialerPackage = getSystemDialerPackage(context),
            isPhoneAccountRegistered = isPhoneAccountRegistered(context),
            hasManageOwnCallsPermission = hasManageOwnCallsPermission(context),
            hasManageOngoingCallsPermission = hasManageOngoingCallsPermission(context),
            isInCall = isInCall(context),
            isInManagedCall = isInManagedCall(context),
            isTtySupported = isTtySupported(context),
            isIncomingCallPermitted = isIncomingCallPermitted(context),
            isOutgoingCallPermitted = isOutgoingCallPermitted(context),
            callCapableAccountCount = getCallCapablePhoneAccounts(context).size,
            ownSelfManagedAccountCount = getOwnSelfManagedPhoneAccounts(context).size,
            registeredPhoneAccountCount = getRegisteredPhoneAccounts(context).size,
            simCallManagerForDefaultSub = getSimCallManagerForSubscription(context, defaultSubId)?.id,
            line1Number = getLine1Number(context, defaultOutgoing),
            adnUri = getAdnUriForPhoneAccount(context, defaultOutgoing)?.toString()
        )
    }
}
