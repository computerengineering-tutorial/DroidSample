# AGENT 3: CameraX Jetpack & ML Kit Implementation Specification

## Role & Mission
You are the **CameraX Jetpack & ML Kit Specialist**. Your mission is to implement all advanced CameraX features in a dedicated, modular file: `app-core/src/main/kotlin/com/example/droidsample/camera/CameraXAdvancedFeatures.kt`.

## Target File (Only write to this file)
`app-core/src/main/kotlin/com/example/droidsample/camera/CameraXAdvancedFeatures.kt`

## Official Documentation References
- [CameraX VideoCapture](https://developer.android.com/training/camerax/video-capture)
- [CameraX ImageAnalysis](https://developer.android.com/training/camerax/analyze)
- [CameraX CameraEffect (SurfaceProcessor)](https://developer.android.com/training/camerax/effects)
- [CameraX Camera2Interop](https://developer.android.com/training/camerax/interop)

---

## Detailed Components to Implement in `CameraXAdvancedFeatures.kt`

### 1. `CameraXVideoQualityHelper`
- Data class `VideoResolutionOption(val name: String, val quality: Quality, val isSupported: Boolean)`
- Method `getSupportedVideoQualities(cameraInfo: CameraInfo): List<VideoResolutionOption>` using `Recorder.getVideoCapabilities(cameraInfo).getSupportedQualities(DynamicRange.SDR)`.
- Method `buildRecorder(quality: Quality): Recorder` with `QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))`.

### 2. `CameraXAudioStreamConfig`
- Class `CameraXAudioStreamConfig(val channelCount: Int = 2, val sampleRate: Int = 44100, val audioBitrate: Int = 128_000)`
- Live Audio VU Meter: Computes root-mean-square (RMS) amplitude and decibels (dB) from audio samples to show microphone levels on the HUD.

### 3. `CameraXAnalyzers` (Real-Time Vision & Barcode Scanning)
- Sealed class `DetectionResult`
  - `data class BarcodeFound(val value: String, val format: String, val bounds: Rect)`
  - `data class TextFound(val fullText: String, val blocks: List<String>)`
  - `data class FaceFound(val bounds: Rect, val rollAngle: Float, val yawAngle: Float)`
- Class `CameraXVisionAnalyzer(val onDetection: (DetectionResult) -> Unit) : ImageAnalysis.Analyzer`
  - Extracts Y plane luminance buffer.
  - Implements lightweight luminance thresholding / QR edge detection algorithm.
  - Provides hooks for ML Kit Barcode Scanning, Text Recognition, and Face Detection.

### 4. `CameraXSurfaceEffects` (CameraEffect / SurfaceProcessor)
- Class `TimestampWatermarkEffect : CameraEffect` (CameraX 1.3+)
  - Injects timestamp, device model, and GPS/coordinate watermark into the preview and recording stream.
- Class `GlShaderEffect : CameraEffect`
  - Applies real-time OpenGL ES 2.0 fragment shader (e.g. Grayscale, Negative, Sepia, Sharpness, Edge-Detection).

### 5. `CameraXCamera2InteropHelper`
- Method `applyCamera2Setting<T>(cameraControl: CameraControl, key: CaptureRequest.Key<T>, value: T)` using `Camera2CameraControl.from(cameraControl).setCaptureRequestOptions(...)`.
- Method `queryCamera2Characteristic<T>(cameraInfo: CameraInfo, key: CameraCharacteristics.Key<T>): T?` using `Camera2CameraInfo.from(cameraInfo).getCameraCharacteristic(key)`.

## Strict Instructions
- Write complete, robust, compiling code.
- Do NOT run `lightbuild`, `gradle`, or any test suites.
- Do NOT edit files outside your assigned list.
