# Camera Multi-Agent Implementation Architecture & Orchestration

> **Strict Execution Policy**:
> 1. Each subagent is strictly dedicated to **writing production-ready code** for its assigned module.
> 2. Subagents **do NOT** run builds, do **NOT** execute tests, and do **NOT** modify other agents' designated files.
> 3. All specifications, signatures, Android docs links, and expected outputs are predetermined so agents do not need to guess or figure out any architectural details.
> 4. Once all subagents complete their code files, the **Coordinator Agent** integrates them into the main managers and UI views, verifies end-to-end functionality, and resolves all integration points.

---

## Assigned Subagents Matrix

| Agent ID | Role / Specialization | Dedicated Target File(s) | Primary Subsystem |
| :--- | :--- | :--- | :--- |
| **Agent 1** | `NDK Camera C++ & JNI Specialist` | `app-core/src/main/cpp/camera_engine.h`<br>`app-core/src/main/cpp/camera_engine.cpp`<br>`app-core/src/main/cpp/native_camera_bridge.cpp`<br>`app-core/src/main/kotlin/com/example/droidsample/camera/CameraNdkBridge.kt` | Native Camera2 NDK (`libcamera2ndk`), C++, availability callbacks, native torch, YUV-to-RGBA, RAW capture, native video recording via `AMediaCodec`. |
| **Agent 2** | `Camera2 Pro Framework Specialist` | `app-core/src/main/kotlin/com/example/droidsample/camera/Camera2AdvancedFeatures.kt` | `android.hardware.camera2` advanced pro features: `DngCreator` RAW photography, `CameraConstrainedHighSpeedCaptureSession` 120/240 FPS slow motion, `CameraExtensionSession` (Android 12+), logical multi-camera physical streams, multi-level torch strength, face detection & landmarks, ISP modes, `MediaCodec` hardware video pipeline. |
| **Agent 3** | `CameraX Jetpack & ML Kit Specialist` | `app-core/src/main/kotlin/com/example/droidsample/camera/CameraXAdvancedFeatures.kt` | `androidx.camera.*`: Dynamic Video `QualitySelector`, audio VU meter, ML Kit image analyzers (QR/Barcode, OCR Text Recognition, Face Mesh), `CameraEffect` SurfaceProcessor shaders & watermarks, `Camera2CameraControl` interop. |
| **Agent 4** | `MediaStore, EXIF & Legacy Camera1 Specialist` | `app-core/src/main/kotlin/com/example/droidsample/camera/CameraStorageAndLegacyFeatures.kt` | Public gallery direct storage (`MediaStore.Images` / `MediaStore.Video` in `DCIM`/`Movies` with `IS_PENDING`), `ExifInterface` GPS/Sensor metadata embedding & reading, legacy `android.hardware.Camera` face detection listener, color effects, AE/AWB locks, anti-banding, shutter sound. |
| **Agent 5** | `Camera Viewfinder Overlays & Diagnostics Specialist` | `app-core/src/main/kotlin/com/example/droidsample/ui/camera/CameraProOverlaysAndDiagnostics.kt` | Live Viewfinder Overlays: Real-time RGB & Luminance Histogram, Horizon Level Indicator / Virtual Gimbal (Gyro/Accelerometer tilt lines), Focus Peaking contrast edge highlight, Zebra Stripes overexposure warning, CTS Hardware Compliance Scorecard, Interactive "Inside the Camera Pipeline" educational diagram. |

---

## Detailed Plans Directory
- [AGENT_1_NDK_PLAN.md](file:///home/jenil-sheth/Desktop/DroidSample/MEMORY/camera/AGENT_1_NDK_PLAN.md)
- [AGENT_2_CAMERA2_PLAN.md](file:///home/jenil-sheth/Desktop/DroidSample/MEMORY/camera/AGENT_2_CAMERA2_PLAN.md)
- [AGENT_3_CAMERAX_PLAN.md](file:///home/jenil-sheth/Desktop/DroidSample/MEMORY/camera/AGENT_3_CAMERAX_PLAN.md)
- [AGENT_4_STORAGE_LEGACY_PLAN.md](file:///home/jenil-sheth/Desktop/DroidSample/MEMORY/camera/AGENT_4_STORAGE_LEGACY_PLAN.md)
- [AGENT_5_UI_DIAGNOSTICS_PLAN.md](file:///home/jenil-sheth/Desktop/DroidSample/MEMORY/camera/AGENT_5_UI_DIAGNOSTICS_PLAN.md)
