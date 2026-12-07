package com.example.droidsample.telephonypro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.MbmsDownloadSession
import android.telephony.MbmsGroupCallSession
import android.telephony.MbmsStreamingSession
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.telephony.emergency.EmergencyNumber
import android.telephony.mbms.DownloadProgressListener
import android.telephony.mbms.DownloadRequest
import android.telephony.mbms.DownloadStatusListener
import android.telephony.mbms.FileInfo
import android.telephony.mbms.FileServiceInfo
import android.telephony.mbms.GroupCall
import android.telephony.mbms.GroupCallCallback
import android.telephony.mbms.MbmsDownloadSessionCallback
import android.telephony.mbms.MbmsGroupCallSessionCallback
import android.telephony.mbms.MbmsStreamingSessionCallback
import android.telephony.mbms.StreamingService
import android.telephony.mbms.StreamingServiceCallback
import android.telephony.mbms.StreamingServiceInfo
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
 * Snapshot of [MbmsGroupCallSession] (API 29+), [GroupCall], [GroupCallCallback],
 * [DownloadProgressListener], [DownloadStatusListener], and [FileServiceInfo] capabilities.
 */
data class MbmsGroupCallSnapshot(
    val isApi29Supported: Boolean,
    val groupCallSessionStatus: String,
    val downloadListenerStatus: String,
    val groupCallCallbackEvents: List<String>,
    val fileServiceInfoSummary: String
)

/**
 * Snapshot of [MbmsDownloadSession] lifecycle operations, temp directory, pending downloads,
 * and result/extra constants (API 28+).
 */
data class MbmsDownloadLifecycleSummary(
    val defaultTempDirName: String,
    val extrasSummary: String,
    val resultCodesSummary: String,
    val lifecycleStatus: String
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
                    override fun onFileServicesUpdated(services: MutableList<FileServiceInfo>) {}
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
     * Probes [MbmsGroupCallSession] (API 29+) and registers/verifies [GroupCallCallback],
     * [DownloadProgressListener], [DownloadStatusListener], and [FileServiceInfo] inspectors.
     */
    fun inspectMbmsGroupCallAndDownloadListeners(): MbmsGroupCallSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return MbmsGroupCallSnapshot(
                isApi29Supported = false,
                groupCallSessionStatus = "Requires Android 9+ (API 28+ for Download, API 29+ for GroupCall)",
                downloadListenerStatus = "Requires API 28+",
                groupCallCallbackEvents = emptyList(),
                fileServiceInfoSummary = "Requires API 28+"
            )
        }
        val listenerEvents = mutableListOf<String>()
        val progressListener = createDownloadProgressListener { event -> listenerEvents.add(event) }
        val statusListener = createDownloadStatusListener { event -> listenerEvents.add(event) }
        val downloadListenerSummary =
            "${progressListener::class.java.superclass?.simpleName} & ${statusListener::class.java.superclass?.simpleName} ready"

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return MbmsGroupCallSnapshot(
                isApi29Supported = false,
                groupCallSessionStatus = "MbmsGroupCallSession requires Android 10 (API 29+)",
                downloadListenerStatus = downloadListenerSummary,
                groupCallCallbackEvents = listenerEvents,
                fileServiceInfoSummary = "FileServiceInfo: files/serviceId/locales/sessionStartTime/sessionEndTime"
            )
        }
        return inspectMbmsGroupCallApi29(downloadListenerSummary, listenerEvents)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDownloadProgressListener(onEvent: (String) -> Unit): DownloadProgressListener {
        return object : DownloadProgressListener() {
            override fun onProgressUpdated(
                request: DownloadRequest,
                fileInfo: FileInfo,
                currentDownloadSize: Int,
                fullDownloadSize: Int,
                currentDecodedSize: Int,
                fullDecodedSize: Int
            ) {
                onEvent(
                    "Progress ${formatFileInfo(fileInfo)}: " +
                        "dl=$currentDownloadSize/$fullDownloadSize, dec=$currentDecodedSize/$fullDecodedSize"
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDownloadStatusListener(onEvent: (String) -> Unit): DownloadStatusListener {
        return object : DownloadStatusListener() {
            override fun onStatusUpdated(
                request: DownloadRequest,
                fileInfo: FileInfo,
                status: Int
            ) {
                onEvent("Status=${decodeDownloadStatus(status)} for ${formatFileInfo(fileInfo)}")
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeDownloadStatus(status: Int): String = when (status) {
        MbmsDownloadSession.STATUS_UNKNOWN -> "STATUS_UNKNOWN"
        MbmsDownloadSession.STATUS_ACTIVELY_DOWNLOADING -> "STATUS_ACTIVELY_DOWNLOADING"
        MbmsDownloadSession.STATUS_PENDING_DOWNLOAD -> "STATUS_PENDING_DOWNLOAD"
        MbmsDownloadSession.STATUS_PENDING_REPAIR -> "STATUS_PENDING_REPAIR"
        MbmsDownloadSession.STATUS_PENDING_DOWNLOAD_WINDOW -> "STATUS_PENDING_DOWNLOAD_WINDOW"
        else -> "STATUS_$status"
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun formatFileServiceInfo(serviceInfo: FileServiceInfo): String {
        val fileSummaries = serviceInfo.files.joinToString { formatFileInfo(it) }
        return "id=${serviceInfo.serviceId}, files=[$fileSummaries]"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun inspectMbmsGroupCallApi29(
        downloadListenerSummary: String,
        events: MutableList<String>
    ): MbmsGroupCallSnapshot {
        var activeGroupCall: GroupCall? = null
        val groupCallCallback = object : GroupCallCallback {
            override fun onError(errorCode: Int, message: String?) {
                events.add("GroupCallCallback.onError($errorCode): $message")
            }

            override fun onGroupCallStateChanged(state: Int, reason: Int) {
                events.add("GroupCallCallback.onStateChanged(state=$state, reason=$reason)")
            }

            override fun onBroadcastSignalStrengthUpdated(signalStrength: Int) {
                events.add("GroupCallCallback.onBroadcastSignalStrengthUpdated($signalStrength)")
            }
        }

        val sessionStatus = try {
            val session = MbmsGroupCallSession.create(
                context,
                context.mainExecutor,
                object : MbmsGroupCallSessionCallback {
                    override fun onError(errorCode: Int, message: String?) {
                        events.add("MbmsGroupCallSessionCallback.onError($errorCode): $message")
                    }

                    override fun onAvailableSaisUpdated(
                        currentSais: List<Int>,
                        availableSais: List<List<Int>>
                    ) {
                        events.add("AvailableSAIs=${currentSais.size}/${availableSais.size}")
                    }

                    override fun onServiceInterfaceAvailable(interfaceName: String, index: Int) {
                        events.add("ServiceInterface=$interfaceName#$index")
                    }

                    override fun onMiddlewareReady() {
                        events.add("GroupCall middleware ready")
                    }
                }
            )
            // Demonstrate GroupCallCallback & GroupCall contract safely
            events.add("GroupCallCallback & MbmsGroupCallSessionCallback wired (${groupCallCallback.hashCode()})")
            if (session != null) {
                activeGroupCall = runCatching {
                    session.startGroupCall(1L, listOf(1), listOf(101), context.mainExecutor, groupCallCallback)
                }.getOrNull()
                activeGroupCall?.let { gc ->
                    gc.updateGroupCall(listOf(1, 2), listOf(101, 102))
                    events.add("GroupCall active tmgi=${gc.tmgi}")
                }
            }
            activeGroupCall?.close()
            session?.close()
            "GroupCall middleware bound & closed cleanly"
        } catch (ise: IllegalStateException) {
            "No MBMS GroupCall middleware: ${ise.message ?: "unavailable"}"
        } catch (t: Throwable) {
            "Unavailable (${t.javaClass.simpleName}: ${t.message})"
        }

        val fileServiceContract = "${FileServiceInfo::class.java.simpleName} (files, serviceId, locales, sessionStartTime, sessionEndTime)"
        return MbmsGroupCallSnapshot(
            isApi29Supported = true,
            groupCallSessionStatus = sessionStatus,
            downloadListenerStatus = downloadListenerSummary,
            groupCallCallbackEvents = events,
            fileServiceInfoSummary = fileServiceContract
        )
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

    /**
     * Probes [MbmsDownloadSession] download lifecycle APIs (`setTempFileRootDirectory`,
     * `getTempFileRootDirectory`, `requestUpdateFileServices`, `listPendingDownloads`,
     * `download`, `addProgressListener`, `addStatusListener`, `requestDownloadState`,
     * `cancelDownload`, `removeProgressListener`, `removeStatusListener`,
     * `resetDownloadKnowledge`, `addServiceAnnouncement`) and `EXTRA_MBMS_*` / `RESULT_*` constants.
     */
    fun probeDownloadSessionLifecycle(
        sourceUriText: String,
        destinationUriText: String
    ): MbmsDownloadLifecycleSummary {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return MbmsDownloadLifecycleSummary(
                defaultTempDirName = "Requires API 28+",
                extrasSummary = "Requires API 28+",
                resultCodesSummary = "Requires API 28+",
                lifecycleStatus = "MbmsDownloadSession requires Android 9 (API 28+)"
            )
        }
        return probeDownloadSessionLifecycleApi28(sourceUriText, destinationUriText)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun probeDownloadSessionLifecycleApi28(
        sourceUriText: String,
        destinationUriText: String
    ): MbmsDownloadLifecycleSummary {
        val extrasSummary = listOf(
            MbmsDownloadSession.EXTRA_MBMS_COMPLETED_FILE_URI,
            MbmsDownloadSession.EXTRA_MBMS_DOWNLOAD_REQUEST,
            MbmsDownloadSession.EXTRA_MBMS_DOWNLOAD_RESULT,
            MbmsDownloadSession.EXTRA_MBMS_FILE_INFO
        ).joinToString(", ")

        val resultCodes = listOf(
            MbmsDownloadSession.RESULT_SUCCESSFUL,
            MbmsDownloadSession.RESULT_CANCELLED,
            MbmsDownloadSession.RESULT_DOWNLOAD_FAILURE,
            MbmsDownloadSession.RESULT_EXPIRED,
            MbmsDownloadSession.RESULT_FILE_ROOT_UNREACHABLE,
            MbmsDownloadSession.RESULT_IO_ERROR,
            MbmsDownloadSession.RESULT_OUT_OF_STORAGE,
            MbmsDownloadSession.RESULT_SERVICE_ID_NOT_DEFINED
        ).joinToString(", ") { decodeDownloadResult(it) }

        val lifecycleStatus = try {
            val session = MbmsDownloadSession.create(
                context,
                context.mainExecutor,
                object : MbmsDownloadSessionCallback() {
                    override fun onError(errorCode: Int, message: String?) {}
                    override fun onFileServicesUpdated(services: MutableList<FileServiceInfo>) {}
                    override fun onMiddlewareReady() {}
                }
            )
            val tempDir = java.io.File(context.cacheDir, MbmsDownloadSession.DEFAULT_TOP_LEVEL_TEMP_DIRECTORY)
            tempDir.mkdirs()
            session.setTempFileRootDirectory(tempDir)
            val resolvedRoot = session.tempFileRootDirectory
            session.requestUpdateFileServices(listOf("sample_service_class"))
            val pending = session.listPendingDownloads()
            val req = DownloadRequest.Builder(
                Uri.parse(sourceUriText.trim()),
                Uri.parse(destinationUriText.trim())
            ).setSubscriptionId(SubscriptionManager.getDefaultSubscriptionId()).build()
            val progressListener = createDownloadProgressListener {}
            val statusListener = createDownloadStatusListener {}
            session.download(req)
            session.addProgressListener(req, context.mainExecutor, progressListener)
            session.addStatusListener(req, context.mainExecutor, statusListener)
            val fileInfoParcel = android.os.Parcel.obtain()
            try {
                Uri.writeToParcel(fileInfoParcel, Uri.parse(sourceUriText.trim()))
                fileInfoParcel.writeString("application/octet-stream")
                fileInfoParcel.setDataPosition(0)
                val fileInfo = FileInfo.CREATOR.createFromParcel(fileInfoParcel)
                session.requestDownloadState(req, fileInfo)
            } finally {
                fileInfoParcel.recycle()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                session.addServiceAnnouncement(ByteArray(0))
            }
            session.cancelDownload(req)
            session.removeProgressListener(req, progressListener)
            session.removeStatusListener(req, statusListener)
            session.resetDownloadKnowledge(req)
            session.close()
            "Lifecycle probed (root=${resolvedRoot?.name}, pending=${pending.size})"
        } catch (ise: IllegalStateException) {
            "No MBMS download middleware: ${ise.message ?: "unavailable"}"
        } catch (t: Throwable) {
            "Probe stopped (${t.javaClass.simpleName}: ${t.message})"
        }

        return MbmsDownloadLifecycleSummary(
            defaultTempDirName = MbmsDownloadSession.DEFAULT_TOP_LEVEL_TEMP_DIRECTORY,
            extrasSummary = extrasSummary,
            resultCodesSummary = resultCodes,
            lifecycleStatus = lifecycleStatus
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeDownloadResult(code: Int): String = when (code) {
        MbmsDownloadSession.RESULT_SUCCESSFUL -> "SUCCESSFUL($code)"
        MbmsDownloadSession.RESULT_CANCELLED -> "CANCELLED($code)"
        MbmsDownloadSession.RESULT_DOWNLOAD_FAILURE -> "FAILURE($code)"
        MbmsDownloadSession.RESULT_EXPIRED -> "EXPIRED($code)"
        MbmsDownloadSession.RESULT_FILE_ROOT_UNREACHABLE -> "ROOT_UNREACHABLE($code)"
        MbmsDownloadSession.RESULT_IO_ERROR -> "IO_ERROR($code)"
        MbmsDownloadSession.RESULT_OUT_OF_STORAGE -> "OUT_OF_STORAGE($code)"
        MbmsDownloadSession.RESULT_SERVICE_ID_NOT_DEFINED -> "SERVICE_ID_UNDEF($code)"
        else -> "RESULT_$code"
    }

    /**
     * Probes [MbmsStreamingSession.requestUpdateStreamingServices], [MbmsStreamingSession.startStreaming],
     * [StreamingService], and [StreamingServiceCallback] on API 28+.
     */
    fun probeStreamingSessionLifecycle(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "MbmsStreamingSession requires API 28+"
        }
        return probeStreamingSessionLifecycleApi28()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun probeStreamingSessionLifecycleApi28(): String {
        var activeStream: StreamingService? = null
        val serviceCallback = object : StreamingServiceCallback() {
            override fun onError(errorCode: Int, message: String?) {}
            override fun onStreamStateUpdated(state: Int, reason: Int) {}
            override fun onMediaDescriptionUpdated() {}
            override fun onBroadcastSignalStrengthUpdated(signalStrength: Int) {}
            override fun onStreamMethodUpdated(methodType: Int) {}
        }
        return try {
            var sessionRef: MbmsStreamingSession? = null
            val session = MbmsStreamingSession.create(
                context,
                context.mainExecutor,
                object : MbmsStreamingSessionCallback() {
                    override fun onError(errorCode: Int, message: String?) {}
                    override fun onMiddlewareReady() {}
                    override fun onStreamingServicesUpdated(services: MutableList<StreamingServiceInfo>) {
                        val first = services.firstOrNull() ?: return
                        activeStream = runCatching {
                            sessionRef?.startStreaming(first, context.mainExecutor, serviceCallback)
                        }.getOrNull()
                    }
                }
            )
            sessionRef = session
            session.requestUpdateStreamingServices(listOf("video"))
            val playback = activeStream?.playbackUri?.toString()
            val svcName = activeStream?.info?.serviceId
            activeStream?.close()
            session.close()
            "Streaming probed (svc=$svcName, uri=$playback)"
        } catch (ise: IllegalStateException) {
            "No MBMS streaming middleware: ${ise.message ?: "unavailable"}"
        } catch (t: Throwable) {
            "Streaming probe stopped (${t.javaClass.simpleName}: ${t.message})"
        }
    }

    private fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
}
