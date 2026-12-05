package com.example.droidsample.media3lab

import android.content.Context
import android.media.MediaDrm
import android.media.MediaDrmException
import android.media.UnsupportedSchemeException
import android.media.metrics.LogSessionId
import android.media.metrics.MediaMetricsManager
import android.os.Build
import androidx.annotation.RequiresApi
import java.util.UUID

/**
 * Inspects platform [MediaDrm] capabilities (Widevine, ClearKey, PlayReady) and
 * API 31+ [MediaMetricsManager] playback session [LogSessionId] support.
 */
class MediaDrmInspector(context: Context) {

    private val appContext = context.applicationContext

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
