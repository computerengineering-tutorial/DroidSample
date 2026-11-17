# AGENT 2: Camera2 Pro Framework Implementation Specification

## Role & Mission
You are the **Camera2 Pro Framework Specialist**. Your mission is to implement all advanced pro-grade Camera2 features in a dedicated, modular file: `app-core/src/main/kotlin/com/example/droidsample/camera/Camera2AdvancedFeatures.kt`.

## Target File (Only write to this file)
`app-core/src/main/kotlin/com/example/droidsample/camera/Camera2AdvancedFeatures.kt`

## Official Documentation References
- [DngCreator (RAW Capture)](https://developer.android.com/reference/android/hardware/camera2/DngCreator)
- [CameraConstrainedHighSpeedCaptureSession (Slow-Motion)](https://developer.android.com/reference/android/hardware/camera2/CameraConstrainedHighSpeedCaptureSession)
- [CameraExtensionSession (Android 12+ Extensions)](https://developer.android.com/media/camera/camera2/camera-extension)
- [Multi-Camera & Logical Cameras](https://developer.android.com/media/camera/camera2/multi-camera)
- [MediaCodec + Surface](https://developer.android.com/reference/android/media/MediaCodec)

---

## Detailed Components to Implement in `Camera2AdvancedFeatures.kt`

### 1. `Camera2DngHelper` (True RAW/DNG Photography)
- Method `saveRawDng(characteristics: CameraCharacteristics, captureResult: TotalCaptureResult, rawImage: Image, outputFile: File, orientation: Int, location: Location? = null)`
- Instantiate `DngCreator(characteristics, captureResult)`.
- Apply orientation, thumbnail, location, and description.
- Write to `FileOutputStream(outputFile)` and close image.

### 2. `Camera2HighSpeedManager` (120/240 FPS Slow-Motion)
- Data class `HighSpeedConfig(val size: Size, val fpsRange: Range<Int>)`
- Method `queryHighSpeedConfigs(chars: CameraCharacteristics): List<HighSpeedConfig>` querying `SCALER_STREAM_CONFIGURATION_MAP.getHighSpeedVideoSizes()` and `getHighSpeedVideoFpsRangesFor(size)`.
- Method `startHighSpeedSession(device: CameraDevice, surfaces: List<Surface>, targetFpsRange: Range<Int>, onSessionReady: (CameraConstrainedHighSpeedCaptureSession, List<CaptureRequest>) -> Unit, onError: (Throwable) -> Unit)`.
- Uses `device.createConstrainedHighSpeedCaptureSession` and `session.createHighSpeedRequestList(requestBuilder.build())`.

### 3. `Camera2MultiCameraHelper` (Logical Multi-Camera & Physical Lenses)
- Data class `PhysicalCameraDescriptor(val id: String, val lensFacing: Int, val focalLengths: List<Float>, val aperture: Float)`
- Method `queryPhysicalCameras(cameraManager: CameraManager, logicalCameraId: String): List<PhysicalCameraDescriptor>`.
- Method `createPhysicalOutputConfiguration(surface: Surface, physicalCameraId: String): OutputConfiguration` (API 28+).
- Method `setPhysicalCameraCaptureKey<T>(builder: CaptureRequest.Builder, physicalCameraId: String, key: CaptureRequest.Key<T>, value: T)` (API 28+).

### 4. `Camera2FrameworkExtensions` (Android 12 / API 31+ Vendor Extensions)
- Method `isExtensionSupported(context: Context, cameraId: String, extensionMode: Int): Boolean` via `CameraExtensionCharacteristics`.
- Method `getSupportedExtensions(context: Context, cameraId: String): List<Int>`.
- Class `FrameworkExtensionSessionHelper` wrapping `CameraExtensionSession`.

### 5. `Camera2FaceDetectionHelper`
- Data class `Camera2DetectedFace(val id: Int, val score: Int, val bounds: Rect, val leftEye: Point?, val rightEye: Point?, val mouth: Point?)`.
- Method `enableFaceDetection(builder: CaptureRequest.Builder, chars: CameraCharacteristics, preferFull: Boolean = true)`.
- Method `parseFaces(result: TotalCaptureResult): List<Camera2DetectedFace>`.

### 6. `Camera2TorchStrengthManager` (Android 13 / API 33+)
- Method `isTorchStrengthSupported(chars: CameraCharacteristics): Boolean` checking `FLASH_INFO_STRENGTH_MAXIMUM_LEVEL > 1`.
- Method `getMaxTorchLevel(chars: CameraCharacteristics): Int`.
- Method `setTorchStrength(cameraManager: CameraManager, cameraId: String, level: Int)`.

### 7. `Camera2MediaCodecPipeline` (Direct Hardware Encoding)
- Class `Camera2MediaCodecPipeline(val width: Int, val height: Int, val fps: Int = 30, val bitrate: Int = 10_000_000)`
- Sets up `MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)`.
- Obtains input surface: `encoder.createInputSurface()`.
- Synchronizes with `AudioRecord` (MIMETYPE_AUDIO_AAC) and muxes frames to `MediaMuxer` with correct presentation timestamps (PTS).

### 8. `Camera2IspModesHelper`
- Methods to set:
  - Color effect (`CONTROL_EFFECT_MODE`)
  - Optical Stabilization (`LENS_OPTICAL_STABILIZATION_MODE`)
  - Video Stabilization (`CONTROL_VIDEO_STABILIZATION_MODE`)
  - Noise reduction mode (`NOISE_REDUCTION_MODE`)
  - Edge enhancement (`EDGE_MODE`)
  - Distortion correction (`DISTORTION_CORRECTION_MODE`)
  - AE Lock (`CONTROL_AE_LOCK`) & AWB Lock (`CONTROL_AWB_LOCK`)
  - Anti-Banding (`CONTROL_AE_ANTIBANDING_MODE`)

## Strict Instructions
- Write complete, robust, compiling code.
- Do NOT run `lightbuild`, `gradle`, or any test suites.
- Do NOT edit files outside your assigned list.
