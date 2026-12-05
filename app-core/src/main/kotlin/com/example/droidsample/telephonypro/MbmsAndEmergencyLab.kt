package com.example.droidsample.telephonypro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.MbmsDownloadSession
import android.telephony.MbmsStreamingSession
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.telephony.emergency.EmergencyNumber
import android.telephony.mbms.DownloadRequest
import android.telephony.mbms.FileInfo
import android.telephony.mbms.MbmsDownloadSessionCallback
import android.telephony.mbms.MbmsStreamingSessionCallback
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Snapshot of a single [EmergencyNumber] entry returned by [TelephonyManager.getEmergencyNumberList].
 */
data class EmergencyNumberEntry(
    val categoryKey: Int,
    val number: String,
    val countryIso: String,
    val mnc: String,
    val routingLabel: String,
    val categories: List<String>,
    val sources: List<String>,
    val urns: List<String>
)

/**
 * Result of inspecting device emergency numbers via [TelephonyManager.getEmergencyNumberList].
 */
data class EmergencyNumberInspectionResult(
    val entries: List<EmergencyNumberEntry>,
    val errorMessage: String? = null
)

/**
 * Snapshot of [MbmsDownloadSession], [MbmsStreamingSession], and [DownloadRequest] capabilities.
 */
data class MbmsConfigSnapshot(
    val isApi28Supported: Boolean,
    val maxServiceAnnouncementSizeBytes: Int?,
    val maxAppIntentSizeBytes: Int?,
    val maxDestinationUriSizeBytes: Int?,
    val downloadSessionStatus: String,
    val streamingSessionStatus: String
)

/**
 * Preview of a built and serialized [DownloadRequest].
 */
data class MbmsDownloadRequestPreview(
    val fileServiceId: String,
    val sourceUri: String,
    val destinationUri: String,
    val subscriptionId: Int,
    val serializedByteCount: Int,
    val roundTripVerified: Boolean,
    val errorMessage: String? = null
)

/**
 * Inspects [EmergencyNumber] lists (API 29+) and provides a safe [MbmsDownloadSession],
 * [MbmsStreamingSession], [DownloadRequest], and [FileInfo] capability & config lab (API 28+).
 */
class MbmsAndEmergencyLab(private val context: Context) {

    private val telephonyManager: TelephonyManager? =
        context.getSystemService(TelephonyManager::class.java)

    /**
     * Queries [TelephonyManager.getEmergencyNumberList] on API 29+ and decodes categories,
     * sources, routing, and URNs for each [EmergencyNumber].
     */
    @SuppressLint("MissingPermission")
    fun inspectEmergencyNumbers(): EmergencyNumberInspectionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return EmergencyNumberInspectionResult(
                entries = emptyList(),
                errorMessage = "TelephonyManager.getEmergencyNumberList() requires Android 10 (API 29+)."
            )
        }
        val tm = telephonyManager ?: return EmergencyNumberInspectionResult(
            entries = emptyList(),
            errorMessage = "TelephonyManager is unavailable on this device."
        )
        if (!hasReadPhoneStatePermission()) {
            return EmergencyNumberInspectionResult(
                entries = emptyList(),
                errorMessage = "READ_PHONE_STATE permission is required to read emergency number lists."
            )
        }
        return inspectEmergencyNumbersApi29(tm)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun inspectEmergencyNumbersApi29(tm: TelephonyManager): EmergencyNumberInspectionResult {
        return try {
            val map: Map<Int, List<EmergencyNumber>> = tm.emergencyNumberList
            val entries = map.entries.flatMap { (categoryKey, list) ->
                list.map { item ->
                    EmergencyNumberEntry(
                        categoryKey = categoryKey,
                        number = item.number,
                        countryIso = item.countryIso.ifBlank { "N/A" },
                        mnc = item.mnc.ifBlank { "N/A" },
                        routingLabel = decodeRouting(item.emergencyCallRouting),
                        categories = item.emergencyServiceCategories.map(::decodeServiceCategory),
                        sources = item.emergencyNumberSources.map(::decodeSource),
                        urns = item.emergencyUrns
                    )
                }
            }
            EmergencyNumberInspectionResult(entries = entries)
        } catch (se: SecurityException) {
            EmergencyNumberInspectionResult(
                entries = emptyList(),
                errorMessage = "SecurityException: ${se.message ?: "Missing permission"}"
            )
        } catch (t: Throwable) {
            EmergencyNumberInspectionResult(
                entries = emptyList(),
                errorMessage = "getEmergencyNumberList() failed: ${t.message}"
            )
        }
    }

    /**
     * Inspects static MBMS limits and safely probes [MbmsDownloadSession] and [MbmsStreamingSession]
     * middleware availability on API 28+.
     */
    fun inspectMbmsCapabilities(): MbmsConfigSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return MbmsConfigSnapshot(
                isApi28Supported = false,
                maxServiceAnnouncementSizeBytes = null,
                maxAppIntentSizeBytes = null,
                maxDestinationUriSizeBytes = null,
                downloadSessionStatus = "Requires Android 9 (API 28+)",
                streamingSessionStatus = "Requires Android 9 (API 28+)"
            )
        }
        return inspectMbmsCapabilitiesApi28()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun inspectMbmsCapabilitiesApi28(): MbmsConfigSnapshot {
        val maxAnnouncement = try {
            MbmsDownloadSession.getMaximumServiceAnnouncementSize()
        } catch (_: Throwable) {
            null
        }
        val maxIntentSize = try {
            DownloadRequest.getMaxAppIntentSize()
        } catch (_: Throwable) {
            null
        }
        val maxDestUriSize = try {
            DownloadRequest.getMaxDestinationUriSize()
        } catch (_: Throwable) {
            null
        }

        val downloadStatus = try {
            val session = MbmsDownloadSession.create(
                context,
                context.mainExecutor,
                object : MbmsDownloadSessionCallback() {
                    override fun onError(errorCode: Int, message: String?) {}
                    override fun onMiddlewareReady() {}
                }
            )
            session.close()
            "Middleware bound & closed cleanly"
        } catch (ise: IllegalStateException) {
            "No MBMS download middleware: ${ise.message ?: "unavailable"}"
        } catch (t: Throwable) {
            "Unavailable (${t.javaClass.simpleName}: ${t.message})"
        }

        val streamingStatus = try {
            val session = MbmsStreamingSession.create(
                context,
                context.mainExecutor,
                object : MbmsStreamingSessionCallback() {
                    override fun onError(errorCode: Int, message: String?) {}
                    override fun onMiddlewareReady() {}
                }
            )
            session.close()
            "Middleware bound & closed cleanly"
        } catch (ise: IllegalStateException) {
            "No MBMS streaming middleware: ${ise.message ?: "unavailable"}"
        } catch (t: Throwable) {
            "Unavailable (${t.javaClass.simpleName}: ${t.message})"
        }

        return MbmsConfigSnapshot(
            isApi28Supported = true,
            maxServiceAnnouncementSizeBytes = maxAnnouncement,
            maxAppIntentSizeBytes = maxIntentSize,
            maxDestinationUriSizeBytes = maxDestUriSize,
            downloadSessionStatus = downloadStatus,
            streamingSessionStatus = streamingStatus
        )
    }

    /**
     * Builds a [DownloadRequest] via [DownloadRequest.Builder] on API 28+, serializes it with
     * [DownloadRequest.toByteArray], and verifies round-trip reconstruction via
     * [DownloadRequest.Builder.fromSerializedRequest].
     */
    fun buildAndInspectDownloadRequest(
        sourceUriText: String,
        destinationUriText: String,
        subId: Int = SubscriptionManager.getDefaultSubscriptionId()
    ): MbmsDownloadRequestPreview {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return MbmsDownloadRequestPreview(
                fileServiceId = "",
                sourceUri = sourceUriText,
                destinationUri = destinationUriText,
                subscriptionId = subId,
                serializedByteCount = 0,
                roundTripVerified = false,
                errorMessage = "DownloadRequest.Builder requires Android 9 (API 28+)."
            )
        }
        return buildAndInspectDownloadRequestApi28(sourceUriText, destinationUriText, subId)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildAndInspectDownloadRequestApi28(
        sourceUriText: String,
        destinationUriText: String,
        subId: Int
    ): MbmsDownloadRequestPreview {
        return try {
            val sourceUri = Uri.parse(sourceUriText.trim())
            val destUri = Uri.parse(destinationUriText.trim())
            val request = DownloadRequest.Builder(sourceUri, destUri)
                .setSubscriptionId(subId)
                .build()
            val bytes = request.toByteArray()
            val roundTrip = DownloadRequest.Builder.fromSerializedRequest(bytes).build()
            MbmsDownloadRequestPreview(
                fileServiceId = request.fileServiceId ?: "",
                sourceUri = request.sourceUri.toString(),
                destinationUri = request.destinationUri.toString(),
                subscriptionId = request.subscriptionId,
                serializedByteCount = bytes.size,
                roundTripVerified = roundTrip == request
            )
        } catch (t: Throwable) {
            MbmsDownloadRequestPreview(
                fileServiceId = "",
                sourceUri = sourceUriText,
                destinationUri = destinationUriText,
                subscriptionId = subId,
                serializedByteCount = 0,
                roundTripVerified = false,
                errorMessage = "${t.javaClass.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Formats an MBMS [FileInfo] instance into a readable summary string on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    private fun formatFileInfo(fileInfo: FileInfo): String =
        "URI=${fileInfo.uri}, MIME=${fileInfo.mimeType}"

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun decodeRouting(routing: Int): String = when (routing) {
        EmergencyNumber.EMERGENCY_CALL_ROUTING_EMERGENCY -> "EMERGENCY"
        EmergencyNumber.EMERGENCY_CALL_ROUTING_NORMAL -> "NORMAL"
        EmergencyNumber.EMERGENCY_CALL_ROUTING_UNKNOWN -> "UNKNOWN"
        else -> "ROUTING_$routing"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun decodeServiceCategory(category: Int): String = when (category) {
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_POLICE -> "POLICE"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_AMBULANCE -> "AMBULANCE"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_FIRE_BRIGADE -> "FIRE_BRIGADE"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_MARINE_GUARD -> "MARINE_GUARD"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_MOUNTAIN_RESCUE -> "MOUNTAIN_RESCUE"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_MIEC -> "MIEC"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_AIEC -> "AIEC"
        EmergencyNumber.EMERGENCY_SERVICE_CATEGORY_UNSPECIFIED -> "UNSPECIFIED"
        else -> "CAT_$category"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun decodeSource(source: Int): String = when (source) {
        EmergencyNumber.EMERGENCY_NUMBER_SOURCE_NETWORK_SIGNALING -> "NETWORK_SIGNALING"
        EmergencyNumber.EMERGENCY_NUMBER_SOURCE_SIM -> "SIM"
        EmergencyNumber.EMERGENCY_NUMBER_SOURCE_DATABASE -> "DATABASE"
        EmergencyNumber.EMERGENCY_NUMBER_SOURCE_MODEM_CONFIG -> "MODEM_CONFIG"
        EmergencyNumber.EMERGENCY_NUMBER_SOURCE_DEFAULT -> "DEFAULT"
        else -> "SRC_$source"
    }

    private fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
}
