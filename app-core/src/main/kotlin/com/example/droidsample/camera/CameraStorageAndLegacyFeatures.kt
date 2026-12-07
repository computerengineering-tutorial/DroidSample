@file:Suppress("DEPRECATION")

package com.example.droidsample.camera

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.Camera
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * -------------------------------------------------------------------------------------------------
 * 1. CameraMediaStoreHelper
 * -------------------------------------------------------------------------------------------------
 * Manages direct saving of photos and videos into public shared storage (DCIM and Movies)
 * utilizing [MediaStore] with Android 10+ (API 29+) scoped storage support, [MediaStore.MediaColumns.IS_PENDING]
 * publication flags, and legacy fallback with [MediaScannerConnection].
 */
object CameraMediaStoreHelper {

    private const val TAG = "CameraMediaStoreHelper"

    /**
     * Saves raw JPEG image bytes directly into the public DCIM gallery folder under the specified sub-directory.
     *
     * On Android 10+ (API 29+), this sets [MediaStore.Images.Media.RELATIVE_PATH] to "DCIM/{subFolder}" and
     * flags the entry as [MediaStore.Images.Media.IS_PENDING] = 1 while writing the content stream. Once the
     * stream is flushed, [MediaStore.Images.Media.IS_PENDING] is flipped back to 0 to publish immediately to
     * Google Photos and system media galleries.
     *
     * @param context Application or activity context.
     * @param imageBytes Encoded image bytes (e.g. JPEG).
     * @param displayName The file name to use (e.g. "IMG_20261117_120000.jpg").
     * @param subFolder Subfolder inside DCIM (defaults to "DroidSample").
     * @return The resulting content [Uri] if successful, or null on failure.
     */
    fun saveImageToPublicDcim(
        context: Context,
        imageBytes: ByteArray,
        displayName: String,
        subFolder: String = "DroidSample"
    ): Uri? {
        val fileName = if (displayName.endsWith(".jpg", ignoreCase = true) ||
            displayName.endsWith(".jpeg", ignoreCase = true)
        ) {
            displayName
        } else {
            "$displayName.jpg"
        }

        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/$subFolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                val dcimDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                    subFolder
                )
                if (!dcimDir.exists()) {
                    dcimDir.mkdirs()
                }
                val destinationFile = File(dcimDir, fileName)
                put(MediaStore.Images.Media.DATA, destinationFile.absolutePath)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: run {
                Log.e(TAG, "Failed to create MediaStore entry for image: $fileName")
                return null
            }

        return try {
            resolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(imageBytes)
                outputStream.flush()
            } ?: run {
                resolver.delete(uri, null, null)
                Log.e(TAG, "Failed to open output stream for image: $uri")
                return null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publishValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
            } else {
                val legacyPath = contentValues.getAsString(MediaStore.Images.Media.DATA)
                if (legacyPath != null) {
                    triggerMediaScan(context, File(legacyPath))
                }
            }
            uri
        } catch (e: Exception) {
            Log.e(TAG, "Exception writing image bytes to MediaStore URI: $uri", e)
            try {
                resolver.delete(uri, null, null)
            } catch (cleanupEx: Exception) {
                Log.w(TAG, "Failed to cleanup incomplete MediaStore entry", cleanupEx)
            }
            null
        }
    }

    /**
     * Convenience overload to compress and save a [Bitmap] directly to public DCIM storage.
     */
    fun saveBitmapToPublicDcim(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
        subFolder: String = "DroidSample",
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG,
        quality: Int = 95
    ): Uri? {
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(format, quality, stream)
        return saveImageToPublicDcim(context, stream.toByteArray(), displayName, subFolder)
    }

    /**
     * Copies a recorded video file into the public Movies directory under the specified subfolder.
     *
     * Handles [MediaStore.Video.Media.RELATIVE_PATH] and [MediaStore.Video.Media.IS_PENDING] on Android 10+
     * to safely stream video data and publish it to gallery apps once transmission completes.
     *
     * @param context Application or activity context.
     * @param sourceVideoFile The source local video file to copy into public Movies.
     * @param displayName Target file name (e.g. "VID_20261117_120000.mp4").
     * @param subFolder Subfolder inside Movies (defaults to "DroidSample").
     * @return The resulting content [Uri] if successful, or null on failure.
     */
    fun saveVideoToPublicMovies(
        context: Context,
        sourceVideoFile: File,
        displayName: String,
        subFolder: String = "DroidSample"
    ): Uri? {
        if (!sourceVideoFile.exists() || !sourceVideoFile.canRead()) {
            Log.e(TAG, "Source video file not readable: ${sourceVideoFile.absolutePath}")
            return null
        }

        val fileName = if (displayName.endsWith(".mp4", ignoreCase = true) ||
            displayName.endsWith(".mkv", ignoreCase = true) ||
            displayName.endsWith(".webm", ignoreCase = true)
        ) {
            displayName
        } else {
            "$displayName.mp4"
        }

        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/$subFolder")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            } else {
                val moviesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    subFolder
                )
                if (!moviesDir.exists()) {
                    moviesDir.mkdirs()
                }
                val destinationFile = File(moviesDir, fileName)
                put(MediaStore.Video.Media.DATA, destinationFile.absolutePath)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: run {
                Log.e(TAG, "Failed to create MediaStore entry for video: $fileName")
                return null
            }

        return try {
            resolver.openOutputStream(uri)?.use { outputStream ->
                sourceVideoFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
                outputStream.flush()
            } ?: run {
                resolver.delete(uri, null, null)
                Log.e(TAG, "Failed to open output stream for video: $uri")
                return null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
            } else {
                val legacyPath = contentValues.getAsString(MediaStore.Video.Media.DATA)
                if (legacyPath != null) {
                    triggerMediaScan(context, File(legacyPath))
                }
            }
            uri
        } catch (e: Exception) {
            Log.e(TAG, "Exception copying video file to MediaStore URI: $uri", e)
            try {
                resolver.delete(uri, null, null)
            } catch (cleanupEx: Exception) {
                Log.w(TAG, "Failed to cleanup incomplete MediaStore video entry", cleanupEx)
            }
            null
        }
    }

    /**
     * Triggers the Android media scanner on a specific file so it becomes indexed and queryable in galleries.
     *
     * @param context Application or activity context.
     * @param file Target file to scan.
     * @param onComplete Callback invoked with the indexed content [Uri] (or null on failure).
     */
    fun triggerMediaScan(
        context: Context,
        file: File,
        onComplete: (Uri?) -> Unit = {}
    ) {
        MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(file.absolutePath),
            null
        ) { _, uri ->
            onComplete(uri)
        }
    }

    /**
     * Overloaded scanner triggering for absolute paths with optional explicit MIME type.
     */
    fun triggerMediaScan(
        context: Context,
        path: String,
        mimeType: String? = null,
        onComplete: (Uri?) -> Unit = {}
    ) {
        MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(path),
            if (mimeType != null) arrayOf(mimeType) else null
        ) { _, uri ->
            onComplete(uri)
        }
    }
}

/**
 * -------------------------------------------------------------------------------------------------
 * 2. CameraExifHelper
 * -------------------------------------------------------------------------------------------------
 * Comprehensive EXIF metadata reading and writing using [androidx.exifinterface.media.ExifInterface].
 */

/**
 * Encapsulates rich EXIF photographic metadata and GPS positioning.
 */
data class ExifMetadata(
    val make: String? = null,
    val model: String? = null,
    val fNumber: Double? = null,
    val exposureTimeSec: Double? = null,
    val iso: Int? = null,
    val focalLengthMm: Double? = null,
    val flashFired: Boolean? = null,
    val whiteBalance: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitude: Double? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val orientation: Int? = null
)

/**
 * Helper for reading and writing EXIF photographic metadata and GPS tags on image files and streams.
 */
object CameraExifHelper {

    private const val TAG = "CameraExifHelper"

    /**
     * Reads photographic attributes and GPS coordinates from a file into [ExifMetadata].
     *
     * @param file Target image file (JPEG, DNG, etc.).
     * @return Extracted [ExifMetadata].
     */
    fun readExif(file: File): ExifMetadata {
        val exif = ExifInterface(file)
        return extractMetadata(exif, file.lastModified())
    }

    /**
     * Reads photographic attributes and GPS coordinates from an [InputStream].
     */
    fun readExif(inputStream: InputStream, fallbackTimestamp: Long = System.currentTimeMillis()): ExifMetadata {
        val exif = ExifInterface(inputStream)
        return extractMetadata(exif, fallbackTimestamp)
    }

    /**
     * Reads photographic attributes from a file path.
     */
    fun readExif(filePath: String): ExifMetadata {
        return readExif(File(filePath))
    }

    private fun extractMetadata(exif: ExifInterface, fallbackTimestamp: Long): ExifMetadata {
        val make = exif.getAttribute(ExifInterface.TAG_MAKE)
        val model = exif.getAttribute(ExifInterface.TAG_MODEL)

        val fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0).takeIf { it > 0.0 }
            ?: exif.getAttributeDouble(ExifInterface.TAG_APERTURE_VALUE, -1.0).takeIf { it > 0.0 }

        val exposureTime = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0).takeIf { it > 0.0 }

        val iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, -1).takeIf { it > 0 }
            ?: exif.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, -1).takeIf { it > 0 }

        val focalLength = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0).takeIf { it > 0.0 }

        val flashVal = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1)
        val flashFired = if (flashVal >= 0) (flashVal and 1) != 0 else null

        val wbInt = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
        val whiteBalance = when (wbInt) {
            ExifInterface.WHITE_BALANCE_AUTO.toInt() -> "AUTO"
            ExifInterface.WHITE_BALANCE_MANUAL.toInt() -> "MANUAL"
            else -> exif.getAttribute(ExifInterface.TAG_WHITE_BALANCE)
        }

        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
            .takeIf { it != ExifInterface.ORIENTATION_UNDEFINED }

        val latLong = exif.latLong
        val latitude = latLong?.getOrNull(0)
        val longitude = latLong?.getOrNull(1)

        val rawAlt = exif.getAltitude(Double.NaN)
        val altitude = if (!rawAlt.isNaN()) rawAlt else null

        val parsedDateTime = exif.dateTime
        val timestamp = if (parsedDateTime != null && parsedDateTime > 0L) parsedDateTime else fallbackTimestamp

        return ExifMetadata(
            make = make,
            model = model,
            fNumber = fNumber,
            exposureTimeSec = exposureTime,
            iso = iso,
            focalLengthMm = focalLength,
            flashFired = flashFired,
            whiteBalance = whiteBalance,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            timestamp = timestamp,
            orientation = orientation
        )
    }

    /**
     * Writes comprehensive metadata into the specified file, including GPS tags and photographic attributes.
     *
     * @param file Target image file to modify.
     * @param metadata The [ExifMetadata] attributes to write.
     */
    fun writeExif(file: File, metadata: ExifMetadata) {
        val exif = ExifInterface(file)
        applyMetadataToExif(exif, metadata)
        exif.saveAttributes()
    }

    /**
     * Overload to write EXIF attributes by file path.
     */
    fun writeExif(filePath: String, metadata: ExifMetadata) {
        writeExif(File(filePath), metadata)
    }

    private fun applyMetadataToExif(exif: ExifInterface, metadata: ExifMetadata) {
        metadata.make?.let { exif.setAttribute(ExifInterface.TAG_MAKE, it) }
        metadata.model?.let { exif.setAttribute(ExifInterface.TAG_MODEL, it) }

        metadata.fNumber?.let {
            exif.setAttribute(ExifInterface.TAG_F_NUMBER, it.toString())
        }

        metadata.exposureTimeSec?.let {
            exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, it.toString())
        }

        metadata.iso?.let {
            exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it.toString())
            exif.setAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS, it.toString())
        }

        metadata.focalLengthMm?.let {
            val rational = "${(it * 1000).toLong()}/1000"
            exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, rational)
        }

        metadata.flashFired?.let {
            exif.setAttribute(ExifInterface.TAG_FLASH, if (it) "1" else "0")
        }

        metadata.whiteBalance?.let { wb ->
            val value = when (wb.trim().uppercase()) {
                "AUTO", "0" -> ExifInterface.WHITE_BALANCE_AUTO.toString()
                "MANUAL", "1" -> ExifInterface.WHITE_BALANCE_MANUAL.toString()
                else -> wb
            }
            exif.setAttribute(ExifInterface.TAG_WHITE_BALANCE, value)
        }

        metadata.orientation?.let {
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, it.toString())
        }

        // Formatted timestamp
        val dateFormat = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        val formattedDate = dateFormat.format(Date(metadata.timestamp))
        exif.setAttribute(ExifInterface.TAG_DATETIME, formattedDate)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formattedDate)
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, formattedDate)

        // GPS coordinates
        if (metadata.latitude != null && metadata.longitude != null) {
            try {
                exif.setLatLong(metadata.latitude, metadata.longitude)
            } catch (e: Throwable) {
                Log.w(TAG, "setLatLong threw exception, falling back to manual rational format", e)
                val latRef = if (metadata.latitude >= 0.0) "N" else "S"
                val lonRef = if (metadata.longitude >= 0.0) "E" else "W"
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toGpsRationalString(metadata.latitude))
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, latRef)
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toGpsRationalString(metadata.longitude))
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, lonRef)
            }
        }

        if (metadata.altitude != null) {
            try {
                exif.setAltitude(metadata.altitude)
            } catch (e: Throwable) {
                Log.w(TAG, "setAltitude threw exception, falling back to manual rational format", e)
                val altAbs = abs(metadata.altitude)
                val altRef = if (metadata.altitude >= 0.0) "0" else "1"
                val altRational = "${(altAbs * 1000).roundToLong()}/1000"
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, altRational)
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, altRef)
            }
        }
    }

    /**
     * Converts a decimal latitude or longitude degree coordinate into the standard EXIF rational string:
     * "degrees/1,minutes/1,secondsRational/1000".
     */
    fun toGpsRationalString(coordinate: Double): String {
        val absCoord = abs(coordinate)
        val degrees = absCoord.toInt()
        val remainderMinutes = (absCoord - degrees) * 60.0
        val minutes = remainderMinutes.toInt()
        val remainderSeconds = (remainderMinutes - minutes) * 60.0
        val secondsRational = (remainderSeconds * 1000.0).roundToLong()
        return "$degrees/1,$minutes/1,$secondsRational/1000"
    }
}

/**
 * -------------------------------------------------------------------------------------------------
 * 3. CameraIntentExtrasHelper
 * -------------------------------------------------------------------------------------------------
 * Configures system camera capture intents with OEM-specific and platform extras (e.g. quickCapture,
 * front-camera request, size limits, and duration limits).
 */
object CameraIntentExtrasHelper {

    /** Request quick capture mode to skip preview confirmation on OEM camera apps. */
    const val EXTRA_QUICK_CAPTURE = "android.intent.extra.quickCapture"

    /** Standard and OEM extras for launching the front-facing camera. */
    const val EXTRA_USE_FRONT_CAMERA = "android.intent.extra.USE_FRONT_CAMERA"
    const val EXTRA_CAMERA_FACING = "android.intent.extras.CAMERA_FACING"
    const val EXTRA_LENS_FACING_FRONT = "android.intent.extras.LENS_FACING_FRONT"

    /**
     * Enhances a capture intent ([MediaStore.ACTION_IMAGE_CAPTURE] or [MediaStore.ACTION_VIDEO_CAPTURE])
     * with extra parameters controlling front/back camera selection, quick capture bypassing,
     * video recording duration limits, and file size thresholds.
     *
     * @param intent The base capture intent to enhance.
     * @param quickCapture Whether to request instant capture without review screen.
     * @param useFrontCamera Whether to request opening the front-facing camera.
     * @param maxDurationSecs Maximum video duration in seconds ([MediaStore.EXTRA_DURATION_LIMIT]).
     * @param maxSizeBytes Maximum recording file size in bytes ([MediaStore.EXTRA_SIZE_LIMIT]).
     * @return The configured [Intent] instance.
     */
    fun enhanceCaptureIntent(
        intent: Intent,
        quickCapture: Boolean = true,
        useFrontCamera: Boolean = false,
        maxDurationSecs: Int = 60,
        maxSizeBytes: Long = 100_000_000L
    ): Intent {
        intent.putExtra(EXTRA_QUICK_CAPTURE, quickCapture)

        if (useFrontCamera) {
            intent.putExtra(EXTRA_USE_FRONT_CAMERA, true)
            intent.putExtra(EXTRA_CAMERA_FACING, 1) // 1 = Camera.CameraInfo.CAMERA_FACING_FRONT
            intent.putExtra(EXTRA_LENS_FACING_FRONT, 1)
        } else {
            intent.putExtra(EXTRA_USE_FRONT_CAMERA, false)
            intent.putExtra(EXTRA_CAMERA_FACING, 0) // 0 = Camera.CameraInfo.CAMERA_FACING_BACK
        }

        if (maxDurationSecs > 0) {
            intent.putExtra(MediaStore.EXTRA_DURATION_LIMIT, maxDurationSecs)
        }

        if (maxSizeBytes > 0L) {
            intent.putExtra(MediaStore.EXTRA_SIZE_LIMIT, maxSizeBytes)
        }

        return intent
    }

    /**
     * Builds and enhances a photo capture intent configured with an output destination URI.
     */
    fun createPhotoCaptureIntent(
        destinationUri: Uri,
        quickCapture: Boolean = true,
        useFrontCamera: Boolean = false
    ): Intent {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, destinationUri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return enhanceCaptureIntent(
            intent = intent,
            quickCapture = quickCapture,
            useFrontCamera = useFrontCamera,
            maxDurationSecs = 0,
            maxSizeBytes = 0L
        )
    }

    /**
     * Builds and enhances a video capture intent configured with an output destination URI and constraints.
     */
    fun createVideoCaptureIntent(
        destinationUri: Uri,
        quickCapture: Boolean = false,
        useFrontCamera: Boolean = false,
        maxDurationSecs: Int = 60,
        maxSizeBytes: Long = 100_000_000L
    ): Intent {
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, destinationUri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return enhanceCaptureIntent(
            intent = intent,
            quickCapture = quickCapture,
            useFrontCamera = useFrontCamera,
            maxDurationSecs = maxDurationSecs,
            maxSizeBytes = maxSizeBytes
        )
    }
}

/**
 * -------------------------------------------------------------------------------------------------
 * 4. Camera1LegacyFeaturesHelper
 * -------------------------------------------------------------------------------------------------
 * Advanced control features for the legacy Camera1 API ([android.hardware.Camera]), including hardware
 * face detection listeners, color effects, auto-exposure / auto-white-balance locks, anti-banding,
 * shutter sound suppression, and raw NV21 preview frame luminance histogram computation.
 */
object Camera1LegacyFeaturesHelper {

    private const val TAG = "Camera1LegacyFeatures"

    // Supported color effect constants
    const val COLOR_EFFECT_NONE = Camera.Parameters.EFFECT_NONE
    const val COLOR_EFFECT_MONO = Camera.Parameters.EFFECT_MONO
    const val COLOR_EFFECT_NEGATIVE = Camera.Parameters.EFFECT_NEGATIVE
    const val COLOR_EFFECT_SOLARIZE = Camera.Parameters.EFFECT_SOLARIZE
    const val COLOR_EFFECT_SEPIA = Camera.Parameters.EFFECT_SEPIA
    const val COLOR_EFFECT_POSTERIZE = Camera.Parameters.EFFECT_POSTERIZE
    const val COLOR_EFFECT_WHITEBOARD = Camera.Parameters.EFFECT_WHITEBOARD
    const val COLOR_EFFECT_BLACKBOARD = Camera.Parameters.EFFECT_BLACKBOARD
    const val COLOR_EFFECT_AQUA = Camera.Parameters.EFFECT_AQUA

    // Antibanding constants
    const val ANTIBANDING_AUTO = Camera.Parameters.ANTIBANDING_AUTO
    const val ANTIBANDING_50HZ = Camera.Parameters.ANTIBANDING_50HZ
    const val ANTIBANDING_60HZ = Camera.Parameters.ANTIBANDING_60HZ
    const val ANTIBANDING_OFF = Camera.Parameters.ANTIBANDING_OFF

    /**
     * Enables hardware face detection on an active legacy Camera instance.
     *
     * Inspects [Camera.Parameters.getMaxNumDetectedFaces] and attaches a [Camera.FaceDetectionListener]
     * before starting face detection via [Camera.startFaceDetection].
     *
     * @param camera Active legacy Camera instance.
     * @param onFaces Callback invoked with detected faces on each frame.
     * @return True if face detection was successfully enabled, false if unsupported or failed.
     */
    fun enableLegacyFaceDetection(
        camera: Camera,
        onFaces: (List<Camera.Face>) -> Unit
    ): Boolean {
        return try {
            val params = camera.parameters ?: return false
            if (params.maxNumDetectedFaces > 0) {
                camera.setFaceDetectionListener { faces, _ ->
                    val faceList = faces?.toList() ?: emptyList()
                    onFaces(faceList)
                }
                camera.startFaceDetection()
                true
            } else {
                Log.w(TAG, "Face detection not supported on this Camera1 device (maxNumDetectedFaces == 0)")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error enabling legacy face detection", e)
            false
        }
    }

    /**
     * Stops face detection and unregisters the listener.
     */
    fun stopLegacyFaceDetection(camera: Camera): Boolean {
        return try {
            camera.stopFaceDetection()
            camera.setFaceDetectionListener(null)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping legacy face detection", e)
            false
        }
    }

    /**
     * Applies a legacy color effect (e.g. Mono, Negative, Sepia, Aqua, Solarize, Posterize)
     * if supported by the camera device.
     *
     * @param camera Active legacy Camera instance.
     * @param effect Color effect constant (e.g. [COLOR_EFFECT_MONO], [COLOR_EFFECT_SEPIA]).
     * @return True if the effect was applied, false if unsupported or on error.
     */
    fun applyLegacyColorEffect(camera: Camera, effect: String): Boolean {
        return try {
            val params = camera.parameters ?: return false
            val supported = params.supportedColorEffects ?: return false
            if (supported.contains(effect)) {
                params.colorEffect = effect
                camera.parameters = params
                true
            } else {
                Log.w(TAG, "Color effect '$effect' not supported. Available: $supported")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply color effect '$effect'", e)
            false
        }
    }

    /**
     * Sets or releases the Auto Exposure (AE) lock.
     *
     * @param camera Active legacy Camera instance.
     * @param lock True to freeze exposure, false to resume auto exposure.
     * @return True if successful, false if unsupported or on error.
     */
    fun setAeLock(camera: Camera, lock: Boolean): Boolean {
        return try {
            val params = camera.parameters ?: return false
            if (params.isAutoExposureLockSupported) {
                params.autoExposureLock = lock
                camera.parameters = params
                true
            } else {
                Log.w(TAG, "Auto exposure lock is not supported on this device")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set auto exposure lock to $lock", e)
            false
        }
    }

    /**
     * Sets or releases the Auto White Balance (AWB) lock.
     *
     * @param camera Active legacy Camera instance.
     * @param lock True to freeze white balance, false to resume auto white balance.
     * @return True if successful, false if unsupported or on error.
     */
    fun setAwbLock(camera: Camera, lock: Boolean): Boolean {
        return try {
            val params = camera.parameters ?: return false
            if (params.isAutoWhiteBalanceLockSupported) {
                params.autoWhiteBalanceLock = lock
                camera.parameters = params
                true
            } else {
                Log.w(TAG, "Auto white balance lock is not supported on this device")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set auto white balance lock to $lock", e)
            false
        }
    }

    /**
     * Configures the camera anti-banding filter (e.g. 50Hz, 60Hz, auto, off) to eliminate flicker.
     *
     * @param camera Active legacy Camera instance.
     * @param mode Antibanding constant (e.g. [ANTIBANDING_AUTO], [ANTIBANDING_50HZ]).
     * @return True if set successfully, false if unsupported or on error.
     */
    fun setAntiBanding(camera: Camera, mode: String): Boolean {
        return try {
            val params = camera.parameters ?: return false
            val supported = params.supportedAntibanding ?: return false
            if (supported.contains(mode)) {
                params.antibanding = mode
                camera.parameters = params
                true
            } else {
                Log.w(TAG, "Antibanding mode '$mode' not supported. Available: $supported")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set antibanding mode '$mode'", e)
            false
        }
    }

    /**
     * Controls the legacy camera shutter sound.
     *
     * On devices and regions where disabling the shutter sound is legally permissible, calling this with
     * [canDisable] = true will silence the capture sound via [Camera.enableShutterSound] with false.
     *
     * @param camera Active legacy Camera instance.
     * @param canDisable True to request disabling the shutter sound, false to re-enable it.
     * @return True if the requested sound state was successfully configured, false otherwise.
     */
    fun disableShutterSound(camera: Camera, canDisable: Boolean = true): Boolean {
        return try {
            // When canDisable == true, we disable shutter sound (enableShutterSound(false))
            val soundEnabled = !canDisable
            camera.enableShutterSound(soundEnabled)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set shutter sound state (canDisable=$canDisable)", e)
            false
        }
    }

    /**
     * Checks whether the device hardware permits disabling the camera shutter sound.
     */
    fun canDisableShutterSound(cameraId: Int): Boolean {
        return try {
            val info = Camera.CameraInfo()
            Camera.getCameraInfo(cameraId, info)
            info.canDisableShutterSound
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query CameraInfo for ID $cameraId", e)
            false
        }
    }

    /**
     * Computes a normalized 64-bin luminance histogram from the raw Y plane of an NV21 frame.
     *
     * In the standard NV21 color space, the first `width * height` bytes constitute the Y (luminance) plane,
     * where each byte ranges from 0 to 255. Luminance values are mapped into 64 uniform bins (bin = y / 4),
     * and each bin represents the fractional pixel frequency (sum of all bins = 1.0f).
     *
     * @param nv21Bytes Raw NV21 frame byte array.
     * @param width Frame width in pixels.
     * @param height Frame height in pixels.
     * @return A 64-element [FloatArray] of normalized luminance distribution.
     */
    fun computeNv21Histogram(nv21Bytes: ByteArray, width: Int, height: Int): FloatArray {
        val numBins = 64
        val histogram = FloatArray(numBins)
        val totalPixels = width * height
        if (totalPixels <= 0 || nv21Bytes.size < totalPixels) {
            return histogram
        }

        val counts = IntArray(numBins)
        for (i in 0 until totalPixels) {
            val y = nv21Bytes[i].toInt() and 0xFF
            val bin = y shr 2 // Maps 0..255 into 0..63
            counts[bin]++
        }

        val total = totalPixels.toFloat()
        for (i in 0 until numBins) {
            histogram[i] = counts[i] / total
        }

        return histogram
    }

    /**
     * Computes raw unnormalized bin pixel counts from an NV21 frame.
     */
    fun computeNv21HistogramCounts(
        nv21Bytes: ByteArray,
        width: Int,
        height: Int,
        numBins: Int = 64
    ): IntArray {
        val counts = IntArray(numBins)
        val totalPixels = width * height
        if (totalPixels <= 0 || nv21Bytes.size < totalPixels) {
            return counts
        }

        val shift = when (numBins) {
            256 -> 0
            128 -> 1
            64 -> 2
            32 -> 3
            16 -> 4
            else -> -1
        }

        for (i in 0 until totalPixels) {
            val y = nv21Bytes[i].toInt() and 0xFF
            val bin = if (shift >= 0) y shr shift else (y * numBins) / 256
            if (bin in 0 until numBins) {
                counts[bin]++
            }
        }

        return counts
    }

    /**
     * Reconnects a legacy [Camera] instance to the calling process after unlocking or media recording.
     *
     * @param camera Active legacy Camera instance.
     * @return True if [Camera.reconnect] succeeded, false on error.
     */
    fun reconnectCamera(camera: Camera): Boolean {
        return try {
            camera.reconnect()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reconnect Camera1", e)
            false
        }
    }

    /**
     * Starts smooth hardware zoom toward [targetZoom] if supported by the legacy [Camera].
     *
     * @param camera Active legacy Camera instance.
     * @param targetZoom Target zoom index within `0..parameters.maxZoom`.
     * @return True if smooth zoom was started, false if unsupported or failed.
     */
    fun startSmoothZoom(camera: Camera, targetZoom: Int): Boolean {
        return try {
            val params = camera.parameters ?: return false
            if (!params.isSmoothZoomSupported) {
                Log.w(TAG, "Smooth zoom is not supported on this Camera1 device")
                return false
            }
            val clamped = targetZoom.coerceIn(0, params.maxZoom)
            camera.startSmoothZoom(clamped)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start smooth zoom to $targetZoom", e)
            false
        }
    }

    /**
     * Stops an in-progress smooth hardware zoom on the legacy [Camera].
     *
     * @param camera Active legacy Camera instance.
     * @return True if [Camera.stopSmoothZoom] succeeded, false otherwise.
     */
    fun stopSmoothZoom(camera: Camera): Boolean {
        return try {
            camera.stopSmoothZoom()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop smooth zoom", e)
            false
        }
    }

    /**
     * Attaches legacy [Camera] error, continuous auto-focus movement, smooth-zoom, and optional
     * one-shot preview frame callbacks.
     *
     * @param camera Active legacy Camera instance.
     * @param onError Callback receiving the error code and human-readable label.
     * @param onAutoFocusMove Callback receiving true when continuous AF starts moving, false when settled.
     * @param onZoomChange Callback receiving `(zoomValue, stopped)`.
     * @param onOneShotPreview Optional callback receiving one raw preview frame byte array.
     * @return True if callbacks were attached without error.
     */
    fun attachLegacyCallbacks(
        camera: Camera,
        onError: (Int, String) -> Unit,
        onAutoFocusMove: (Boolean) -> Unit,
        onZoomChange: (Int, Boolean) -> Unit,
        onOneShotPreview: ((ByteArray) -> Unit)? = null
    ): Boolean {
        return try {
            camera.setErrorCallback { error, _ ->
                val label = when (error) {
                    Camera.CAMERA_ERROR_EVICTED -> "CAMERA_ERROR_EVICTED"
                    Camera.CAMERA_ERROR_SERVER_DIED -> "CAMERA_ERROR_SERVER_DIED"
                    Camera.CAMERA_ERROR_UNKNOWN -> "CAMERA_ERROR_UNKNOWN"
                    else -> "CAMERA_ERROR_$error"
                }
                onError(error, label)
            }
            camera.setAutoFocusMoveCallback { start, _ ->
                onAutoFocusMove(start)
            }
            camera.setZoomChangeListener { zoomValue, stopped, _ ->
                onZoomChange(zoomValue, stopped)
            }
            if (onOneShotPreview != null) {
                camera.setOneShotPreviewCallback { data, _ ->
                    if (data != null) onOneShotPreview(data)
                }
            } else {
                camera.setPreviewCallback(null)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach legacy Camera1 callbacks", e)
            false
        }
    }
}
