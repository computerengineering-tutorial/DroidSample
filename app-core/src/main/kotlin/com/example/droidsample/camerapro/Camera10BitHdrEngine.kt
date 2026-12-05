package com.example.droidsample.camerapro

import android.graphics.ColorSpace
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.ColorSpaceProfiles
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.OutputConfiguration
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Inspects Camera2 10-bit HDR dynamic range profiles (API 33+) and color space profiles (API 34+),
 * and configures [OutputConfiguration] instances for HDR capture.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class Camera10BitHdrEngine(
    private val cameraManager: CameraManager
) {
    private val _hdrProfiles = MutableStateFlow<List<HdrProfileInfo>>(emptyList())
    val hdrProfiles: StateFlow<List<HdrProfileInfo>> = _hdrProfiles.asStateFlow()

    private val _colorSpaceProfiles = MutableStateFlow<List<ColorSpaceProfileInfo>>(emptyList())
    val colorSpaceProfiles: StateFlow<List<ColorSpaceProfileInfo>> = _colorSpaceProfiles.asStateFlow()

    /**
     * Queries [CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES] for [cameraId].
     */
    fun inspectDynamicRangeProfiles(cameraId: String): CameraProResult<List<HdrProfileInfo>> {
        return try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val profiles = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES)
                ?: return CameraProResult.Unsupported(
                    reason = "Device camera $cameraId does not advertise DynamicRangeProfiles",
                    requiredApiLevel = Build.VERSION_CODES.TIRAMISU
                )

            val mapped = profiles.supportedProfiles.map { profileId ->
                HdrProfileInfo(
                    profileName = profileNameFor(profileId),
                    profileId = profileId,
                    is10Bit = isTenBitProfile(profileId),
                    supportedConcurrentProfiles = profiles.getProfileCaptureRequestConstraints(profileId),
                    hasExtraLatency = profiles.isExtraLatencyPresent(profileId)
                )
            }.sortedBy { it.profileId }

            _hdrProfiles.value = mapped
            CameraProResult.Success(mapped)
        } catch (e: SecurityException) {
            CameraProResult.PermissionDenied("android.permission.CAMERA")
        } catch (e: Exception) {
            CameraProResult.Error("Failed to inspect dynamic range profiles for $cameraId", e)
        }
    }

    /**
     * Queries [CameraCharacteristics.REQUEST_AVAILABLE_COLOR_SPACE_PROFILES] (API 34+) for [cameraId].
     */
    fun inspectColorSpaceProfiles(
        cameraId: String,
        imageFormat: Int = ImageFormat.PRIVATE
    ): CameraProResult<List<ColorSpaceProfileInfo>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return CameraProResult.Unsupported(
                reason = "ColorSpaceProfiles requires Android 14 (API 34)",
                requiredApiLevel = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            )
        }

        return try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val colorSpaceProfiles = getColorSpaceProfilesApi34(characteristics)
                ?: return CameraProResult.Unsupported(
                    reason = "Device camera $cameraId does not advertise ColorSpaceProfiles",
                    requiredApiLevel = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                )

            val supported = mapColorSpaceProfilesApi34(colorSpaceProfiles, imageFormat)
            _colorSpaceProfiles.value = supported
            CameraProResult.Success(supported)
        } catch (e: SecurityException) {
            CameraProResult.PermissionDenied("android.permission.CAMERA")
        } catch (e: Exception) {
            CameraProResult.Error("Failed to inspect color space profiles for $cameraId", e)
        }
    }

    /**
     * Creates and configures an [OutputConfiguration] with the requested 10-bit [dynamicRangeProfile].
     * Note: Color space is configured at the [android.hardware.camera2.params.SessionConfiguration] level (API 34+).
     */
    fun buildHdrOutputConfiguration(
        surface: Surface,
        dynamicRangeProfile: Long = DynamicRangeProfiles.HLG10
    ): CameraProResult<OutputConfiguration> {
        return try {
            val config = OutputConfiguration(surface).apply {
                setDynamicRangeProfile(dynamicRangeProfile)
            }
            CameraProResult.Success(config)
        } catch (e: IllegalArgumentException) {
            CameraProResult.Error("Invalid HDR profile configuration", e)
        } catch (e: Exception) {
            CameraProResult.Error("Failed to build HDR OutputConfiguration", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun getColorSpaceProfilesApi34(
        characteristics: CameraCharacteristics
    ): ColorSpaceProfiles? {
        return characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_COLOR_SPACE_PROFILES)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun mapColorSpaceProfilesApi34(
        profiles: ColorSpaceProfiles,
        imageFormat: Int
    ): List<ColorSpaceProfileInfo> {
        return profiles.getSupportedColorSpaces(imageFormat).map { named ->
            ColorSpaceProfileInfo(
                colorSpaceName = named.name,
                colorSpaceId = ColorSpace.get(named).id,
                imageFormat = imageFormat,
                supportedDynamicRangeProfiles = profiles.getSupportedDynamicRangeProfiles(named, imageFormat)
            )
        }.sortedBy { it.colorSpaceId }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun applyColorSpaceApi34(
        sessionConfig: android.hardware.camera2.params.SessionConfiguration,
        colorSpace: ColorSpace.Named
    ) {
        sessionConfig.setColorSpace(colorSpace)
    }

    private fun isTenBitProfile(profileId: Long): Boolean {
        return when (profileId) {
            DynamicRangeProfiles.HLG10,
            DynamicRangeProfiles.HDR10,
            DynamicRangeProfiles.HDR10_PLUS,
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_REF,
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_REF_PO,
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM,
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM_PO -> true
            else -> false
        }
    }

    private fun profileNameFor(profileId: Long): String {
        return when (profileId) {
            DynamicRangeProfiles.STANDARD -> "STANDARD"
            DynamicRangeProfiles.HLG10 -> "HLG10"
            DynamicRangeProfiles.HDR10 -> "HDR10"
            DynamicRangeProfiles.HDR10_PLUS -> "HDR10_PLUS"
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_REF -> "DOLBY_VISION_10B_HDR_REF"
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_REF_PO -> "DOLBY_VISION_10B_HDR_REF_PO"
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM -> "DOLBY_VISION_10B_HDR_OEM"
            DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM_PO -> "DOLBY_VISION_10B_HDR_OEM_PO"
            DynamicRangeProfiles.DOLBY_VISION_8B_HDR_REF -> "DOLBY_VISION_8B_HDR_REF"
            DynamicRangeProfiles.DOLBY_VISION_8B_HDR_REF_PO -> "DOLBY_VISION_8B_HDR_REF_PO"
            DynamicRangeProfiles.DOLBY_VISION_8B_HDR_OEM -> "DOLBY_VISION_8B_HDR_OEM"
            DynamicRangeProfiles.DOLBY_VISION_8B_HDR_OEM_PO -> "DOLBY_VISION_8B_HDR_OEM_PO"
            else -> "CUSTOM_PROFILE_$profileId"
        }
    }
}
