package com.example.droidsample.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionPlan
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

/**
 * Representation of a SIM subscription (physical SIM card or eSIM profile).
 */
data class SimSubscriptionData(
    val subscriptionId: Int,
    val simSlotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val countryIso: String,
    val mcc: String?,
    val mnc: String?,
    val isDataRoaming: Boolean,
    val isEmbedded: Boolean,
    val isDefaultVoice: Boolean,
    val isDefaultSms: Boolean,
    val isDefaultData: Boolean,
    val cardId: Int = -1,
    val phoneNumber: String? = null,
    val isOpportunistic: Boolean = false,
    val isNetworkRoaming: Boolean = false,
    val subscriptionTypeLabel: String = "Local SIM",
    val usageSettingLabel: String = "Default",
    val groupUuid: String? = null,
    val iconTint: Int = 0
) {
    val displaySlotNumber: String
        get() = if (simSlotIndex >= 0 && simSlotIndex != SubscriptionManager.INVALID_SIM_SLOT_INDEX) {
            "SIM ${simSlotIndex + 1}"
        } else {
            "Embedded (eSIM)"
        }

    val plmn: String
        get() = if (!mcc.isNullOrEmpty() && !mnc.isNullOrEmpty()) "$mcc-$mnc" else "Unknown"
}

/**
 * Encapsulates the overall state of SIM subscriptions on the device.
 */
data class SubscriptionsState(
    val activeSubscriptions: List<SimSubscriptionData> = emptyList(),
    val opportunisticSubscriptions: List<SimSubscriptionData> = emptyList(),
    val activeSubscriptionCount: Int = 0,
    val maxSubscriptionCount: Int = 1,
    val isMultiSimSupported: Boolean = false,
    val defaultVoiceSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
    val defaultSmsSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
    val defaultDataSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
    val activeDataSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
    val defaultSubId: Int = SubscriptionManager.DEFAULT_SUBSCRIPTION_ID,
    val hasPermission: Boolean = false
)

/**
 * Manages access to Android's [SubscriptionManager] and related telephony queries.
 * Provides real-time reactive updates for multi-SIM cards, carrier metadata,
 * default routing SIMs, and eSIM profiles.
 */
class SubscriptionInfoManager(private val context: Context) {

    private val subscriptionManager: SubscriptionManager? by lazy {
        context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
    }

    private val telephonyManager: TelephonyManager? by lazy {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }

    /**
     * Checks if READ_PHONE_STATE permission is granted.
     */
    fun hasReadPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Checks if READ_PHONE_NUMBERS permission is granted (used for phone number access on API 30+).
     */
    fun hasReadPhoneNumbersPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_NUMBERS
        ) == PackageManager.PERMISSION_GRANTED || hasReadPhoneStatePermission()
    }

    /**
     * Checks whether the device hardware and telephony stack support Multi-SIM/Dual-SIM.
     */
    fun isMultiSimSupported(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            telephonyManager?.isMultiSimSupported == TelephonyManager.MULTISIM_ALLOWED
        } else {
            @Suppress("DEPRECATION")
            val phoneCount = telephonyManager?.phoneCount ?: 1
            phoneCount > 1
        }
    }

    /**
     * Retrieves an immediate snapshot of the current SIM subscription state.
     */
    @SuppressLint("MissingPermission")
    fun getSubscriptionsState(): SubscriptionsState {
        if (!hasReadPhoneStatePermission() || subscriptionManager == null) {
            return SubscriptionsState(hasPermission = hasReadPhoneStatePermission())
        }

        return try {
            val subManager = subscriptionManager!!
            val subList: List<SubscriptionInfo> = subManager.activeSubscriptionInfoList ?: emptyList()
            val opportunisticList: List<SubscriptionInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    subManager.opportunisticSubscriptions
                } catch (_: SecurityException) {
                    emptyList()
                }
            } else {
                emptyList()
            }

            val defaultVoiceId = SubscriptionManager.getDefaultVoiceSubscriptionId()
            val defaultSmsId = SubscriptionManager.getDefaultSmsSubscriptionId()
            val defaultDataId = SubscriptionManager.getDefaultDataSubscriptionId()
            val activeDataId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                SubscriptionManager.getActiveDataSubscriptionId()
            } else {
                defaultDataId
            }

            val mappedSubscriptions = subList.map { info ->
                mapSubscriptionInfo(info, defaultVoiceId, defaultSmsId, defaultDataId)
            }
            val mappedOpportunistic = opportunisticList.map { info ->
                mapSubscriptionInfo(info, defaultVoiceId, defaultSmsId, defaultDataId)
            }

            val activeCount = try {
                subManager.activeSubscriptionInfoCount
            } catch (_: Exception) {
                mappedSubscriptions.size
            }
            val maxCount = try {
                subManager.activeSubscriptionInfoCountMax
            } catch (_: Exception) {
                1
            }

            SubscriptionsState(
                activeSubscriptions = mappedSubscriptions,
                opportunisticSubscriptions = mappedOpportunistic,
                activeSubscriptionCount = activeCount,
                maxSubscriptionCount = maxCount,
                isMultiSimSupported = isMultiSimSupported() || mappedSubscriptions.size > 1,
                defaultVoiceSubId = defaultVoiceId,
                defaultSmsSubId = defaultSmsId,
                defaultDataSubId = defaultDataId,
                activeDataSubId = activeDataId,
                defaultSubId = SubscriptionManager.getDefaultSubscriptionId(),
                hasPermission = true
            )
        } catch (se: SecurityException) {
            SubscriptionsState(hasPermission = false)
        } catch (e: Exception) {
            SubscriptionsState(hasPermission = true)
        }
    }

    /**
     * Produces a cold [Flow] that listens to subscription changes via [SubscriptionManager.OnSubscriptionsChangedListener]
     * and emits the updated [SubscriptionsState].
     */
    @SuppressLint("MissingPermission")
    fun subscriptionsFlow(): Flow<SubscriptionsState> = callbackFlow {
        // Emit initial snapshot
        trySend(getSubscriptionsState())

        val subManager = subscriptionManager
        if (subManager == null || !hasReadPhoneStatePermission()) {
            awaitClose { }
            return@callbackFlow
        }

        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                trySend(getSubscriptionsState())
            }
        }

        try {
            subManager.addOnSubscriptionsChangedListener(context.mainExecutor, listener)
        } catch (se: SecurityException) {
            trySend(SubscriptionsState(hasPermission = false))
        } catch (e: Exception) {
            // Older API fallback or platform variance
        }

        awaitClose {
            try {
                subManager.removeOnSubscriptionsChangedListener(listener)
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun mapSubscriptionInfo(
        info: SubscriptionInfo,
        defaultVoiceId: Int,
        defaultSmsId: Int,
        defaultDataId: Int
    ): SimSubscriptionData {
        val subId = info.subscriptionId

        val mcc: String?
        val mnc: String?
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mcc = info.mccString
            mnc = info.mncString
        } else {
            @Suppress("DEPRECATION")
            mcc = if (info.mcc > 0) info.mcc.toString() else null
            @Suppress("DEPRECATION")
            mnc = if (info.mnc > 0) info.mnc.toString() else null
        }

        val isEmbedded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.isEmbedded
        } else {
            false
        }

        val cardId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.cardId
        } else {
            -1
        }

        val phoneNumber: String? = resolvePhoneNumber(subId, info)

        val isOpportunistic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isOpportunistic
        } else {
            false
        }

        val isNetworkRoaming = try {
            subscriptionManager?.isNetworkRoaming(subId) ?: false
        } catch (_: Exception) {
            false
        }

        val subTypeLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (info.subscriptionType) {
                SubscriptionManager.SUBSCRIPTION_TYPE_REMOTE_SIM -> "Remote SIM"
                SubscriptionManager.SUBSCRIPTION_TYPE_LOCAL_SIM -> "Local SIM"
                else -> "Unknown"
            }
        } else {
            "Local SIM"
        }

        val usageSettingLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (info.usageSetting) {
                SubscriptionManager.USAGE_SETTING_VOICE_CENTRIC -> "Voice Centric"
                SubscriptionManager.USAGE_SETTING_DATA_CENTRIC -> "Data Centric"
                SubscriptionManager.USAGE_SETTING_DEFAULT -> "Default"
                SubscriptionManager.USAGE_SETTING_UNKNOWN -> "Unknown"
                else -> "Default"
            }
        } else {
            "Default"
        }

        val groupUuid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.groupUuid?.toString()
        } else {
            null
        }
        val iconTint = info.iconTint

        return SimSubscriptionData(
            subscriptionId = subId,
            simSlotIndex = info.simSlotIndex,
            displayName = info.displayName?.toString() ?: "SIM ${info.simSlotIndex + 1}",
            carrierName = info.carrierName?.toString() ?: "Unknown Carrier",
            countryIso = info.countryIso?.uppercase(Locale.ROOT) ?: "",
            mcc = mcc,
            mnc = mnc,
            isDataRoaming = info.dataRoaming == SubscriptionManager.DATA_ROAMING_ENABLE &&
                info.dataRoaming != SubscriptionManager.DATA_ROAMING_DISABLE,
            isEmbedded = isEmbedded,
            isDefaultVoice = subId == defaultVoiceId,
            isDefaultSms = subId == defaultSmsId,
            isDefaultData = subId == defaultDataId,
            cardId = cardId,
            phoneNumber = phoneNumber,
            isOpportunistic = isOpportunistic,
            isNetworkRoaming = isNetworkRoaming,
            subscriptionTypeLabel = subTypeLabel,
            usageSettingLabel = usageSettingLabel,
            groupUuid = groupUuid,
            iconTint = iconTint
        )
    }

    /**
     * Checks whether [subscriptionId] is currently active on the device (API 29+).
     * Falls back to scanning [SubscriptionManager.getActiveSubscriptionInfoList] on older APIs.
     */
    @SuppressLint("MissingPermission")
    fun isSubscriptionActive(subscriptionId: Int): Boolean {
        val subManager = subscriptionManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subManager.isActiveSubscriptionId(subscriptionId)
            } else {
                hasReadPhoneStatePermission() &&
                    subManager.activeSubscriptionInfoList?.any { it.subscriptionId == subscriptionId } == true
            }
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Validates whether [subscriptionId] is syntactically valid and usable (API 29+).
     */
    fun isSubscriptionIdValidAndUsable(subscriptionId: Int): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            SubscriptionManager.isValidSubscriptionId(subscriptionId) &&
                SubscriptionManager.isUsableSubscriptionId(subscriptionId)
        } else {
            subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
    }

    /**
     * Returns the subscription IDs associated with a physical SIM [slotIndex] (API 29+),
     * or falls back to querying [SubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex].
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun getSubscriptionIdsForSlot(slotIndex: Int): List<Int> {
        val subManager = subscriptionManager ?: return emptyList()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subManager.getSubscriptionIds(slotIndex)?.toList() ?: emptyList()
            } else if (hasReadPhoneStatePermission()) {
                val info = subManager.getActiveSubscriptionInfoForSimSlotIndex(slotIndex)
                if (info != null) listOf(info.subscriptionId) else emptyList()
            } else {
                emptyList()
            }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Resolves the SIM slot index for a given [subscriptionId] (API 29+),
     * or returns [SubscriptionManager.INVALID_SIM_SLOT_INDEX] if unavailable.
     */
    @SuppressLint("MissingPermission")
    fun getSlotIndexForSubscription(subscriptionId: Int): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                SubscriptionManager.getSlotIndex(subscriptionId)
            } else if (hasReadPhoneStatePermission()) {
                subscriptionManager?.getActiveSubscriptionInfo(subscriptionId)?.simSlotIndex
                    ?: SubscriptionManager.INVALID_SIM_SLOT_INDEX
            } else {
                SubscriptionManager.INVALID_SIM_SLOT_INDEX
            }
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SIM_SLOT_INDEX
        }
    }

    /**
     * Returns eSIM/accessible subscriptions that this app has carrier/manageable access to (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun getAccessibleSubscriptions(): List<SimSubscriptionData> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        val subManager = subscriptionManager ?: return emptyList()
        if (!hasReadPhoneStatePermission()) return emptyList()

        return try {
            val defaultVoiceId = SubscriptionManager.getDefaultVoiceSubscriptionId()
            val defaultSmsId = SubscriptionManager.getDefaultSmsSubscriptionId()
            val defaultDataId = SubscriptionManager.getDefaultDataSubscriptionId()
            subManager.accessibleSubscriptionInfoList.orEmpty().map { info ->
                mapSubscriptionInfo(info, defaultVoiceId, defaultSmsId, defaultDataId)
            }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Retrieves carrier-configured [SubscriptionPlan] entries for [subscriptionId] (API 28+).
     * Returns an empty list if the caller lacks carrier privileges or on older APIs.
     */
    fun getSubscriptionPlansForId(subscriptionId: Int): List<SubscriptionPlan> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        val subManager = subscriptionManager ?: return emptyList()
        return try {
            subManager.getSubscriptionPlans(subscriptionId)
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Produces a cold [Flow] that observes opportunistic subscription changes on API 29+.
     * Emits the current opportunistic list immediately and updates on changes.
     */
    @SuppressLint("MissingPermission")
    fun opportunisticSubscriptionsFlow(): Flow<List<SimSubscriptionData>> = callbackFlow {
        trySend(getSubscriptionsState().opportunisticSubscriptions)

        val subManager = subscriptionManager
        if (subManager == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !hasReadPhoneStatePermission()) {
            awaitClose { }
            return@callbackFlow
        }

        val listener = object : SubscriptionManager.OnOpportunisticSubscriptionsChangedListener() {
            override fun onOpportunisticSubscriptionsChanged() {
                trySend(getSubscriptionsState().opportunisticSubscriptions)
            }
        }

        try {
            subManager.addOnOpportunisticSubscriptionsChangedListener(context.mainExecutor, listener)
        } catch (_: SecurityException) {
            trySend(emptyList())
        } catch (_: Exception) {
        }

        awaitClose {
            try {
                subManager.removeOnOpportunisticSubscriptionsChangedListener(listener)
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolvePhoneNumber(subId: Int, info: SubscriptionInfo): String? {
        if (!hasReadPhoneNumbersPermission()) return null

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                subscriptionManager?.getPhoneNumber(subId)?.takeIf { it.isNotBlank() }
            } else {
                @Suppress("DEPRECATION")
                info.number?.takeIf { it.isNotBlank() }
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns all subscription info records including inactive ones on API 33+ ([SubscriptionManager.getAllSubscriptionInfoList]).
     */
    @SuppressLint("MissingPermission")
    fun getAllSubscriptionInfoListSafe(): List<SimSubscriptionData> {
        val subManager = subscriptionManager ?: return emptyList()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !hasReadPhoneStatePermission()) {
            return emptyList()
        }
        return try {
            val defaultVoiceId = SubscriptionManager.getDefaultVoiceSubscriptionId()
            val defaultSmsId = SubscriptionManager.getDefaultSmsSubscriptionId()
            val defaultDataId = SubscriptionManager.getDefaultDataSubscriptionId()
            subManager.allSubscriptionInfoList.map { info ->
                mapSubscriptionInfo(info, defaultVoiceId, defaultSmsId, defaultDataId)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Returns the complete active subscription info list on API 30+ ([SubscriptionManager.getCompleteActiveSubscriptionInfoList]).
     */
    @SuppressLint("MissingPermission")
    fun getCompleteActiveSubscriptionInfoListSafe(): List<SimSubscriptionData> {
        val subManager = subscriptionManager ?: return emptyList()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !hasReadPhoneStatePermission()) {
            return emptyList()
        }
        return try {
            val defaultVoiceId = SubscriptionManager.getDefaultVoiceSubscriptionId()
            val defaultSmsId = SubscriptionManager.getDefaultSmsSubscriptionId()
            val defaultDataId = SubscriptionManager.getDefaultDataSubscriptionId()
            subManager.completeActiveSubscriptionInfoList.map { info ->
                mapSubscriptionInfo(info, defaultVoiceId, defaultSmsId, defaultDataId)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Inspects [SubscriptionManager] group operations (`addSubscriptionsIntoGroup`,
     * `getSubscriptionsInGroup`, `removeSubscriptionsFromGroup`), intent action constants,
     * D2D sharing preferences (API 31+), and service capabilities (API 35+).
     */
    @SuppressLint("MissingPermission")
    fun inspectExtendedSubscriptionManager(subId: Int, groupUuid: ParcelUuid): String {
        val subManager = subscriptionManager ?: return "SubscriptionManager unavailable"
        val sb = StringBuilder()

        val allCount = getAllSubscriptionInfoListSafe().size
        val completeActiveCount = getCompleteActiveSubscriptionInfoListSafe().size
        sb.append("allSubs=$allCount, completeActive=$completeActiveCount\n")

        sb.append(
            "Actions: ${SubscriptionManager.ACTION_DEFAULT_SMS_SUBSCRIPTION_CHANGED}, " +
                "${SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED}, " +
                "${SubscriptionManager.ACTION_MANAGE_SUBSCRIPTION_PLANS}, " +
                "${SubscriptionManager.ACTION_REFRESH_SUBSCRIPTION_PLANS}\n"
        )
        sb.append(
            "Extras: ${SubscriptionManager.EXTRA_SLOT_INDEX}, ${SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX}\n"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            try {
                subManager.addSubscriptionsIntoGroup(listOf(subId), groupUuid)
                val inGroup = subManager.getSubscriptionsInGroup(groupUuid).size
                subManager.removeSubscriptionsFromGroup(listOf(subId), groupUuid)
                sb.append("Group ops OK (inGroup=$inGroup)\n")
            } catch (e: Exception) {
                sb.append("Group ops restricted: ${e.javaClass.simpleName}\n")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            try {
                val pref = subManager.getDeviceToDeviceStatusSharingPreference(subId)
                val contacts = subManager.getDeviceToDeviceStatusSharingContacts(subId).size
                val prefLabel = when (pref) {
                    SubscriptionManager.D2D_SHARING_ALL -> "D2D_SHARING_ALL"
                    SubscriptionManager.D2D_SHARING_ALL_CONTACTS -> "D2D_SHARING_ALL_CONTACTS"
                    SubscriptionManager.D2D_SHARING_SELECTED_CONTACTS -> "D2D_SHARING_SELECTED_CONTACTS"
                    else -> "D2D_SHARING_DISABLED"
                }
                sb.append(
                    "D2D: $prefLabel, contacts=$contacts " +
                        "(keys: ${SubscriptionManager.D2D_STATUS_SHARING}, ${SubscriptionManager.D2D_STATUS_SHARING_SELECTED_CONTACTS})\n"
                )
            } catch (e: Exception) {
                sb.append("D2D restricted: ${e.javaClass.simpleName}\n")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sb.append(
                "NumberSources: CARRIER=${SubscriptionManager.PHONE_NUMBER_SOURCE_CARRIER}, " +
                    "IMS=${SubscriptionManager.PHONE_NUMBER_SOURCE_IMS}, " +
                    "UICC=${SubscriptionManager.PHONE_NUMBER_SOURCE_UICC}\n"
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            sb.append(
                "ServiceCaps: VOICE=${SubscriptionManager.SERVICE_CAPABILITY_VOICE}, " +
                    "SMS=${SubscriptionManager.SERVICE_CAPABILITY_SMS}, " +
                    "DATA=${SubscriptionManager.SERVICE_CAPABILITY_DATA}"
            )
        }
        return sb.toString().trim()
    }

    /**
     * Exercises carrier/privileged [SubscriptionManager] mutation APIs:
     * [SubscriptionManager.switchToSubscription] (API 31+),
     * [SubscriptionManager.setSubscriptionPlans] (API 28+),
     * [SubscriptionManager.setSubscriptionOverrideUnmetered] (API 28+), and
     * [SubscriptionManager.setCarrierPhoneNumber] (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun manageSubscriptionOverridesAndNumber(
        subId: Int,
        plans: List<SubscriptionPlan>,
        callbackIntent: PendingIntent
    ): String {
        val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            ?: return "SubscriptionManager unavailable"
        val sb = StringBuilder()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                @Suppress("DEPRECATION")
                subManager.setSubscriptionPlans(subId, plans)
                sb.append("setSubscriptionPlans: OK\n")
            } catch (t: Throwable) {
                sb.append("setSubscriptionPlans: ${t.javaClass.simpleName}\n")
            }
            try {
                subManager.setSubscriptionOverrideUnmetered(subId, true, 60_000L)
                sb.append("setSubscriptionOverrideUnmetered: OK\n")
            } catch (t: Throwable) {
                sb.append("setSubscriptionOverrideUnmetered: ${t.javaClass.simpleName}\n")
            }
            try {
                subManager.setSubscriptionOverrideCongested(subId, true, 60_000L)
                sb.append("setSubscriptionOverrideCongested(28): OK\n")
            } catch (t: Throwable) {
                sb.append("setSubscriptionOverrideCongested(28): ${t.javaClass.simpleName}\n")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                subManager.setSubscriptionOverrideCongested(
                    subId,
                    true,
                    intArrayOf(TelephonyManager.NETWORK_TYPE_LTE),
                    60_000L
                )
                sb.append("setSubscriptionOverrideCongested(31): OK\n")
            } catch (t: Throwable) {
                sb.append("setSubscriptionOverrideCongested(31): ${t.javaClass.simpleName}\n")
            }
            try {
                subManager.setDeviceToDeviceStatusSharingPreference(
                    subId,
                    SubscriptionManager.D2D_SHARING_DISABLED
                )
                sb.append("setDeviceToDeviceStatusSharingPreference: OK\n")
            } catch (t: Throwable) {
                sb.append("setDeviceToDeviceStatusSharingPreference: ${t.javaClass.simpleName}\n")
            }
            try {
                subManager.setDeviceToDeviceStatusSharingContacts(subId, emptyList())
                sb.append("setDeviceToDeviceStatusSharingContacts: OK\n")
            } catch (t: Throwable) {
                sb.append("setDeviceToDeviceStatusSharingContacts: ${t.javaClass.simpleName}\n")
            }
            try {
                @Suppress("DEPRECATION")
                subManager.switchToSubscription(subId, callbackIntent)
                sb.append("switchToSubscription: dispatched\n")
            } catch (t: Throwable) {
                sb.append("switchToSubscription: ${t.javaClass.simpleName}\n")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                subManager.setCarrierPhoneNumber(subId, "+15550109999")
                sb.append("setCarrierPhoneNumber: OK")
            } catch (t: Throwable) {
                sb.append("setCarrierPhoneNumber: ${t.javaClass.simpleName}")
            }
        }
        return sb.toString().trim().ifEmpty { "Requires API 28+" }
    }
}
