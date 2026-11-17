# AGENT 1: NDK Camera C++ & JNI Implementation Specification

## Role & Mission
You are the **NDK Camera C++ & JNI Specialist**. Your sole responsibility is to write comprehensive, production-ready C++ and JNI bridge code extending the native camera engine using Android NDK Camera2 (`libcamera2ndk`), Media NDK (`libmediandk`), and Android Native Window APIs.

## Target Files (Only write to these files)
1. `app-core/src/main/cpp/camera_engine.h`
2. `app-core/src/main/cpp/camera_engine.cpp`
3. `app-core/src/main/cpp/native_camera_bridge.cpp`
4. `app-core/src/main/kotlin/com/example/droidsample/camera/CameraNdkBridge.kt`

## Official Documentation References
- [Android NDK Camera API Reference](https://developer.android.com/ndk/reference/group/camera)
- [AOSP NdkCameraManager.h](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/camera/ndk/include/camera/NdkCameraManager.h)
- [AOSP NdkCameraDevice.h](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/camera/ndk/include/camera/NdkCameraDevice.h)
- [AOSP NdkCameraMetadataTags.h](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/camera/ndk/include/camera/NdkCameraMetadataTags.h)

---

## Detailed Feature Requirements

### 1. Device Availability Callback
- Define static callback: `OnCameraAvailable(void* context, const char* cameraId)` and `OnCameraUnavailable(void* context, const char* cameraId)`.
- In `CameraEngine::Initialize()`, register via `ACameraManager_registerAvailabilityCallback(mCameraManager, &mAvailabilityCallbacks)`.
- In `CameraEngine::Shutdown()`, unregister via `ACameraManager_unregisterAvailabilityCallback(mCameraManager, &mAvailabilityCallbacks)`.
- Expose state to JNI so Kotlin `CameraNdkBridge` can emit camera connection/disconnection events.

### 2. Native Torch Control (API 29+)
- Implement `CameraEngine::SetTorchMode(const std::string& cameraId, bool enabled)` using `ACameraManager_setTorchMode`.
- Expose JNI method `nativeSetTorchMode(handle, cameraId, enabled)`.

### 3. Extended Native Characteristics
Extract and populate:
- `ACAMERA_LENS_INTRINSIC_CALIBRATION` (5 floats: fx, fy, cx, cy, s)
- `ACAMERA_LENS_DISTORTION` (5 floats: k1, k2, k3, p1, p2)
- `ACAMERA_SENSOR_INFO_PHYSICAL_SIZE` (2 floats: width_mm, height_mm)
- `ACAMERA_SENSOR_INFO_PIXEL_ARRAY_SIZE` (2 ints: width, height)
- `ACAMERA_LOGICAL_MULTI_CAMERA_PHYSICAL_IDS` (comma-separated string or array of physical IDs)
- Pass these through `NativeMetadataHolder` to Kotlin.

### 4. Real-time Native YUV Multi-Plane Processing
- Configure an `AImageReader` for `AIMAGE_FORMAT_YUV_420_888`.
- In `OnImageAvailable`:
  - Acquire latest image: `AImageReader_acquireLatestImage`.
  - Extract planes: Y (`AImage_getPlaneData(image, 0, &yData, &yLen)`), U, V.
  - Read row strides (`AImage_getPlaneRowStride`) and pixel strides (`AImage_getPlanePixelStride`).
  - Compute a 64-bin luminance histogram natively in C++ without passing raw megabyte buffers through JNI.
  - Expose histogram array (64 floats) to Kotlin telemetry stats.

### 5. Native ISP Controls in ACaptureRequest
Update `NativeControlSettings` and `CameraEngine::ApplySettingsToRequest`:
- `ACAMERA_CONTROL_EFFECT_MODE` (Mono, Negative, Solarize, Sepia, Posterize, Aqua, Blackboard, Whiteboard)
- `ACAMERA_CONTROL_VIDEO_STABILIZATION_MODE` (Off, On)
- `ACAMERA_NOISE_REDUCTION_MODE` (Off, Fast, High Quality, Zero Shutter Lag, Minimal)
- `ACAMERA_EDGE_MODE` (Off, Fast, High Quality, Zero Shutter Lag)
- `ACAMERA_STATISTICS_FACE_DETECT_MODE` (Off, Simple, Full)

### 6. Native Face Detection Bounding Boxes
- In `OnCaptureCompleted`, query `ACAMERA_STATISTICS_FACE_RECTANGLES` and `ACAMERA_STATISTICS_FACE_SCORES` from `ACameraMetadata`.
- Store detected face rectangles (left, top, right, bottom, score) in `NativeCameraStats` and pass to Kotlin.

### 7. Kotlin Bridge Updates (`CameraNdkBridge.kt`)
- Add new fields in `NdkCameraControlSettings`:
  - `colorEffect: Int`
  - `videoStabilization: Boolean`
  - `noiseReductionMode: Int`
  - `edgeMode: Int`
  - `faceDetectMode: Int`
- Add new fields in `NdkCaptureStats`:
  - `luminanceHistogram: FloatArray`
  - `faceRectangles: List<NdkFaceRect>`
- Add methods:
  - `setTorchMode(cameraId: String, enabled: Boolean): Boolean`
  - High-fidelity mock fallback updates for testing when native hardware is unavailable.

## Strict Instructions
- Write complete, robust, compiling code.
- Do NOT run `lightbuild`, `gradle`, or any test suites.
- Do NOT edit files outside your assigned list.
