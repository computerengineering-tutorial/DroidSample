package com.example.droidsample.platform36

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
