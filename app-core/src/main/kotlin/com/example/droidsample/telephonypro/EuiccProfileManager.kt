package com.example.droidsample.telephonypro

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import android.telephony.UiccCardInfo
import android.telephony.euicc.DownloadableSubscription
import android.telephony.euicc.EuiccInfo
import android.telephony.euicc.EuiccManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps [EuiccManager] (API 28+) and [TelephonyManager.getUiccCardsInfo] (API 29+) to inspect
 * eSIM hardware status, EID, OS version, available memory, and multi-UICC card metadata.
 */
@RequiresApi(Build.VERSION_CODES.P)
class EuiccProfileManager(private val context: Context) {

    private val euiccManager: EuiccManager? =
        context.getSystemService(EuiccManager::class.java)

    private val telephonyManager: TelephonyManager? =
        context.getSystemService(TelephonyManager::class.java)

    private val _status = MutableStateFlow<EuiccStatusSnapshot?>(null)
    val status: StateFlow<EuiccStatusSnapshot?> = _status.asStateFlow()

    /**
     * Refreshes and emits the default [EuiccStatusSnapshot] to [status].
     */
    fun refresh(): EuiccStatusSnapshot {
        val snapshot = inspect()
        _status.value = snapshot
        return snapshot
    }

    /**
     * Inspects the default [EuiccManager] instance and any available UICC card metadata.
     */
    fun inspect(): EuiccStatusSnapshot = inspectManager(euiccManager, cardId = null)

    /**
     * Inspects an eUICC manager bound to a specific [cardId] via [EuiccManager.createForCardId]
     * on API 29+. Falls back to an error snapshot on API 28.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun inspectForCardId(cardId: Int): EuiccStatusSnapshot {
        val manager = euiccManager ?: return unavailableSnapshot(
            cardId = cardId,
            errorMessage = "EuiccManager is unavailable on this device."
        )
        val scopedManager = try {
            manager.createForCardId(cardId)
        } catch (t: Throwable) {
            return unavailableSnapshot(
                cardId = cardId,
                errorMessage = "createForCardId($cardId) failed: ${t.message}"
            )
        }
        return inspectManager(scopedManager, cardId = cardId)
    }

    /**
     * Returns whether eUICC hardware feature is declared and [EuiccManager.isEnabled] is true.
     */
    fun isEuiccEnabled(): Boolean {
        val hasFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC)
        return hasFeature && (euiccManager?.isEnabled == true)
    }

    /**
     * Reads the eUICC EID if enabled and permitted, or null otherwise.
     */
    @SuppressLint("MissingPermission", "HardwareIds")
    fun readEid(manager: EuiccManager? = euiccManager): String? {
        if (manager == null || !manager.isEnabled) return null
        if (!hasReadPhoneStatePermission()) return null
        return try {
            manager.eid
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Reads the [EuiccInfo] object from [EuiccManager.getEuiccInfo], or null if unavailable.
     */
    fun inspectEuiccInfo(manager: EuiccManager? = euiccManager): EuiccInfo? {
        if (manager == null || !manager.isEnabled) return null
        return try {
            manager.euiccInfo
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Reads the eUICC OS version from [EuiccManager.getEuiccInfo], or null if unavailable.
     */
    fun readOsVersion(manager: EuiccManager? = euiccManager): String? =
        inspectEuiccInfo(manager)?.osVersion

    /**
     * Constructs an [EuiccInfo] snapshot with the given [osVersion] string (API 28+).
     */
    fun createEuiccInfoSnapshot(osVersion: String): EuiccInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            EuiccInfo(osVersion)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Builds and inspects a [DownloadableSubscription] from an LPA [activationCode]
     * using [DownloadableSubscription.forActivationCode].
     */
    fun inspectActivationCode(activationCode: String): DownloadableSubscriptionPreview {
        val trimmed = activationCode.trim()
        if (trimmed.isEmpty()) {
            return DownloadableSubscriptionPreview(
                encodedActivationCode = null,
                confirmationCode = null,
                isValid = false,
                errorMessage = "Activation code cannot be empty."
            )
        }
        return try {
            val subscription = DownloadableSubscription.forActivationCode(trimmed)
            DownloadableSubscriptionPreview(
                encodedActivationCode = subscription.encodedActivationCode,
                confirmationCode = subscription.confirmationCode,
                isValid = !subscription.encodedActivationCode.isNullOrBlank()
            )
        } catch (t: Throwable) {
            DownloadableSubscriptionPreview(
                encodedActivationCode = null,
                confirmationCode = null,
                isValid = false,
                errorMessage = t.message ?: "Invalid activation code format."
            )
        }
    }

    /**
     * Creates an [Intent] with [EuiccManager.ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS] to open
     * the system eSIM profile management UI.
     */
    fun createManageEmbeddedSubscriptionsIntent(): Intent =
        Intent(EuiccManager.ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS)

    /**
     * Creates an [Intent] with [EuiccManager.ACTION_START_EUICC_ACTIVATION] on API 29+
     * (falling back to [EuiccManager.ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS] on API 28).
     */
    fun createStartEuiccActivationIntent(useQrScanner: Boolean = true): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(EuiccManager.ACTION_START_EUICC_ACTIVATION).apply {
                putExtra(EuiccManager.EXTRA_USE_QR_SCANNER, useQrScanner)
            }
        } else {
            createManageEmbeddedSubscriptionsIntent()
        }
    }

    /**
     * Creates an [Intent] with [EuiccManager.ACTION_NOTIFY_CARRIER_SETUP_INCOMPLETE] (API 28+).
     */
    fun createNotifyCarrierSetupIncompleteIntent(): Intent =
        Intent(EuiccManager.ACTION_NOTIFY_CARRIER_SETUP_INCOMPLETE)

    /**
     * Builds and updates a [DownloadableSubscription] using [DownloadableSubscription.Builder]
     * (API 31+), falling back to [DownloadableSubscription.forActivationCode] on older APIs.
     */
    fun buildDownloadableSubscription(
        activationCode: String,
        confirmationCode: String? = null
    ): DownloadableSubscriptionPreview {
        val trimmed = activationCode.trim()
        if (trimmed.isEmpty()) {
            return DownloadableSubscriptionPreview(
                encodedActivationCode = null,
                confirmationCode = confirmationCode,
                isValid = false,
                errorMessage = "Activation code cannot be empty."
            )
        }
        return try {
            val subscription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val initial = DownloadableSubscription.Builder(trimmed)
                    .apply {
                        if (!confirmationCode.isNullOrBlank()) {
                            setConfirmationCode(confirmationCode)
                        }
                    }
                    .build()
                DownloadableSubscription.Builder(initial)
                    .setEncodedActivationCode(trimmed)
                    .build()
            } else {
                DownloadableSubscription.forActivationCode(trimmed)
            }
            DownloadableSubscriptionPreview(
                encodedActivationCode = subscription.encodedActivationCode,
                confirmationCode = subscription.confirmationCode,
                isValid = !subscription.encodedActivationCode.isNullOrBlank()
            )
        } catch (t: Throwable) {
            DownloadableSubscriptionPreview(
                encodedActivationCode = null,
                confirmationCode = confirmationCode,
                isValid = false,
                errorMessage = t.message ?: "Failed to build DownloadableSubscription."
            )
        }
    }

    /**
     * Indicates whether the eUICC appears capable of receiving OTA profile/OS updates based on
     * public SDK availability (enabled state and non-null [android.telephony.euicc.EuiccInfo]).
     */
    fun isOtaUpdatable(manager: EuiccManager? = euiccManager): Boolean {
        if (manager == null || !manager.isEnabled) return false
        return readOsVersion(manager) != null
    }

    /**
     * Reads available eUICC memory in bytes on API 35+, or null if unavailable.
     */
    fun readAvailableMemoryBytes(manager: EuiccManager? = euiccManager): Long? {
        if (manager == null || !manager.isEnabled) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        return try {
            val bytes = manager.availableMemoryInBytes
            if (bytes == EuiccManager.EUICC_MEMORY_FIELD_UNAVAILABLE) null else bytes
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Initiates downloading an eSIM profile via [EuiccManager.downloadSubscription].
     */
    @SuppressLint("MissingPermission")
    fun downloadSubscriptionProfile(
        activationCode: String,
        switchAfterDownload: Boolean,
        callbackIntent: PendingIntent
    ): Result<String> {
        val manager = euiccManager ?: return Result.failure(IllegalStateException("EuiccManager unavailable"))
        if (!manager.isEnabled) return Result.failure(IllegalStateException("eUICC is not enabled"))
        return runCatching {
            val sub = DownloadableSubscription.forActivationCode(activationCode.trim())
            manager.downloadSubscription(sub, switchAfterDownload, callbackIntent)
            "downloadSubscription dispatched (switch=$switchAfterDownload)"
        }
    }

    /**
     * Switches the active eSIM profile via [EuiccManager.switchToSubscription], using the port-indexed
     * overload on API 33+ when [portIndex] is provided.
     */
    @SuppressLint("MissingPermission")
    fun switchSubscriptionProfile(
        subscriptionId: Int,
        portIndex: Int? = null,
        callbackIntent: PendingIntent
    ): Result<String> {
        val manager = euiccManager ?: return Result.failure(IllegalStateException("EuiccManager unavailable"))
        if (!manager.isEnabled) return Result.failure(IllegalStateException("eUICC is not enabled"))
        return runCatching {
            if (portIndex != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.switchToSubscription(subscriptionId, portIndex, callbackIntent)
                "switchToSubscription(subId=$subscriptionId, port=$portIndex) dispatched"
            } else {
                manager.switchToSubscription(subscriptionId, callbackIntent)
                "switchToSubscription(subId=$subscriptionId) dispatched"
            }
        }
    }

    /**
     * Deletes an eSIM profile via [EuiccManager.deleteSubscription].
     */
    @SuppressLint("MissingPermission")
    fun deleteSubscriptionProfile(
        subscriptionId: Int,
        callbackIntent: PendingIntent
    ): Result<String> {
        val manager = euiccManager ?: return Result.failure(IllegalStateException("EuiccManager unavailable"))
        if (!manager.isEnabled) return Result.failure(IllegalStateException("eUICC is not enabled"))
        return runCatching {
            manager.deleteSubscription(subscriptionId, callbackIntent)
            "deleteSubscription(subId=$subscriptionId) dispatched"
        }
    }

    /**
     * Updates an eSIM profile nickname via [EuiccManager.updateSubscriptionNickname] (API 29+).
     */
    @SuppressLint("MissingPermission")
    fun updateSubscriptionNicknameCompat(
        subscriptionId: Int,
        nickname: String,
        callbackIntent: PendingIntent
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(
                UnsupportedOperationException("updateSubscriptionNickname requires Android 10 (API 29+)")
            )
        }
        val manager = euiccManager ?: return Result.failure(IllegalStateException("EuiccManager unavailable"))
        if (!manager.isEnabled) return Result.failure(IllegalStateException("eUICC is not enabled"))
        return runCatching {
            manager.updateSubscriptionNickname(subscriptionId, nickname, callbackIntent)
            "updateSubscriptionNickname(subId=$subscriptionId, '$nickname') dispatched"
        }
    }

    /**
     * Checks whether SIM port [portIndex] is available via [EuiccManager.isSimPortAvailable] (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun isSimPortAvailableCompat(portIndex: Int): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val manager = euiccManager ?: return null
        if (!manager.isEnabled) return null
        return runCatching { manager.isSimPortAvailable(portIndex) }.getOrNull()
    }

    /**
     * Safely launches [EuiccManager.startResolutionActivity] when [activity] is non-null and eUICC is enabled.
     */
    fun startResolutionActivitySafely(
        activity: Activity?,
        requestCode: Int,
        resultIntent: Intent,
        callbackIntent: PendingIntent
    ): Result<String> {
        if (activity == null) return Result.failure(IllegalStateException("Host Activity unavailable"))
        val manager = euiccManager ?: return Result.failure(IllegalStateException("EuiccManager unavailable"))
        if (!manager.isEnabled) return Result.failure(IllegalStateException("eUICC is not enabled"))
        return try {
            manager.startResolutionActivity(activity, requestCode, resultIntent, callbackIntent)
            Result.success("startResolutionActivity launched (req=$requestCode)")
        } catch (e: IntentSender.SendIntentException) {
            Result.failure(e)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Queries [TelephonyManager.getUiccCardsInfo] on API 29+ to list physical and embedded UICC
     * card metadata.
     */
    @SuppressLint("MissingPermission")
    fun getUiccCardsMetadata(): List<UiccCardMetadata> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val tm = telephonyManager ?: return emptyList()
        if (!hasReadPhoneStatePermission()) return emptyList()
        return getUiccCardsMetadataApi29(tm)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun getUiccCardsMetadataApi29(tm: TelephonyManager): List<UiccCardMetadata> {
        val cards: List<UiccCardInfo> = try {
            tm.uiccCardsInfo
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Throwable) {
            return emptyList()
        }
        return cards.map { info ->
            val physicalSlot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                info.physicalSlotIndex
            } else {
                @Suppress("DEPRECATION")
                info.slotIndex
            }
            val multiEnabledProfiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                info.isMultipleEnabledProfilesSupported
            } else {
                false
            }
            @Suppress("DEPRECATION")
            UiccCardMetadata(
                cardId = info.cardId,
                slotIndex = info.slotIndex,
                physicalSlotIndex = physicalSlot,
                isEuicc = info.isEuicc,
                isRemovable = info.isRemovable,
                isMultipleEnabledProfilesSupported = multiEnabledProfiles,
                eid = info.eid
            )
        }
    }

    private fun inspectManager(manager: EuiccManager?, cardId: Int?): EuiccStatusSnapshot {
        if (manager == null) {
            return unavailableSnapshot(
                cardId = cardId,
                errorMessage = "EuiccManager is unavailable on this device."
            )
        }
        val enabled = try {
            manager.isEnabled
        } catch (_: Throwable) {
            false
        }
        val cards = getUiccCardsMetadata()
        val eid = readEid(manager)
        val osVersion = readOsVersion(manager)
        val availableMemory = readAvailableMemoryBytes(manager)
        val otaUpdatable = isOtaUpdatable(manager)
        val error = when {
            !enabled -> "eUICC is not enabled or not supported on this device."
            !hasReadPhoneStatePermission() -> "READ_PHONE_STATE permission missing; EID may be null."
            else -> null
        }

        return EuiccStatusSnapshot(
            isEnabled = enabled,
            eid = eid,
            osVersion = osVersion,
            availableMemoryBytes = availableMemory,
            isOtaUpdatable = otaUpdatable,
            cardId = cardId,
            uiccCards = cards,
            errorMessage = error
        )
    }

    private fun unavailableSnapshot(cardId: Int?, errorMessage: String): EuiccStatusSnapshot =
        EuiccStatusSnapshot(
            isEnabled = false,
            eid = null,
            osVersion = null,
            availableMemoryBytes = null,
            isOtaUpdatable = false,
            cardId = cardId,
            uiccCards = emptyList(),
            errorMessage = errorMessage
        )

    private fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
}
