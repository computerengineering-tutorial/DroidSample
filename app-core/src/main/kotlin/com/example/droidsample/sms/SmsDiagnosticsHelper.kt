package com.example.droidsample.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors

/**
 * Snapshot of carrier MMS/SMS configuration values extracted from [SmsManager.getCarrierConfigValues].
 */
data class SmsCarrierConfig(
    val mmsEnabled: Boolean,
    val maxMessageSizeBytes: Int,
    val maxImageWidth: Int,
    val maxImageHeight: Int,
    val recipientLimit: Int,
    val groupMmsEnabled: Boolean,
    val multipartSmsEnabled: Boolean,
    val smsToMmsTextLengthThreshold: Int,
    val smsToMmsTextThreshold: Int,
    val smsDeliveryReportEnabled: Boolean,
    val mmsDeliveryReportEnabled: Boolean,
    val mmsReadReportEnabled: Boolean,
    val allowAttachAudio: Boolean,
    val subjectMaxLength: Int,
    val aliasEnabled: Boolean,
    val notifyWapMmscEnabled: Boolean,
    val sendMultipartAsSeparate: Boolean,
    val supportMmsContentDisposition: Boolean,
    val userAgent: String?,
    val uaProfUrl: String?,
    val emailGatewayNumber: String?
)

/**
 * Runtime diagnostics for an [SmsManager] instance, including subscription ID,
 * SMSC address, ICC/SIM SMS capacity, and carrier config values.
 */
data class SmsManagerDiagnostics(
    val hasTelephonyHardware: Boolean,
    val subscriptionId: Int,
    val smscAddress: String?,
    val smsCapacityOnIcc: Int?,
    val carrierConfig: SmsCarrierConfig?
)

/**
 * Detailed PDU-level diagnostics decoded from an [SmsMessage].
 *
 * @property format PDU format (`3gpp` or `3gpp2`).
 * @property tpLayerLength TPDU layer length in bytes.
 * @property messageClass Decoded SMS message class.
 * @property protocolIdentifier TP-PID value.
 * @property status Status value from the message.
 * @property statusOnIcc Status on ICC/SIM.
 * @property indexOnIcc Index on ICC/SIM.
 * @property statusOnSim Legacy SIM status from [SmsMessage.getStatusOnSim].
 * @property indexOnSim Legacy SIM index from [SmsMessage.getIndexOnSim].
 * @property isReplace Whether this is a replace-type SMS.
 * @property isReplyPathPresent Whether TP-Reply-Path is set.
 * @property isStatusReport Whether this is an SMS status report.
 * @property isCphsMwi Whether this is a CPHS MWI message.
 * @property isMwiSet Whether MWI set flag is active.
 * @property isMwiClear Whether MWI clear flag is active.
 * @property isMwiDontStore Whether MWI don't-store flag is active.
 * @property isEmail Whether the message is an email-over-SMS.
 * @property emailFrom Decoded email sender, if any.
 * @property emailBody Decoded email body, if any.
 * @property pseudoSubject Pseudo-subject, if any.
 * @property originatingAddress Sender address.
 * @property recipientAddress Recipient address.
 * @property serviceCenterAddress SMSC address.
 * @property messageBody Decoded message body.
 * @property userDataSizeBytes User data byte length.
 * @property pduSizeBytes Total raw PDU byte length.
 */
data class SmsPduDiagnostics(
    val format: String,
    val tpLayerLength: Int,
    val messageClass: String,
    val protocolIdentifier: Int,
    val status: Int,
    val statusOnIcc: Int,
    val indexOnIcc: Int,
    val statusOnSim: Int,
    val indexOnSim: Int,
    val isReplace: Boolean,
    val isReplyPathPresent: Boolean,
    val isStatusReport: Boolean,
    val isCphsMwi: Boolean,
    val isMwiSet: Boolean,
    val isMwiClear: Boolean,
    val isMwiDontStore: Boolean,
    val isEmail: Boolean,
    val emailFrom: String?,
    val emailBody: String?,
    val pseudoSubject: String?,
    val originatingAddress: String?,
    val recipientAddress: String?,
    val serviceCenterAddress: String?,
    val messageBody: String?,
    val userDataSizeBytes: Int,
    val pduSizeBytes: Int
)

/**
 * Preview of an encoded outgoing SMS PDU generated via [SmsMessage.getSubmitPdu].
 */
data class SubmitPduPreview(
    val encodedScAddressHex: String,
    val encodedMessageHex: String,
    val tpLayerLength: Int
)

/**
 * Deep inspection snapshot of a single [SubscriptionInfo] (API 24–35+).
 *
 * @property subscriptionId Subscription ID.
 * @property simSlotIndex Physical SIM slot index.
 * @property displayName User-visible subscription display name.
 * @property carrierName Carrier name.
 * @property cardId UICC card ID (API 29+), or `null` if unavailable.
 * @property carrierId Carrier ID (API 29+), or `null` if unavailable.
 * @property countryIso ISO country code.
 * @property mccString Mobile Country Code string (API 29+).
 * @property mncString Mobile Network Code string (API 29+).
 * @property dataRoaming Data roaming state flag.
 * @property portIndex Physical SIM port index (API 33+).
 * @property subscriptionType Subscription type (API 29+).
 * @property usageSetting Subscription usage setting (API 33+).
 * @property serviceCapabilities Set of service capabilities (API 35+).
 * @property isEmbedded Whether this is an eSIM/embedded subscription (API 28+).
 * @property isOpportunistic Whether this is an opportunistic subscription (API 29+).
 * @property isOnlyNonTerrestrialNetwork Whether this subscription is NTN-only (API 35+).
 * @property isNetworkRoaming Whether the subscription is currently roaming.
 * @property hasIconBitmap Whether [SubscriptionInfo.createIconBitmap] produced an icon.
 */
data class SubscriptionDeepSnapshot(
    val subscriptionId: Int,
    val simSlotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val cardId: Int?,
    val carrierId: Int?,
    val countryIso: String,
    val mccString: String?,
    val mncString: String?,
    val dataRoaming: Int,
    val portIndex: Int?,
    val subscriptionType: Int?,
    val usageSetting: Int?,
    val serviceCapabilities: Set<Int>,
    val isEmbedded: Boolean,
    val isOpportunistic: Boolean,
    val isOnlyNonTerrestrialNetwork: Boolean,
    val isNetworkRoaming: Boolean,
    val hasIconBitmap: Boolean,
)

/**
 * Overview of [SubscriptionManager] state and active [SubscriptionInfo] entries.
 *
 * @property activeCount Number of currently active subscriptions.
 * @property activeCountMax Maximum supported active subscriptions.
 * @property defaultDataSubId Default data subscription ID.
 * @property defaultVoiceSubId Default voice subscription ID.
 * @property activeDataSubId Active data subscription ID (API 30+).
 * @property defaultSubValid Whether the default SMS subscription ID is valid (API 29+).
 * @property subscriptions Detailed snapshots of active subscriptions.
 * @property permissionDenied Whether `READ_PHONE_STATE` was denied.
 */
data class SubscriptionManagerOverview(
    val activeCount: Int,
    val activeCountMax: Int,
    val defaultDataSubId: Int,
    val defaultVoiceSubId: Int,
    val activeDataSubId: Int,
    val defaultSubValid: Boolean,
    val subscriptions: List<SubscriptionDeepSnapshot>,
    val permissionDenied: Boolean,
)

/**
 * Diagnostic helper for exploring [SmsManager] carrier configuration, SMSC/ICC state,
 * app-specific verification tokens, PDU inspection, and MMS error reporting.
 */
class SmsDiagnosticsHelper(private val context: Context) {

    /**
     * Returns true if the device advertises cellular telephony hardware.
     */
    fun hasTelephonyHardware(): Boolean {
        val pm = context.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }

    /**
     * Resolves an [SmsManager] for [subscriptionId] (or the default subscription when null).
     */
    fun resolveSmsManager(subscriptionId: Int? = null): SmsManager {
        val baseManager = context.getSystemService(SmsManager::class.java)
            ?: @Suppress("DEPRECATION") SmsManager.getDefault()

        return if (subscriptionId != null && subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                baseManager.createForSubscriptionId(subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            }
        } else {
            baseManager
        }
    }

    /**
     * Collects [SmsManager] diagnostics including subscription ID, SMSC address (API 30+),
     * SIM/ICC SMS capacity (API 31+), and [SmsManager.getCarrierConfigValues].
     * Gracefully handles missing hardware or [SecurityException] when privileged permissions are absent.
     */
    fun inspectManagerState(subscriptionId: Int? = null): SmsManagerDiagnostics {
        val hasHardware = hasTelephonyHardware()
        val smsManager = resolveSmsManager(subscriptionId)
        val resolvedSubId = smsManager.subscriptionId

        val smscAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                smsManager.smscAddress
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val iccCapacity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                smsManager.smsCapacityOnIcc
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val carrierConfig = try {
            parseCarrierConfig(smsManager.carrierConfigValues)
        } catch (_: Exception) {
            null
        }

        return SmsManagerDiagnostics(
            hasTelephonyHardware = hasHardware,
            subscriptionId = resolvedSubId,
            smscAddress = smscAddress,
            smsCapacityOnIcc = iccCapacity,
            carrierConfig = carrierConfig
        )
    }

    /**
     * Parses a [Bundle] returned by [SmsManager.getCarrierConfigValues] into [SmsCarrierConfig].
     */
    fun parseCarrierConfig(bundle: Bundle?): SmsCarrierConfig? {
        if (bundle == null) return null
        return SmsCarrierConfig(
            mmsEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_MMS_ENABLED, true),
            maxMessageSizeBytes = bundle.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 307200),
            maxImageWidth = bundle.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_WIDTH, 640),
            maxImageHeight = bundle.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_HEIGHT, 480),
            recipientLimit = bundle.getInt(SmsManager.MMS_CONFIG_RECIPIENT_LIMIT, Int.MAX_VALUE),
            groupMmsEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_GROUP_MMS_ENABLED, true),
            multipartSmsEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_MULTIPART_SMS_ENABLED, true),
            smsToMmsTextLengthThreshold = bundle.getInt(SmsManager.MMS_CONFIG_SMS_TO_MMS_TEXT_LENGTH_THRESHOLD, -1),
            smsToMmsTextThreshold = bundle.getInt(SmsManager.MMS_CONFIG_SMS_TO_MMS_TEXT_THRESHOLD, -1),
            smsDeliveryReportEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_SMS_DELIVERY_REPORT_ENABLED, false),
            mmsDeliveryReportEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_MMS_DELIVERY_REPORT_ENABLED, false),
            mmsReadReportEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_MMS_READ_REPORT_ENABLED, false),
            allowAttachAudio = bundle.getBoolean(SmsManager.MMS_CONFIG_ALLOW_ATTACH_AUDIO, true),
            subjectMaxLength = bundle.getInt(SmsManager.MMS_CONFIG_SUBJECT_MAX_LENGTH, 40),
            aliasEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_ALIAS_ENABLED, false),
            notifyWapMmscEnabled = bundle.getBoolean(SmsManager.MMS_CONFIG_NOTIFY_WAP_MMSC_ENABLED, false),
            sendMultipartAsSeparate = bundle.getBoolean(
                SmsManager.MMS_CONFIG_SEND_MULTIPART_SMS_AS_SEPARATE_MESSAGES,
                false
            ),
            supportMmsContentDisposition = bundle.getBoolean(
                SmsManager.MMS_CONFIG_SUPPORT_MMS_CONTENT_DISPOSITION,
                true
            ),
            userAgent = bundle.getString(SmsManager.MMS_CONFIG_USER_AGENT),
            uaProfUrl = bundle.getString(SmsManager.MMS_CONFIG_UA_PROF_URL),
            emailGatewayNumber = bundle.getString(SmsManager.MMS_CONFIG_EMAIL_GATEWAY_NUMBER)
        )
    }

    /**
     * Updates the SMSC address on the active SIM/subscription via [SmsManager.setSmscAddress] (API 30+).
     * Requires carrier privileges or `MODIFY_PHONE_STATE`.
     */
    fun updateSmscAddress(
        smscAddress: String,
        subscriptionId: Int? = null
    ): Result<Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("setSmscAddress requires API 30+"))
        }
        if (smscAddress.isBlank()) {
            return Result.failure(IllegalArgumentException("SMSC address cannot be blank"))
        }
        return try {
            val smsManager = resolveSmsManager(subscriptionId)
            Result.success(smsManager.setSmscAddress(smscAddress))
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Generates a one-time app-specific SMS verification token using [SmsManager.createAppSpecificSmsToken]
     * (API 26+) or [SmsManager.createAppSpecificSmsTokenWithPackageInfo] (API 29+ when [prefixes] is provided).
     *
     * @param callbackIntent PendingIntent invoked by the platform when a matching SMS arrives.
     * @param prefixes Optional comma-separated sender prefix filter (used on API 29+).
     * @param subscriptionId Optional SIM subscription ID.
     */
    fun createVerificationToken(
        callbackIntent: PendingIntent,
        prefixes: String? = null,
        subscriptionId: Int? = null
    ): Result<String?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("createAppSpecificSmsToken requires API 26+"))
        }
        if (!hasTelephonyHardware()) {
            return Result.failure(IllegalStateException("Device lacks telephony hardware"))
        }
        return try {
            val smsManager = resolveSmsManager(subscriptionId)
            val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && prefixes != null) {
                smsManager.createAppSpecificSmsTokenWithPackageInfo(prefixes, callbackIntent)
            } else {
                smsManager.createAppSpecificSmsToken(callbackIntent)
            }
            Result.success(token)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Injects a raw incoming SMS PDU into the Android telephony framework via [SmsManager.injectSmsPdu].
     * Requires carrier privileges or system permissions.
     */
    fun injectIncomingPdu(
        pduBytes: ByteArray,
        format: String = SmsMessage.FORMAT_3GPP,
        receivedIntent: PendingIntent? = null,
        subscriptionId: Int? = null
    ): Result<Unit> {
        if (pduBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("PDU bytes cannot be empty"))
        }
        return try {
            val smsManager = resolveSmsManager(subscriptionId)
            smsManager.injectSmsPdu(pduBytes, format, receivedIntent)
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Decodes a raw SMS PDU byte array into detailed [SmsPduDiagnostics] using [SmsMessage.createFromPdu].
     *
     * @param pduBytes Raw PDU bytes.
     * @param format [SmsMessage.FORMAT_3GPP] or [SmsMessage.FORMAT_3GPP2].
     */
    fun inspectPdu(
        pduBytes: ByteArray,
        format: String = SmsMessage.FORMAT_3GPP
    ): SmsPduDiagnostics? {
        if (pduBytes.isEmpty()) return null
        val msg = try {
            SmsMessage.createFromPdu(pduBytes, format)
        } catch (_: Exception) {
            null
        } ?: return null

        val pduHex = pduBytes.toHexString()
        val tpLength = try {
            SmsMessage.getTPLayerLengthForPDU(pduHex)
        } catch (_: Exception) {
            0
        }

        return SmsPduDiagnostics(
            format = format,
            tpLayerLength = tpLength,
            messageClass = msg.messageClass?.name ?: SmsMessage.MessageClass.UNKNOWN.name,
            protocolIdentifier = msg.protocolIdentifier,
            status = msg.status,
            statusOnIcc = msg.statusOnIcc,
            indexOnIcc = msg.indexOnIcc,
            statusOnSim = msg.statusOnIcc,
            indexOnSim = msg.indexOnIcc,
            isReplace = msg.isReplace,
            isReplyPathPresent = msg.isReplyPathPresent,
            isStatusReport = msg.isStatusReportMessage,
            isCphsMwi = msg.isCphsMwiMessage,
            isMwiSet = msg.isMWISetMessage,
            isMwiClear = msg.isMWIClearMessage,
            isMwiDontStore = msg.isMwiDontStore,
            isEmail = msg.isEmail,
            emailFrom = msg.emailFrom,
            emailBody = msg.emailBody,
            pseudoSubject = msg.pseudoSubject,
            originatingAddress = msg.displayOriginatingAddress ?: msg.originatingAddress,
            recipientAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                msg.recipientAddress
            } else {
                null
            },
            serviceCenterAddress = msg.serviceCenterAddress,
            messageBody = msg.displayMessageBody ?: msg.messageBody,
            userDataSizeBytes = msg.userData?.size ?: 0,
            pduSizeBytes = msg.pdu?.size ?: pduBytes.size
        )
    }

    /**
     * Builds an encoded outgoing text SubmitPdu preview via [SmsMessage.getSubmitPdu].
     */
    fun buildSubmitPduPreview(
        destinationAddress: String,
        message: String,
        scAddress: String? = null,
        statusReportRequested: Boolean = true
    ): SubmitPduPreview? {
        if (destinationAddress.isBlank() || message.isEmpty()) return null
        val submitPdu = try {
            SmsMessage.getSubmitPdu(scAddress, destinationAddress, message, statusReportRequested)
        } catch (_: Exception) {
            null
        }
        return toSubmitPduPreview(submitPdu)
    }

    /**
     * Builds an encoded outgoing binary data SubmitPdu preview via [SmsMessage.getSubmitPdu].
     */
    fun buildDataSubmitPduPreview(
        destinationAddress: String,
        destinationPort: Short,
        data: ByteArray,
        scAddress: String? = null,
        statusReportRequested: Boolean = false
    ): SubmitPduPreview? {
        if (destinationAddress.isBlank() || data.isEmpty()) return null
        val submitPdu = try {
            SmsMessage.getSubmitPdu(
                scAddress,
                destinationAddress,
                destinationPort,
                data,
                statusReportRequested
            )
        } catch (_: Exception) {
            null
        }
        return toSubmitPduPreview(submitPdu)
    }

    private fun toSubmitPduPreview(submitPdu: SmsMessage.SubmitPdu?): SubmitPduPreview? {
        if (submitPdu == null) return null
        val encodedMessageHex = submitPdu.encodedMessage?.toHexString().orEmpty()
        val tpLength = if (encodedMessageHex.isNotEmpty()) {
            try {
                SmsMessage.getTPLayerLengthForPDU(encodedMessageHex)
            } catch (_: Exception) {
                0
            }
        } else {
            0
        }

        return SubmitPduPreview(
            encodedScAddressHex = submitPdu.encodedScAddress?.toHexString().orEmpty(),
            encodedMessageHex = encodedMessageHex,
            tpLayerLength = tpLength
        )
    }

    /**
     * Extracts MMS error details and HTTP status from an [SmsManager] MMS result [Intent].
     */
    fun extractMmsResultSummary(resultCode: Int, intent: Intent?): String {
        val httpStatus = intent?.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, -1) ?: -1
        val mmsDataSize = intent?.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)?.size ?: 0
        val errorLabel = describeMmsError(resultCode)
        return buildString {
            append(errorLabel)
            if (httpStatus != -1) {
                append(" (HTTP $httpStatus)")
            }
            if (mmsDataSize > 0) {
                append(" [${mmsDataSize}B data]")
            }
        }
    }

    /**
     * Maps [SmsManager] `MMS_ERROR_*` result codes to human-readable descriptions.
     */
    fun describeMmsError(errorCode: Int): String = when (errorCode) {
        SmsManager.MMS_ERROR_UNSPECIFIED -> "MMS error: Unspecified"
        SmsManager.MMS_ERROR_INVALID_APN -> "MMS error: Invalid APN"
        SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS -> "MMS error: Unable to connect to MMSC"
        SmsManager.MMS_ERROR_HTTP_FAILURE -> "MMS error: HTTP failure"
        SmsManager.MMS_ERROR_IO_ERROR -> "MMS error: I/O error"
        SmsManager.MMS_ERROR_RETRY -> "MMS error: Retry suggested"
        SmsManager.MMS_ERROR_CONFIGURATION_ERROR -> "MMS error: Configuration error"
        SmsManager.MMS_ERROR_NO_DATA_NETWORK -> "MMS error: No data network"
        SmsManager.MMS_ERROR_DATA_DISABLED -> "MMS error: Mobile data disabled"
        SmsManager.MMS_ERROR_INACTIVE_SUBSCRIPTION -> "MMS error: Inactive subscription"
        SmsManager.MMS_ERROR_INVALID_SUBSCRIPTION_ID -> "MMS error: Invalid subscription ID"
        SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER -> "MMS error: Disabled by carrier"
        else -> "MMS result code: $errorCode"
    }

    /**
     * Maps [SmsManager] `RESULT_ERROR_*` SMS dispatch result codes to human-readable descriptions.
     */
    fun describeSmsResultCode(resultCode: Int): String = when (resultCode) {
        SmsManager.RESULT_ERROR_NONE -> "RESULT_ERROR_NONE (Success)"
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "RESULT_ERROR_GENERIC_FAILURE"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "RESULT_ERROR_RADIO_OFF"
        SmsManager.RESULT_ERROR_NULL_PDU -> "RESULT_ERROR_NULL_PDU"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "RESULT_ERROR_NO_SERVICE"
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "RESULT_ERROR_LIMIT_EXCEEDED"
        SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE -> "RESULT_ERROR_FDN_CHECK_FAILURE"
        SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "RESULT_ERROR_SHORT_CODE_NOT_ALLOWED"
        SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED"
        else -> "SMS result code: $resultCode"
    }

    /**
     * Queries [SubscriptionManager] and builds a [SubscriptionManagerOverview] with deep
     * [SubscriptionInfo] metadata, handling missing `READ_PHONE_STATE` permission gracefully.
     */
    @Suppress("MissingPermission")
    fun inspectSubscriptions(): SubscriptionManagerOverview {
        val subMgr = context.getSystemService(SubscriptionManager::class.java)
            ?: return SubscriptionManagerOverview(
                activeCount = 0,
                activeCountMax = 0,
                defaultDataSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                defaultVoiceSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                activeDataSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                defaultSubValid = false,
                subscriptions = emptyList(),
                permissionDenied = false,
            )

        val defaultData = SubscriptionManager.getDefaultDataSubscriptionId()
        val defaultVoice = SubscriptionManager.getDefaultVoiceSubscriptionId()
        val activeData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            SubscriptionManager.getActiveDataSubscriptionId()
        } else {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        val defaultSmsSub = SmsManager.getDefaultSmsSubscriptionId()
        val defaultValid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            SubscriptionManager.isValidSubscriptionId(defaultSmsSub)
        } else {
            defaultSmsSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }

        return try {
            val activeCount = subMgr.activeSubscriptionInfoCount
            val activeMax = subMgr.activeSubscriptionInfoCountMax
            val slot0Info = subMgr.getActiveSubscriptionInfoForSimSlotIndex(0)
            val defaultInfo = subMgr.getActiveSubscriptionInfo(defaultSmsSub)
            val list = subMgr.activeSubscriptionInfoList.orEmpty()
                .ifEmpty { listOfNotNull(defaultInfo, slot0Info).distinctBy { it.subscriptionId } }

            val snapshots = list.map { info -> buildSubscriptionSnapshot(subMgr, info) }
            SubscriptionManagerOverview(
                activeCount = activeCount,
                activeCountMax = activeMax,
                defaultDataSubId = defaultData,
                defaultVoiceSubId = defaultVoice,
                activeDataSubId = activeData,
                defaultSubValid = defaultValid,
                subscriptions = snapshots,
                permissionDenied = false,
            )
        } catch (_: SecurityException) {
            SubscriptionManagerOverview(
                activeCount = 0,
                activeCountMax = runCatching { subMgr.activeSubscriptionInfoCountMax }.getOrDefault(0),
                defaultDataSubId = defaultData,
                defaultVoiceSubId = defaultVoice,
                activeDataSubId = activeData,
                defaultSubValid = defaultValid,
                subscriptions = emptyList(),
                permissionDenied = true,
            )
        }
    }

    /**
     * Registers a [SubscriptionManager.OnSubscriptionsChangedListener] and returns a handle
     * to unregister it cleanly.
     */
    fun registerSubscriptionListener(
        onChanged: () -> Unit,
    ): SubscriptionManager.OnSubscriptionsChangedListener? {
        val subMgr = context.getSystemService(SubscriptionManager::class.java) ?: return null
        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                onChanged()
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                subMgr.addOnSubscriptionsChangedListener(Executors.newSingleThreadExecutor(), listener)
            } else {
                @Suppress("DEPRECATION")
                subMgr.addOnSubscriptionsChangedListener(listener)
            }
        }
        return listener
    }

    /**
     * Unregisters a previously registered [SubscriptionManager.OnSubscriptionsChangedListener].
     */
    fun unregisterSubscriptionListener(
        listener: SubscriptionManager.OnSubscriptionsChangedListener?,
    ) {
        if (listener == null) return
        val subMgr = context.getSystemService(SubscriptionManager::class.java) ?: return
        runCatching { subMgr.removeOnSubscriptionsChangedListener(listener) }
    }

    /**
     * Probes [SmsManager.getSmsMessagesForFinancialApp] (API 29+) and invokes [onResult]
     * with the resulting row count or permission/API status message.
     */
    fun queryFinancialSmsMessages(
        subscriptionId: Int? = null,
        onResult: (String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onResult("getSmsMessagesForFinancialApp requires Android 10 (API 29+).")
            return
        }
        queryFinancialSmsInternal(subscriptionId, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryFinancialSmsInternal(
        subscriptionId: Int?,
        onResult: (String) -> Unit,
    ) {
        val smsManager = resolveSmsManager(subscriptionId)
        val executor = Executors.newSingleThreadExecutor()
        try {
            smsManager.getSmsMessagesForFinancialApp(
                Bundle(),
                executor,
                object : SmsManager.FinancialSmsCallback() {
                    override fun onFinancialSmsMessages(msgs: android.database.CursorWindow?) {
                        val count = msgs?.numRows ?: 0
                        msgs?.close()
                        onResult("Financial SMS cursor returned $count message(s).")
                    }
                },
            )
        } catch (e: SecurityException) {
            onResult("Restricted (SMS_FINANCIAL_TRANSACTIONS permission required): ${e.message}")
        } catch (e: Exception) {
            onResult("Failed: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun buildSubscriptionSnapshot(
        subMgr: SubscriptionManager,
        info: SubscriptionInfo,
    ): SubscriptionDeepSnapshot {
        val isEmbedded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.isEmbedded else false
        val isOpp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isOpportunistic else false
        val cardId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.cardId else null
        val carrierId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.carrierId else null
        val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.mccString else null
        val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.mncString else null
        val subType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.subscriptionType else null
        val portIndex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) info.portIndex else null
        val usageSetting = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) info.usageSetting else null
        val capabilities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            info.serviceCapabilities
        } else {
            emptySet()
        }
        val ntnOnly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            info.isOnlyNonTerrestrialNetwork
        } else {
            false
        }
        val roaming = runCatching { subMgr.isNetworkRoaming(info.subscriptionId) }.getOrDefault(false)
        val hasIcon = runCatching { info.createIconBitmap(context) != null }.getOrDefault(false)

        return SubscriptionDeepSnapshot(
            subscriptionId = info.subscriptionId,
            simSlotIndex = info.simSlotIndex,
            displayName = info.displayName?.toString().orEmpty(),
            carrierName = info.carrierName?.toString().orEmpty(),
            cardId = cardId,
            carrierId = carrierId,
            countryIso = info.countryIso.orEmpty(),
            mccString = mcc,
            mncString = mnc,
            dataRoaming = info.dataRoaming,
            portIndex = portIndex,
            subscriptionType = subType,
            usageSetting = usageSetting,
            serviceCapabilities = capabilities,
            isEmbedded = isEmbedded,
            isOpportunistic = isOpp,
            isOnlyNonTerrestrialNetwork = ntnOnly,
            isNetworkRoaming = roaming,
            hasIconBitmap = hasIcon,
        )
    }

    /**
     * Calculates SMS segment metrics using [SmsMessage.calculateLength] (String, Boolean) and
     * inspects [SmsMessage.MessageClass] enum helpers (`values()` and `valueOf("CLASS_1")`).
     */
    fun inspectSmsLengthAndMessageClasses(
        messageBody: String,
        use7bitOnly: Boolean = false
    ): String {
        val metrics = try {
            SmsMessage.calculateLength(messageBody, use7bitOnly)
        } catch (_: Throwable) {
            intArrayOf(0, 0, 0, 0)
        }
        val allClasses = SmsMessage.MessageClass.values().joinToString(",") { it.name }
        val class1 = SmsMessage.MessageClass.valueOf("CLASS_1").name
        return "metrics=${metrics.joinToString(",")}, classes=[$allClasses], lookup=$class1"
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02X".format(it) }
}
