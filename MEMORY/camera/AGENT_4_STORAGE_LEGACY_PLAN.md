# AGENT 4: MediaStore, EXIF & Legacy Camera1 Implementation Specification

## Role & Mission
You are the **MediaStore, EXIF & Legacy Camera1 Specialist**. Your mission is to implement direct public gallery storage, comprehensive EXIF metadata writing and reading, system intent extras, and legacy Camera1 advanced capabilities in a dedicated file: `app-core/src/main/kotlin/com/example/droidsample/camera/CameraStorageAndLegacyFeatures.kt`.

## Target File (Only write to this file)
`app-core/src/main/kotlin/com/example/droidsample/camera/CameraStorageAndLegacyFeatures.kt`

## Official Documentation References
- [Access Media Store](https://developer.android.com/training/data-storage/shared/media)
- [ExifInterface](https://developer.android.com/reference/androidx/exifinterface/media/ExifInterface)
- [Legacy Camera API](https://developer.android.com/reference/android/hardware/Camera)

---

## Detailed Components to Implement in `CameraStorageAndLegacyFeatures.kt`

### 1. `CameraMediaStoreHelper` (Public DCIM/Movies Storage)
- Method `saveImageToPublicDcim(context: Context, imageBytes: ByteArray, displayName: String, subFolder: String = "DroidSample"): Uri?`
  - Configures `ContentValues`:
    - `MediaStore.Images.Media.DISPLAY_NAME = displayName`
    - `MediaStore.Images.Media.MIME_TYPE = "image/jpeg"`
    - `MediaStore.Images.Media.RELATIVE_PATH = "DCIM/$subFolder"`
    - `MediaStore.Images.Media.IS_PENDING = 1` (API 29+)
  - Inserts via `context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)`.
  - Streams `imageBytes` into output stream.
  - Updates `IS_PENDING = 0` to immediately publish to Google Photos and gallery apps.
- Method `saveVideoToPublicMovies(context: Context, sourceVideoFile: File, displayName: String, subFolder: String = "DroidSample"): Uri?`
  - Same pattern targeting `MediaStore.Video.Media.EXTERNAL_CONTENT_URI` with `RELATIVE_PATH = "Movies/$subFolder"`.
- Method `triggerMediaScan(context: Context, file: File, onComplete: (Uri?) -> Unit)` using `MediaScannerConnection.scanFile`.

### 2. `CameraExifHelper` (Rich Metadata Management)
- Data class `ExifMetadata(val make: String? = null, val model: String? = null, val fNumber: Double? = null, val exposureTimeSec: Double? = null, val iso: Int? = null, val focalLengthMm: Double? = null, val flashFired: Boolean? = null, val whiteBalance: String? = null, val latitude: Double? = null, val longitude: Double? = null, val altitude: Double? = null, val timestamp: Long = System.currentTimeMillis())`
- Method `readExif(file: File): ExifMetadata` using `androidx.exifinterface.media.ExifInterface`.
  - Reads `TAG_MAKE`, `TAG_MODEL`, `TAG_F_NUMBER`, `TAG_EXPOSURE_TIME`, `TAG_PHOTOGRAPHIC_SENSITIVITY`, `TAG_FOCAL_LENGTH`, `TAG_FLASH`, `TAG_WHITE_BALANCE`, and `getLatLong()`.
- Method `writeExif(file: File, metadata: ExifMetadata)`
  - Applies all tags, calculates GPS rational strings, and calls `exif.saveAttributes()`.

### 3. `CameraIntentExtrasHelper`
- Method `enhanceCaptureIntent(intent: Intent, quickCapture: Boolean = true, useFrontCamera: Boolean = false, maxDurationSecs: Int = 60, maxSizeBytes: Long = 100_000_000L): Intent`
  - Injects `android.intent.extra.quickCapture`
  - Injects `android.intent.extra.USE_FRONT_CAMERA`
  - Injects `MediaStore.EXTRA_DURATION_LIMIT` and `MediaStore.EXTRA_SIZE_LIMIT`.

### 4. `Camera1LegacyFeaturesHelper`
- Method `enableLegacyFaceDetection(camera: Camera, onFaces: (List<Camera.Face>) -> Unit): Boolean`
  - Checks `params.maxNumDetectedFaces > 0`.
  - Registers `Camera.FaceDetectionListener` and calls `camera.startFaceDetection()`.
- Method `applyLegacyColorEffect(camera: Camera, effect: String): Boolean` (Mono, Negative, Sepia, Aqua, Solarize, Posterize).
- Method `setAeLock(camera: Camera, lock: Boolean): Boolean` checking `params.isAutoExposureLockSupported`.
- Method `setAwbLock(camera: Camera, lock: Boolean): Boolean` checking `params.isAutoWhiteBalanceLockSupported`.
- Method `setAntiBanding(camera: Camera, mode: String): Boolean`.
- Method `disableShutterSound(camera: Camera, canDisable: Boolean): Boolean`.
- Method `computeNv21Histogram(nv21Bytes: ByteArray, width: Int, height: Int): FloatArray` (Calculates 64-bin luminance histogram from raw Y plane).

## Strict Instructions
- Write complete, robust, compiling code.
- Do NOT run `lightbuild`, `gradle`, or any test suites.
- Do NOT edit files outside your assigned list.
