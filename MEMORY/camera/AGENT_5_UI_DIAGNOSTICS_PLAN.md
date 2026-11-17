# AGENT 5: Viewfinder Overlays, Diagnostics & Educational Tools Implementation Specification

## Role & Mission
You are the **Camera Viewfinder Overlays & Diagnostics Specialist**. Your mission is to implement all professional visual overlays (Live Histogram, Virtual Gimbal Horizon Level, Face Tracking Bounding Boxes, Focus Peaking), CTS Hardware Compliance Verification, and an interactive "Inside the Camera Pipeline" educational visualizer in: `app-core/src/main/kotlin/com/example/droidsample/ui/camera/CameraProOverlaysAndDiagnostics.kt`.

## Target File (Only write to this file)
`app-core/src/main/kotlin/com/example/droidsample/ui/camera/CameraProOverlaysAndDiagnostics.kt`

## Official Documentation References
- [Compose Graphics Canvas](https://developer.android.com/develop/ui/compose/graphics/draw/overview)
- [Android Sensors Overview](https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview)
- [Camera2 Hardware Levels & Capabilities](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics#INFO_SUPPORTED_HARDWARE_LEVEL)
- [Dynamic Range Profiles](https://developer.android.com/reference/android/hardware/camera2/params/DynamicRangeProfiles)

---

## Detailed Components to Implement in `CameraProOverlaysAndDiagnostics.kt`

### 1. `LiveHistogramOverlay`
- Composable `LiveHistogramOverlay(histogramData: FloatArray, modifier: Modifier = Modifier)`
- Canvas rendering a smooth area chart (64 bins) representing shadows, midtones, and highlights with translucent gradient fill and white stroke line.

### 2. `HorizonLevelIndicator` (Virtual Gimbal)
- Composable `HorizonLevelIndicator(rollDegrees: Float, pitchDegrees: Float, modifier: Modifier = Modifier)`
- Canvas rendering central crosshair and dynamic tilt line.
- When angle is within $\pm 1.0^\circ$, lines turn vibrant neon green and indicate "LEVEL". Otherwise, shows angle in degrees and yellow/white tilt horizon.

### 3. `FaceTrackingOverlay`
- Data class `UiFaceBox(val id: Int, val rect: Rect, val score: Int, val leftEye: Offset? = null, val rightEye: Offset? = null, val mouth: Offset? = null)`
- Composable `FaceTrackingOverlay(faces: List<UiFaceBox>, previewSize: Size, modifier: Modifier = Modifier)`
- Scales sensor active array coordinates to Compose layout coordinates.
- Draws smooth animated rounded rectangles around faces with score tags and landmark dots.

### 4. `FocusPeakingOverlay`
- Composable `FocusPeakingOverlay(edgePoints: List<Offset>, isEnabled: Boolean = true, modifier: Modifier = Modifier)`
- Renders glowing neon green/cyan high-contrast edge markers highlighting sharp in-focus regions.

### 5. `CameraCtsComplianceTester` (Hardware Verification Suite)
- Data class `CtsCheckItem(val title: String, val category: String, val isPassed: Boolean, val details: String)`
- Data class `CtsScorecard(val hardwareLevel: String, val overallGrade: String, val scorePercent: Int, val checks: List<CtsCheckItem>)`
- Class `CameraCtsComplianceTester`
  - Method `runComplianceCheck(chars: CameraCharacteristics): CtsScorecard`
  - Checks:
    - Hardware Level (LEVEL_3 / FULL / LIMITED / LEGACY)
    - RAW Sensor Capability
    - Manual Sensor & Post-Processing
    - Burst Capture (>= 20 FPS at full resolution)
    - Logical Multi-Camera Physical IDs
    - 10-bit HDR / Dynamic Range Profiles (Android 13+)
    - Ultra HDR Support (Android 14+)
    - Stream Use Cases (`SCALER_AVAILABLE_STREAM_USE_CASES`)
    - Flash Torch Strength Levels
    - High-Speed Video (120/240 FPS)
- Composable `CtsScorecardDialog(scorecard: CtsScorecard, onDismiss: () -> Unit)` displaying audit results with pass/fail badges.

### 6. `InteractiveCameraPipelineVisualizer` (Educational Learning Tool)
- Data class `PipelineStage(val id: String, val name: String, val category: String, val description: String, val apiKeys: List<String>)`
- Composable `InteractiveCameraPipelineVisualizer(onClose: () -> Unit, modifier: Modifier = Modifier)`
- Interactive step-by-step pipeline diagram:
  1. `Photons & Optics`: Lens, Aperture (`LENS_APERTURE`), OIS (`LENS_OPTICAL_STABILIZATION_MODE`), Focal Length (`LENS_FOCAL_LENGTH`).
  2. `Color Filter Array (CFA)`: Bayer Pattern (RGGB, BGGR), Optical Format, Physical Sensor Size.
  3. `CMOS Sensor & ADC`: Exposure Time (`SENSOR_EXPOSURE_TIME`), ISO Sensitivity (`SENSOR_SENSITIVITY`), Rolling Shutter.
  4. `3A Engines`: Auto-Exposure (`CONTROL_AE_MODE`), Auto-Focus (`CONTROL_AF_MODE`), Auto-White-Balance (`CONTROL_AWB_MODE`).
  5. `ISP Demosaicing & Denoising`: Noise Reduction (`NOISE_REDUCTION_MODE`), Edge Enhancement (`EDGE_MODE`), Distortion Correction (`DISTORTION_CORRECTION_MODE`).
  6. `Color Transform & Tonemapping`: Color Correction Matrix, Tonemap Curve, Color Effects (`CONTROL_EFFECT_MODE`).
  7. `Stream Output Routing`: YUV_420_888 (`ImageAnalysis`), RAW16 (`DngCreator`), JPEG (`ImageCapture`), Video Surface (`MediaCodec`/`MediaRecorder`).
- Tapping any node displays an explanation card with the exact Camera2 / NDK keys that configure it.

## Strict Instructions
- Write complete, robust, compiling code.
- Do NOT run `lightbuild`, `gradle`, or any test suites.
- Do NOT edit files outside your assigned list.
