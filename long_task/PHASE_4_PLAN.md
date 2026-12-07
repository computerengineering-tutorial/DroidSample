# Phase 4 Execution Plan — Hardware-Edge Domains & Final Polish (5 Subagents)

**Project:** DroidSample (`minSdk = 24`, `compileSdk = 36`, Target SDK 36)
**Goal:** Complete all remaining hardware-edge SDK integrations (Envelope Haptics, Lights, Gestures/IME/Stylus, Direct Sensor Channels, Orthometric Altitude, Raw GNSS, OMAPI Secure Element, NFC/HCE Deepening, SMS/MMS Deepening, Raw SQLite Engine, ResourcesLoader/OverlayManager), close all `OBJECT_GAPS` unused attributes, and **preserve 100.0% UI coverage (0 unwired)** + **100% KDoc coverage (0 missing)** across all Phase 4 domains.

> **Already Completed Baseline:** `UI_GAPS` (100.0%, 0 unwired) and `docs --missing` (0 missing) are already complete across all Phase 4 domains.
>
> **Global Rules for All Subagents:**
> - Read [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md) first and build all new/updated UI using `ui/common` components (`DroidLabScaffold`, `LabTabPage`, `LabSectionCard`, `LabCollapsibleSection`, `LabKeyValueRow`, `LabBooleanRow`, `LabMetricGrid`, `LabLogConsole`, `LabCodeBlock`, `LabActionRow`, `LabPermissionBanner`, `LabFormatters`).
> - Guard every API > 24 call with `@RequiresApi(Build.VERSION_CODES.X)` or `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.X)` and provide graceful fallback/status reporting on older APIs.
> - Do **NOT** modify `AndroidManifest.xml`, `build.gradle.kts`, `Navigation.kt`, `FeatureCatalog.kt`, `ui/common/`, `theme/`, or any `Analyzer/` files. Report any Manifest/Permission additions to the Coordinator.
> - Every new public/internal class, data class, enum, interface, function, and `@Composable` MUST have a KDoc comment.
> - Every new helper class/method/model MUST be wired into the domain's `*Screen.kt` (`ui-gaps` = `100.0%`, `0` unwired), and every property on domain models/snapshots returned to UI MUST be rendered (`object-gaps` = `0` unused).

---

## Subagent 4.1 — `input` Architect

### 1. Strict Read/Write Boundary
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/input/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/input/`
  - `app-core/src/test/kotlin/com/example/droidsample/input/` (optional unit tests)
- **Forbidden Files:** `AndroidManifest.xml`, `build.gradle*`, `Analyzer/*`, all other domain packages.

### 2. Existing Files & Current Gap Baseline
- **Domain Files (8 files, 3,042 lines):**
  - `input/AccessibilityDiagnostics.kt`, `input/AdvancedHapticsEngine.kt`, `input/InputDeviceControllerLab.kt`, `input/InputHapticsModels.kt`
  - `ui/input/InputHapticsScreen.kt`, `ui/input/AdvancedHapticsTab.kt`, `ui/input/InputDevicesTab.kt`, `ui/input/AccessibilityDiagnosticsTab.kt`
- **Current `ui-gaps --domain input`:** `25/25` types, `21+2/23` funcs (`100.0%`, `0` unwired).
- **Current `docs --missing --domain input`:** `0` missing (`100%`).
- **`OBJECT_GAPS` to Close (2 classes, 2 unused attributes):**
  - `InputEventSnapshot.Key` (`timestampMs`), `InputEventSnapshot.Motion` (`timestampMs`) — render via `LabKeyValueRow` + `LabFormatters.formatTimestamp` in `InputDevicesTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown (`input`)
- **`android.os.Vibrator`** (33.3% cov | 9 missing methods, 3 missing constants):
  - Methods: `areAllEffectsSupported`, `areEffectsSupported`, `areEnvelopeEffectsSupported`, `getEnvelopeEffectInfo`, `getFrequencyProfile`, `getId`, `getPrimitiveDurations`, `getQFactor`, `getResonantFrequency`
  - Constants: `VIBRATION_EFFECT_SUPPORT_NO`, `VIBRATION_EFFECT_SUPPORT_UNKNOWN`, `VIBRATION_EFFECT_SUPPORT_YES`
- **`android.os.VibratorManager`** (80.0% cov | 1 missing method): `getVibrator(int)`
- **`android.os.CombinedVibration`** (50.0% cov | 1 missing method): `startParallel()`
- **`android.os.VibrationEffect`** (90.0% cov | 1 missing method): `createRepeatingEffect(VibrationEffect)` / `createRepeatingEffect(VibrationEffect, VibrationEffect)`
- **`android.view.InputDevice`** (37.7% cov | 13 missing methods, 25 missing constants):
  - Methods: `getBatteryState`, `getControllerNumber`, `getDeviceIds`, `getKeyCharacterMap`, `getKeyCodeForKeyLocation`, `getKeyboardType`, `getLightsManager`, `getMotionRange`, `getSensorManager`, `getVibrator`, `getVibratorManager`, `hasKeys`, `supportsSource`
  - Key Constants: `KEYBOARD_TYPE_ALPHABETIC`, `KEYBOARD_TYPE_NONE`, `KEYBOARD_TYPE_NON_ALPHABETIC`, `MOTION_RANGE_*`, `SOURCE_CLASS_*`, `SOURCE_HDMI`, `SOURCE_MOUSE_RELATIVE`, `SOURCE_SENSOR`, `SOURCE_TOUCH_NAVIGATION`
- **`android.view.InputDevice$MotionRange`** (88.9% cov | 1 missing method): `isFromSource(int)`
- **`android.hardware.input.InputManager`** (36.4% cov | 5 missing methods, 2 missing constants):
  - Methods: `getHostUsiVersion`, `getInputDeviceViewBehavior`, `getMaximumObscuringOpacityForTouch`, `isStylusPointerIconEnabled`, `verifyInputEvent`
  - Constants: `ACTION_QUERY_KEYBOARD_LAYOUTS`, `META_DATA_KEYBOARD_LAYOUTS`
- **`android.view.MotionEvent`** (23.0% cov | 43 missing methods, 81 missing constants):
  - Target Methods: `getClassification`, `getActionButton`, `isButtonPressed`, `getHistorySize`, `getHistoricalX`, `getHistoricalY`, `getHistoricalPressure`, `getHistoricalSize`, `getHistoricalOrientation`, `getHistoricalTouchMajor`, `getHistoricalTouchMinor`, `getHistoricalToolMajor`, `getHistoricalToolMinor`, `getHistoricalEventTime`, `getHistoricalEventTimeNanos`, `getHistoricalAxisValue`, `getRawX`, `getRawY`, `getMetaState`, `getFlags`, `getEdgeFlags`, `getDownTime`, `getEventTimeNanos`, `findPointerIndex`, `getPointerId`, `getPointerProperties`, `getPointerCoords`, `getTouchMajor`, `getTouchMinor`, `getToolMajor`, `getToolMinor`, `getXPrecision`, `getYPrecision`, `axisFromString`
  - Target Constants: `CLASSIFICATION_AMBIGUOUS_GESTURE`, `CLASSIFICATION_DEEP_PRESS`, `CLASSIFICATION_NONE`, `CLASSIFICATION_PINCH`, `CLASSIFICATION_TWO_FINGER_SWIPE`, `ACTION_BUTTON_PRESS`, `ACTION_BUTTON_RELEASE`, `ACTION_HOVER_ENTER`, `ACTION_HOVER_MOVE`, `ACTION_HOVER_EXIT`, `ACTION_SCROLL`, `AXIS_BRAKE`, `AXIS_GAS`, `AXIS_DISTANCE`, `AXIS_TILT`, `AXIS_PRESSURE`
- **`android.view.accessibility.AccessibilityManager`** (48.3% cov | 15 missing methods):
  - Methods: `getAccessibilityServiceList`, `getInstalledAccessibilityServiceList`, `isAccessibilityButtonSupported`, `isHighContrastTextEnabled`, `isRequestFromAccessibilityTool`, `getAccessibilityFocusColor`, `getAccessibilityFocusStrokeWidth`, `addAudioDescriptionRequestedChangeListener`, `removeAudioDescriptionRequestedChangeListener`, `addHighContrastTextStateChangeListener`, `removeHighContrastTextStateChangeListener`, `interrupt`, `sendAccessibilityEvent`, `addAccessibilityRequestPreparer`, `removeAccessibilityRequestPreparer`
- **`android.accessibilityservice.AccessibilityServiceInfo`** (33.3% cov | 17 missing methods, 17 missing constants):
  - Methods: `capabilityToString`, `feedbackTypeToString`, `flagToString`, `getCanRetrieveWindowContent`, `getDescription`, `getInteractiveUiTimeoutMillis`, `getNonInteractiveUiTimeoutMillis`, `getMotionEventSources`, `getSettingsActivityName`, `getTileServiceName`, `isAccessibilityTool`, `loadDescription`, `loadIntro`, `loadSummary`
  - Constants: `CAPABILITY_CAN_REQUEST_ENHANCED_WEB_ACCESSIBILITY`, `DEFAULT`, `FLAG_ENABLE_ACCESSIBILITY_VOLUME`, `FLAG_INCLUDE_NOT_IMPORTANT_VIEWS`, `FLAG_INPUT_METHOD_EDITOR`, `FLAG_REPORT_VIEW_IDS`, `FLAG_REQUEST_2_FINGER_PASSTHROUGH`, `FLAG_REQUEST_ACCESSIBILITY_BUTTON`, `FLAG_REQUEST_FILTER_KEY_EVENTS`, `FLAG_REQUEST_FINGERPRINT_GESTURES`, `FLAG_REQUEST_MULTI_FINGER_GESTURES`, `FLAG_REQUEST_TOUCH_EXPLORATION_MODE`, `FLAG_RETRIEVE_INTERACTIVE_WINDOWS`, `FLAG_SEND_MOTION_EVENTS`, `FLAG_SERVICE_HANDLES_DOUBLE_TAP`

### 4. New SDK Packages & Exact API 36 Signatures
1. **`android.os.vibrator.*` & `VibrationEffect` Envelopes (API 36 / Baklava):**
   - `Vibrator.areEnvelopeEffectsSupported(): Boolean`
   - `Vibrator.getEnvelopeEffectInfo(): VibratorEnvelopeEffectInfo` -> `getMaxControlPointDurationMillis()`, `getMinControlPointDurationMillis()`, `getMaxDurationMillis()`, `getMaxSize()`
   - `Vibrator.getFrequencyProfile(): VibratorFrequencyProfile` -> `getMinFrequencyHz()`, `getMaxFrequencyHz()`, `getMaxOutputAccelerationGs()`, `getOutputAccelerationGs(float)`, `getFrequencyRange(float)`, `getFrequenciesOutputAcceleration()`
   - `VibrationEffect.BasicEnvelopeBuilder()` (API 36) -> `setInitialSharpness(float)`, `addControlPoint(float intensity, float sharpness, long durationMillis)`, `build()`
   - `VibrationEffect.WaveformEnvelopeBuilder()` (API 36) -> `setInitialFrequencyHz(float)`, `addControlPoint(float amplitude, float frequencyHz, long durationMillis)`, `build()`
   - `VibrationEffect.createRepeatingEffect(VibrationEffect)` / `createRepeatingEffect(VibrationEffect preamble, VibrationEffect repeating)` (API 36)
   - `CombinedVibration.startParallel()` -> `addVibrator(int, VibrationEffect)`, `combine()` (API 31+)
2. **`android.hardware.lights.*` (API 31+):**
   - `LightsManager` (from `Context.LIGHTS_SERVICE` or `InputDevice.getLightsManager()`): `getLights(): List<Light>`, `getLightState(Light): LightState`, `openSession(): LightsSession`
   - `Light`: `getId()`, `getName()`, `getOrdinal()`, `getType()` (`LIGHT_TYPE_INPUT`, `LIGHT_TYPE_KEYBOARD_BACKLIGHT`, `LIGHT_TYPE_MICROPHONE`, `LIGHT_TYPE_PLAYER_ID`), `hasBrightnessControl()`, `hasRgbControl()`
   - `LightState`: `getColor()`, `getPlayerId()`
   - `LightsRequest.Builder()`: `addLight(Light, LightState)`, `clearLight(Light)`, `build()`; `LightsSession.requestLights(LightsRequest)`, `close()`
3. **`android.gesture.*` (API 4+):**
   - `GestureLibraries.fromPrivateFile(Context, String)` / `fromFile(File)` -> `GestureLibrary`: `addGesture(String, Gesture)`, `recognize(Gesture): ArrayList<Prediction>`, `getGestureEntries()`, `getGestures(String)`, `removeEntry(String)`, `save()`, `load()`
   - `GestureOverlayView`: `setGestureStrokeType(GESTURE_STROKE_TYPE_SINGLE / MULTIPLE)`, `setOrientation(ORIENTATION_HORIZONTAL / VERTICAL)`, `addOnGesturePerformedListener`, `clear(boolean)`, `getGesture()`
   - `Gesture`: `getID()`, `getLength()`, `getBoundingBox()`, `getStrokes()`, `getStrokesCount()`, `toBitmap(int, int, int, int)`
   - `Prediction`: `name`, `score`
4. **`android.view.inputmethod.*` (API 3+ / Stylus Handwriting API 33–34+):**
   - `InputMethodManager`: `getEnabledInputMethodList()`, `getInputMethodList()`, `isAcceptingText()`, `isActive()`, `isStylusHandwritingAvailable()` (API 34+), `startStylusHandwriting(View)` (API 33+), `prepareStylusHandwritingDelegation(View)` (API 34+), `acceptStylusHandwritingDelegation(View)` (API 34+)
   - `InputMethodInfo`: `getId()`, `getPackageName()`, `getServiceName()`, `getSettingsActivity()`, `getSubtypeCount()`, `supportsStylusHandwriting()` (API 33+), `supportsConnectionlessStylusHandwriting()` (API 35+), `createImeLanguageSettingsActivityIntent()`, `createStylusHandwritingSettingsActivityIntent()`
   - `CursorAnchorInfo`: `getSelectionStart()`, `getSelectionEnd()`, `getComposingText()`, `getInsertionMarkerHorizontal()`, `getInsertionMarkerTop()`, `getInsertionMarkerBaseline()`, `getInsertionMarkerBottom()`, `getVisibleLineBounds()` (API 34+), `getTextAppearanceInfo()` (API 34+)
   - `HandwritingGesture` (API 34+): `getFallbackText()`, `GRANULARITY_CHARACTER`, `GRANULARITY_WORD`; `DeleteGesture` (`getDeletionArea()`, `getGranularity()`), `SelectGesture` (`getSelectionArea()`, `getGranularity()`), `InsertGesture` (`getInsertionPoint()`, `getTextToInsert()`)

### 5. Exact Kotlin + Compose UI Plan
- **Modify `input/InputHapticsModels.kt`:** Add data classes/enums for `EnvelopeHapticConfig`, `VibratorHardwareProfile`, `LightsDeviceSummary`, `GesturePredictionResult`, `ImeStylusReport`, and extended `MotionEvent` history/classification fields.
- **Modify `input/AdvancedHapticsEngine.kt`:** Add envelope haptics support (`VibratorEnvelopeEffectInfo`, `VibratorFrequencyProfile`, `BasicEnvelopeBuilder`, `WaveformEnvelopeBuilder`, `createRepeatingEffect`), `areEffectsSupported`, `getPrimitiveDurations`, `getResonantFrequency`, `getQFactor`, `CombinedVibration.startParallel()`, and `LightsManager` inspection/session helpers.
- **Modify `input/InputDeviceControllerLab.kt`:** Add `InputDevice` extended inspection (`getBatteryState`, `getControllerNumber`, `getKeyboardType`, `getLightsManager`, `getVibratorManager`, `supportsSource`, `hasKeys`), `InputManager` USI/opacity/stylus checks (`getHostUsiVersion`, `getMaximumObscuringOpacityForTouch`, `isStylusPointerIconEnabled`), and `MotionEvent` history/classification/button/axis decoding.
- **Modify `input/AccessibilityDiagnostics.kt`:** Expose `getInstalledAccessibilityServiceList`, `isAccessibilityButtonSupported`, `isHighContrastTextEnabled`, `getAccessibilityFocusColor`, `getAccessibilityFocusStrokeWidth`, audio-description & high-contrast listeners, and full `AccessibilityServiceInfo` decoding (`capabilityToString`, `feedbackTypeToString`, `flagToString`, `isAccessibilityTool`, `loadIntro`, `loadSummary`).
- **Create `input/GestureImeLab.kt`:** Encapsulate `GestureLibrary` (in-app private file store + stroke recognition) and `InputMethodManager` / `InputMethodInfo` / stylus handwriting & `HandwritingGesture` diagnostics.
- **Create `ui/input/GestureImeTab.kt` (using `ui/common` per `COMMON_UI_GUIDE.md`):** `LabTabPage` with `LabSectionCard` + `AndroidView` hosting `GestureOverlayView` for drawing/saving/recognizing custom gestures + `InputMethodManager` & stylus handwriting capability inspector + `LightsManager` light list card.
- **Modify `ui/input/AdvancedHapticsTab.kt`, `InputDevicesTab.kt`, `AccessibilityDiagnosticsTab.kt`, `InputHapticsScreen.kt`:** Surface `InputEventSnapshot.Key.timestampMs` and `InputEventSnapshot.Motion.timestampMs`, add Envelope Haptics & Lights cards, MotionEvent history/classification & InputManager USI cards, extended AccessibilityServiceInfo cards, and add the new `GestureImeTab` to `InputHapticsTab` enum in `InputHapticsScreen.kt`.

### 6. Manifest / Permission Notes & Self-Audit
- **Manifest:** `VIBRATE` already present. No new dangerous permissions required.
- **Self-Audit Commands:**
  - `python3 Analyzer/ast_helper.py ui-gaps --domain input` -> `100.0% (0 unwired)`
  - `python3 Analyzer/ast_helper.py docs --missing --domain input` -> `0 missing`
  - `python3 Analyzer/ast_helper.py object-gaps --domain input` -> `0 unused`
  - `python3 Analyzer/ast_helper.py api-gaps --domain input --no-write --top 30`

---

## Subagent 4.2 — `sensors` Architect

### 1. Strict Read/Write Boundary
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/sensors/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/sensors/`
  - `app-core/src/test/kotlin/com/example/droidsample/sensors/`
- **Forbidden Files:** `AndroidManifest.xml`, `build.gradle*`, `Analyzer/*`, all other domain packages.

### 2. Existing Files & Current Gap Baseline
- **Domain Files (16 files, 5,620 lines):**
  - `sensors/EnvironmentalSensorManager.kt`, `sensors/HealthSensorManager.kt`, `sensors/MotionSensorManager.kt`, `sensors/NovelSensorManager.kt`, `sensors/PositionSensorManager.kt`, `sensors/SensorFilters.kt`, `sensors/SensorInventoryManager.kt`
  - `ui/sensors/SensorsScreen.kt`, `ui/sensors/SensorCatalogView.kt`, `ui/sensors/MotionOscilloscopeView.kt`, `ui/sensors/EnvironmentalSensorsView.kt`, `ui/sensors/Compass3DView.kt`, `ui/sensors/StepTrackerView.kt`, `ui/sensors/NovelSensorsView.kt`
- **Current `ui-gaps --domain sensors`:** `34/34` types, `64+6/70` funcs (`100.0%`, `0` unwired).
- **Current `docs --missing --domain sensors`:** `0` missing (`100%`).
- **`OBJECT_GAPS` to Close (6 classes, 13 unused attributes):**
  - `Pose6DofSample` (4: `deltaQx`, `deltaQy`, `deltaQz`, `deltaQw`)
  - `OrientationSample` (3: `azimuthRad`, `pitchRad`, `rollRad`)
  - `SensorMetadata` (3: `supportsMemoryFileDirectChannel`, `supportsHardwareBufferDirectChannel`, `debugSummary`)
  - `ProximitySample` (1: `maxRangeCm`), `MotionSample` (1: `sensorType`), `LimitedAxesMotionSample` (1: `sensorType`).

### 3. Class-by-Class `API_GAPS` Breakdown (`sensors`)
- **`android.hardware.SensorDirectChannel`** (33.3% cov | 2 missing methods, 4 missing constants):
  - Methods: `configure(Sensor, int rateLevel)`, `isOpen()`, `close()`
  - Constants: `RATE_STOP`, `RATE_NORMAL`, `RATE_FAST`, `RATE_VERY_FAST`, `TYPE_MEMORY_FILE`, `TYPE_HARDWARE_BUFFER`
- **`android.os.MemoryFile`** (12.5% cov | 7 missing methods):
  - Methods: `allowPurging(boolean)`, `getInputStream()`, `getOutputStream()`, `isPurgingAllowed()`, `length()`, `readBytes(byte[], int, int, int)`, `writeBytes(byte[], int, int, int)`
- **`android.hardware.HardwareBuffer`** (18.2% cov | 4 missing methods, 32 missing constants):
  - Methods: `getLayers()`, `getUsage()`, `isClosed()`, `isSupported(int, int, int, int, long)`
  - Key Constants: `BLOB`, `RGBA_8888`, `RGBA_FP16`, `RGB_565`, `USAGE_SENSOR_DIRECT_DATA`, `USAGE_CPU_READ_OFTEN`, `USAGE_CPU_WRITE_OFTEN`, `USAGE_GPU_SAMPLED_IMAGE`
- **`android.hardware.SensorManager`** (67.1% cov | 2 missing methods, 24 missing constants):
  - Methods: `getAltitude(float p0, float p)`, `getSensors(int)` (legacy; note `getSensorList(Sensor.TYPE_ALL)` is preferred), plus `createDirectChannel(MemoryFile)`, `createDirectChannel(HardwareBuffer)`, `registerDynamicSensorCallback`, `unregisterDynamicSensorCallback`, `getDynamicSensorList`, `requestTriggerSensor`, `cancelTriggerSensor`, `flush`
  - Constants: `AXIS_MINUS_X`, `AXIS_MINUS_Y`, `AXIS_MINUS_Z`, `AXIS_X`, `AXIS_Y`, `AXIS_Z`, `DATA_X/Y/Z`, `GRAVITY_*`, `LIGHT_*`, `PRESSURE_STANDARD_ATMOSPHERE`
- **`android.hardware.Sensor`** (63.4% cov | 0 missing methods, 34 missing constants):
  - Constants: `STRING_TYPE_ACCELEROMETER`, `STRING_TYPE_ACCELEROMETER_LIMITED_AXES`, `STRING_TYPE_ACCELEROMETER_LIMITED_AXES_UNCALIBRATED`, `STRING_TYPE_GYROSCOPE_LIMITED_AXES`, `STRING_TYPE_HEADING`, `STRING_TYPE_HEAD_TRACKER`, `STRING_TYPE_HINGE_ANGLE`, `STRING_TYPE_LOW_LATENCY_OFFBODY_DETECT`, `STRING_TYPE_POSE_6DOF`, `TYPE_LOW_LATENCY_OFFBODY_DETECT`, `REPORTING_MODE_*`

### 4. New / Deepened SDK Classes & Exact API 36 Signatures
- **`SensorDirectChannel` + `MemoryFile` + `HardwareBuffer` (API 26+):**
  - `SensorManager.createDirectChannel(MemoryFile): SensorDirectChannel`
  - `SensorManager.createDirectChannel(HardwareBuffer): SensorDirectChannel`
  - `HardwareBuffer.isSupported(width, height, HardwareBuffer.BLOB, 1, HardwareBuffer.USAGE_SENSOR_DIRECT_DATA or HardwareBuffer.USAGE_CPU_READ_OFTEN)`
  - `HardwareBuffer.create(sizeBytes, 1, HardwareBuffer.BLOB, 1, HardwareBuffer.USAGE_SENSOR_DIRECT_DATA or HardwareBuffer.USAGE_CPU_READ_OFTEN)`
  - `SensorDirectChannel.configure(Sensor, int rateLevel): int` (returns report token > 0 or 0 on failure)
  - `SensorDirectChannel.isOpen(): Boolean`, `close()`
  - `MemoryFile(name, length)`: `length()`, `isPurgingAllowed()`, `allowPurging(boolean)`, `readBytes(...)` (read ring buffer header/sample bytes from shared memory).
- **`SensorManager.DynamicSensorCallback` (API 24+):**
  - `onDynamicSensorConnected(Sensor)` / `onDynamicSensorDisconnected(Sensor)`
  - `registerDynamicSensorCallback(callback, handler)` / `unregisterDynamicSensorCallback(callback)`
  - `getDynamicSensorList(Sensor.TYPE_ALL)`
- **`SensorManager.getAltitude(p0, p)` & `Sensor.isAdditionalInfoSupported()` / `flush()`:**
  - Wire `getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressureHpa)` into `EnvironmentalSensorManager`.
  - Decode all remaining `Sensor.STRING_TYPE_*` constants and `TYPE_LOW_LATENCY_OFFBODY_DETECT` in `SensorInventoryManager`.

### 5. Exact Kotlin + Compose UI Plan
- **Create `sensors/DirectChannelLab.kt`:**
  - Manages `MemoryFile` and `HardwareBuffer` creation (`isSupported` check, `getLayers`, `getUsage`, `isClosed`), `SensorManager.createDirectChannel(...)`, `configure(sensor, rateLevel)` (`RATE_STOP`, `RATE_NORMAL`, `RATE_FAST`, `RATE_VERY_FAST`), reading sample ring-buffer bytes from `MemoryFile.readBytes`, and clean `close()`.
  - Exposes `StateFlow<DirectChannelState>` for Compose.
- **Modify `sensors/SensorInventoryManager.kt`:**
  - Add complete `Sensor.STRING_TYPE_*` mapping, `TYPE_LOW_LATENCY_OFFBODY_DETECT`, `SensorManager.DynamicSensorCallback` live stream, and `flush(listener)` trigger.
- **Modify `sensors/EnvironmentalSensorManager.kt`:**
  - Add barometric altitude calculation using `SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressure)`.
- **Create `ui/sensors/DirectChannelTab.kt` (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Interactive Direct Sensor Channel lab (`LabTabPage` + `LabSectionCard` + `LabChipSelector` + `LabActionRow` + `LabLogConsole`): select compatible sensor (`isDirectChannelTypeSupported`), choose backing (`MemoryFile` vs `HardwareBuffer`), choose rate (`RATE_NORMAL`..`RATE_VERY_FAST`), start/configure/stop channel, inspect `HardwareBuffer` metadata (`getWidth`, `getLayers`, `getUsage`, `isClosed`) and `MemoryFile` byte preview, plus live `DynamicSensorCallback` log.
- **Modify `ui/sensors/SensorsScreen.kt`, `SensorCatalogView.kt`, `Compass3DView.kt`, `MotionOscilloscopeView.kt`, `NovelSensorsView.kt`, `EnvironmentalSensorsView.kt`:**
  - Add `DirectChannelTab` to `SensorTab` enum in `SensorsScreen.kt`.
  - Surface all 13 `OBJECT_GAPS` attributes (`Pose6DofSample` delta quaternions in `NovelSensorsView.kt`, `OrientationSample` radians in `Compass3DView.kt`, `SensorMetadata` direct-channel & debugSummary in `SensorCatalogView.kt`, `ProximitySample.maxRangeCm`, `MotionSample.sensorType`, `LimitedAxesMotionSample.sensorType`).
  - Display computed barometric altitude in `EnvironmentalSensorsView.kt`.

### 6. Manifest / Permission Notes & Self-Audit
- **Manifest:** `HIGH_SAMPLING_RATE_SENSORS`, `BODY_SENSORS`, `ACTIVITY_RECOGNITION` already present. Note: `RATE_FAST` / `RATE_VERY_FAST` direct channels require `HIGH_SAMPLING_RATE_SENSORS` on API 31+ (already declared).
- **Self-Audit Commands:**
  - `python3 Analyzer/ast_helper.py ui-gaps --domain sensors` -> `100.0% (0 unwired)`
  - `python3 Analyzer/ast_helper.py docs --missing --domain sensors` -> `0 missing`
  - `python3 Analyzer/ast_helper.py object-gaps --domain sensors` -> `0 unused`
  - `python3 Analyzer/ast_helper.py api-gaps --domain sensors --no-write --top 20`

---

## Subagent 4.3 — `location` & `gnsspro` Architect

### 1. Strict Read/Write Boundary
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/location/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/location/`
  - `app-core/src/main/kotlin/com/example/droidsample/gnsspro/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/gnsspro/`
  - `app-core/src/test/kotlin/com/example/droidsample/location/`
  - `app-core/src/test/kotlin/com/example/droidsample/gnsspro/`
- **Forbidden Files:** `AndroidManifest.xml`, `build.gradle*`, `Analyzer/*`, all other domain packages.

### 2. Existing Files & Current Gap Baseline
- **`location` (15 files, 5,202 lines):** `DistanceCalculator.kt`, `GeocodingHelper.kt`, `GeofenceManager.kt`, `GnssStatusManager.kt`, `GnssTelemetryMonitor.kt`, `LocationTrackerService.kt`, `MockLocationDetector.kt`, `NativeLocationManager.kt`, plus 6 UI files.
  - `ui-gaps --domain location`: `20/20` types, `52+3/55` funcs (`100.0%`, `0` unwired).
  - `docs --missing --domain location`: `45` OK / `0` missing.
- **`gnsspro` (10 files, 4,051 lines):** `GnssCapabilitiesInspector.kt`, `GnssExtendedAnalyzer.kt`, `GnssProModels.kt`, `GnssRawMeasurementAnalyzer.kt`, `NmeaStreamParser.kt`, plus 5 UI files.
  - `ui-gaps --domain gnsspro`: `29/29` types, `14+5/19` funcs (`100.0%`, `0` unwired).
  - `docs --missing --domain gnsspro`: `0` missing (`100%`).
- **`OBJECT_GAPS` to Close (5 classes, 9 unused attributes):**
  - `location` (4 classes, 8 unused): `SatelliteInfo` (`hasCarrierFrequency`, `carrierFrequencyHz`, `hasBasebandCn0`, `basebandCn0DbHz`), `GeofenceItem` (`expirationMillis`, `createdAtMillis`), `GeofenceEvent` (`geofenceId`), `MockEvaluationResult` (`mockSettingsActive`).
  - `gnsspro` (1 class, 1 unused): `RawGnssMeasurementBatch` (`timestampMs`).

### 3. Class-by-Class `API_GAPS` Breakdown (`location` + `gnsspro`)
- **`android.location.GnssCapabilities`** (`location` 0% / `gnsspro` 63.3% | 10 missing methods in `gnsspro`):
  - `hasMeasurementCorrectionsForDriving()`, `hasMeasurementCorrectionsReflectingPlane()`, `hasMeasurementCorrelationVectors()`, `hasMsa()`, `hasMsb()`, `hasOnDemandTime()`, `hasPowerMultibandAcquisition()`, `hasPowerOtherModes()`, `hasPowerSinglebandAcquisition()`, `hasScheduling()`, plus `getGnssSignalTypes()`, `hasAccumulatedDeltaRange()`, `hasAntennaInfo()`, `hasGeofencing()`, `hasLowPowerMode()`, `hasPowerTotal()`, `hasSatelliteBlocklist()`, `hasSatellitePvt()`, `hasSingleShotFix()`.
- **`android.location.GnssMeasurement`** (`gnsspro` 71.9% | 18 missing methods):
  - `getAccumulatedDeltaRangeUncertaintyMeters()`, `getAutomaticGainControlLevelDb()`, `hasAutomaticGainControlLevelDb()`, `getCarrierCycles()`, `hasCarrierCycles()`, `getCarrierPhase()`, `hasCarrierPhase()`, `getCarrierPhaseUncertainty()`, `hasCarrierPhaseUncertainty()`, `getReceivedSvTimeUncertaintyNanos()`, `getSatelliteInterSignalBiasNanos()`, `hasSatelliteInterSignalBiasNanos()`, `getSatelliteInterSignalBiasUncertaintyNanos()`, `hasSatelliteInterSignalBiasUncertaintyNanos()`, `getFullInterSignalBiasUncertaintyNanos()`, `hasFullInterSignalBiasUncertaintyNanos()`, `getTimeOffsetNanos()`, `hasCodeType()`.
- **`android.location.GnssClock`** (`gnsspro` 46.2% | 14 missing methods):
  - `getElapsedRealtimeNanos()`, `hasElapsedRealtimeNanos()`, `getElapsedRealtimeUncertaintyNanos()`, `hasElapsedRealtimeUncertaintyNanos()`, `getLeapSecond()`, `hasLeapSecond()`, `getReferenceCarrierFrequencyHzForIsb()`, `hasReferenceCarrierFrequencyHzForIsb()`, `getReferenceCodeTypeForIsb()`, `hasReferenceCodeTypeForIsb()`, `getReferenceConstellationTypeForIsb()`, `hasReferenceConstellationTypeForIsb()`, `getTimeUncertaintyNanos()`, `hasTimeUncertaintyNanos()`.
- **`android.location.GnssMeasurementsEvent`** (40.0% cov | 3 missing methods):
  - `getGnssAutomaticGainControls()`, `hasIsFullTracking()`, `isFullTracking()`
- **`android.location.Location`** (`location` 76.5% / `gnsspro` 23.5%):
  - MSL & Accuracy: `hasMslAltitude()`, `getMslAltitudeMeters()`, `hasMslAltitudeAccuracy()`, `getMslAltitudeAccuracyMeters()`, `setMslAltitudeMeters(double)`, `setMslAltitudeAccuracyMeters(float)`, `hasVerticalAccuracy()`, `getVerticalAccuracyMeters()`, `hasSpeedAccuracy()`, `getSpeedAccuracyMetersPerSecond()`, `hasBearingAccuracy()`, `getBearingAccuracyDegrees()`, `getElapsedRealtimeAgeMillis()`, `getElapsedRealtimeMillis()`, `hasElapsedRealtimeUncertaintyNanos()`, `getElapsedRealtimeUncertaintyNanos()`, `isMock()`, `isComplete()`, `convert(double, int)` (`FORMAT_DEGREES`, `FORMAT_MINUTES`, `FORMAT_SECONDS`).
- **`android.location.GnssAntennaInfo`** (`location` 0%):
  - `getCarrierFrequencyMHz()`, `getPhaseCenterOffset()` (`getXOffsetMm`, `getYOffsetMm`, `getZOffsetMm`, `getXOffsetUncertaintyMm`, etc.), `getPhaseCenterVariationCorrections()`, `getSignalGainCorrections()` (`getDeltaTheta()`, `getDeltaPhi()`, `getCorrectionsArray()`).
- **`android.location.LocationManager`** (`gnsspro` 30.5% / `location` 69.5%):
  - `requestFlush(String, LocationListener, int)`, `LocationListener.onFlushComplete(int)`, `onProviderEnabled(String)`, `getBestProvider(Criteria, boolean)`, `ACTION_GNSS_CAPABILITIES_CHANGED`, `EXTRA_GNSS_CAPABILITIES`.
- **`android.os.SystemClock`** (`location` 0% | 9 missing methods):
  - `currentGnssTimeClock()` (API 29+), `currentNetworkTimeClock()` (API 33+), `elapsedRealtime()`, `elapsedRealtimeNanos()`.

### 4. New SDK Package: `android.location.altitude.*` (API 34+)
- **`android.location.altitude.AltitudeConverter`** (API 34 / `Build.VERSION_CODES.UPSIDE_DOWN_CAKE`):
  - `AltitudeConverter()` (public no-arg constructor)
  - `addMslAltitudeToLocation(Context context, Location location)` (suspend/IO blocking — call on `Dispatchers.IO`, throws `IOException`)
  - `tryAddMslAltitudeToLocation(Location location): Boolean` (non-blocking, uses cached geoid tiles if available)
  - Populates `location.mslAltitudeMeters` and `location.mslAltitudeAccuracyMeters` so `location.hasMslAltitude()` becomes `true`.

### 5. Exact Kotlin + Compose UI Plan
- **Modify `gnsspro/GnssExtendedAnalyzer.kt` & `gnsspro/GnssProModels.kt`:**
  - Add `AltitudeConversionResult` model and `convertToMslAltitude(location: Location)` using `AltitudeConverter` (API 34+, `tryAddMslAltitudeToLocation` + `Dispatchers.IO` `addMslAltitudeToLocation`) + `Location` accuracy/MSL/elapsedRealtime/mock fields.
  - Expand `GnssCapabilitiesMatrix` to cover all remaining `GnssCapabilities` flags (`hasMsa`, `hasMsb`, `hasScheduling`, `hasOnDemandTime`, `hasPowerMultibandAcquisition`, `hasPowerSinglebandAcquisition`, `hasPowerOtherModes`, `hasMeasurementCorrectionsForDriving`, `hasMeasurementCorrectionsReflectingPlane`, `hasMeasurementCorrelationVectors`).
  - Expand `GnssMeasurementDecoded` with all 18 remaining `GnssMeasurement` getters (`hasAutomaticGainControlLevelDb`, `getAutomaticGainControlLevelDb`, `getCarrierCycles`, `getCarrierPhase`, `getCarrierPhaseUncertainty`, `getAccumulatedDeltaRangeUncertaintyMeters`, `getReceivedSvTimeUncertaintyNanos`, `getSatelliteInterSignalBiasNanos`, `getFullInterSignalBiasUncertaintyNanos`, `getTimeOffsetNanos`).
- **Modify `gnsspro/GnssRawMeasurementAnalyzer.kt`:**
  - Expand `GnssClockSnapshot` with `leapSecond`, `elapsedRealtimeNanos`, `elapsedRealtimeUncertaintyNanos`, `timeUncertaintyNanos`, `referenceConstellationTypeForIsb`, `referenceCodeTypeForIsb`, `referenceCarrierFrequencyHzForIsb`.
  - Expose `GnssMeasurementsEvent.isFullTracking` / `getGnssAutomaticGainControls()` and `LocationManager.requestFlush(...)` / `LocationListener.onFlushComplete`.
- **Modify `gnsspro/GnssCapabilitiesInspector.kt`:**
  - Expose `GnssAntennaInfo.SphericalCorrections` (`getDeltaTheta`, `getDeltaPhi`, matrix dimensions) alongside `PhaseCenterOffset`.
- **Modify `location/NativeLocationManager.kt`:**
  - Expose `Location.convert(double, FORMAT_DEGREES/MINUTES/SECONDS)`, `SystemClock.currentGnssTimeClock()` / `currentNetworkTimeClock()` (guarded API 29+/33+), and `Location` vertical/speed/bearing accuracy fields.
- **Modify `ui/gnsspro/GnssProExtendedTab.kt`, `GnssMeasurementsTab.kt`, `GnssCapabilitiesTab.kt`, and `ui/location/` (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface all 9 `OBJECT_GAPS` attributes (`SatelliteInfo`, `GeofenceItem`, `GeofenceEvent`, `MockEvaluationResult` in `ui/location/` tabs; `RawGnssMeasurementBatch.timestampMs` in `GnssMeasurementsTab.kt`) using `LabKeyValueRow` / `LabBooleanRow` / `LabFormatters.formatTimestamp`.
  - Add **Orthometric MSL Altitude Converter `LabSectionCard`** in `GnssProExtendedTab.kt` (convert current fix or manual lat/lon/HAE ellipsoidal height -> WGS84 vs EGM96/MSL orthometric height + geoid undulation delta).
  - Render all new `GnssClock`, `GnssMeasurement`, `GnssCapabilities`, `GnssAntennaInfo` spherical corrections, and `LocationManager.requestFlush` controls in the existing tabs.

### 6. Manifest / Permission Notes & Self-Audit
- **Manifest:** `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `FOREGROUND_SERVICE_LOCATION` already declared.
- **Self-Audit Commands:**
  - `python3 Analyzer/ast_helper.py ui-gaps --domain location` & `gnsspro` -> `100.0% (0 unwired)`
  - `python3 Analyzer/ast_helper.py docs --missing --domain location` & `gnsspro` -> `0 missing`
  - `python3 Analyzer/ast_helper.py object-gaps --domain location` & `gnsspro` -> `0 unused`
  - `python3 Analyzer/ast_helper.py api-gaps --domain gnsspro --no-write --top 25`

---

## Subagent 4.4 — `nfc` & `sms` Architect

### 1. Strict Read/Write Boundary
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/nfc/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/nfc/`
  - `app-core/src/main/kotlin/com/example/droidsample/sms/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/sms/`
  - `app-core/src/test/kotlin/com/example/droidsample/nfc/`
  - `app-core/src/test/kotlin/com/example/droidsample/sms/`
- **Forbidden Files:** `AndroidManifest.xml`, `build.gradle*`, `Analyzer/*`, all other domain packages.

### 2. Existing Files & Current Gap Baseline
- **`nfc` (8 files, 2,439 lines):** `DroidHostApduService.kt`, `NdefPayloadCodec.kt`, `NfcCapabilityModels.kt`, `NfcReaderModeManager.kt`, plus 4 UI files.
  - `ui-gaps --domain nfc`: `12/12` types, `17+2/19` funcs (`100.0%`, `0` unwired).
  - `docs --missing --domain nfc`: `25` OK / `0` missing.
- **`sms` (16 files, 6,093 lines):** `DefaultSmsRoleManager.kt`, `MmsMetadataHelper.kt`, `RespondViaMessageService.kt`, `SmsBroadcastReceiver.kt`, `SmsDatabaseRepository.kt`, `SmsDiagnosticsHelper.kt`, `SmsRetrieverHelper.kt`, `SmsSenderHelper.kt`, plus 6 UI files & 2 test files.
  - `ui-gaps --domain sms`: `27/27` types, `51+3/54` funcs (`100.0%`, `0` unwired).
  - `docs --missing --domain sms`: `45` OK / `0` missing.
- **`OBJECT_GAPS` to Close (11 classes, 23 unused attributes):**
  - `nfc` (2 classes, 2 unused): `NfcWriteResult.Failure` (`cause`), `ScannedNfcTagInfo` (`scannedAtMs`).
  - `sms` (9 classes, 21 unused): `ReceivedSms` (7: `id`, `isStatusReport`, `isCphsMwi`, `mwiSet`, `mwiClear`, `mwiDontStore`, `userDataSizeBytes`), `MmsNotification` (4: `id`, `messageType`, `expirySeconds`, `receivedTimestamp`), `SmsDispatchRecord` (3: `timestamp`, `isMultipart`, `errorMessage`), `MmsAttachmentMetadata` (2: `contentId`, `contentLocation`), plus 1 unused each on `OtpDetectionResult` (`timestamp`), `SimSubscription` (`slotIndex`), `SmsConversation` (`messageCount`), `NativeSmsLengthInfo` (`encodingType`), `SmsMessageItem` (`status`).

### 3. Class-by-Class `API_GAPS` Breakdown (`nfc` + `sms`)
- **`android.nfc.NfcAdapter`** (22.4% cov | 15 missing methods, 30 missing constants):
  - Target Methods: `getNfcAntennaInfo()` (API 34+), `isSecureNfcSupported()`, `isSecureNfcEnabled()` (API 29+), `isReaderOptionSupported()`, `isReaderOptionEnabled()` (API 34+), `isObserveModeSupported()`, `isObserveModeEnabled()`, `setObserveModeEnabled(boolean)` (API 35+), `setDiscoveryTechnology(Activity, int pollTech, int listenTech)`, `resetDiscoveryTechnology(Activity)` (API 35+), `isTagIntentAllowed()`, `isTagIntentAppPreferenceSupported()` (API 35+)
  - Target Constants: `FLAG_READER_NFC_BARCODE`, `FLAG_READER_KEEP`, `FLAG_READER_DISABLE`, `FLAG_LISTEN_NFC_PASSIVE_A/B/F`, `FLAG_LISTEN_KEEP`, `FLAG_LISTEN_DISABLE`, `ACTION_ADAPTER_STATE_CHANGED`, `ACTION_PREFERRED_PAYMENT_CHANGED`, `ACTION_TRANSACTION_DETECTED`
- **`android.nfc.tech.MifareClassic`** (30.6% cov | 16 missing methods, 9 missing constants):
  - Methods: `authenticateSectorWithKeyA`, `authenticateSectorWithKeyB`, `blockToSector`, `sectorToBlock`, `getBlockCountInSector`, `readBlock`, `writeBlock`, `increment`, `decrement`, `restore`, `transfer`, `getTimeout`, `setTimeout`, `transceive`, `isConnected`, `getTag`
  - Constants: `BLOCK_SIZE`, `KEY_DEFAULT`, `KEY_MIFARE_APPLICATION_DIRECTORY`, `KEY_NFC_FORUM`, `SIZE_1K`, `SIZE_2K`, `SIZE_4K`, `SIZE_MINI`, `TYPE_UNKNOWN`
- **`android.nfc.tech.MifareUltralight`** (43.8% cov | 7 missing methods, 2 missing constants):
  - Methods: `readPages(int)`, `writePage(int, byte[])`, `getTimeout`, `setTimeout`, `transceive`, `isConnected`, `getTag`
  - Constants: `PAGE_SIZE`, `TYPE_UNKNOWN`
- **`android.nfc.tech.NfcA` / `NfcF` / `IsoDep` / `NfcB` / `NfcV` / `Ndef` / `NdefFormatable`**:
  - Methods: `getTimeout`, `setTimeout`, `transceive`, `isConnected`, `getTag`, `Ndef.canMakeReadOnly`, `Ndef.makeReadOnly`, `NdefFormatable.formatReadOnly`, `NdefMessage.getByteArrayLength`
- **`android.nfc.cardemulation.HostApduService`** (20.0% cov | 4 missing methods, 4 missing constants):
  - Methods: `processPollingFrames(List<PollingFrame>)` (API 35+), `notifyUnhandled()`, `sendResponseApdu(byte[])`
- **`android.telephony.SmsManager`** (34.3% cov | 3 missing methods, 110 missing constants):
  - Methods: `getSmsMessagesForFinancialApp(Bundle, Executor, FinancialSmsCallback)` (API 29+), `sendMultimediaMessage(...)`, `downloadMultimediaMessage(...)`
  - Constants: `MMS_CONFIG_*` keys (already partially read via `getCarrierConfigValues`), `RESULT_ERROR_*` / `MMS_ERROR_*` decoding
- **`android.telephony.SubscriptionManager`** (8.3% cov | 39 missing methods) & **`SubscriptionInfo`** (20.8% cov | 19 missing methods):
  - Methods: `getActiveSubscriptionInfoCount()`, `getActiveSubscriptionInfoCountMax()`, `getActiveSubscriptionInfo(int)`, `getActiveSubscriptionInfoForSimSlotIndex(int)`, `getDefaultDataSubscriptionId()`, `getDefaultVoiceSubscriptionId()`, `getActiveDataSubscriptionId()`, `isNetworkRoaming(int)`, `isValidSubscriptionId(int)`, `addOnSubscriptionsChangedListener`, `removeOnSubscriptionsChangedListener`
  - `SubscriptionInfo`: `getCardId()`, `getCarrierId()`, `getCountryIso()`, `getMccString()`, `getMncString()`, `getDataRoaming()`, `getPortIndex()`, `getSubscriptionType()`, `getUsageSetting()`, `getServiceCapabilities()`, `isEmbedded()`, `isOpportunistic()`, `isOnlyNonTerrestrialNetwork()` (API 35+), `createIconBitmap(Context)`
- **`android.telephony.SmsMessage`** (95.2% cov | 2 missing methods): `getIndexOnSim()`, `getStatusOnSim()`

### 4. New SDK Packages & Exact API 36 Signatures
1. **`android.se.omapi.*` (OMAPI Secure Element, API 28+):**
   - `SEService(Context, Executor, SEService.OnConnectedListener)`: `isConnected()`, `getVersion()`, `getReaders(): Array<Reader>`, `getUiccReader(int slotNumber)`, `shutdown()`
   - `Reader`: `getName()`, `isSecureElementPresent()`, `openSession(): Session`, `closeSessions()`
   - `Session`: `getATR(): ByteArray?`, `isClosed()`, `openBasicChannel(aid: ByteArray?)`, `openLogicalChannel(aid: ByteArray?)`, `closeChannels()`, `close()`
   - `Channel`: `isOpen()`, `isBasicChannel()`, `getSelectResponse(): ByteArray?`, `transmit(command: ByteArray): ByteArray`, `selectNext()`, `close()`
2. **`android.nfc.NfcAntennaInfo` & `AvailableNfcAntenna` (API 34+):**
   - `NfcAdapter.getNfcAntennaInfo()`: `getDeviceWidth()`, `getDeviceHeight()`, `isDeviceFoldable()`, `getAvailableNfcAntennas(): List<AvailableNfcAntenna>` (`getLocationX()`, `getLocationY()`)
3. **`android.nfc.cardemulation.NfcFCardEmulation` (API 24+) & `PollingFrame` (API 35+):**
   - `NfcFCardEmulation.getInstance(NfcAdapter)`: `getSystemCodeForService(ComponentName)`, `getNfcid2ForService(ComponentName)`, `registerSystemCodeForService(...)`, `setNfcid2ForService(...)`
   - `PollingFrame` (API 35+): `getType()` (`POLLING_LOOP_TYPE_A`, `B`, `F`, `ON`, `OFF`, `UNKNOWN`), `getData(): ByteArray`, `getTimestamp()`, `getVendorSpecificGain()`, `getTriggeredAutoTransact()`
   - Override `HostApduService.processPollingFrames(frames: List<PollingFrame>)` in `DroidHostApduService.kt` (API 35+) and record to `HceApduHistoryRepository`.

### 5. Exact Kotlin + Compose UI Plan
- **Create `nfc/OmapiInspector.kt`:**
  - Safe lifecycle wrapper around `SEService` (API 28+) that enumerates `Reader`s (`eSE`, `SIM1`, `SIM2`, `SD`), checks `isSecureElementPresent()`, opens `Session` to read ATR hex, and optionally opens a logical channel to transmit a test `SELECT` APDU (catching `SecurityException` / `IOException` cleanly).
- **Modify `nfc/NfcCapabilityModels.kt`, `nfc/NfcReaderModeManager.kt`, `nfc/DroidHostApduService.kt`:**
  - Add `NfcAntennaInfo` (API 34+), `isSecureNfcSupported`/`Enabled` (API 29+), `isObserveModeSupported`/`Enabled` (API 35+), `isReaderOptionSupported`/`Enabled`, `setDiscoveryTechnology` (API 35+), `NfcFCardEmulation` capability check, and `PollingFrame` logging in `DroidHostApduService`.
  - Add safe `MifareClassic` sector/block/key-type helper & `MifareUltralight` page read helper + `Ndef.canMakeReadOnly` / `NdefMessage.getByteArrayLength` + transceive timeout inspection for `IsoDep`/`NfcA`/`NfcF`.
- **Create `ui/nfc/OmapiSecureElementTab.kt` & Modify `ui/nfc/NfcHceScreen.kt`, `NfcReaderTab.kt`, `HceApduTab.kt` (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface `NfcWriteResult.Failure.cause` and `ScannedNfcTagInfo.scannedAtMs` in `NfcReaderTab.kt`.
  - Add `OmapiSecureElementTab` (`LabTabPage` + `LabSectionCard` + `LabCodeBlock`) to `NfcHceTab` enum in `NfcHceScreen.kt` showing OMAPI readers, ATR, and APDU probe.
  - Display `NfcAntennaInfo` visual coordinates, Secure NFC / Observe Mode / Discovery Tech controls in `NfcReaderTab.kt`, and `PollingFrame` logs (`LabLogConsole`) in `HceApduTab.kt`.
- **Modify `sms/SmsDiagnosticsHelper.kt` & `sms/SmsSenderHelper.kt` & `ui/sms/` (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface all 21 `sms` `OBJECT_GAPS` attributes (`ReceivedSms`, `MmsNotification`, `SmsDispatchRecord`, `MmsAttachmentMetadata`, `OtpDetectionResult`, `SimSubscription`, `SmsConversation`, `NativeSmsLengthInfo`, `SmsMessageItem`) across `ui/sms/` views using `LabCollapsibleSection` + `LabKeyValueRow` / `LabBooleanRow` / `LabFormatters.formatTimestamp`.
  - Add `SubscriptionManager` + `SubscriptionInfo` deep inspector (`isEmbedded`, `isOpportunistic`, `isOnlyNonTerrestrialNetwork`, `getCarrierId`, `getCardId`, `getPortIndex`, `getUsageSetting`, `getServiceCapabilities`, `isNetworkRoaming`), `SmsManager` `RESULT_ERROR_*` / `MMS_ERROR_*` decoder, `getSmsMessagesForFinancialApp` probe (API 29+, handles SecurityException gracefully), and `SmsMessage.getIndexOnSim` / `getStatusOnSim`.
  - Render the expanded SIM/Subscription & Financial SMS/MMS diagnostics cards in `SmsDiagnosticsView.kt`.

### 6. Manifest / Permission Notes & Self-Audit
- **Manifest:** `NFC`, `SEND_SMS`, `RECEIVE_SMS`, `READ_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`, `DroidHostApduService`, `RespondViaMessageService` already declared.
- **Self-Audit Commands:**
  - `python3 Analyzer/ast_helper.py ui-gaps --domain nfc` & `sms` -> `100.0% (0 unwired)`
  - `python3 Analyzer/ast_helper.py docs --missing --domain nfc` & `sms` -> `0 missing`
  - `python3 Analyzer/ast_helper.py object-gaps --domain nfc` & `sms` -> `0 unused`
  - `python3 Analyzer/ast_helper.py api-gaps --domain nfc --no-write --top 25`

---

## Subagent 4.5 — `persistence` Architect

### 1. Strict Read/Write Boundary
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/persistence/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/persistence/`
  - `app-core/src/test/kotlin/com/example/droidsample/persistence/`
- **Forbidden Files:** `AndroidManifest.xml`, `build.gradle*`, `Analyzer/*`, all other domain packages.

### 2. Existing Files & Current Gap Baseline
- **Domain Files (9 files, 2,027 lines):**
  - `persistence/AppPreferencesDataStore.kt`, `persistence/DeviceEventDao.kt`, `persistence/DroidSampleDatabase.kt`, `persistence/TelemetryEntities.kt`, `persistence/TelemetryPagingRepository.kt`
  - `ui/persistence/PersistenceRoomScreen.kt`, `ui/persistence/RoomFtsTab.kt`, `ui/persistence/PreferencesDataStoreTab.kt`, `ui/persistence/PagingLogsTab.kt`
- **Current `ui-gaps --domain persistence`:** `13/13` types, `17+6/23` funcs (`100.0%`, `0` unwired).
- **Current `docs --missing --domain persistence`:** `0` missing (`100%`).
- **`OBJECT_GAPS` to Close (1 class, 3 unused attributes):**
  - `DeviceEventFtsEntity`: render `domain`, `eventType`, and `payloadJson` in `RoomFtsTab.kt` using `LabKeyValueRow` / `LabCodeBlock`.

### 3. Class-by-Class `API_GAPS` Breakdown (`persistence`)
- Currently `0` domain-specific SDK gaps (only `android.content.Context` base class appears). Adding `android.database.sqlite.*`, `android.content.res.loader.*`, and `android.content.om.*` introduces rich framework APIs directly into `persistence`.

### 4. New SDK Packages & Exact API 36 Signatures
1. **`android.database.sqlite.*` (API 1+ / WAL API 11+ / OpenParams API 27+):**
   - `SQLiteOpenHelper(Context, name, factory, version)` / `(Context, name, version, SQLiteDatabase.OpenParams)`: `onCreate`, `onUpgrade`, `onConfigure`, `onOpen`, `getWritableDatabase()`, `getReadableDatabase()`, `setWriteAheadLoggingEnabled(boolean)`, `close()`
   - `SQLiteDatabase`:
     - Transactions: `beginTransaction()`, `beginTransactionNonExclusive()`, `beginTransactionReadOnly()` (API 35+), `setTransactionSuccessful()`, `endTransaction()`, `inTransaction()`, `yieldIfContendedSafely()`
     - WAL & Diagnostics: `enableWriteAheadLogging()`, `disableWriteAheadLogging()`, `isWriteAheadLoggingEnabled()`, `getPageSize()`, `getMaximumSize()`, `getPath()`, `getVersion()`, `getAttachedDbs()`, `isDatabaseIntegrityOk()`, `getLastInsertRowId()`, `getLastChangedRowCount()` (API 35+), `getTotalChangedRowCount()` (API 35+)
     - Statements & Queries: `compileStatement(String): SQLiteStatement`, `rawQuery(String, String[])`, `execSQL(String)`, `insert`, `update`, `delete`, `validateSql(String, CancellationSignal)` (API 24+)
     - Constants: `JOURNAL_MODE_WAL`, `JOURNAL_MODE_DELETE`, `CONFLICT_REPLACE`, `CONFLICT_IGNORE`, `CONFLICT_ABORT`
   - `SQLiteStatement`: `bindLong`, `bindString`, `bindDouble`, `clearBindings()`, `execute()`, `executeInsert()`, `executeUpdateDelete()`, `simpleQueryForLong()`, `simpleQueryForString()`
   - `SQLiteCursor`: `getColumnNames()`, `getColumnIndex(String)`, `getCount()`, `getDatabase()`, `setFillWindowForwardOnly(boolean)` (API 28+)
   - `SQLiteQueryBuilder`: `setTables`, `setStrict(boolean)`, `setDistinct(boolean)`, `buildQuery(...)`, `query(...)`
2. **`android.content.res.loader.*` (API 30+ / `Build.VERSION_CODES.R`):**
   - `ResourcesLoader()`: `addProvider(ResourcesProvider)`, `removeProvider(ResourcesProvider)`, `clearProviders()`, `getProviders(): List<ResourcesProvider>`
   - `ResourcesProvider`: `empty(AssetsProvider)`, `loadFromApk(ParcelFileDescriptor)`, `loadFromDirectory(String, AssetsProvider)`, `loadFromSplit(Context, String)`, `loadOverlay(OverlayInfo)`, `close()`
   - `AssetsProvider`: `loadAssetFd(String fileName, int accessMode)`
   - Attach/detach dynamically via `context.resources.addLoaders(loader)` / `removeLoaders(loader)`!
3. **`android.content.om.*` (OverlayManager, API 34+ / `Build.VERSION_CODES.UPSIDE_DOWN_CAKE`):**
   - `OverlayManager` (via `context.getSystemService(OverlayManager::class.java)`): `getOverlayInfosForTarget(String targetPackageName): List<OverlayInfo>`
   - `OverlayInfo`: `getOverlayIdentifier()`, `getOverlayName()`, `getTargetPackageName()`, `getTargetOverlayableName()`

### 5. Exact Kotlin + Compose UI Plan
- **Create `persistence/SqliteEngineLab.kt`:**
  - Standalone `SQLiteOpenHelper` (`droidsample_raw_engine.db`) with a primary table (`kv_telemetry`) + `FTS4` virtual table (`kv_telemetry_fts` — note: FTS4 is universally supported across all Android SQLite builds, with FTS5 probe fallback).
  - Supports: toggling WAL (`enableWriteAheadLogging` / `disableWriteAheadLogging`), batch transactional insert via `beginTransactionNonExclusive` + `SQLiteStatement` (`compileStatement`, `bindString`, `bindLong`, `executeInsert`), `PRAGMA` diagnostics (`journal_mode`, `page_size`, `freelist_count`, `integrity_check`, `compile_options`), `EXPLAIN QUERY PLAN` runner, `SQLiteQueryBuilder` strict query, and `SQLiteCursor` column/count/window inspection.
- **Create `persistence/ResourcesOverlayInspector.kt`:**
  - Read-only `OverlayManager` inspector (`getOverlayInfosForTarget(context.packageName)` and `"android"`).
  - Interactive `ResourcesLoader` + `ResourcesProvider.empty(AssetsProvider)` attach/detach diagnostic on `context.resources` (API 30+), reporting active `ResourcesLoader` provider count and `AssetsProvider` status.
- **Create `ui/persistence/SqliteEngineTab.kt` (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `LabTabPage` with `LabSectionCard`s for the Raw SQLite Engine Lab: `LabSwitchRow` WAL toggle, `PRAGMA` diagnostics card (`LabKeyValueList`), batch `SQLiteStatement` insert button (`LabActionRow`), FTS search + `EXPLAIN QUERY PLAN` viewer (`LabCodeBlock`), and `SQLiteCursor` metadata card.
  - Include a **ResourcesLoader & OverlayManager `LabSectionCard`** displaying `OverlayInfo` entries and `ResourcesLoader` attach/detach test.
- **Modify `ui/persistence/PersistenceRoomScreen.kt` & `RoomFtsTab.kt`:**
  - Surface `DeviceEventFtsEntity` (`domain`, `eventType`, `payloadJson`) in `RoomFtsTab.kt`.
  - Add `SqliteEngineTab` to `PersistenceTab` enum and wire it in `PersistenceRoomScreen`.

### 6. Manifest / Permission Notes & Self-Audit
- **Manifest:** No new permissions needed (`Context.OVERLAY_SERVICE` read-only `getOverlayInfosForTarget` requires no special permission; `SQLiteOpenHelper` uses app-private DB directory).
- **Self-Audit Commands:**
  - `python3 Analyzer/ast_helper.py ui-gaps --domain persistence` -> `100.0% (0 unwired)`
  - `python3 Analyzer/ast_helper.py docs --missing --domain persistence` -> `0 missing`
  - `python3 Analyzer/ast_helper.py object-gaps --domain persistence` -> `0 unused`
  - `python3 Analyzer/ast_helper.py api-gaps --domain persistence --no-write --top 20`
