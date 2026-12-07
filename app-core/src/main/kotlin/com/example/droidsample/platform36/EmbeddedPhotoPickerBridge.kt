package com.example.droidsample.platform36

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.provider.MediaStore
import android.widget.photopicker.EmbeddedPhotoPickerClient
import android.widget.photopicker.EmbeddedPhotoPickerFeatureInfo
import android.widget.photopicker.EmbeddedPhotoPickerProvider
import android.widget.photopicker.EmbeddedPhotoPickerProviderFactory
import android.widget.photopicker.EmbeddedPhotoPickerSession
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Media type filter options for [PickVisualMediaRequest].
 */
enum class VisualMediaFilter {
    IMAGE_ONLY,
    VIDEO_ONLY,
    IMAGE_AND_VIDEO
}

/**
 * Snapshot of system Photo Picker capabilities and current media permission granularity.
 */
data class PhotoPickerCapabilities(
    val maxPickImagesLimit: Int,
    val isSystemPhotoPickerAvailable: Boolean,
    val accessGranularity: PhotoAccessGranularity,
    val supportsPartialAccess: Boolean
)

/**
 * Snapshot of [EmbeddedPhotoPickerProvider] and [EmbeddedPhotoPickerSession] state (API 35+).
 */
data class EmbeddedPickerSessionState(
    val isEmbeddedPickerSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
    val providerCreated: Boolean = false,
    val sessionStateLabel: String = "IDLE",
    val featureInfoSummary: String = "Not configured",
    val surfacePackageAvailable: Boolean = false,
    val grantedUrisCount: Int = 0,
    val revokedUrisCount: Int = 0,
    val selectionCompleteCount: Int = 0,
    val lastError: String? = null
)

/**
 * Diagnostics snapshot for [MediaStore] volumes, cloud provider status, and URI capabilities.
 */
data class MediaStoreDiagnostics(
    val canManageMedia: Boolean = false,
    val mediaStoreVersion: String = "—",
    val externalVolumeNames: List<String> = emptyList(),
    val recentExternalVolumeNames: List<String> = emptyList(),
    val primaryVolumeGeneration: Long = 0L,
    val isCurrentSystemGallery: Boolean = false,
    val cloudProviderSupported: Boolean = false,
    val cloudProviderIsCurrent: Boolean = false,
    val matchConstantsSummary: String = "",
    val lastUriInspection: String = "Select a media URI to inspect"
)

/**
 * Bridge for Android 13/14+ Photo Picker configuration, [MediaStore.getPickImagesMaxLimit],
 * and granular media permission inspection (`READ_MEDIA_VISUAL_USER_SELECTED`).
 */
class EmbeddedPhotoPickerBridge(
    private val context: Context
) {
    private val appContext: Context = context.applicationContext

    private val _capabilities = MutableStateFlow(computeCapabilities())

    /** Observable snapshot of Photo Picker capabilities and media access granularity. */
    val capabilities: StateFlow<PhotoPickerCapabilities> = _capabilities.asStateFlow()

    private val _embeddedState = MutableStateFlow(EmbeddedPickerSessionState())

    /** Observable state of the API 35+ [EmbeddedPhotoPickerSession]. */
    val embeddedState: StateFlow<EmbeddedPickerSessionState> = _embeddedState.asStateFlow()

    private val _mediaStoreDiagnostics = MutableStateFlow(inspectMediaStoreDiagnostics(null))

    /** Observable [MediaStore] volume, cloud-provider, and URI diagnostics. */
    val mediaStoreDiagnostics: StateFlow<MediaStoreDiagnostics> = _mediaStoreDiagnostics.asStateFlow()

    private val pickerExecutor: Executor = Executors.newSingleThreadExecutor()
    private var activeProvider: Any? = null
    private var activeSession: Any? = null

    /**
     * Re-evaluates media permissions and Photo Picker capabilities and updates [capabilities].
     */
    fun refreshCapabilities(): PhotoPickerCapabilities {
        val updated = computeCapabilities()
        _capabilities.value = updated
        return updated
    }

    /**
     * Determines whether the app has [PhotoAccessGranularity.FULL],
     * [PhotoAccessGranularity.PARTIAL_USER_SELECTED] (API 34+), or [PhotoAccessGranularity.DENIED] access.
     */
    fun getPhotoAccessGranularity(): PhotoAccessGranularity {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                getGranularityApi34()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                getGranularityApi33()
            else ->
                getGranularityLegacy()
        }
    }

    /**
     * Returns the runtime permission array appropriate for the current Android API level.
     */
    fun getRequiredMediaPermissions(includeVideo: Boolean = true): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                if (includeVideo) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                } else {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                if (includeVideo) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO
                    )
                } else {
                    arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
                }
            }
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    /**
     * Queries [MediaStore.getPickImagesMaxLimit] on API 33+, or returns [DEFAULT_FALLBACK_MAX_LIMIT].
     */
    fun getPickImagesMaxLimit(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MediaStore.getPickImagesMaxLimit()
        } else {
            DEFAULT_FALLBACK_MAX_LIMIT
        }
    }

    /**
     * Checks whether the Android system Photo Picker is available on this device.
     */
    fun isPhotoPickerAvailable(): Boolean =
        PickVisualMedia.isPhotoPickerAvailable(appContext)

    /**
     * Builds a [PickVisualMediaRequest] for the given [VisualMediaFilter].
     */
    fun buildPickVisualMediaRequest(
        filter: VisualMediaFilter = VisualMediaFilter.IMAGE_AND_VIDEO
    ): PickVisualMediaRequest {
        val visualMediaType = when (filter) {
            VisualMediaFilter.IMAGE_ONLY -> PickVisualMedia.ImageOnly
            VisualMediaFilter.VIDEO_ONLY -> PickVisualMedia.VideoOnly
            VisualMediaFilter.IMAGE_AND_VIDEO -> PickVisualMedia.ImageAndVideo
        }
        return PickVisualMediaRequest(mediaType = visualMediaType)
    }

    /**
     * Builds a [PickVisualMediaRequest] restricted to a specific MIME type (e.g. `"image/gif"`).
     */
    fun buildSingleMimeTypeRequest(mimeType: String): PickVisualMediaRequest =
        PickVisualMediaRequest(mediaType = PickVisualMedia.SingleMimeType(mimeType))

    /**
     * Builds a system Photo Picker [Intent] using [MediaStore.ACTION_PICK_IMAGES] and extras (API 33+).
     */
    fun buildMediaStorePickIntent(
        maxItems: Int = 5,
        ordered: Boolean = true,
        launchAlbumsTab: Boolean = false,
        accentColor: Int? = null
    ): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return Intent(MediaStore.ACTION_PICK_IMAGES).apply {
            putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, maxItems.coerceAtLeast(1))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(MediaStore.EXTRA_PICK_IMAGES_IN_ORDER, ordered)
                putExtra(
                    MediaStore.EXTRA_PICK_IMAGES_LAUNCH_TAB,
                    if (launchAlbumsTab) MediaStore.PICK_IMAGES_TAB_ALBUMS else MediaStore.PICK_IMAGES_TAB_IMAGES
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && accentColor != null) {
                putExtra(MediaStore.EXTRA_PICK_IMAGES_ACCENT_COLOR, accentColor)
            }
        }
    }

    /**
     * Builds an [Intent] for [MediaStore.ACTION_PICK_IMAGES_SETTINGS] (API 33+).
     */
    fun buildPickImagesSettingsIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return Intent(MediaStore.ACTION_PICK_IMAGES_SETTINGS)
    }

    /**
     * Inspects [MediaStore] capabilities, volumes, generation, cloud media provider state, and optional [sampleUri].
     */
    fun inspectMediaStoreDiagnostics(sampleUri: Uri? = null): MediaStoreDiagnostics {
        val resolver = appContext.contentResolver
        val canManage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaStore.canManageMedia(appContext)
        } else {
            false
        }
        val version = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { MediaStore.getVersion(appContext) }.getOrDefault("Unavailable")
        } else {
            "API 30+"
        }
        val externalVolumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getExternalVolumeNames(appContext).sorted() }.getOrDefault(emptyList())
        } else {
            listOf(MediaStore.VOLUME_EXTERNAL, MediaStore.VOLUME_INTERNAL)
        }
        val recentVolumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { MediaStore.getRecentExternalVolumeNames(appContext).sorted() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val generation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.getGeneration(appContext, MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }.getOrDefault(0L)
        } else {
            0L
        }
        val isSystemGallery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.isCurrentSystemGallery(resolver, Process.myUid(), appContext.packageName)
            }.getOrDefault(false)
        } else {
            false
        }
        val cloudAuthority = "com.android.providers.media.photopicker"
        val cloudSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                MediaStore.isSupportedCloudMediaProviderAuthority(resolver, cloudAuthority)
            }.getOrDefault(false)
        } else {
            false
        }
        val cloudCurrent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                MediaStore.isCurrentCloudMediaProviderAuthority(resolver, cloudAuthority)
            }.getOrDefault(false)
        } else {
            false
        }

        val matchSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "MATCH[def=${MediaStore.MATCH_DEFAULT}, inc=${MediaStore.MATCH_INCLUDE}, exc=${MediaStore.MATCH_EXCLUDE}, only=${MediaStore.MATCH_ONLY}] " +
                "ARGS[${MediaStore.QUERY_ARG_MATCH_FAVORITE}, ${MediaStore.QUERY_ARG_MATCH_PENDING}, ${MediaStore.QUERY_ARG_MATCH_TRASHED}]" +
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    ", ${MediaStore.QUERY_ARG_LATEST_SELECTION_ONLY}"
                } else {
                    ""
                }
        } else {
            "API 30+"
        }

        val uriSummary = if (sampleUri != null) {
            inspectMediaUriDetails(sampleUri)
        } else {
            "No URI selected"
        }

        val diagnostics = MediaStoreDiagnostics(
            canManageMedia = canManage,
            mediaStoreVersion = version,
            externalVolumeNames = externalVolumes,
            recentExternalVolumeNames = recentVolumes,
            primaryVolumeGeneration = generation,
            isCurrentSystemGallery = isSystemGallery,
            cloudProviderSupported = cloudSupported,
            cloudProviderIsCurrent = cloudCurrent,
            matchConstantsSummary = matchSummary,
            lastUriInspection = uriSummary
        )
        _mediaStoreDiagnostics.value = diagnostics
        return diagnostics
    }

    /**
     * Builds a preview summary of [EmbeddedPhotoPickerFeatureInfo] (API 35+) using [EmbeddedPhotoPickerFeatureInfo.Builder].
     */
    fun buildEmbeddedFeatureInfoSummary(
        maxLimit: Int = 5,
        ordered: Boolean = true,
        mimeTypes: List<String> = listOf("image/*", "video/*"),
        accentColor: Long = 0xFF6750A4L,
        nightMode: Int = Configuration.UI_MODE_NIGHT_UNDEFINED,
        preSelectedUris: List<Uri> = emptyList()
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return "EmbeddedPhotoPickerFeatureInfo requires API 35+"
        }
        val info = buildFeatureInfoApi35(maxLimit, ordered, mimeTypes, accentColor, nightMode, preSelectedUris)
        val summary = "max=${info.maxSelectionLimit}, ordered=${info.isOrderedSelection}, " +
            "mimes=${info.mimeTypes}, preSelected=${info.preSelectedUris.size}, " +
            "accent=0x${info.accentColor.toString(16)}, night=${info.themeNightMode}"
        _embeddedState.update { it.copy(featureInfoSummary = summary) }
        return summary
    }

    /**
     * Opens an [EmbeddedPhotoPickerSession] via [EmbeddedPhotoPickerProviderFactory] (API 35+).
     */
    fun openEmbeddedPickerSession(
        hostToken: IBinder?,
        displayId: Int,
        width: Int,
        height: Int,
        maxLimit: Int = 5,
        ordered: Boolean = true,
        mimeTypes: List<String> = listOf("image/*", "video/*"),
        preSelectedUris: List<Uri> = emptyList()
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("EmbeddedPhotoPicker requires API 35+"))
        }
        if (hostToken == null) {
            return Result.failure(IllegalStateException("Host window IBinder token is null"))
        }
        return openEmbeddedPickerSessionApi35(
            hostToken = hostToken,
            displayId = displayId,
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1),
            maxLimit = maxLimit,
            ordered = ordered,
            mimeTypes = mimeTypes,
            preSelectedUris = preSelectedUris
        )
    }

    /**
     * Notifies the active [EmbeddedPhotoPickerSession] of a resize, visibility, or expansion change (API 35+).
     */
    fun notifyEmbeddedSession(
        width: Int? = null,
        height: Int? = null,
        visible: Boolean? = null,
        expanded: Boolean? = null,
        config: Configuration? = null
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("EmbeddedPhotoPickerSession requires API 35+"))
        }
        return notifyEmbeddedSessionApi35(width, height, visible, expanded, config)
    }

    /**
     * Requests revocation of [uris] on the active [EmbeddedPhotoPickerSession] or closes the session (API 35+).
     */
    fun closeEmbeddedSession(revokeUris: List<Uri> = emptyList()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            closeEmbeddedSessionApi35(revokeUris)
        }
    }

    /**
     * Creates a [MediaStore] write/favorite/trash/delete [PendingIntent] preview for [uris] (API 30+).
     */
    fun buildMediaStoreRequestSummary(uris: List<Uri>): String {
        if (uris.isEmpty()) return "No URIs provided"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "MediaStore batch requests require API 30+"
        val resolver = appContext.contentResolver
        val ops = buildList {
            runCatching { MediaStore.createWriteRequest(resolver, uris) }.onSuccess { add("write=${it.creatorPackage}") }
            runCatching { MediaStore.createFavoriteRequest(resolver, uris, true) }.onSuccess { add("fav=${it.creatorPackage}") }
            runCatching { MediaStore.createTrashRequest(resolver, uris, true) }.onSuccess { add("trash=${it.creatorPackage}") }
            runCatching { MediaStore.createDeleteRequest(resolver, uris) }.onSuccess { add("delete=${it.creatorPackage}") }
        }
        val summary = if (ops.isEmpty()) "URI scheme unsupported for MediaStore requests" else ops.joinToString(", ")
        _mediaStoreDiagnostics.update { it.copy(lastUriInspection = summary) }
        return summary
    }

    private fun inspectMediaUriDetails(uri: Uri): String {
        val resolver = appContext.contentResolver
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getVolumeName(uri) }.onSuccess { parts.add("vol=$it") }
            runCatching { MediaStore.getRequireOriginal(uri) }.onSuccess { parts.add("reqOrig=$it") }
            runCatching { MediaStore.setRequireOriginal(uri) }.onSuccess { parts.add("origUri=ok") }
            runCatching { MediaStore.setIncludePending(uri) }.onSuccess { parts.add("pendingUri=ok") }
            runCatching { MediaStore.getMediaUri(appContext, uri) }.onSuccess { if (it != null) parts.add("mediaUri=ok") }
            runCatching { MediaStore.getDocumentUri(appContext, uri) }.onSuccess { if (it != null) parts.add("docUri=ok") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { MediaStore.getRedactedUri(resolver, uri) }.onSuccess { parts.add("redacted=ok") }
        }
        runCatching {
            MediaStore.openAssetFileDescriptor(resolver, uri, "r", null)?.close()
        }.onSuccess { parts.add("assetFd=ok") }
        return if (parts.isEmpty()) "Inspected $uri" else parts.joinToString(" • ")
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun buildFeatureInfoApi35(
        maxLimit: Int,
        ordered: Boolean,
        mimeTypes: List<String>,
        accentColor: Long,
        nightMode: Int,
        preSelectedUris: List<Uri>
    ): EmbeddedPhotoPickerFeatureInfo = EmbeddedPhotoPickerFeatureInfo.Builder()
        .setMaxSelectionLimit(maxLimit.coerceIn(1, 50))
        .setOrderedSelection(ordered)
        .setMimeTypes(mimeTypes)
        .setAccentColor(accentColor)
        .setThemeNightMode(nightMode)
        .setPreSelectedUris(preSelectedUris)
        .build()

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun openEmbeddedPickerSessionApi35(
        hostToken: IBinder,
        displayId: Int,
        width: Int,
        height: Int,
        maxLimit: Int,
        ordered: Boolean,
        mimeTypes: List<String>,
        preSelectedUris: List<Uri>
    ): Result<String> = runCatching {
        val provider = (activeProvider as? EmbeddedPhotoPickerProvider)
            ?: EmbeddedPhotoPickerProviderFactory.create(appContext).also { activeProvider = it }
        val featureInfo = buildFeatureInfoApi35(
            maxLimit = maxLimit,
            ordered = ordered,
            mimeTypes = mimeTypes,
            accentColor = 0xFF6750A4L,
            nightMode = Configuration.UI_MODE_NIGHT_UNDEFINED,
            preSelectedUris = preSelectedUris
        )
        val client = object : EmbeddedPhotoPickerClient {
            override fun onSessionOpened(session: EmbeddedPhotoPickerSession) {
                activeSession = session
                val hasSurface = session.surfacePackage != null
                _embeddedState.update {
                    it.copy(
                        providerCreated = true,
                        sessionStateLabel = "OPENED",
                        surfacePackageAvailable = hasSurface,
                        lastError = null
                    )
                }
            }

            override fun onSessionError(throwable: Throwable) {
                _embeddedState.update {
                    it.copy(
                        sessionStateLabel = "ERROR",
                        lastError = throwable.message ?: throwable::class.java.simpleName
                    )
                }
            }

            override fun onUriPermissionGranted(uris: MutableList<Uri>) {
                _embeddedState.update { it.copy(grantedUrisCount = it.grantedUrisCount + uris.size) }
            }

            override fun onUriPermissionRevoked(uris: MutableList<Uri>) {
                _embeddedState.update { it.copy(revokedUrisCount = it.revokedUrisCount + uris.size) }
            }

            override fun onSelectionComplete() {
                _embeddedState.update {
                    it.copy(
                        sessionStateLabel = "SELECTION_COMPLETE",
                        selectionCompleteCount = it.selectionCompleteCount + 1
                    )
                }
            }
        }
        provider.openSession(hostToken, displayId, width, height, featureInfo, pickerExecutor, client)
        _embeddedState.update {
            it.copy(
                providerCreated = true,
                sessionStateLabel = "OPENING",
                lastError = null
            )
        }
        "Requested EmbeddedPhotoPickerSession (${width}x$height)"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun notifyEmbeddedSessionApi35(
        width: Int?,
        height: Int?,
        visible: Boolean?,
        expanded: Boolean?,
        config: Configuration?
    ): Result<Unit> = runCatching {
        val session = activeSession as? EmbeddedPhotoPickerSession
            ?: error("No active EmbeddedPhotoPickerSession")
        if (width != null && height != null) session.notifyResized(width, height)
        if (visible != null) session.notifyVisibilityChanged(visible)
        if (expanded != null) session.notifyPhotoPickerExpanded(expanded)
        if (config != null) session.notifyConfigurationChanged(config)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun closeEmbeddedSessionApi35(revokeUris: List<Uri>) {
        val session = activeSession as? EmbeddedPhotoPickerSession ?: return
        runCatching {
            if (revokeUris.isNotEmpty()) {
                session.requestRevokeUriPermission(revokeUris)
            }
            session.close()
        }
        activeSession = null
        _embeddedState.update {
            it.copy(
                sessionStateLabel = "CLOSED",
                surfacePackageAvailable = false
            )
        }
    }

    private fun computeCapabilities(): PhotoPickerCapabilities = PhotoPickerCapabilities(
        maxPickImagesLimit = getPickImagesMaxLimit(),
        isSystemPhotoPickerAvailable = isPhotoPickerAvailable(),
        accessGranularity = getPhotoAccessGranularity(),
        supportsPartialAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    )

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun getGranularityApi34(): PhotoAccessGranularity {
        if (hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
        ) {
            return PhotoAccessGranularity.FULL
        }
        if (hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)) {
            return PhotoAccessGranularity.PARTIAL_USER_SELECTED
        }
        return PhotoAccessGranularity.DENIED
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getGranularityApi33(): PhotoAccessGranularity {
        return if (hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
        ) {
            PhotoAccessGranularity.FULL
        } else {
            PhotoAccessGranularity.DENIED
        }
    }

    private fun getGranularityLegacy(): PhotoAccessGranularity {
        return if (hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)) {
            PhotoAccessGranularity.FULL
        } else {
            PhotoAccessGranularity.DENIED
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val DEFAULT_FALLBACK_MAX_LIMIT = 100
    }
}
