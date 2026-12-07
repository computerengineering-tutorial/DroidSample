# Phase 3 Master Execution Plan — Camera, Graphics, Audio DSP, Media3 & Speech (`compileSdk = 36`, `minSdk = 24`)

**Goal:** Close all remaining non-boilerplate `API_GAPS`, integrate every new Phase 3 Android SDK package (`android.graphics.fonts.*`, `android.graphics.text.*`, `android.graphics.drawable.shapes.*`, `android.animation.*`, `android.view.animation.*`, `android.transition.*`, `android.media.effect.*`, `android.media.quality.*`, `android.service.media.*`, `android.service.voice.*`, `android.media.browse.*`, `android.view.textclassifier.*`, `android.app.assist.*`), close all `OBJECT_GAPS` unused attributes, and **preserve 100.0% UI reachability (`ui-gaps` = 0 unwired)** + **100% KDoc coverage (`docs --missing` = 0)** across all 8 Phase 3 domains.

> **Already Completed Baseline:** `UI_GAPS` (100.0%, 0 unwired) and `docs --missing` (0 missing) are already complete across all Phase 3 domains. All new/updated UI MUST follow [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md) (`ui/common`).

---

## Global Rules for All Phase 3 Subagents

1. **Disjoint Directory Boundary:** Only create/edit files inside your assigned `app-core/src/main/kotlin/com/example/droidsample/<domain>/` and `app-core/src/main/kotlin/com/example/droidsample/ui/<domain>/` directories.
2. **Forbidden Files (NEVER edit):**
   - `app-core/src/main/AndroidManifest.xml` (report required `<uses-permission>` / `<service>` XML to Coordinator instead)
   - `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `ui/common/`, `theme/`
   - `Analyzer/` (any Python script or memory file)
   - Any other domain's Kotlin or test files
3. **Common UI, `OBJECT_GAPS`, API & KDoc Discipline:**
   - Read [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md) first and use `ui/common` components (`DroidLabScaffold`, `LabTabPage`, `LabSectionCard`, `LabCollapsibleSection`, `LabKeyValueRow`, `LabBooleanRow`, `LabMetricGrid`, `LabLogConsole`, `LabCodeBlock`, `LabActionRow`, `LabPermissionBanner`, `LabFormatters`).
   - Guard all API 25–36 calls with `@RequiresApi(Build.VERSION_CODES....)` and runtime `Build.VERSION.SDK_INT >= ...` checks.
   - Use ONLY public symbols verified in `android-36/android.jar` (no `@hide` / `@SystemApi`).
   - Add complete KDoc docstrings on every new public class, interface, enum, data class, property, and function (including `@Composable` functions).
   - Render every property on domain models/snapshots returned to UI (`OBJECT_GAPS` = 0).
4. **No Gradle Builds in Subagents:** Verify via `Analyzer/ast_helper.py` self-audit commands only; Coordinator runs `./build.sh` after all 5 subagents finish.

---

## Subagent 3.1 — `camera` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/camera/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/camera/`
- **Forbidden:** All other directories, `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`.

### 2. Existing Files & Current Analyzer Status
- **Baseline:** `ui-gaps` = **100.0% (0 unwired / 247 funcs)**, `docs --missing` = **0 missing** — **preserve at 100%**.
- **`OBJECT_GAPS` to Close (17 classes, 62 unused attributes):**
  - `PlatformExifReport` (19): `apertureValue`, `exposureBiasValue`, `exposureMode`, `exposureProgram`, `focalLengthMm`, `focalLength35mm`, `digitalZoomRatio`, `flash`, `whiteBalance`, `contrast`, `saturation`, `sharpness`, `gpsDateStamp`, `gpsTimeStamp`, `dateTimeString`, `dateTimeOriginalMs`, `dateTimeDigitizedMs`, `gpsDateTimeMs`, `thumbnailSizeBytes`
  - `Camera2CharacteristicsInfo` (12): `hardwareLevel`, `lensFacing`, `activeArraySize`, `focusDistanceCalibration`, `isFlashAvailable`, `supportedAfModes`, `supportedAeModes`, `supportedAwbModes`, `minZoomRatio`, `supportedJpegSizes`, `supportedYuvSizes`, `supportedSceneModes`
  - `CameraCharacteristicsReport` (11): `lensFacing`, `aeModes`, `afModes`, `awbModes`, `aeCompensationRange`, `aeCompensationStep`, `maxRegionsAe`, `maxRegionsAf`, `maxRegionsAwb`, `automotiveLensFacing`, `automotiveLocation`
  - `CameraAnalysisStats` (3), `DetectionResult.FaceFound` (2), `NdkCameraState.Streaming` (2), `TorchStrengthDetails` (2), `NdkCameraInfo` (2), plus 1 unused each on `DetectionResult.TextFound`, `ExtensionsState.Ready`, `NdkCameraState.Opened`, `VideoRecordingState.Recording`, `PhysicalCameraDescriptor`, `VideoResolutionOption`, `AvailableExtensions`, `PipelineStage`, `Camera1ParametersInfo`.
- **Core (`camera/`):**
  `Camera1Manager.kt`, `Camera2AdvancedFeatures.kt`, `Camera2DiagnosticsAndExif.kt`, `Camera2Manager.kt`, `CameraIntentsHelper.kt`, `CameraNdkBridge.kt`, `CameraStorageAndLegacyFeatures.kt`, `CameraXAdvancedFeatures.kt`, `CameraXConcurrentManager.kt`, `CameraXExtensionsManager.kt`, `CameraXManager.kt`
- **UI (`ui/camera/`):**
  `Camera1View.kt`, `Camera2View.kt`, `CameraAdvancedControlsPanel.kt`, `CameraCommonUi.kt`, `CameraMetadataInspector.kt`, `CameraNdkView.kt`, `CameraProOverlaysAndDiagnostics.kt`, `CameraScreen.kt`, `CameraXView.kt`

### 3. Class-by-Class `API_GAPS` Breakdown

1. **`android.opengl.GLES20`** (108 methods / 281 constants remaining — 12.2% cov):
   - **FBO & Renderbuffer:** `glGenFramebuffers`, `glBindFramebuffer`, `glFramebufferTexture2D`, `glCheckFramebufferStatus`, `glDeleteFramebuffers`, `glIsFramebuffer`, `glGenRenderbuffers`, `glBindRenderbuffer`, `glRenderbufferStorage`, `glFramebufferRenderbuffer`, `glDeleteRenderbuffers`, `glIsRenderbuffer`, `glGetFramebufferAttachmentParameteriv`, `glGetRenderbufferParameteriv`.
   - **VBO / IBO & Draw:** `glGenBuffers`, `glBindBuffer`, `glBufferData`, `glBufferSubData`, `glDeleteBuffers`, `glIsBuffer`, `glGetBufferParameteriv`, `glDrawElements`, `glBindAttribLocation`, `glDisableVertexAttribArray`, `glGetVertexAttribfv`, `glGetVertexAttribiv`, `glVertexAttrib1f`..`glVertexAttrib4fv`.
   - **Blending, Stencil, Depth, Scissor, Cull:** `glBlendColor`, `glBlendEquation`, `glBlendEquationSeparate`, `glBlendFuncSeparate`, `glColorMask`, `glCullFace`, `glFrontFace`, `glDepthFunc`, `glDepthMask`, `glDepthRangef`, `glClearDepthf`, `glClearStencil`, `glStencilFunc`, `glStencilFuncSeparate`, `glStencilMask`, `glStencilMaskSeparate`, `glStencilOp`, `glStencilOpSeparate`, `glScissor`, `glPolygonOffset`, `glSampleCoverage`, `glLineWidth`, `glHint`.
   - **Textures, Mipmaps & Readback:** `glTexImage2D`, `glTexSubImage2D`, `glCopyTexImage2D`, `glCopyTexSubImage2D`, `glCompressedTexImage2D`, `glCompressedTexSubImage2D`, `glGenerateMipmap`, `glTexParameterf`, `glTexParameterfv`, `glTexParameteriv`, `glGetTexParameterfv`, `glGetTexParameteriv`, `glPixelStorei`, `glReadPixels`, `glFinish`, `glFlush`, `glIsTexture`.
   - **Shader/Program Introspection & Uniforms:** `glGetActiveAttrib`, `glGetActiveUniform`, `glGetAttachedShaders`, `glGetShaderPrecisionFormat`, `glGetShaderSource`, `glDetachShader`, `glReleaseShaderCompiler`, `glValidateProgram`, `glIsProgram`, `glIsShader`, `glGetBooleanv`, `glGetFloatv`, `glGetIntegerv`, `glGetError`, `glIsEnabled`, `glGetUniformfv`, `glGetUniformiv`, `glUniform1f`..`glUniform4iv`, `glUniformMatrix2fv`, `glUniformMatrix3fv`.
   - **Key Constants:** `GL_FRAMEBUFFER`, `GL_RENDERBUFFER`, `GL_COLOR_ATTACHMENT0`, `GL_DEPTH_ATTACHMENT`, `GL_STENCIL_ATTACHMENT`, `GL_FRAMEBUFFER_COMPLETE`, `GL_ARRAY_BUFFER`, `GL_ELEMENT_ARRAY_BUFFER`, `GL_STATIC_DRAW`, `GL_DYNAMIC_DRAW`, `GL_STREAM_DRAW`, `GL_TRIANGLES`, `GL_TRIANGLE_FAN`, `GL_LINES`, `GL_LINE_STRIP`, `GL_POINTS`, `GL_SCISSOR_TEST`, `GL_CULL_FACE`, `GL_DEPTH_TEST`, `GL_STENCIL_TEST`, `GL_FUNC_ADD`, `GL_FUNC_SUBTRACT`, `GL_FUNC_REVERSE_SUBTRACT`, `GL_REPEAT`, `GL_MIRRORED_REPEAT`, `GL_LINEAR_MIPMAP_LINEAR`, `GL_MAX_TEXTURE_SIZE`, `GL_MAX_RENDERBUFFER_SIZE`, `GL_SHADING_LANGUAGE_VERSION`, `GL_VENDOR`, `GL_EXTENSIONS`.

2. **`android.opengl.GLES11Ext`** (86 methods / 106 constants remaining — 0.5% cov):
   - **OES External Texture & FBO Extensions:** `glGenFramebuffersOES`, `glBindFramebufferOES`, `glFramebufferTexture2DOES`, `glCheckFramebufferStatusOES`, `glDeleteFramebuffersOES`, `glIsFramebufferOES`, `glGenRenderbuffersOES`, `glBindRenderbufferOES`, `glRenderbufferStorageOES`, `glFramebufferRenderbufferOES`, `glDeleteRenderbuffersOES`, `glIsRenderbufferOES`, `glGenerateMipmapOES`, `glBlendEquationOES`, `glBlendEquationSeparateOES`, `glBlendFuncSeparateOES`, `glEGLImageTargetTexture2DOES`, `glEGLImageTargetRenderbufferStorageOES`.
   - **Key Constants:** `GL_TEXTURE_BINDING_EXTERNAL_OES`, `GL_SAMPLER_EXTERNAL_OES`, `GL_FRAMEBUFFER_OES`, `GL_RENDERBUFFER_OES`, `GL_COLOR_ATTACHMENT0_OES`, `GL_FRAMEBUFFER_COMPLETE_OES`, `GL_ETC1_RGB8_OES`, `GL_BGRA`, `GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT`, `GL_TEXTURE_MAX_ANISOTROPY_EXT`, `GL_DEPTH24_STENCIL8_OES`, `GL_RGBA8_OES`, `GL_RGB565_OES`.

3. **`android.graphics.Matrix`** (29 methods / 10 constants remaining — 7.1% cov):
   - **Methods:** `getValues`, `setValues`, `reset`, `set`, `setTranslate`, `setScale`, `setRotate`, `setSinCos`, `setSkew`, `setConcat`, `preTranslate`, `preScale`, `preRotate`, `preSkew`, `preConcat`, `postTranslate`, `postScale`, `postSkew`, `postConcat`, `invert`, `mapPoints`, `mapVectors`, `mapRect`, `mapRadius`, `setPolyToPoly`, `isIdentity`, `isAffine`, `rectStaysRect`, `toShortString`, `dump`.
   - **Constants:** `IDENTITY_MATRIX`, `MSCALE_X`, `MSKEW_X`, `MTRANS_X`, `MSKEW_Y`, `MSCALE_Y`, `MTRANS_Y`, `MPERSP_0`, `MPERSP_1`, `MPERSP_2`.

4. **`android.view.SurfaceView`** (21 methods / 3 constants remaining — 4.0% cov):
   - **Methods:** `getHolder`, `setZOrderOnTop`, `setZOrderMediaOverlay`, `setSecure`, `setVisibility`, `setClipBounds`, `setSurfaceLifecycle` (API 34+), `setDesiredHdrHeadroom` (API 34+), `getSurfaceControl` (API 29+), `getHostToken` (API 29+), `applyTransactionToFrame` (API 29+), `setCompositionOrder` / `getCompositionOrder`, `setChildSurfacePackage` / `getChildSurfacePackage` / `clearChildSurfacePackage`.
   - **Constants:** `SURFACE_LIFECYCLE_DEFAULT`, `SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT`, `SURFACE_LIFECYCLE_FOLLOWS_VISIBILITY`.

5. **`android.hardware.camera2.CameraCharacteristics` / `CaptureRequest` / `CaptureResult` / `OutputConfiguration` / `SessionConfiguration` / `CameraCaptureSession` / `RecommendedStreamConfigurationMap`:**
   - **`CameraCharacteristics` (74 constants):** Expose sensor/lens/color/stream keys (`SENSOR_INFO_PHYSICAL_SIZE`, `SENSOR_INFO_PIXEL_ARRAY_SIZE`, `SENSOR_INFO_COLOR_FILTER_ARRANGEMENT`, `SENSOR_INFO_WHITE_LEVEL`, `SENSOR_MAX_ANALOG_SENSITIVITY`, `SENSOR_BLACK_LEVEL_PATTERN`, `SENSOR_CALIBRATION_TRANSFORM1`, `SENSOR_FORWARD_MATRIX1`, `LENS_INFO_HYPERFOCAL_DISTANCE`, `LENS_INFO_MINIMUM_FOCUS_DISTANCE`, `LENS_INTRINSIC_CALIBRATION`, `LENS_DISTORTION`, `CONTROL_AVAILABLE_MODES`, `CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES`, `SCALER_CROPPING_TYPE`, `SCALER_MANDATORY_STREAM_COMBINATIONS`, `STATISTICS_INFO_AVAILABLE_OIS_DATA_MODES`, `SYNC_MAX_LATENCY`).
   - **`CaptureRequest` (3m / 35o):** `getKeys`, `getTag`, `isReprocess`; keys `BLACK_LEVEL_LOCK`, `COLOR_CORRECTION_ABERRATION_MODE`, `COLOR_CORRECTION_GAINS`, `COLOR_CORRECTION_TRANSFORM`, `CONTROL_AE_PRECAPTURE_TRIGGER`, `CONTROL_CAPTURE_INTENT`, `CONTROL_ENABLE_ZSL`, `TONEMAP_GAMMA`, `TONEMAP_PRESET_CURVE`, `SENSOR_TEST_PATTERN_MODE`, `STATISTICS_OIS_DATA_MODE`.
   - **`CaptureResult` (4m / 77o):** `getCameraId`, `getKeys`, `getRequest`, `getSequenceId`; telemetry keys `SENSOR_FRAME_DURATION`, `SENSOR_ROLLING_SHUTTER_SKEW`, `LENS_FOCUS_RANGE`, `LENS_FOCAL_LENGTH`, `LENS_APERTURE`, `LENS_STATE`, `CONTROL_AE_STATE`, `CONTROL_AF_STATE`, `CONTROL_AWB_STATE`, `STATISTICS_OIS_SAMPLES`, `TONEMAP_GAMMA`.
   - **`CameraCaptureSession` (12m):** `captureSingleRequest`, `captureBurst`, `captureBurstRequests`, `setSingleRepeatingRequest`, `setRepeatingBurst`, `setRepeatingBurstRequests`, `finalizeOutputConfigurations`, `getInputSurface`, `isReprocessable`, `supportsOfflineProcessing` (API 30+), `switchToOffline` (API 30+), `updateOutputConfiguration` (API 28+).
   - **`OutputConfiguration` (11m / 6o):** `addSurface`, `removeSurface`, `getSurfaces`, `setTimestampBase` / `getTimestampBase` (API 33+), `setReadoutTimestampEnabled` / `isReadoutTimestampEnabled` (API 33+), `addSensorPixelModeUsed` / `removeSensorPixelModeUsed` (API 31+), `createInstancesForMultiResolutionOutput` (API 31+), `TIMESTAMP_BASE_DEFAULT` / `SENSOR` / `MONOTONIC` / `REALTIME` / `CHOREOGRAPHER_SYNCED`.
   - **`ImageWriter` (API 23+):** `newInstance(Surface, maxImages)`, `newInstance(Surface, maxImages, format)` (API 29+), `dequeueInputImage`, `queueInputImage`, `getFormat`, `getHardwareBufferFormat` (API 28+), `getDataSpace` (API 33+), `getUsage` (API 28+), `getWidth`, `getHeight`, `getMaxImages`, `setOnImageReleasedListener`, `close`.
   - **`android.hardware.Camera` (8m / 5o):** `reconnect`, `setAutoFocusMoveCallback`, `setErrorCallback`, `setOneShotPreviewCallback`, `setPreviewCallback`, `setZoomChangeListener`, `startSmoothZoom`, `stopSmoothZoom`, `CAMERA_ERROR_EVICTED`, `CAMERA_ERROR_SERVER_DIED`, `CAMERA_ERROR_UNKNOWN`.

### 4. Exact Kotlin + Compose UI Plan
- **Create `camera/GlPipelineLab.kt`:**
  - `GlCapabilitiesSnapshot`, `FboOffscreenResult`, `MatrixTransformReport`, `ImageWriterProbeResult`.
  - `GlPipelineLab` object/class implementing offscreen FBO + VBO/IBO + mipmap + scissor/blend pass + `glReadPixels` stats, `GLES11Ext` OES capability query, `Matrix` 2D/perspective transform lab (`postScale`, `postRotate`, `invert`, `mapRect`, `setPolyToPoly`, `getValues`), `SurfaceView` config helper, and `ImageWriter` probe.
- **Enhance `camera/Camera2DiagnosticsAndExif.kt` & `camera/CameraStorageAndLegacyFeatures.kt`:**
  - Expand `Camera2CharacteristicsInspector` with the remaining `CameraCharacteristics`, `CaptureRequest`, `CaptureResult`, `OutputConfiguration`, and `CameraCaptureSession` inspection methods.
  - Expand `Camera1LegacyFeaturesHelper` with `reconnect`, `startSmoothZoom`/`stopSmoothZoom`, `setAutoFocusMoveCallback`, `setErrorCallback`.
- **UI Wiring (`ui/camera/` — using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface all 62 `OBJECT_GAPS` attributes across `CameraMetadataInspector.kt` (`PlatformExifReport`, `Camera2CharacteristicsInfo`, `CameraCharacteristicsReport`), `Camera2View.kt` (`TorchStrengthDetails`, `PhysicalCameraDescriptor`), `CameraXView.kt` (`CameraAnalysisStats`, `DetectionResult`, `ExtensionsState`, `VideoRecordingState`, `VideoResolutionOption`), `CameraNdkView.kt` (`NdkCameraInfo`, `NdkCameraState`), and `Camera1View.kt` (`Camera1ParametersInfo`) using `LabCollapsibleSection` + `LabKeyValueRow` / `LabBooleanRow`.
  - Add a **"GL & Matrix Lab"** `LabSectionCard` inside `CameraXAudioAndShaderLabTab` (in `CameraAdvancedControlsPanel.kt`) or a dedicated tab so every public function in `GlPipelineLab` and the expanded `Camera2CharacteristicsInspector` / `Camera1LegacyFeaturesHelper` is directly callable from Compose UI.

### 5. Manifest & Self-Audit
- **Manifest:** No new permissions required (`CAMERA`, `RECORD_AUDIO` already present).
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain camera
  python3 Analyzer/ast_helper.py docs --missing --domain camera
  python3 Analyzer/ast_helper.py object-gaps --domain camera
  python3 Analyzer/ast_helper.py api-gaps --domain camera --no-write --top 50
  ```
  Target: `ui-gaps == 100.0% (0 unwired)`, `docs --missing == 0`.

---

## Subagent 3.2 — `camerapro` & `graphics` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/camerapro/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/camerapro/`
  - `app-core/src/main/kotlin/com/example/droidsample/graphics/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/graphics/`
- **Forbidden:** All other directories, `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`.

### 2. Existing Files & Current Analyzer Status
- **`camerapro`:** 11 files (3,336 lines), `ui-gaps` = **100.0% (0 unwired / 14 funcs)**, `docs --missing` = **0 missing (37 OK)**.
  - Core: `Camera10BitHdrEngine.kt`, `CameraIspPipelineLab.kt`, `CameraProModels.kt`, `CameraStreamUseCasePlanner.kt`, `EglOffscreenRenderer.kt`
  - UI: `CameraProComponents.kt`, `CameraProScreen.kt`, `EglOffscreenTab.kt`, `HdrAndColorSpaceTab.kt`, `IspPipelineLabTab.kt`, `StreamUseCasesTab.kt`
- **`graphics`:** 10 files (2,518 lines), `ui-gaps` = **100.0% (0 unwired / 20 funcs)**, `docs --missing` = **0 missing (27 OK)**.
  - Core: `AgslShaderLibrary.kt`, `FramePacingMonitor.kt`, `GraphicsModels.kt`, `HardwareBufferInspector.kt`, `RenderEffectFactory.kt`
  - UI: `AgslPlaygroundTab.kt`, `FramePacingAdpfTab.kt`, `GraphicsAgslScreen.kt`, `HardwareBufferMatrixTab.kt`, `RenderEffectLabTab.kt`
- **`OBJECT_GAPS` to Close:**
  - `camerapro`: `0 unused` (`100%` covered).
  - `graphics`: `HardwareBufferSupportEntry` (2 unused: `formatCode`, `usageFlags`) — render via `LabKeyValueRow` in `HardwareBufferMatrixTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown

1. **`android.opengl.EGL14` (20m / 94o) & `EGLExt` (1m / 9o) in `camerapro`:**
   - **EGL14 Methods:** `eglBindAPI`, `eglQueryAPI`, `eglGetConfigs`, `eglGetConfigAttrib`, `eglCreatePbufferFromClientBuffer`, `eglCreatePixmapSurface`, `eglGetCurrentContext`, `eglGetCurrentDisplay`, `eglGetCurrentSurface`, `eglQueryContext`, `eglQuerySurface`, `eglSurfaceAttrib`, `eglSwapInterval`, `eglBindTexImage`, `eglReleaseTexImage`, `eglCopyBuffers`, `eglWaitClient`, `eglWaitGL`, `eglWaitNative`, `eglReleaseThread`.
   - **EGLExt:** `eglDupNativeFenceFDANDROID`, `EGL_CONTEXT_FLAGS_KHR`, `EGL_CONTEXT_MAJOR_VERSION_KHR`, `EGL_CONTEXT_MINOR_VERSION_KHR`, `EGL_OPENGL_ES3_BIT_KHR`, `EGL_RECORDABLE_ANDROID`, `EGL_SYNC_NATIVE_FENCE_ANDROID`.

2. **`android.graphics.ColorSpace` (15m / 11o) & `ColorSpaceProfiles` (2m / 1o) in `camerapro`:**
   - **ColorSpace:** `adapt`, `chromaticAdaptation`, `cctToXyz`, `connect`, `fromXyz`, `toXyz`, `getComponentCount`, `getDataSpace` (API 33+), `getFromDataSpace` (API 33+), `getMaxValue`, `getMinValue`, `getModel`, `isSrgb`, `isWideGamut`, `match`; constants `ILLUMINANT_A`, `ILLUMINANT_B`, `ILLUMINANT_C`, `ILLUMINANT_D50`, `ILLUMINANT_D55`, `ILLUMINANT_D60`, `ILLUMINANT_D65`, `ILLUMINANT_D75`, `ILLUMINANT_E`.
   - **ColorSpaceProfiles (API 34+):** `getSupportedColorSpacesForDynamicRange`, `getSupportedImageFormatsForColorSpace`, `UNSPECIFIED`.

3. **`android.hardware.camera2.params.TonemapCurve` (3m / 6o), `SurfaceTexture` (5m), `ImageReader` (7m) in `camerapro`:**
   - **TonemapCurve:** `getPointCount`, `getPoint`, `copyColorCurve`, `CHANNEL_RED`, `CHANNEL_GREEN`, `CHANNEL_BLUE`, `LEVEL_BLACK`, `LEVEL_WHITE`, `POINT_SIZE`.
   - **SurfaceTexture:** `attachToGLContext`, `detachFromGLContext`, `getDataSpace` (API 33+), `isReleased`, `releaseTexImage`.
   - **ImageReader:** `acquireNextImage`, `discardFreeBuffers` (API 28+), `getDataSpace` (API 33+), `getHardwareBufferFormat` (API 28+), `getImageFormat`, `getMaxImages`, `getUsage` (API 28+).

4. **`android.graphics.RuntimeShader` (6m), `ColorMatrix` (10m), `ColorMatrixColorFilter` (1m), `RenderEffect` (3m), `Shader` (2m) in `graphics`:**
   - **RuntimeShader (API 33+):** `setColorUniform`, `setIntUniform`, `setInputShader`, `setInputColorFilter` (API 33+), `setInputBuffer` (API 33+), `setInputXfermode`.
   - **ColorMatrix:** `getArray`, `reset`, `set`, `setScale`, `setRotate`, `setConcat`, `preConcat`, `postConcat`, `setRGB2YUV`, `setYUV2RGB`.
   - **ColorMatrixColorFilter:** `getColorMatrix(ColorMatrix)`.
   - **RenderEffect (API 31+):** `createBitmapEffect`, `createBlendModeEffect`, `createShaderEffect`.
   - **Shader:** `getLocalMatrix`, `setLocalMatrix`.

5. **`android.os.PerformanceHintManager` (1m), `PerformanceHintManager$Session` (5m), `Choreographer` (3m), `HardwareBuffer` (3m / 24o) in `graphics`:**
   - **PerformanceHintManager (API 31+):** `getPreferredUpdateRateNanos`, `createHintSession`.
   - **PerformanceHintManager$Session (API 31+):** `updateTargetWorkDuration`, `reportActualWorkDuration`, `setPreferPowerEfficiency` (API 34+), `setThreads` (API 34+), `close`.
   - **Choreographer:** `postFrameCallbackDelayed`, `postVsyncCallback` (API 33+), `removeVsyncCallback` (API 33+).
   - **HardwareBuffer (API 26+):** `getLayers`, `getUsage`, `isClosed`; formats `RGB_565`, `RGB_888`, `RGBX_8888`, `RGBA_10101010`, `YCBCR_P010`, `YCBCR_P210`, `D_16`, `D_24`, `D_FP32`, `DS_24UI8`, `DS_FP32UI8`, `R_8`, `R_16`, `RG_1616`, `S_UI8`; usages `USAGE_CPU_READ_RARELY`, `USAGE_CPU_WRITE_OFTEN`, `USAGE_GPU_CUBE_MAP`, `USAGE_GPU_MIPMAP_COMPLETE`, `USAGE_VIDEO_ENCODE`, `USAGE_PROTECTED_CONTENT`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)

1. **`android.graphics.fonts.*` (API 29+, `buildVariableFamily` API 35+):**
   - `SystemFonts`: `getAvailableFonts(): Set<Font>`.
   - `Font`: `getAxes()`, `getStyle()`, `getFile()`, `getBuffer()`, `getTtcIndex()`, `getLocaleList()`, `getSourceIdentifier()`, `getMetrics(Paint, Paint.FontMetrics)`, `getGlyphBounds(int, Paint, RectF)`.
   - `Font.Builder`: `Font.Builder(File)` / `(AssetManager, String)` / `(Resources, int)` / `(ByteBuffer)` / `(Font)`, `setWeight(int)`, `setSlant(int)`, `setTtcIndex(int)`, `setFontVariationSettings(String)` / `(FontVariationAxis[])`, `build()`.
   - `FontFamily.Builder`: `FontFamily.Builder(Font)`, `addFont(Font)`, `build()`, `buildVariableFamily()` (API 35+).
   - `FontStyle`: `getWeight()`, `getSlant()`, `FONT_SLANT_UPRIGHT`, `FONT_SLANT_ITALIC`, `FONT_WEIGHT_THIN`..`FONT_WEIGHT_BLACK`.
   - `FontVariationAxis`: `FontVariationAxis(tag, styleValue)`, `getTag()`, `getStyleValue()`, `fromFontVariationSettings(String)`, `toFontVariationSettings(FontVariationAxis[])`.

2. **`android.graphics.text.*` (API 29+ / 31+ / 33+):**
   - `LineBreakConfig` & `LineBreakConfig.Builder` (API 33+): `setLineBreakStyle(int)` (`LINE_BREAK_STYLE_NONE`, `LOOSE`, `NORMAL`, `STRICT`, `NO_BREAK`, `AUTO`), `setLineBreakWordStyle(int)` (`NONE`, `PHRASE`, `AUTO`), `setHyphenation(int)` (`HYPHENATION_DISABLED`, `ENABLED`), `merge(LineBreakConfig)`, `build()`.
   - `LineBreaker` & `LineBreaker.Builder` (API 29+): `setBreakStrategy(int)` (`BREAK_STRATEGY_SIMPLE`, `HIGH_QUALITY`, `BALANCED`), `setHyphenationFrequency(int)` (`NONE`, `NORMAL`, `FULL`), `setJustificationMode(int)` (`NONE`, `INTER_WORD`, `INTER_CHARACTER`), `setIndents(int[])`, `setUseBoundsForWidth(boolean)`, `build()`, `computeLineBreaks(MeasuredText, LineBreaker.ParagraphConstraints, int)`.
   - `MeasuredText` & `MeasuredText.Builder` (API 29+): `MeasuredText.Builder(char[])`, `appendStyleRun(Paint, int, boolean)` / `(Paint, LineBreakConfig, int, boolean)` (API 33+), `setComputeHyphenation(int)`, `setComputeLayout(boolean)`, `build()`, `getWidth(start, end)`, `getBounds(start, end, Rect)`, `getCharWidthAt(index)`.
   - `TextRunShaper` (API 31+): `shapeTextRun(CharSequence, int, int, int, int, float, float, boolean, Paint): PositionedGlyphs`.
   - `PositionedGlyphs` (API 31+): `glyphCount()`, `getGlyphId(i)`, `getGlyphX(i)`, `getGlyphY(i)`, `getAdvance()`, `getAscent()`, `getDescent()`, `getFont(i)`, `getWeightOverride(i)`, `getItalicOverride(i)`.

3. **`android.graphics.drawable.shapes.*` (API 1+):**
   - `Shape` (`resize(w, h)`, `draw(Canvas, Paint)`, `getOutline(Outline)`, `getWidth()`, `getHeight()`), `RectShape()`, `RoundRectShape(outerRadii, inset, innerRadii)`, `OvalShape()`, `ArcShape(startAngle, sweepAngle)`, `PathShape(Path, stdWidth, stdHeight)`.

4. **`android.animation.*` (API 11+, `registerDurationScaleChangeListener` API 33+):**
   - `ValueAnimator`: `ofFloat`, `ofInt`, `ofArgb`, `ofObject(ArgbEvaluator(), ...)`, `ofPropertyValuesHolder`, `addUpdateListener`, `setDuration`, `setRepeatCount`, `setRepeatMode`, `setInterpolator`, `start`, `pause`, `resume`, `reverse`, `cancel`, `areAnimatorsEnabled()`, `getDurationScale()` (API 33+).
   - `ObjectAnimator`: `ofFloat`, `ofArgb`, `ofMultiFloat(target, prop, Path)`, `setAutoCancel`.
   - `AnimatorSet`: `play(a).with(b).before(c).after(d)`, `playTogether`, `playSequentially`, `reverse`, `getTotalDuration`, `getChildAnimations`.
   - `PropertyValuesHolder` + `Keyframe` (`ofFloat`, `ofInt`, `ofObject`, `ofKeyframe`), `TimeAnimator` (`setTimeListener`), `AnimatorListenerAdapter`.

5. **`android.view.animation.*` (API 1+ / `PathInterpolator` API 21+):**
   - `AnimationSet(shareInterpolator)`, `AlphaAnimation(from, to)`, `ScaleAnimation(...)`, `RotateAnimation(...)`, `TranslateAnimation(...)`, `AccelerateDecelerateInterpolator`, `PathInterpolator(controlX1, controlY1, controlX2, controlY2)`, `BounceInterpolator`, `OvershootInterpolator`, `CycleInterpolator`, `Animation.getTransformation(currentTime, Transformation)`.

6. **`android.transition.*` (API 19+ / 21+):**
   - `TransitionManager.beginDelayedTransition(ViewGroup, Transition)`, `TransitionManager.go(Scene, Transition)`, `TransitionManager.endTransitions(ViewGroup)`.
   - `TransitionSet` (`ORDERING_TOGETHER`, `ORDERING_SEQUENTIAL`), `AutoTransition`, `ChangeBounds` (`setResizeClip`), `ChangeClipBounds`, `ChangeTransform`, `ChangeImageTransform`, `Fade` (`IN`, `OUT`), `Slide` (`setSlideEdge`), `Explode`, `ArcMotion` (`setMaximumAngle`, `setMinimumHorizontalAngle`, `setMinimumVerticalAngle`), `Scene`.

### 5. Exact Kotlin + Compose UI Plan
- **`camerapro/`:**
  - Deepen `EglOffscreenRenderer.kt` with `eglBindAPI`, `eglQueryAPI`, `eglGetConfigs`, `eglGetConfigAttrib`, `eglQueryContext`, `eglQuerySurface`, `eglSurfaceAttrib`, `eglSwapInterval`, `eglWaitGL`, `eglWaitClient` + `EGLExt.eglDupNativeFenceFDANDROID` / ES3 context attributes.
  - Deepen `Camera10BitHdrEngine.kt` with `ColorSpace` chromaticity/CCT/adaptation/DataSpace methods + `ColorSpaceProfiles` queries.
  - Deepen `CameraIspPipelineLab.kt` with `TonemapCurve` extraction (`getPointCount`, `getPoint`, `copyColorCurve`) and `SurfaceTexture`/`ImageReader` DataSpace & usage inspection.
  - Wire new methods into `EglOffscreenTab.kt`, `HdrAndColorSpaceTab.kt`, `IspPipelineLabTab.kt`.
- **`graphics/`:**
  - Create `graphics/VariableFontsAndTextLab.kt` (`android.graphics.fonts.*` + `android.graphics.text.*` + `android.graphics.drawable.shapes.*`).
  - Create `graphics/AnimationAndTransitionLab.kt` (`android.animation.*`, `android.view.animation.*`, `android.transition.*`).
  - Deepen `AgslShaderLibrary.kt` (`setColorUniform`, `setIntUniform`, `setInputShader`, `setInputColorFilter`), `RenderEffectFactory.kt` (`ColorMatrix` + `ColorMatrixColorFilter` + `createBitmapEffect` + `createBlendModeEffect` + `createShaderEffect` + `Shader.setLocalMatrix`/`getLocalMatrix`), `FramePacingMonitor.kt` (`PerformanceHintManager.Session` + `Choreographer.postVsyncCallback` / `postFrameCallbackDelayed`), `HardwareBufferInspector.kt` (remaining formats/usages + `getLayers`/`getUsage`/`isClosed`).
  - **UI (`ui/graphics/` — using `ui/common` per `COMMON_UI_GUIDE.md`):** Surface `HardwareBufferSupportEntry.formatCode` & `usageFlags` in `HardwareBufferMatrixTab.kt`, and add 2 new `LabTab` entries to `GraphicsTab` in `GraphicsAgslScreen.kt`:
    1. `VariableFontsAndTextTab.kt` (`LabTabPage` + `LabSectionCard` + `LabLabeledSlider`: SystemFonts browser, `wght`/`wdth`/`slnt` sliders, `LineBreaker`/`LineBreakConfig` preview, `TextRunShaper` glyph inspector, `ShapeDrawable` canvas preview).
    2. `AnimationTransitionTab.kt` (`AnimatorSet` + `ValueAnimator` + `Keyframe` + `PathInterpolator` curve visualizer, `View.animation` `Transformation` sampler, and live `AndroidView` `TransitionManager` `Scene` / `AutoTransition` / `ChangeBounds` / `ArcMotion` / `Explode` playground).

### 6. Manifest & Self-Audit
- **Manifest:** No new permissions required.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain camerapro
  python3 Analyzer/ast_helper.py ui-gaps --domain graphics
  python3 Analyzer/ast_helper.py docs --missing --domain camerapro
  python3 Analyzer/ast_helper.py docs --missing --domain graphics
  python3 Analyzer/ast_helper.py object-gaps --domain camerapro
  python3 Analyzer/ast_helper.py object-gaps --domain graphics
  python3 Analyzer/ast_helper.py api-gaps --domain camerapro --no-write --top 50
  python3 Analyzer/ast_helper.py api-gaps --domain graphics --no-write --top 50
  ```

---

## Subagent 3.3 — `audio` & `audiopro` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/audio/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/audio/`
  - `app-core/src/main/kotlin/com/example/droidsample/audiopro/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/audiopro/`
- **Forbidden:** All other directories, `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`.

### 2. Existing Files & Current Analyzer Status
- **`audio`:** 17 files (7,473 lines), `ui-gaps` = **100.0% (0 unwired / 156 funcs)**, `docs --missing` = **0 missing (29 OK)**.
  - Core: `AudioAnalyzer.kt`, `AudioEffectsManager.kt`, `AudioExtendedManager.kt`, `AudioPlaybackCaptureHelper.kt`, `AudioRoutingManager.kt`, `MediaAudioRecorder.kt`, `MicrophoneCharacteristicsManager.kt`, `NativeAudioBridge.kt`, `PcmAudioRecorder.kt`
  - UI: `AudioEffectsView.kt`, `AudioExtendedView.kt`, `AudioRoutingView.kt`, `AudioScreen.kt`, `MediaRecorderView.kt`, `PcmRecorderView.kt`
- **`audiopro`:** 12 files (4,926 lines), `ui-gaps` = **100.0% (0 unwired / 101 funcs)**, `docs --missing` = **0 missing (49 OK)**.
  - Core: `AudioProModels.kt`, `AudioTrackExtendedLab.kt`, `DynamicsProcessingEngine.kt`, `MidiDeviceLab.kt`, `PcmSynthGenerator.kt`, `SpatialAudioController.kt`
  - UI: `AudioProScreen.kt`, `AudioTrackExtendedTab.kt`, `DynamicsProcessingTab.kt`, `MidiDeviceLabTab.kt`, `PcmSynthTab.kt`, `SpatializerTab.kt`
- **`OBJECT_GAPS` to Close (14 classes, 32 unused attributes):**
  - `audio` (8 classes, 17 unused): `AudioEffectsManager.EffectsState` (`isEqualizerAvailable`, `isEqualizerEnabled`, `isBassBoostEnabled`, `isVirtualizerEnabled`, `isLoudnessEnhancerEnabled`), `EqualizerBandInfo` (`centerFreqHz`, `minLevelMb`, `maxLevelMb`), `NativeAudioBridge.StreamStats` (`framesRead`, `framesWritten`, `isMMapUsed`), `MediaAudioRecorder.RecordingStats` (`currentMaxAmplitude`, `infoEventCode`), `AudioAnalyzer.BandDef` (`name`), `NativeAudioBridge.StreamConfig` (`framesPerBurst`), `PcmAudioRecorder.RecordingStats` (`currentRms`), `MicrophoneDetail` (`indexInGroup`).
  - `audiopro` (6 classes, 15 unused): `MbcBandConfig` (`attackTimeMs`, `releaseTimeMs`, `kneeWidthDb`, `noiseGateThresholdDb`, `expanderRatio`), `MidiPacketLog` (`channel`, `messageType`, `data1`, `data2`), `LimiterConfig` (`linkGroup`, `attackTimeMs`, `releaseTimeMs`), `DynamicsEngineState.Active` (`config`), `SpatialFormatCapability` (`channelMask`), `MidiEndpointInfo` (`product`).

### 3. Class-by-Class `API_GAPS` Breakdown

1. **`android.media.audiofx.DynamicsProcessing` (20m / 1o remaining — 32.3% cov, API 28+):**
   - **Methods:** `getConfig`, `getChannelByChannelIndex`, `setChannelTo`, `setAllChannelsTo`, `getInputGainByChannelIndex`, `setInputGainbyChannel`, `getPreEqByChannelIndex`, `setPreEqByChannelIndex`, `getPreEqBandByChannelIndex`, `setPreEqBandByChannelIndex`, `getMbcByChannelIndex`, `setMbcByChannelIndex`, `getMbcBandByChannelIndex`, `setMbcBandByChannelIndex`, `getPostEqByChannelIndex`, `setPostEqByChannelIndex`, `getPostEqBandByChannelIndex`, `setPostEqBandByChannelIndex`, `getLimiterByChannelIndex`, `setLimiterByChannelIndex`.
   - **Constants:** `VARIANT_FAVOR_TIME_RESOLUTION` (alongside `VARIANT_FAVOR_FREQUENCY_RESOLUTION`).
   - **Inner Classes (`Config`, `Config.Builder`, `Eq`, `EqBand`, `Mbc`, `MbcBand`, `Limiter`):** `Config.Builder.setPreferredFrameDuration`, `setInputGainAllChannelsTo`, `setPreEqAllChannelsTo`, `setMbcAllChannelsTo`, `setPostEqAllChannelsTo`, `setLimiterAllChannelsTo`, `Config.isPreEqInUse`, `isMbcInUse`, `isPostEqInUse`, `isLimiterInUse`, `getPreEqBandCount`, `getMbcBandCount`, `getPostEqBandCount`.

2. **`android.media.AudioPresentation` (8m / 16o) & `AudioPresentation$Builder` (7m) (API 28+):**
   - **`AudioPresentation` Methods:** `getPresentationId`, `getProgramId`, `getLocale`, `getLabels`, `getMasteringIndication`, `hasAudioDescription`, `hasSpokenSubtitles`, `hasDialogueEnhancement`.
   - **`AudioPresentation.Builder` Methods:** `Builder(presentationId)`, `setProgramId(int)`, `setLocale(ULocale)`, `setLabels(Map<ULocale, CharSequence>)`, `setMasteringIndication(int)`, `setHasAudioDescription(boolean)`, `setHasSpokenSubtitles(boolean)`, `setHasDialogueEnhancement(boolean)`, `build()`.
   - **Constants:** `CONTENT_MAIN`, `CONTENT_MUSIC_AND_EFFECTS`, `CONTENT_VISUALLY_IMPAIRED`, `CONTENT_HEARING_IMPAIRED`, `CONTENT_DIALOG`, `CONTENT_COMMENTARY`, `CONTENT_EMERGENCY`, `CONTENT_VOICEOVER`, `CONTENT_UNKNOWN`, `MASTERED_FOR_STEREO`, `MASTERED_FOR_SURROUND`, `MASTERED_FOR_3D`, `MASTERED_FOR_HEADPHONE`, `MASTERING_NOT_INDICATED`, `PRESENTATION_ID_UNKNOWN`, `PROGRAM_ID_UNKNOWN`.

3. **`android.media.AudioRecord` (12m / 5o remaining — 64.6% cov):**
   - **Methods:** `getAudioFormat`, `getLogSessionId` / `setLogSessionId` (API 31+), `getMetrics` (API 28+), `getRoutedDevices` (API 24+), `registerAudioRecordingCallback` / `unregisterAudioRecordingCallback` (API 29+), `getNotificationMarkerPosition`, `setNotificationMarkerPosition`, `getPositionNotificationPeriod`, `setPositionNotificationPeriod`, `setRecordPositionUpdateListener`.
   - **Constants:** `READ_NON_BLOCKING`, `STATE_UNINITIALIZED`, `ERROR_BAD_VALUE`, `ERROR_DEAD_OBJECT`, `ERROR_INVALID_OPERATION`.

4. **`android.media.AudioDeviceInfo` (8m / 4o in `audio`, 15m / 32o in `audiopro`):**
   - **Methods:** `getAddress` (API 28+), `getAudioDescriptors` (API 31+), `getAudioProfiles` (API 31+), `getChannelIndexMasks`, `getChannelMasks`, `getEncapsulationMetadataTypes` (API 30+), `getEncapsulationModes` (API 30+), `getSpeakerLayoutChannelMask` (API 34+).
   - **Constants:** `TYPE_HDMI_EARC` (API 31+), `TYPE_MULTICHANNEL_GROUP` (API 35+), `TYPE_REMOTE_SUBMIX`, `TYPE_UNKNOWN`, `TYPE_BLE_BROADCAST` (API 33+), `TYPE_AUX_LINE`.

5. **`android.media.AudioAttributes` (5m / 17o) & `AudioAttributes$Builder` (5m):**
   - **Methods:** `getFlags`, `getVolumeControlStream` (API 26+), `areHapticChannelsMuted` (API 29+), `isContentSpatialized` (API 32+), `getSpatializationBehavior` (API 32+), `getAllowedCapturePolicy` (API 29+).
   - **Builder Methods:** `setFlags`, `setLegacyStreamType`, `setHapticChannelsMuted` (API 29+), `setIsContentSpatialized` (API 32+), `setSpatializationBehavior` (API 32+), `setAllowedCapturePolicy` (API 29+).
   - **Constants:** `SPATIALIZATION_BEHAVIOR_AUTO`, `SPATIALIZATION_BEHAVIOR_NEVER`, `CONTENT_TYPE_SONIFICATION`, `FLAG_AUDIBILITY_ENFORCED`, `FLAG_HW_AV_SYNC`, `FLAG_LOW_LATENCY`.

6. **`android.media.VolumeShaper` (2m) & `VolumeShaper$Configuration` (API 26+):**
   - `VolumeShaper`: `getVolume()`, `replace(Configuration, Operation, join)`.
   - `VolumeShaper.Configuration`: `LINEAR_RAMP`, `CUBIC_RAMP`, `SCURVE_RAMP`, `SINE_RAMP`, `getMaximumCurvePoints()`, `Builder().setCurve(times, volumes).setDuration(ms).setInterpolatorType(...).invertVolumes().reflectTimes().scaleToEndVolume(...).scaleToStartVolume(...).build()`.

7. **Remaining Effect/Audio Classes:**
   - **`Equalizer` (5m / 10o):** `getBand`, `getBandFreqRange`, `getProperties`, `setProperties`, `setParameterListener`.
   - **`Virtualizer` (7m / 6o):** `canVirtualize`, `forceVirtualizationMode`, `getProperties`, `setProperties`, `getSpeakerAngles`, `getVirtualizationMode`, `setParameterListener`.
   - **`BassBoost` (3m / 2o):** `getProperties`, `setProperties`, `setParameterListener`.
   - **`LoudnessEnhancer` (1m / 1o):** `getTargetGain`, `PARAM_TARGET_GAIN_MB`.
   - **`Spatializer` (1m in `audiopro`):** `getSpatializedChannelMasks` (API 33+).
   - **`AudioProfile` (2m / 3o):** `getChannelMasks`, `getChannelIndexMasks`, `AUDIO_ENCAPSULATION_TYPE_PCM` / `NONE` / `IEC61937`.
   - **`MicrophoneInfo` (1m / 8o):** `getDescription`, `CHANNEL_MAPPING_DIRECT`, `CHANNEL_MAPPING_PROCESSED`.
   - **`AudioTrack` (1m / 22o):** `getFormat`, `ENCAPSULATION_MODE_ELEMENTARY_STREAM`, `DUAL_MONO_MODE_LR`/`RR`.
   - **`PlaybackParams` (1m / 3o):** `allowDefaults()`, `AUDIO_FALLBACK_MODE_DEFAULT` / `FAIL` / `MUTE`.
   - **`MediaMetricsManager` (5m / 1o in `audiopro`):** `createBundleSession`, `createEditingSession` (API 35+), `createRecordingSession`, `createTranscodingSession`, `releaseSessionId`.

### 4. Exact Kotlin + Compose UI Plan
- **`audiopro/`:**
  - Deepen `DynamicsProcessingEngine.kt` with per-channel/per-band `getChannelByChannelIndex`, `getConfig`, `setPreEqBandByChannelIndex`, `setMbcBandByChannelIndex`, `setPostEqBandByChannelIndex`, `setLimiterByChannelIndex`, `setInputGainbyChannel`, `VARIANT_FAVOR_TIME_RESOLUTION`.
  - Create `audiopro/AudioPresentationLab.kt` wrapping `AudioPresentation` & `AudioPresentation.Builder` (interactive AC-4 / object-based audio presentation builder & inspector) + `AudioDeviceInfo` (`getAudioDescriptors`, `getAudioProfiles`, `getEncapsulationModes`, `getSpeakerLayoutChannelMask`) + `AudioAttributes.Builder` spatialization/haptic/capture policy builder.
  - Deepen `AudioTrackExtendedLab.kt` with `VolumeShaper.replace`, `getVolume`, `VolumeShaper.Configuration.Builder` custom curves, `AudioTrack.getFormat()`, `Spatializer.getSpatializedChannelMasks()`.
  - **UI (`ui/audiopro/` — using `ui/common` per `COMMON_UI_GUIDE.md`):** Surface all 15 `audiopro` `OBJECT_GAPS` attributes (`MbcBandConfig`, `LimiterConfig`, `DynamicsEngineState.Active` in `DynamicsProcessingTab.kt`, `MidiPacketLog`, `MidiEndpointInfo` in `MidiDeviceLabTab.kt`, `SpatialFormatCapability` in `SpatializerTab.kt`), add `AudioPresentationTab.kt` (`LabTabPage` + `LabSectionCard`) to `AudioProTab` in `AudioProScreen.kt`, and wire new `DynamicsProcessing` & `VolumeShaper` controls into `DynamicsProcessingTab.kt` and `AudioTrackExtendedTab.kt`.
- **`audio/`:**
  - Deepen `PcmAudioRecorder.kt` (`getAudioFormat`, `getLogSessionId`/`setLogSessionId`, `getMetrics`, `getRoutedDevices`, `registerAudioRecordingCallback`, `setNotificationMarkerPosition`, `setPositionNotificationPeriod`, `setRecordPositionUpdateListener`).
  - Deepen `AudioEffectsManager.kt` (`Equalizer`/`Virtualizer`/`BassBoost` `getProperties`/`setProperties`/`setParameterListener`, `Virtualizer.canVirtualize`/`getSpeakerAngles`, `LoudnessEnhancer.getTargetGain`).
  - Deepen `AudioRoutingManager.kt` (`AudioDeviceInfo` profiles/descriptors/encapsulation/speakerLayout, `AudioProfile` channel masks, `MicrophoneInfo.getDescription`).
  - **UI (`ui/audio/` — using `ui/common` per `COMMON_UI_GUIDE.md`):** Surface all 17 `audio` `OBJECT_GAPS` attributes (`EffectsState` & `EqualizerBandInfo` in `AudioEffectsView.kt`, `StreamStats` & `StreamConfig` & `RecordingStats` in `PcmRecorderView.kt`/`MediaRecorderView.kt`, `MicrophoneDetail` in `AudioRoutingView.kt`), and wire all new methods into `PcmRecorderView.kt`, `AudioEffectsView.kt`, and `AudioRoutingView.kt`.

### 5. Manifest & Self-Audit
- **Manifest:** No new permissions required (`RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` already present).
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain audio
  python3 Analyzer/ast_helper.py ui-gaps --domain audiopro
  python3 Analyzer/ast_helper.py docs --missing --domain audio
  python3 Analyzer/ast_helper.py docs --missing --domain audiopro
  python3 Analyzer/ast_helper.py object-gaps --domain audio
  python3 Analyzer/ast_helper.py object-gaps --domain audiopro
  python3 Analyzer/ast_helper.py api-gaps --domain audio --no-write --top 50
  python3 Analyzer/ast_helper.py api-gaps --domain audiopro --no-write --top 50
  ```

---

## Subagent 3.4 — `media` & `media3lab` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/media/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/media/`
  - `app-core/src/main/kotlin/com/example/droidsample/media3lab/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/media3lab/`
- **Forbidden:** All other directories, `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`.

### 2. Existing Files, UI Gaps & Missing KDocs
- **`media`:** 15 files (6,105 lines), `ui-gaps` = **100.0% (0 unwired / 88 funcs)**, `docs --missing` = **0 missing (19 OK)**.
  - Core: `Camera2MediaRecorder.kt`, `CameraVideoRecorder.kt`, `MediaCodecInspector.kt`, `MediaFormatAndCodecHelper.kt`, `MediaPipelineProcessor.kt`, `MediaPlayerController.kt`, `ScreenRecorderManager.kt`
  - UI: `CodecCapabilityBrowserView.kt`, `MediaInspectorView.kt`, `MediaPlayerControlsSection.kt`, `MediaScreen.kt`, `ScreenCaptureView.kt`, `VideoCaptureView.kt`
- **`media3lab`:** `ui-gaps` = **100.0% (0 unwired / 54 funcs)**, `docs --missing` = **0 missing** — **preserve at 100%**.
  - Core: `Media3Models.kt`, `Media3PlaybackEngine.kt`, `Media3SessionService.kt`, `Media3TransformerEngine.kt`, `MediaDrmInspector.kt`
  - UI: `DrmMetricsTab.kt`, `ExoPlayerTab.kt`, `Media3LabScreen.kt`, `TransformerTab.kt`
- **`OBJECT_GAPS` to Close (17 classes in `media`, 40 unused attributes; `media3lab` = 0 unused):**
  - `media`: `MediaPipelineProcessor.TrackDetailInfo` (12: `durationUs`, `language`, `colorRange`, `colorStandard`, `colorTransfer`, `rotationDegrees`, `codecsString`, `hasHdrStaticInfo`, `hasHdr10PlusInfo`, `formatKeyCount`, `enabledFeatures`, `audioPresentationCount`), `VideoCapabilitiesInfo` (5), `MediaFileInfo` (5), `ColorFormatInfo` (2), `PlayerState.Error` (2), `ProfileLevelInfo` (2), `CodecOverviewStats` (2), plus 1 unused each on `RecordingStatus.Starting`, `PlayerState.Ready`, `PipelineState.Finished`, `PipelineState.Recording`, `PlayerState.Paused`, `PlayerState.Playing`, `AudioCapabilitiesInfo`, `ScreenRecordState.Recording`, `RecordingStatus.Completed`, `FormatInspectionSummary`.

### 3. Class-by-Class `API_GAPS` Breakdown

1. **`android.media.MediaCodec` (22m / 16o) & `MediaCodecInfo$CodecCapabilities` (6m / 61o) & `MediaCodecList` (4m / 1o):**
   - **`MediaCodec`:** `createPersistentInputSurface`, `setInputSurface`, `setOutputSurface`, `detachOutputSurface` (API 35+), `setCallback`, `setOnFrameRenderedListener`, `setOnFirstTunnelFrameReadyListener` (API 35+), `getInputImage`, `getOutputImage`, `getOutputFrame` (API 34+), `getParameterDescriptor` (API 31+), `getSupportedVendorParameters` (API 31+), `subscribeToVendorParameters` / `unsubscribeFromVendorParameters` (API 31+), `mapHardwareBuffer` (API 34+), `setAudioPresentation` (API 28+), `queueSecureInputBuffer`, `BUFFER_FLAG_KEY_FRAME`, `BUFFER_FLAG_PARTIAL_FRAME`, `CONFIGURE_FLAG_DETACHED_SURFACE` (API 35+), `CONFIGURE_FLAG_USE_BLOCK_MODEL` (API 30+), `VIDEO_SCALING_MODE_SCALE_TO_FIT`, `PARAMETER_KEY_HDR10_PLUS_INFO`, `PARAMETER_KEY_TUNNEL_PEEK`.
   - **`CodecCapabilities`:** `createFromProfileLevel`, `getDefaultFormat`, `getEncoderCapabilities`, `isFeatureSupported`, `isFeatureRequired`, `isFormatSupported`; features `FEATURE_AdaptivePlayback`, `FEATURE_HdrEditing` (API 33+), `FEATURE_HlgEditing` (API 35+), `FEATURE_LowLatency` (API 30+), `FEATURE_SecurePlayback`, `FEATURE_TunneledPlayback`, `FEATURE_DynamicColorAspects` (API 31+), `FEATURE_EncodingStatistics` (API 33+), `FEATURE_QpBounds` (API 33+), `FEATURE_Roi` (API 35+), `COLOR_FormatYUVP010`, `COLOR_FormatYUVP210`.
   - **`MediaCodecList`:** `findDecoderForFormat`, `findEncoderForFormat`, `getCodecCount` (legacy), `ALL_CODECS`.

2. **`android.media.MediaFormat` (2m / 139o):**
   - `getFloat`, `setLong`; keys `KEY_LATENCY`, `KEY_OPERATING_RATE`, `KEY_PRIORITY`, `KEY_PROFILE`, `KEY_LEVEL`, `KEY_MAX_B_FRAMES`, `KEY_TEMPORAL_LAYERING`, `KEY_VIDEO_ENCODING_STATISTICS_LEVEL`, `MIMETYPE_VIDEO_AV1`, `MIMETYPE_VIDEO_APV` (API 36), `MIMETYPE_VIDEO_DOLBY_VISION`, `MIMETYPE_AUDIO_IAMF` (API 35+), `MIMETYPE_IMAGE_AVIF`.

3. **`android.media.MediaMetadataRetriever` (7m / 32o):**
   - **Methods:** `getScaledFrameAtTime` (API 27+), `getFrameAtIndex` (API 28+), `getFramesAtIndex` (API 28+), `getImageAtIndex` (API 28+), `getPrimaryImage` (API 28+), `getEmbeddedPicture`, `close` (API 29+).
   - **Constants:** `OPTION_CLOSEST`, `OPTION_NEXT_SYNC`, `OPTION_PREVIOUS_SYNC`, `METADATA_KEY_COLOR_STANDARD`, `METADATA_KEY_COLOR_TRANSFER`, `METADATA_KEY_COLOR_RANGE`, `METADATA_KEY_VIDEO_FRAME_COUNT`, `METADATA_KEY_IMAGE_COUNT`, `METADATA_KEY_EXIF_OFFSET`, `METADATA_KEY_EXIF_LENGTH`, `METADATA_KEY_XMP_OFFSET`, `METADATA_KEY_XMP_LENGTH`.

4. **`android.media.MediaDrm` (15o in `media3lab`, 41m/29o in `media`), `MediaDrmException` (3m), `MediaMetricsManager` (5m / 1o), `MediaExtractor` (2m):**
   - **`MediaDrmException` (API 28+/34+):** `getVendorError`, `getOemError`, `getErrorContext`.
   - **`MediaDrm` constants:** `EVENT_KEY_EXPIRED`, `EVENT_KEY_REQUIRED`, `EVENT_PROVISION_REQUIRED`, `EVENT_SESSION_RECLAIMED`, `EVENT_VENDOR_DEFINED`, `KEY_TYPE_OFFLINE`, `KEY_TYPE_RELEASE`, `PROPERTY_ALGORITHMS`, `PROPERTY_DESCRIPTION`, `SECURITY_LEVEL_HW_SECURE_ALL` / `CRYPTO` / `DECODE`, `SECURITY_LEVEL_SW_SECURE_CRYPTO` / `DECODE`.
   - **`MediaMetricsManager` (API 31+/35+):** `createBundleSession`, `createEditingSession` (API 35+), `createRecordingSession`, `createTranscodingSession`, `releaseSessionId`, `INVALID_TIMESTAMP`.
   - **`MediaExtractor`:** `getCasInfo` (API 26+), `setMediaCas` (API 26+).
   - **`SyncParams` (1m / 5o) & `PlaybackParams` (1m / 3o) & `MediaPlayer` (1m / 28o):** `SyncParams.allowDefaults()`, `MediaPlayer.getMetrics()` (API 26+), `SEEK_CLOSEST` / `SEEK_CLOSEST_SYNC`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)

1. **`android.media.effect.*` (API 14+):**
   - `EffectContext`: `EffectContext.createWithCurrentGlContext()`, `getFactory()`, `release()`.
   - `EffectFactory`: `EffectFactory.isEffectSupported(String): Boolean`, `createEffect(String): Effect`.
   - **Effect Constants:** `EFFECT_BRIGHTNESS`, `EFFECT_CONTRAST`, `EFFECT_SEPIA`, `EFFECT_VIGNETTE`, `EFFECT_GRAYSCALE`, `EFFECT_NEGATIVE`, `EFFECT_SHARPEN`, `EFFECT_SATURATE`, `EFFECT_TEMPERATURE`, `EFFECT_TINT`, `EFFECT_GRAIN`, `EFFECT_LOMOISH`, `EFFECT_DOCUMENTARY`, `EFFECT_CROSSPROCESS`, `EFFECT_DUOTONE`, `EFFECT_FILLLIGHT`, `EFFECT_FISHEYE`, `EFFECT_POSTERIZE`, `EFFECT_AUTOFIX`.
   - `Effect`: `apply(inputTexId, width, height, outputTexId)`, `setParameter(key, value)`, `setUpdateListener(EffectUpdateListener)`, `getName()`, `release()`.

2. **`android.media.quality.*` (API 36 — `Build.VERSION_CODES.BAKLAVA`):**
   - `MediaQualityManager` (`context.getSystemService(MediaQualityManager::class.java)`):
     - Capability & state: `isAmbientBacklightEnabled()`, `isAutoPictureQualityEnabled()`, `isAutoSoundQualityEnabled()`, `isSuperResolutionEnabled()`, `getParameterCapabilities(List<String>): List<ParameterCapability>`.
     - Profiles: `getAvailablePictureProfiles(ProfileQueryParams)`, `getAvailableSoundProfiles(ProfileQueryParams)`, `getPictureProfile(type, id, params)`, `getSoundProfile(type, id, params)`, `createPictureProfile`, `updatePictureProfile`, `removePictureProfile`, `createSoundProfile`, `updateSoundProfile`, `removeSoundProfile`.
     - Ambient Backlight: `setAmbientBacklightEnabled(Boolean)`, `setAmbientBacklightSettings(AmbientBacklightSettings)`, `registerAmbientBacklightCallback` / `unregisterAmbientBacklightCallback`, `addActiveProcessingPictureListener` / `removeActiveProcessingPictureListener`, `registerPictureProfileCallback` / `registerSoundProfileCallback`.
   - `AmbientBacklightSettings`: `AmbientBacklightSettings(source, maxFps, colorFormat, horizontalZonesCount, verticalZonesCount, isLetterboxOmitted, threshold)` (`SOURCE_NONE`, `SOURCE_AUDIO`, `SOURCE_VIDEO`, `SOURCE_AUDIO_VIDEO`).
   - `AmbientBacklightEvent` & `AmbientBacklightMetadata`: `getEventType()`, `getMetadata()` (`getZoneColors()`, `getHorizontalZonesCount()`, `getVerticalZonesCount()`, `getCompressionAlgorithm()`).
   - `PictureProfile.Builder(name)` / `SoundProfile.Builder(name)`: `setParameters(PersistableBundle)`, `build()`.
   - `ParameterCapability`: `getParameterName()`, `getParameterType()`, `isSupported()`, `getCapabilities()`.
   - `MediaQualityContract`: `LEVEL_OFF`, `LEVEL_LOW`, `LEVEL_MEDIUM`, `LEVEL_HIGH`.

3. **`android.service.media.*` (API 21+ / 23+):**
   - `MediaBrowserService` (API 21+): Subclass `AppMediaBrowserService : MediaBrowserService()` implementing `onGetRoot(clientPackageName, clientUid, rootHints): BrowserRoot?` and `onLoadChildren(parentId, result)` + `onLoadItem(itemId, result)`.
   - `CameraPrewarmService` (API 23+): Subclass `AppCameraPrewarmService : CameraPrewarmService()` implementing `onPrewarm()` and `onCooldown(cameraIntentFired)`.

### 5. Exact Kotlin + Compose UI Plan
- **`media/`:**
  - Deepen `MediaFormatAndCodecHelper.kt` & `MediaCodecInspector.kt` with `MediaCodec` (`createPersistentInputSurface`, `detachOutputSurface`, `getParameterDescriptor`, `getSupportedVendorParameters`, `setAudioPresentation`, `setOnFrameRenderedListener`), `CodecCapabilities` (`isFeatureSupported`, `isFeatureRequired`, `isFormatSupported`, `getDefaultFormat`, `getEncoderCapabilities`, HDR/LL/ROI features), and `MediaFormat` (`getFloat`, `setLong`).
  - Deepen `MediaPipelineProcessor.kt` with `MediaMetadataRetriever` (`getScaledFrameAtTime`, `getFrameAtIndex`, `getFramesAtIndex`, `getPrimaryImage`, `getEmbeddedPicture`) and `MediaExtractor.getCasInfo`.
  - Deepen `MediaPlayerController.kt` with `MediaPlayer.getMetrics()`, `SyncParams.allowDefaults()`, `PlaybackParams.allowDefaults()`.
  - Create `media/MediaEffectAndQualityLab.kt` covering `android.media.effect.*` (`EffectFactory.isEffectSupported` probe for all 19+ effects + GL `EffectContext` runner) and `android.media.quality.*` (`MediaQualityManager` API 36 inspector: `isAmbientBacklightEnabled`, `isAutoPictureQualityEnabled`, `isAutoSoundQualityEnabled`, `isSuperResolutionEnabled`, `getAvailablePictureProfiles`, `getAvailableSoundProfiles`, `getParameterCapabilities`, `AmbientBacklightSettings`).
  - **UI (`ui/media/` — using `ui/common` per `COMMON_UI_GUIDE.md`):** Surface all 40 `media` `OBJECT_GAPS` attributes across `MediaInspectorView.kt`, `CodecCapabilityBrowserView.kt`, `MediaPlayerControlsSection.kt`, `VideoCaptureView.kt`, `ScreenCaptureView.kt` using `LabCollapsibleSection` + `LabKeyValueRow` / `LabBooleanRow`. Add a **"Effects & Quality"** `LabTab` (`MediaEffectsQualityTab.kt`) to `MediaScreen.kt` + wire new codec/retriever/player controls.
- **`media3lab/`:**
  - Deepen `MediaDrmInspector.kt` with `MediaMetricsManager` (`createEditingSession` API 35+, `createTranscodingSession`, `createBundleSession`, `createRecordingSession`, `releaseSessionId`), `MediaDrmException` (`getVendorError`, `getOemError`, `getErrorContext`), and `MediaDrm` constants.
  - Create `media3lab/AppMediaBrowserService.kt` (`MediaBrowserService`) + `media3lab/AppCameraPrewarmService.kt` (`CameraPrewarmService`).
  - **UI (`ui/media3lab/` — using `ui/common` per `COMMON_UI_GUIDE.md`):** Wire new `MediaMetricsManager` / `MediaDrmException` / service status cards into `DrmMetricsTab.kt` using `LabSectionCard` / `LabKeyValueRow` / `LabActionRow`.

### 6. Manifest & Self-Audit
- **Manifest Note for Coordinator:** Report `<service>` XML for `AppMediaBrowserService` (`android.media.browse.MediaBrowserService` intent-filter) and `AppCameraPrewarmService` (`android.service.media.CameraPrewarmService`) to Coordinator.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain media
  python3 Analyzer/ast_helper.py ui-gaps --domain media3lab
  python3 Analyzer/ast_helper.py docs --missing --domain media
  python3 Analyzer/ast_helper.py docs --missing --domain media3lab
  python3 Analyzer/ast_helper.py object-gaps --domain media
  python3 Analyzer/ast_helper.py object-gaps --domain media3lab
  python3 Analyzer/ast_helper.py api-gaps --domain media --no-write --top 50
  python3 Analyzer/ast_helper.py api-gaps --domain media3lab --no-write --top 50
  ```

---

## Subagent 3.5 — `speech` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/speech/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/speech/`
- **Forbidden:** All other directories, `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`.

### 2. Existing Files & `OBJECT_GAPS`
- **Baseline:** `ui-gaps` = **100.0% (0 unwired / 22 funcs)**, `docs --missing` = **0 missing** — **preserve at 100%**.
  - Core: `MediaSessionInspector.kt`, `SpeechAndTtsManager.kt`
  - UI: `MediaSessionTab.kt`, `SpeechAndTtsTab.kt`, `SpeechMediaSessionScreen.kt`
- **`OBJECT_GAPS` to Close (1 class, 1 unused attribute):**
  - `MediaControllerSnapshot`: render `playbackStateCode` via `LabKeyValueRow` in `MediaSessionTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown

1. **`android.speech.tts.TextToSpeech` (18m / 8o) & `UtteranceProgressListener` (4m):**
   - **TextToSpeech:** `synthesizeToFile`, `getDefaultVoice`, `getVoice`, `setVoice`, `getDefaultLanguage`, `getLanguage`, `isLanguageAvailable`, `getFeatures`, `getMaxSpeechInputLength`, `setAudioAttributes`, `playSilentUtterance`, `playEarcon`, `addEarcon`, `addSpeech`, `areDefaultsEnforced`, `setEngineByPackageName`, `setOnUtteranceCompletedListener` (legacy note); constants `ACTION_TTS_QUEUE_PROCESSING_COMPLETED`, `ERROR_INVALID_REQUEST`, `ERROR_NETWORK_TIMEOUT`, `ERROR_NOT_INSTALLED_YET`, `ERROR_OUTPUT`, `ERROR_SERVICE`, `ERROR_SYNTHESIS`, `STOPPED`.
   - **UtteranceProgressListener:** `onBeginSynthesis(utteranceId, sampleRateInHz, audioFormat, channelCount)`, `onAudioAvailable(utteranceId, audio)`, `onRangeStart(utteranceId, start, end, frame)` (API 26+), `onStop(utteranceId, interrupted)`.

2. **`android.speech.RecognitionListener` (3m) & `AlternativeSpans` (1m) & `SpeechRecognizer` (19o) & `RecognizerIntent` (1m / 48o):**
   - **RecognitionListener (API 33+/34+):** `onSegmentResults(Bundle)` (API 33+), `onEndOfSegmentedSession()` (API 33+), `onLanguageDetection(Bundle)` (API 34+).
   - **AlternativeSpans (API 34+):** `getSpans()`.
   - **SpeechRecognizer Constants:** `ERROR_CANNOT_CHECK_SUPPORT`, `ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS`, `ERROR_LANGUAGE_NOT_SUPPORTED`, `ERROR_LANGUAGE_UNAVAILABLE`, `ERROR_NETWORK_TIMEOUT`, `ERROR_SERVER_DISCONNECTED`, `ERROR_TOO_MANY_REQUESTS`, `LANGUAGE_DETECTION_CONFIDENCE_LEVEL`, `LANGUAGE_SWITCH_RESULT`, `RECOGNITION_PARTS`, `TOP_LOCALE_ALTERNATIVES`.
   - **RecognizerIntent:** `getVoiceDetailsIntent(Context)`, `EXTRA_ENABLE_LANGUAGE_DETECTION`, `EXTRA_ENABLE_LANGUAGE_SWITCH`, `EXTRA_SEGMENTED_SESSION`, `EXTRA_MASK_OFFENSIVE_WORDS`, `EXTRA_AUDIO_SOURCE`.

3. **`android.media.session.MediaController` (12m), `MediaMetadata` (8m / 25o), `PlaybackState` (8m / 21o), `MediaSessionManager` (7m):**
   - **MediaController:** `getSessionToken`, `getSessionInfo` (API 30+), `getTag`, `getExtras`, `getQueue`, `getRatingType`, `getSessionActivity`, `registerCallback`, `unregisterCallback`, `sendCommand`, `setVolumeTo`, `dispatchMediaButtonEvent`.
   - **MediaController.TransportControls:** `play`, `pause`, `stop`, `skipToNext`, `skipToPrevious`, `seekTo`, `fastForward`, `rewind`, `setPlaybackSpeed` (API 29+), `sendCustomAction`.
   - **PlaybackState:** `getActions`, `getActiveQueueItemId`, `getBufferedPosition`, `getCustomActions`, `getErrorMessage`, `getExtras`, `getLastPositionUpdateTime`, `isActive` (API 31+); `PlaybackState.CustomAction` (`getAction`, `getName`, `getIcon`, `getExtras`).
   - **MediaMetadata:** `containsKey`, `size`, `keySet`, `getText`, `getBitmap`, `getBitmapDimensionLimit` (API 31+), `getDescription`, `getRating`; keys `METADATA_KEY_DISPLAY_TITLE`, `METADATA_KEY_ALBUM_ART`, `METADATA_KEY_DURATION`, `METADATA_KEY_TRACK_NUMBER`, etc.
   - **MediaSessionManager:** `getMediaKeyEventSession` (API 33+), `isTrustedForMediaControl` (API 28+), `addOnMediaKeyEventSessionChangedListener` / `removeOnMediaKeyEventSessionChangedListener` (API 33+), `addOnSession2TokensChangedListener` / `removeOnSession2TokensChangedListener` (API 29+), `notifySession2Created` (API 29+).

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)

1. **`android.media.browse.*` (API 21+):**
   - `MediaBrowser(Context, ComponentName, MediaBrowser.ConnectionCallback, Bundle)`: `connect()`, `disconnect()`, `isConnected()`, `getRoot()`, `getExtras()`, `getServiceComponent()`, `getSessionToken()`, `subscribe(parentId, SubscriptionCallback)`, `unsubscribe(parentId)`, `getItem(mediaId, ItemCallback)`.
   - `MediaBrowser.MediaItem`: `getMediaId()`, `getDescription()`, `getFlags()`, `isBrowsable()`, `isPlayable()`.

2. **`android.view.textclassifier.*` (API 26+ / 28+ / 29+):**
   - `TextClassificationManager` (`context.getSystemService(TextClassificationManager::class.java)`): `getTextClassifier()`, `createTextClassificationSession(TextClassificationContext)` (API 28+).
   - `TextClassifier`:
     - `classifyText(TextClassification.Request)` (API 28+) / `classifyText(text, start, end, LocaleList)` (API 26+) → `TextClassification` (`getText()`, `getEntityCount()`, `getEntity(i)`, `getConfidenceScore(entity)`, `getActions()`, `getLabel()`, `getIntent()`).
     - `suggestSelection(TextSelection.Request)` (API 28+) / `suggestSelection(text, start, end, LocaleList)` (API 26+) → `TextSelection` (`getSelectionStartIndex()`, `getSelectionEndIndex()`, `getEntityCount()`, `getEntity(i)`, `getTextClassification()`).
     - `generateLinks(TextLinks.Request)` (API 28+) → `TextLinks` (`getLinks()`, `getText()`).
     - `detectLanguage(TextLanguage.Request)` (API 29+) → `TextLanguage` (`getLocaleHypothesisCount()`, `getLocale(i)`, `getConfidenceScore(locale)`).
     - `suggestConversationActions(ConversationActions.Request)` (API 29+) → `ConversationActions` (`getConversationActions()` → `ConversationAction`: `getType()`, `getTextReply()`, `getConfidenceScore()`, `getAction()`).

3. **`android.app.assist.*` (API 23+ / 34+ / 36+):**
   - `AssistContent`: `setIntent(Intent)`, `setWebUri(Uri)`, `setStructuredData(String)` (JSON-LD), `setClipData(ClipData)`, `setSessionTransferUri(Uri)` (API 34+), `getIntent()`, `getWebUri()`, `getStructuredData()`, `isAppProvidedIntent()`, `isAppProvidedWebUri()`, `EXTRA_APP_FUNCTION_DATA` (API 36+).
   - `AssistStructure`: `getActivityComponent()`, `getWindowNodeCount()`, `getWindowNodeAt(i)`, `getAcquisitionStartTime()`, `getAcquisitionEndTime()`, `isHomeActivity()`.

4. **`android.service.voice.*` (API 21+ / 33+):**
   - `VoiceInteractionService`: `isActiveService(Context, ComponentName)`, `SERVICE_INTERFACE`, `SERVICE_META_DATA`, `onReady()`, `onShutdown()`, `onGetSupportedVoiceActions(Set<String>)`, `showSession(Bundle, flags)`.
   - `VoiceInteractionSession`: `onHandleAssist(AssistState)`, `onHandleScreenshot(Bitmap)`, `registerVisibleActivityCallback` / `unregisterVisibleActivityCallback` (API 33+), `requestDirectActions` (API 29+), `performDirectAction` (API 29+).
   - `VoiceInteractionSessionService`: `onNewSession(Bundle): VoiceInteractionSession`.
   - `VisibleActivityInfo` (API 33+): `getActivityId()`.

### 5. Exact Kotlin + Compose UI Plan
- **Deepen `speech/SpeechAndTtsManager.kt`:**
  - Add `synthesizeToFile`, `getVoice` / `setVoice` / `getDefaultVoice`, `getDefaultLanguage` / `isLanguageAvailable`, `getFeatures`, `getMaxSpeechInputLength`, `setAudioAttributes`, `playSilentUtterance`, `playEarcon` / `addEarcon` / `addSpeech`, `areDefaultsEnforced`.
  - Complete `UtteranceProgressListener` (`onBeginSynthesis`, `onAudioAvailable`, `onRangeStart`, `onStop`) and `RecognitionListener` (`onSegmentResults`, `onEndOfSegmentedSession`, `onLanguageDetection` + `AlternativeSpans` + `RecognizerIntent.getVoiceDetailsIntent`).
- **Deepen `speech/MediaSessionInspector.kt`:**
  - Expose `MediaController` (`getSessionInfo`, `getQueue`, `getExtras`, `getRatingType`, `getSessionActivity`, `registerCallback`/`unregisterCallback`, `sendCommand`, `setVolumeTo`), `PlaybackState` (`getCustomActions`, `getBufferedPosition`, `getErrorMessage`, `isActive`), `MediaMetadata` (`keySet`, `getDescription`, `getBitmapDimensionLimit`), `MediaSessionManager` (`getMediaKeyEventSession`, `isTrustedForMediaControl`, `addOnMediaKeyEventSessionChangedListener`, `addOnSession2TokensChangedListener`), and `MediaBrowser` (`android.media.browse.MediaBrowser`) client probe connecting to `AppMediaBrowserService` / system media browsers.
- **Create `speech/TextClassifierAndAssistLab.kt`:**
  - Wrap `TextClassificationManager` / `TextClassifier` (`classifyText`, `suggestSelection`, `generateLinks`, `detectLanguage`, `suggestConversationActions`), `AssistContent` builder/inspector, `AssistStructure` summary helper, and `VoiceInteractionService.isActiveService` / capability probe.
- **UI (`ui/speech/` — using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface `MediaControllerSnapshot.playbackStateCode` in `MediaSessionTab.kt`.
  - Add **"Classifier & Voice"** `LabTab` (`TextClassifierAndAssistTab.kt` using `LabTabPage` + `LabSectionCard`) to `SpeechMediaTab` in `SpeechMediaSessionScreen.kt`.
  - Wire new TTS, Recognition, MediaController, and MediaBrowser controls into `SpeechAndTtsTab.kt` and `MediaSessionTab.kt`.

### 6. Manifest & Self-Audit
- **Manifest Note for Coordinator:** No new permissions required unless an optional `VoiceInteractionService` stub is declared (`BIND_VOICE_INTERACTION`); `RECORD_AUDIO` is already present.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain speech
  python3 Analyzer/ast_helper.py docs --missing --domain speech
  python3 Analyzer/ast_helper.py object-gaps --domain speech
  python3 Analyzer/ast_helper.py api-gaps --domain speech --no-write --top 50
  ```
  Target: `ui-gaps == 100.0% (0 unwired)`, `docs --missing == 0`.
