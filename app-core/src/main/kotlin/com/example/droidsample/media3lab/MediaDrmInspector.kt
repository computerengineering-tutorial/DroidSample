package com.example.droidsample.media3lab

import android.content.Context
import android.media.MediaDrm
import android.media.MediaDrmException
import android.media.UnsupportedSchemeException
import android.media.metrics.LogSessionId
import android.media.metrics.MediaMetricsManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Inspects platform [MediaDrm] capabilities (Widevine, ClearKey, PlayReady) and
 * API 31+ [MediaMetricsManager] playback session [LogSessionId] support.
 */
class MediaDrmInspector(context: Context) {

    private val appContext = context.applicationContext
    private var activeDrm: MediaDrm? = null
    private var activeSchemeUuid: UUID? = null
    private var activeSessionId: ByteArray? = null
    private val listenerExecutor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** Returns the currently open DRM session ID as a hex string, or null if none is open. */
    fun getActiveSessionHex(): String? = activeSessionId?.toHex()

    /** Releases any active [MediaDrm] instance and session held by this inspector. */
    fun release() {
        val drm = activeDrm
        val sessionId = activeSessionId
        if (drm != null && sessionId != null) {
            runCatching { drm.closeSession(sessionId) }
        }
        activeSessionId = null
        activeSchemeUuid = null
        activeDrm = null
        if (drm != null) {
            runCatching { closeMediaDrm(drm) }
        }
    }

    /**
     * Inspects Widevine, ClearKey, and PlayReady DRM support on the current device.
     */
    fun inspectAllSchemes(): List<DrmSchemeCapability> {
        return listOf(
            inspectScheme("Widevine", WIDEVINE_UUID),
            inspectScheme("ClearKey", CLEARKEY_UUID),
            inspectScheme("PlayReady", PLAYREADY_UUID)
        )
    }

    /**
     * Inspects a single DRM scheme identified by [schemeUuid].
     */
    fun inspectScheme(schemeName: String, schemeUuid: UUID): DrmSchemeCapability {
        if (!MediaDrm.isCryptoSchemeSupported(schemeUuid)) {
            return DrmSchemeCapability(
                schemeName = schemeName,
                schemeUuid = schemeUuid.toString(),
                isSupported = false
            )
        }

        var drm: MediaDrm? = null
        return try {
            drm = MediaDrm(schemeUuid)
            val securityLevel = runCatching { drm.getPropertyString("securityLevel") }.getOrNull()
            val vendor = runCatching { drm.getPropertyString(MediaDrm.PROPERTY_VENDOR) }.getOrNull()
            val version = runCatching { drm.getPropertyString(MediaDrm.PROPERTY_VERSION) }.getOrNull()

            var maxHdcp: String? = null
            var connectedHdcp: String? = null
            var maxSessions: Int? = null
            var openSessions: Int? = null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                maxHdcp = runCatching { formatHdcpLevel(drm.maxHdcpLevel) }.getOrNull()
                connectedHdcp = runCatching { formatHdcpLevel(drm.connectedHdcpLevel) }.getOrNull()
                maxSessions = runCatching { drm.maxSessionCount }.getOrNull()
                openSessions = runCatching { drm.openSessionCount }.getOrNull()
            }

            DrmSchemeCapability(
                schemeName = schemeName,
                schemeUuid = schemeUuid.toString(),
                isSupported = true,
                securityLevel = securityLevel,
                maxHdcpLevel = maxHdcp,
                connectedHdcpLevel = connectedHdcp,
                maxSessionCount = maxSessions,
                openSessionCount = openSessions,
                vendor = vendor,
                version = version
            )
        } catch (e: UnsupportedSchemeException) {
            DrmSchemeCapability(
                schemeName = schemeName,
                schemeUuid = schemeUuid.toString(),
                isSupported = false,
                errorMessage = e.localizedMessage ?: "Unsupported DRM scheme"
            )
        } catch (e: MediaDrmException) {
            DrmSchemeCapability(
                schemeName = schemeName,
                schemeUuid = schemeUuid.toString(),
                isSupported = true,
                errorMessage = e.localizedMessage ?: "MediaDrm query error"
            )
        } catch (e: SecurityException) {
            DrmSchemeCapability(
                schemeName = schemeName,
                schemeUuid = schemeUuid.toString(),
                isSupported = true,
                errorMessage = e.localizedMessage ?: "Permission denied querying MediaDrm"
            )
        } catch (e: IllegalArgumentException) {
            DrmSchemeCapability(
                schemeName = schemeName,
                schemeUuid = schemeUuid.toString(),
                isSupported = false,
                errorMessage = e.localizedMessage
            )
        } finally {
            drm?.let { closeMediaDrm(it) }
        }
    }

    /**
     * Creates a temporary [MediaMetricsManager] playback session on API 31+ to inspect
     * [LogSessionId] availability, returning a safe fallback on older API levels.
     */
    fun inspectPlaybackSessionMetrics(): PlaybackSessionMetricsInfo {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return PlaybackSessionMetricsInfo(
                isSupported = false,
                note = "MediaMetricsManager LogSessionId requires API 31+ (current: ${Build.VERSION.SDK_INT})"
            )
        }
        return createPlaybackSessionInfoApi31()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    fun createLogSessionId(): LogSessionId? {
        val manager = appContext.getSystemService(MediaMetricsManager::class.java) ?: return null
        return manager.createPlaybackSession().use { session ->
            session.sessionId
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createPlaybackSessionInfoApi31(): PlaybackSessionMetricsInfo {
        val manager = appContext.getSystemService(MediaMetricsManager::class.java)
            ?: return PlaybackSessionMetricsInfo(
                isSupported = false,
                note = "MediaMetricsManager system service unavailable"
            )

        return try {
            manager.createPlaybackSession().use { session ->
                PlaybackSessionMetricsInfo(
                    isSupported = true,
                    logSessionId = session.sessionId.stringId
                )
            }
        } catch (e: Exception) {
            PlaybackSessionMetricsInfo(
                isSupported = false,
                note = e.localizedMessage ?: "Failed to create PlaybackSession"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Platform & Capability Queries
    // -------------------------------------------------------------------------

    /** Queries all crypto scheme [UUID]s supported by the device on API 30+. */
    fun getSupportedCryptoSchemes(): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return apiUnavailableResult("getSupportedCryptoSchemes", Build.VERSION_CODES.R)
        }
        return try {
            val schemes = MediaDrm.getSupportedCryptoSchemes()
            DrmOperationResult(
                operation = "getSupportedCryptoSchemes",
                success = true,
                summary = "Found ${schemes.size} supported crypto scheme(s)",
                details = schemes.mapIndexed { idx, uuid -> "Scheme #${idx + 1}" to uuid.toString() }
            )
        } catch (t: Throwable) {
            errorResult("getSupportedCryptoSchemes", t)
        }
    }

    /** Queries the maximum security level constant supported by [MediaDrm] on API 28+. */
    fun getMaxSecurityLevel(): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return apiUnavailableResult("getMaxSecurityLevel", Build.VERSION_CODES.P)
        }
        return try {
            val maxLevel = MediaDrm.getMaxSecurityLevel()
            DrmOperationResult(
                operation = "getMaxSecurityLevel",
                success = true,
                summary = "Max security level: ${formatSecurityLevel(maxLevel)} ($maxLevel)",
                details = listOf(
                    "MaxSecurityLevel" to formatSecurityLevel(maxLevel),
                    "RawLevel" to maxLevel.toString()
                )
            )
        } catch (t: Throwable) {
            errorResult("getMaxSecurityLevel", t)
        }
    }

    /**
     * Exercises all [MediaMetricsManager] session factories (`BundleSession`, `RecordingSession`,
     * `TranscodingSession`, and API 35+ `EditingSession`) plus `releaseSessionId` and `INVALID_TIMESTAMP`.
     */
    fun inspectAllMetricsSessions(): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return apiUnavailableResult("inspectAllMetricsSessions", Build.VERSION_CODES.S)
        }
        return inspectAllMetricsSessionsApi31()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectAllMetricsSessionsApi31(): DrmOperationResult {
        val manager = appContext.getSystemService(MediaMetricsManager::class.java)
            ?: return DrmOperationResult(
                operation = "inspectAllMetricsSessions",
                success = false,
                summary = "MediaMetricsManager system service unavailable"
            )
        val details = mutableListOf<Pair<String, String>>()
        details.add("INVALID_TIMESTAMP" to MediaMetricsManager.INVALID_TIMESTAMP.toString())
        details.add("LOG_SESSION_ID_NONE" to LogSessionId.LOG_SESSION_ID_NONE.stringId.ifEmpty { "<empty>" })

        runCatching {
            manager.createBundleSession().use { session ->
                val id = session.sessionId.stringId
                details.add("BundleSession" to id)
                manager.releaseSessionId(id)
            }
        }.onFailure { details.add("BundleSession" to "Error: ${it.localizedMessage}") }

        runCatching {
            manager.createRecordingSession().use { session ->
                val id = session.sessionId.stringId
                details.add("RecordingSession" to id)
                manager.releaseSessionId(id)
            }
        }.onFailure { details.add("RecordingSession" to "Error: ${it.localizedMessage}") }

        runCatching {
            manager.createTranscodingSession().use { session ->
                val id = session.sessionId.stringId
                details.add("TranscodingSession" to id)
                manager.releaseSessionId(id)
            }
        }.onFailure { details.add("TranscodingSession" to "Error: ${it.localizedMessage}") }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                manager.createEditingSession().use { session ->
                    val id = session.sessionId.stringId
                    details.add("EditingSession (API 35+)" to id)
                    manager.releaseSessionId(id)
                }
            }.onFailure { details.add("EditingSession (API 35+)" to "Error: ${it.localizedMessage}") }
        } else {
            details.add("EditingSession (API 35+)" to "Requires API 35+ (current: ${Build.VERSION.SDK_INT})")
        }

        return DrmOperationResult(
            operation = "inspectAllMetricsSessions",
            success = true,
            summary = "Inspected MediaMetricsManager session factories & releaseSessionId()",
            details = details
        )
    }

    /**
     * Inspects [MediaDrm] extended properties (`PROPERTY_ALGORITHMS`, `PROPERTY_DESCRIPTION`),
     * key types (`KEY_TYPE_OFFLINE`, `KEY_TYPE_RELEASE`), event codes, and security level constants.
     */
    fun inspectDrmConstantsAndProperties(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        return runWithDrm("inspectDrmConstantsAndProperties", schemeUuid) { drm ->
            val algorithms = runCatching { drm.getPropertyString(MediaDrm.PROPERTY_ALGORITHMS) }.getOrNull() ?: "N/A"
            val description = runCatching { drm.getPropertyString(MediaDrm.PROPERTY_DESCRIPTION) }.getOrNull() ?: "N/A"
            @Suppress("DEPRECATION")
            val eventsSummary = "KEY_REQUIRED=${MediaDrm.EVENT_KEY_REQUIRED}, " +
                "KEY_EXPIRED=${MediaDrm.EVENT_KEY_EXPIRED}, " +
                "PROVISION_REQUIRED=${MediaDrm.EVENT_PROVISION_REQUIRED}, " +
                "SESSION_RECLAIMED=${MediaDrm.EVENT_SESSION_RECLAIMED}, " +
                "VENDOR_DEFINED=${MediaDrm.EVENT_VENDOR_DEFINED}"
            val details = mutableListOf(
                "PROPERTY_ALGORITHMS" to algorithms,
                "PROPERTY_DESCRIPTION" to description,
                "KeyTypes" to "STREAMING=${MediaDrm.KEY_TYPE_STREAMING}, OFFLINE=${MediaDrm.KEY_TYPE_OFFLINE}, RELEASE=${MediaDrm.KEY_TYPE_RELEASE}",
                "Events" to eventsSummary
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                details.add(
                    "SecurityLevels" to "SW_CRYPTO=${MediaDrm.SECURITY_LEVEL_SW_SECURE_CRYPTO}, SW_DECODE=${MediaDrm.SECURITY_LEVEL_SW_SECURE_DECODE}, HW_CRYPTO=${MediaDrm.SECURITY_LEVEL_HW_SECURE_CRYPTO}, HW_DECODE=${MediaDrm.SECURITY_LEVEL_HW_SECURE_DECODE}, HW_ALL=${MediaDrm.SECURITY_LEVEL_HW_SECURE_ALL}"
                )
            }
            DrmOperationResult(
                operation = "inspectDrmConstantsAndProperties",
                success = true,
                summary = "Algorithms=$algorithms, Description=$description",
                details = details
            )
        }
    }

    /**
     * Probes [MediaDrmException] diagnostic fields (`getVendorError`, `getOemError`, `getErrorContext`)
     * on API 34+ (`UPSIDE_DOWN_CAKE`).
     */
    fun probeMediaDrmException(): DrmOperationResult {
        val synthetic = MediaDrmException("Diagnostic probe exception")
        val details = mutableListOf(
            "ExceptionClass" to synthetic.javaClass.simpleName,
            "Message" to (synthetic.message ?: "")
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            details.add("vendorError" to synthetic.vendorError.toString())
            details.add("oemError" to synthetic.oemError.toString())
            details.add("errorContext" to synthetic.errorContext.toString())
        } else {
            details.add("ThrowableFields" to "getVendorError/getOemError/getErrorContext require API 34+")
        }
        return DrmOperationResult(
            operation = "probeMediaDrmException",
            success = true,
            summary = "Inspected MediaDrmException diagnostic fields",
            details = details
        )
    }

    /** Checks whether [mimeType] requires a secure decoder on API 31+. */
    fun requiresSecureDecoder(
        schemeUuid: UUID = WIDEVINE_UUID,
        mimeType: String = "video/avc",
        securityLevel: Int? = null
    ): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return apiUnavailableResult("requiresSecureDecoder", Build.VERSION_CODES.S)
        }
        return runWithDrm("requiresSecureDecoder", schemeUuid) { drm ->
            val required = if (securityLevel != null) {
                drm.requiresSecureDecoder(mimeType, securityLevel)
            } else {
                drm.requiresSecureDecoder(mimeType)
            }
            DrmOperationResult(
                operation = "requiresSecureDecoder",
                success = true,
                summary = "$mimeType requires secure decoder: $required",
                details = listOf(
                    "MIME Type" to mimeType,
                    "Security Level" to (securityLevel?.toString() ?: "Default"),
                    "Required" to required.toString()
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // Session & CryptoSession Lifecycle
    // -------------------------------------------------------------------------

    /** Opens a new [MediaDrm] session for [schemeUuid] (optionally at [securityLevel] on API 28+). */
    fun openSession(
        schemeUuid: UUID = WIDEVINE_UUID,
        securityLevel: Int? = null
    ): DrmOperationResult {
        return try {
            val drm = ensureActiveDrm(schemeUuid)
            activeSessionId?.let { existing ->
                runCatching { drm.closeSession(existing) }
            }
            val sessionId = if (securityLevel != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                drm.openSession(securityLevel)
            } else {
                drm.openSession()
            }
            activeSessionId = sessionId
            DrmOperationResult(
                operation = "openSession",
                success = true,
                summary = "Opened session (${sessionId.size} bytes)",
                details = listOf(
                    "Scheme" to schemeUuid.toString(),
                    "Session ID" to sessionId.toHex()
                )
            )
        } catch (t: Throwable) {
            errorResult("openSession", t)
        }
    }

    /** Closes the specified [sessionId] (or the active session) on the active [MediaDrm] instance. */
    fun closeSession(sessionId: ByteArray? = activeSessionId): DrmOperationResult {
        val drm = activeDrm ?: return noActiveDrmResult("closeSession")
        val targetId = sessionId ?: return noActiveSessionResult("closeSession")
        return try {
            drm.closeSession(targetId)
            if (activeSessionId?.contentEquals(targetId) == true) {
                activeSessionId = null
            }
            DrmOperationResult(
                operation = "closeSession",
                success = true,
                summary = "Closed session ${targetId.toHex()}"
            )
        } catch (t: Throwable) {
            errorResult("closeSession", t)
        }
    }

    /** Obtains a [MediaDrm.CryptoSession] for the given [sessionId] and algorithms. */
    fun getCryptoSession(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId,
        cipherAlgorithm: String = "AES/CBC/NoPadding",
        macAlgorithm: String = "HmacSHA256"
    ): DrmOperationResult {
        return runWithSession("getCryptoSession", schemeUuid, sessionId) { drm, targetId ->
            val cryptoSession = drm.getCryptoSession(targetId, cipherAlgorithm, macAlgorithm)
            DrmOperationResult(
                operation = "getCryptoSession",
                success = true,
                summary = "Obtained CryptoSession ($cipherAlgorithm / $macAlgorithm)",
                details = listOf(
                    "Session ID" to targetId.toHex(),
                    "CryptoSession" to cryptoSession.javaClass.simpleName
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // Key Requests, Responses & Key Status
    // -------------------------------------------------------------------------

    /** Generates a [MediaDrm.KeyRequest] for the active or specified session. */
    fun getKeyRequest(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId,
        initData: ByteArray = ByteArray(0),
        mimeType: String = "video/mp4",
        keyType: Int = MediaDrm.KEY_TYPE_STREAMING,
        optionalParameters: HashMap<String, String>? = null
    ): DrmOperationResult {
        return runWithSession("getKeyRequest", schemeUuid, sessionId) { drm, targetId ->
            val request = drm.getKeyRequest(targetId, initData, mimeType, keyType, optionalParameters)
            DrmOperationResult(
                operation = "getKeyRequest",
                success = true,
                summary = "KeyRequest generated (${request.data.size} bytes)",
                details = listOf(
                    "Default URL" to request.defaultUrl.ifBlank { "—" },
                    "Request Type" to request.requestType.toString(),
                    "Payload Bytes" to request.data.size.toString()
                )
            )
        }
    }

    /** Provides a license [response] to [MediaDrm.provideKeyResponse] for [sessionId]. */
    fun provideKeyResponse(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId,
        response: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        return runWithSession("provideKeyResponse", schemeUuid, sessionId) { drm, targetId ->
            val keySetId = drm.provideKeyResponse(targetId, response)
            DrmOperationResult(
                operation = "provideKeyResponse",
                success = true,
                summary = if (keySetId != null) {
                    "Key response accepted (keySetId: ${keySetId.toHex()})"
                } else {
                    "Key response accepted"
                }
            )
        }
    }

    /** Queries key status metadata for [sessionId] via [MediaDrm.queryKeyStatus]. */
    fun queryKeyStatus(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId
    ): DrmOperationResult {
        return runWithSession("queryKeyStatus", schemeUuid, sessionId) { drm, targetId ->
            val statusMap = drm.queryKeyStatus(targetId)
            DrmOperationResult(
                operation = "queryKeyStatus",
                success = true,
                summary = "Queried ${statusMap.size} key status attribute(s)",
                details = statusMap.entries.map { it.key to it.value }
            )
        }
    }

    /** Removes keys associated with [sessionId] via [MediaDrm.removeKeys]. */
    fun removeKeys(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId
    ): DrmOperationResult {
        return runWithSession("removeKeys", schemeUuid, sessionId) { drm, targetId ->
            drm.removeKeys(targetId)
            DrmOperationResult(
                operation = "removeKeys",
                success = true,
                summary = "Removed keys for session ${targetId.toHex()}"
            )
        }
    }

    /** Restores offline keys identified by [keySetId] into [sessionId] via [MediaDrm.restoreKeys]. */
    fun restoreKeys(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId,
        keySetId: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        return runWithSession("restoreKeys", schemeUuid, sessionId) { drm, targetId ->
            drm.restoreKeys(targetId, keySetId)
            DrmOperationResult(
                operation = "restoreKeys",
                success = true,
                summary = "Restored keys into session ${targetId.toHex()}"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Provisioning
    // -------------------------------------------------------------------------

    /** Generates a [MediaDrm.ProvisionRequest] for [schemeUuid]. */
    fun getProvisionRequest(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        return runWithDrm("getProvisionRequest", schemeUuid) { drm ->
            val request = drm.getProvisionRequest()
            DrmOperationResult(
                operation = "getProvisionRequest",
                success = true,
                summary = "ProvisionRequest generated (${request.data.size} bytes)",
                details = listOf(
                    "Default URL" to request.defaultUrl.ifBlank { "—" },
                    "Payload Bytes" to request.data.size.toString()
                )
            )
        }
    }

    /** Delivers a provisioning [response] to [MediaDrm.provideProvisionResponse]. */
    fun provideProvisionResponse(
        schemeUuid: UUID = WIDEVINE_UUID,
        response: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        return runWithDrm("provideProvisionResponse", schemeUuid) { drm ->
            drm.provideProvisionResponse(response)
            DrmOperationResult(
                operation = "provideProvisionResponse",
                success = true,
                summary = "Provision response accepted"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Properties, Metrics, Logs & PlaybackComponent
    // -------------------------------------------------------------------------

    /** Reads a byte-array property via [MediaDrm.getPropertyByteArray]. */
    fun getPropertyByteArray(
        schemeUuid: UUID = WIDEVINE_UUID,
        propertyName: String = MediaDrm.PROPERTY_DEVICE_UNIQUE_ID
    ): DrmOperationResult {
        return runWithDrm("getPropertyByteArray", schemeUuid) { drm ->
            val value = drm.getPropertyByteArray(propertyName)
            DrmOperationResult(
                operation = "getPropertyByteArray",
                success = true,
                summary = "$propertyName: ${value.size} bytes",
                details = listOf(
                    "Property" to propertyName,
                    "Hex (prefix)" to value.take(16).toByteArray().toHex()
                )
            )
        }
    }

    /** Sets a byte-array property via [MediaDrm.setPropertyByteArray]. */
    fun setPropertyByteArray(
        schemeUuid: UUID = WIDEVINE_UUID,
        propertyName: String = "sessionSharing",
        value: ByteArray = byteArrayOf(0)
    ): DrmOperationResult {
        return runWithDrm("setPropertyByteArray", schemeUuid) { drm ->
            drm.setPropertyByteArray(propertyName, value)
            DrmOperationResult(
                operation = "setPropertyByteArray",
                success = true,
                summary = "Set byte[] property '$propertyName' (${value.size} bytes)"
            )
        }
    }

    /** Sets a string property via [MediaDrm.setPropertyString]. */
    fun setPropertyString(
        schemeUuid: UUID = WIDEVINE_UUID,
        propertyName: String = "securityLevel",
        value: String = "L3"
    ): DrmOperationResult {
        return runWithDrm("setPropertyString", schemeUuid) { drm ->
            drm.setPropertyString(propertyName, value)
            DrmOperationResult(
                operation = "setPropertyString",
                success = true,
                summary = "Set string property '$propertyName' = '$value'"
            )
        }
    }

    /** Retrieves [MediaDrm.getMetrics] as a [PersistableBundle] summary on API 28+. */
    fun getMetrics(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return apiUnavailableResult("getMetrics", Build.VERSION_CODES.P)
        }
        return runWithDrm("getMetrics", schemeUuid) { drm ->
            val bundle = drm.metrics
            val entries = formatMetricsBundle(bundle)
            DrmOperationResult(
                operation = "getMetrics",
                success = true,
                summary = "Retrieved ${entries.size} DRM metric(s)",
                details = entries
            )
        }
    }

    /** Retrieves [MediaDrm.getLogMessages] on API 31+. */
    fun getLogMessages(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return apiUnavailableResult("getLogMessages", Build.VERSION_CODES.S)
        }
        return runWithDrm("getLogMessages", schemeUuid) { drm ->
            val logs = drm.logMessages
            DrmOperationResult(
                operation = "getLogMessages",
                success = true,
                summary = "Retrieved ${logs.size} log message(s)",
                details = logs.take(10).mapIndexed { idx, msg ->
                    "Log #${idx + 1} (P${msg.priority})" to "${msg.timestampMillis}: ${msg.message}"
                }
            )
        }
    }

    /** Retrieves [MediaDrm.getPlaybackComponent] for [sessionId] on API 31+. */
    fun getPlaybackComponent(
        schemeUuid: UUID = WIDEVINE_UUID,
        sessionId: ByteArray? = activeSessionId
    ): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return apiUnavailableResult("getPlaybackComponent", Build.VERSION_CODES.S)
        }
        return runWithSession("getPlaybackComponent", schemeUuid, sessionId) { drm, targetId ->
            val component = drm.getPlaybackComponent(targetId)
            DrmOperationResult(
                operation = "getPlaybackComponent",
                success = component != null,
                summary = if (component != null) {
                    "PlaybackComponent available (LogSessionId: ${component.logSessionId.stringId})"
                } else {
                    "PlaybackComponent returned null"
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Offline Licenses (API 29+)
    // -------------------------------------------------------------------------

    /** Lists offline license key set IDs via [MediaDrm.getOfflineLicenseKeySetIds] on API 29+. */
    fun getOfflineLicenseKeySetIds(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return apiUnavailableResult("getOfflineLicenseKeySetIds", Build.VERSION_CODES.Q)
        }
        return runWithDrm("getOfflineLicenseKeySetIds", schemeUuid) { drm ->
            val ids = drm.offlineLicenseKeySetIds
            DrmOperationResult(
                operation = "getOfflineLicenseKeySetIds",
                success = true,
                summary = "Found ${ids.size} offline license keySetId(s)",
                details = ids.mapIndexed { idx, bytes -> "KeySet #${idx + 1}" to bytes.toHex() }
            )
        }
    }

    /** Queries the state of an offline license via [MediaDrm.getOfflineLicenseState] on API 29+. */
    fun getOfflineLicenseState(
        schemeUuid: UUID = WIDEVINE_UUID,
        keySetId: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return apiUnavailableResult("getOfflineLicenseState", Build.VERSION_CODES.Q)
        }
        return runWithDrm("getOfflineLicenseState", schemeUuid) { drm ->
            val state = drm.getOfflineLicenseState(keySetId)
            DrmOperationResult(
                operation = "getOfflineLicenseState",
                success = true,
                summary = "Offline license state: ${formatOfflineLicenseState(state)}"
            )
        }
    }

    /** Removes an offline license via [MediaDrm.removeOfflineLicense] on API 29+. */
    fun removeOfflineLicense(
        schemeUuid: UUID = WIDEVINE_UUID,
        keySetId: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return apiUnavailableResult("removeOfflineLicense", Build.VERSION_CODES.Q)
        }
        return runWithDrm("removeOfflineLicense", schemeUuid) { drm ->
            drm.removeOfflineLicense(keySetId)
            DrmOperationResult(
                operation = "removeOfflineLicense",
                success = true,
                summary = "Removed offline license"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Secure Stops
    // -------------------------------------------------------------------------

    /** Lists secure stop IDs via [MediaDrm.getSecureStopIds] on API 28+. */
    fun getSecureStopIds(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return apiUnavailableResult("getSecureStopIds", Build.VERSION_CODES.P)
        }
        return runWithDrm("getSecureStopIds", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            val ids = drm.secureStopIds
            DrmOperationResult(
                operation = "getSecureStopIds",
                success = true,
                summary = "Found ${ids.size} secure stop ID(s)",
                details = ids.mapIndexed { idx, bytes -> "SSID #${idx + 1}" to bytes.toHex() }
            )
        }
    }

    /** Lists secure stops via deprecated [MediaDrm.getSecureStops]. */
    fun getSecureStops(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        return runWithDrm("getSecureStops", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            val stops = drm.secureStops
            DrmOperationResult(
                operation = "getSecureStops",
                success = true,
                summary = "Found ${stops.size} secure stop(s)"
            )
        }
    }

    /** Retrieves a single secure stop via deprecated [MediaDrm.getSecureStop]. */
    fun getSecureStop(
        schemeUuid: UUID = WIDEVINE_UUID,
        ssid: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        return runWithDrm("getSecureStop", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            val stop = drm.getSecureStop(ssid)
            DrmOperationResult(
                operation = "getSecureStop",
                success = true,
                summary = "Retrieved secure stop (${stop.size} bytes)"
            )
        }
    }

    /** Removes a secure stop by [ssid] via [MediaDrm.removeSecureStop] on API 28+. */
    fun removeSecureStop(
        schemeUuid: UUID = WIDEVINE_UUID,
        ssid: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return apiUnavailableResult("removeSecureStop", Build.VERSION_CODES.P)
        }
        return runWithDrm("removeSecureStop", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            drm.removeSecureStop(ssid)
            DrmOperationResult(
                operation = "removeSecureStop",
                success = true,
                summary = "Removed secure stop"
            )
        }
    }

    /** Removes all secure stops via [MediaDrm.removeAllSecureStops] on API 28+. */
    fun removeAllSecureStops(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return apiUnavailableResult("removeAllSecureStops", Build.VERSION_CODES.P)
        }
        return runWithDrm("removeAllSecureStops", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            drm.removeAllSecureStops()
            DrmOperationResult(
                operation = "removeAllSecureStops",
                success = true,
                summary = "Removed all secure stops"
            )
        }
    }

    /** Releases secure stops via deprecated [MediaDrm.releaseSecureStops]. */
    fun releaseSecureStops(
        schemeUuid: UUID = WIDEVINE_UUID,
        ssRelease: ByteArray = ByteArray(0)
    ): DrmOperationResult {
        return runWithDrm("releaseSecureStops", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            drm.releaseSecureStops(ssRelease)
            DrmOperationResult(
                operation = "releaseSecureStops",
                success = true,
                summary = "Released secure stops"
            )
        }
    }

    /** Releases all secure stops via deprecated [MediaDrm.releaseAllSecureStops]. */
    fun releaseAllSecureStops(schemeUuid: UUID = WIDEVINE_UUID): DrmOperationResult {
        return runWithDrm("releaseAllSecureStops", schemeUuid) { drm ->
            @Suppress("DEPRECATION")
            drm.releaseAllSecureStops()
            DrmOperationResult(
                operation = "releaseAllSecureStops",
                success = true,
                summary = "Released all secure stops"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Event & State Listeners
    // -------------------------------------------------------------------------

    /** Registers [MediaDrm.OnEventListener] on the active [MediaDrm] instance. */
    fun setOnEventListener(
        schemeUuid: UUID = WIDEVINE_UUID,
        onEvent: (String) -> Unit = {}
    ): DrmOperationResult {
        return try {
            val drm = ensureActiveDrm(schemeUuid)
            val listener = MediaDrm.OnEventListener { _, sessionId, event, extra, _ ->
                onEvent("Event($event, extra=$extra, session=${sessionId?.toHex() ?: "—"})")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                drm.setOnEventListener(listenerExecutor, listener)
            } else {
                drm.setOnEventListener(listener)
            }
            DrmOperationResult(
                operation = "setOnEventListener",
                success = true,
                summary = "Registered OnEventListener"
            )
        } catch (t: Throwable) {
            errorResult("setOnEventListener", t)
        }
    }

    /** Clears [MediaDrm.OnEventListener] on the active [MediaDrm] instance. */
    fun clearOnEventListener(): DrmOperationResult {
        val drm = activeDrm ?: return noActiveDrmResult("clearOnEventListener")
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                drm.clearOnEventListener()
            } else {
                drm.setOnEventListener(null)
            }
            DrmOperationResult(
                operation = "clearOnEventListener",
                success = true,
                summary = "Cleared OnEventListener"
            )
        } catch (t: Throwable) {
            errorResult("clearOnEventListener", t)
        }
    }

    /** Registers [MediaDrm.OnExpirationUpdateListener] on the active [MediaDrm] instance. */
    fun setOnExpirationUpdateListener(
        schemeUuid: UUID = WIDEVINE_UUID,
        onUpdate: (String) -> Unit = {}
    ): DrmOperationResult {
        return try {
            val drm = ensureActiveDrm(schemeUuid)
            val listener = MediaDrm.OnExpirationUpdateListener { _, sessionId, expirationTime ->
                onUpdate("ExpirationUpdate(session=${sessionId.toHex()}, time=$expirationTime)")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                drm.setOnExpirationUpdateListener(listenerExecutor, listener)
            } else {
                drm.setOnExpirationUpdateListener(listener, mainHandler)
            }
            DrmOperationResult(
                operation = "setOnExpirationUpdateListener",
                success = true,
                summary = "Registered OnExpirationUpdateListener"
            )
        } catch (t: Throwable) {
            errorResult("setOnExpirationUpdateListener", t)
        }
    }

    /** Clears [MediaDrm.OnExpirationUpdateListener] on the active [MediaDrm] instance. */
    fun clearOnExpirationUpdateListener(): DrmOperationResult {
        val drm = activeDrm ?: return noActiveDrmResult("clearOnExpirationUpdateListener")
        return try {
            drm.clearOnExpirationUpdateListener()
            DrmOperationResult(
                operation = "clearOnExpirationUpdateListener",
                success = true,
                summary = "Cleared OnExpirationUpdateListener"
            )
        } catch (t: Throwable) {
            errorResult("clearOnExpirationUpdateListener", t)
        }
    }

    /** Registers [MediaDrm.OnKeyStatusChangeListener] on the active [MediaDrm] instance. */
    fun setOnKeyStatusChangeListener(
        schemeUuid: UUID = WIDEVINE_UUID,
        onStatusChange: (String) -> Unit = {}
    ): DrmOperationResult {
        return try {
            val drm = ensureActiveDrm(schemeUuid)
            val listener = MediaDrm.OnKeyStatusChangeListener { _, sessionId, keyInfo, hasNewUsableKey ->
                onStatusChange(
                    "KeyStatusChange(session=${sessionId.toHex()}, keys=${keyInfo.size}, usable=$hasNewUsableKey)"
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                drm.setOnKeyStatusChangeListener(listenerExecutor, listener)
            } else {
                drm.setOnKeyStatusChangeListener(listener, mainHandler)
            }
            DrmOperationResult(
                operation = "setOnKeyStatusChangeListener",
                success = true,
                summary = "Registered OnKeyStatusChangeListener"
            )
        } catch (t: Throwable) {
            errorResult("setOnKeyStatusChangeListener", t)
        }
    }

    /** Clears [MediaDrm.OnKeyStatusChangeListener] on the active [MediaDrm] instance. */
    fun clearOnKeyStatusChangeListener(): DrmOperationResult {
        val drm = activeDrm ?: return noActiveDrmResult("clearOnKeyStatusChangeListener")
        return try {
            drm.clearOnKeyStatusChangeListener()
            DrmOperationResult(
                operation = "clearOnKeyStatusChangeListener",
                success = true,
                summary = "Cleared OnKeyStatusChangeListener"
            )
        } catch (t: Throwable) {
            errorResult("clearOnKeyStatusChangeListener", t)
        }
    }

    /** Registers [MediaDrm.OnSessionLostStateListener] on API 29+. */
    fun setOnSessionLostStateListener(
        schemeUuid: UUID = WIDEVINE_UUID,
        onSessionLost: (String) -> Unit = {}
    ): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return apiUnavailableResult("setOnSessionLostStateListener", Build.VERSION_CODES.Q)
        }
        return try {
            val drm = ensureActiveDrm(schemeUuid)
            val listener = MediaDrm.OnSessionLostStateListener { _, sessionId ->
                onSessionLost("SessionLost(session=${sessionId.toHex()})")
            }
            drm.setOnSessionLostStateListener(listenerExecutor, listener)
            DrmOperationResult(
                operation = "setOnSessionLostStateListener",
                success = true,
                summary = "Registered OnSessionLostStateListener"
            )
        } catch (t: Throwable) {
            errorResult("setOnSessionLostStateListener", t)
        }
    }

    /** Clears [MediaDrm.OnSessionLostStateListener] on API 29+. */
    fun clearOnSessionLostStateListener(): DrmOperationResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return apiUnavailableResult("clearOnSessionLostStateListener", Build.VERSION_CODES.Q)
        }
        val drm = activeDrm ?: return noActiveDrmResult("clearOnSessionLostStateListener")
        return try {
            drm.clearOnSessionLostStateListener()
            DrmOperationResult(
                operation = "clearOnSessionLostStateListener",
                success = true,
                summary = "Cleared OnSessionLostStateListener"
            )
        } catch (t: Throwable) {
            errorResult("clearOnSessionLostStateListener", t)
        }
    }

    // -------------------------------------------------------------------------
    // Internal Helpers
    // -------------------------------------------------------------------------

    private fun ensureActiveDrm(schemeUuid: UUID): MediaDrm {
        val current = activeDrm
        if (current != null && activeSchemeUuid == schemeUuid) {
            return current
        }
        release()
        val created = MediaDrm(schemeUuid)
        activeDrm = created
        activeSchemeUuid = schemeUuid
        return created
    }

    private inline fun runWithDrm(
        operation: String,
        schemeUuid: UUID,
        block: (MediaDrm) -> DrmOperationResult
    ): DrmOperationResult {
        val active = activeDrm
        if (active != null && activeSchemeUuid == schemeUuid) {
            return try {
                block(active)
            } catch (t: Throwable) {
                errorResult(operation, t)
            }
        }
        var tempDrm: MediaDrm? = null
        return try {
            tempDrm = MediaDrm(schemeUuid)
            block(tempDrm)
        } catch (t: Throwable) {
            errorResult(operation, t)
        } finally {
            tempDrm?.let { runCatching { closeMediaDrm(it) } }
        }
    }

    private inline fun runWithSession(
        operation: String,
        schemeUuid: UUID,
        sessionId: ByteArray?,
        block: (MediaDrm, ByteArray) -> DrmOperationResult
    ): DrmOperationResult {
        val targetId = sessionId ?: return noActiveSessionResult(operation)
        return runWithDrm(operation, schemeUuid) { drm ->
            block(drm, targetId)
        }
    }

    private fun apiUnavailableResult(operation: String, requiredApi: Int): DrmOperationResult {
        return DrmOperationResult(
            operation = operation,
            success = false,
            summary = "Requires API $requiredApi+ (current: ${Build.VERSION.SDK_INT})"
        )
    }

    private fun noActiveDrmResult(operation: String): DrmOperationResult {
        return DrmOperationResult(
            operation = operation,
            success = false,
            summary = "No active MediaDrm instance; open a session or register a listener first"
        )
    }

    private fun noActiveSessionResult(operation: String): DrmOperationResult {
        return DrmOperationResult(
            operation = operation,
            success = false,
            summary = "No active DRM session; call openSession() first"
        )
    }

    private fun errorResult(operation: String, t: Throwable): DrmOperationResult {
        val label = t.javaClass.simpleName
        val msg = t.localizedMessage ?: "Operation failed"
        val details = mutableListOf<Pair<String, String>>()
        if (t is MediaDrmException && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            details.add("vendorError" to t.vendorError.toString())
            details.add("oemError" to t.oemError.toString())
            details.add("errorContext" to t.errorContext.toString())
        }
        return DrmOperationResult(
            operation = operation,
            success = false,
            summary = "$label: $msg",
            details = details
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun formatSecurityLevel(level: Int): String {
        return when (level) {
            MediaDrm.SECURITY_LEVEL_SW_SECURE_CRYPTO -> "SW_SECURE_CRYPTO"
            MediaDrm.SECURITY_LEVEL_SW_SECURE_DECODE -> "SW_SECURE_DECODE"
            MediaDrm.SECURITY_LEVEL_HW_SECURE_CRYPTO -> "HW_SECURE_CRYPTO"
            MediaDrm.SECURITY_LEVEL_HW_SECURE_DECODE -> "HW_SECURE_DECODE"
            MediaDrm.SECURITY_LEVEL_HW_SECURE_ALL -> "HW_SECURE_ALL"
            MediaDrm.SECURITY_LEVEL_UNKNOWN -> "UNKNOWN"
            else -> "Level($level)"
        }
    }

    @Suppress("DEPRECATION")
    private fun formatMetricsBundle(bundle: PersistableBundle): List<Pair<String, String>> {
        return bundle.keySet().sorted().map { key ->
            key to (bundle.get(key)?.toString() ?: "null")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun formatOfflineLicenseState(state: Int): String {
        return when (state) {
            MediaDrm.OFFLINE_LICENSE_STATE_USABLE -> "Usable"
            MediaDrm.OFFLINE_LICENSE_STATE_RELEASED -> "Released"
            MediaDrm.OFFLINE_LICENSE_STATE_UNKNOWN -> "Unknown"
            else -> "State($state)"
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun formatHdcpLevel(level: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && level == MediaDrm.HDCP_V2_3) {
            return "HDCP 2.3"
        }
        return when (level) {
            MediaDrm.HDCP_NONE -> "HDCP None"
            MediaDrm.HDCP_V1 -> "HDCP 1.x"
            MediaDrm.HDCP_V2 -> "HDCP 2.0"
            MediaDrm.HDCP_V2_1 -> "HDCP 2.1"
            MediaDrm.HDCP_V2_2 -> "HDCP 2.2"
            MediaDrm.HDCP_NO_DIGITAL_OUTPUT -> "No Digital Output"
            MediaDrm.HDCP_LEVEL_UNKNOWN -> "Unknown"
            else -> "Level($level)"
        }
    }

    private fun closeMediaDrm(drm: MediaDrm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            drm.close()
        } else {
            @Suppress("DEPRECATION")
            drm.release()
        }
    }

    companion object {
        val WIDEVINE_UUID: UUID = UUID.fromString("EDEF8BA9-79D6-4ACE-A3C8-27DCD51D21ED")
        val CLEARKEY_UUID: UUID = UUID.fromString("E2719D58-A985-B3C9-781A-B030AF78D30E")
        val PLAYREADY_UUID: UUID = UUID.fromString("9A04F079-9840-4286-AB92-E65BE0885F95")
    }
}
