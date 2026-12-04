package com.example.droidsample.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager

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
 */
data class SmsPduDiagnostics(
    val format: String,
    val tpLayerLength: Int,
    val messageClass: String,
    val protocolIdentifier: Int,
    val status: Int,
    val statusOnIcc: Int,
    val indexOnIcc: Int,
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
            recipientAddress = msg.recipientAddress,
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

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02X".format(it) }
}
