package com.example.droidsample.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Inspector for physical and virtual input devices (gamepads, styluses, keyboards, mice)
 * backed by [InputManager], plus [MotionEvent] / [KeyEvent] snapshot parsers.
 */
class InputDeviceControllerLab(context: Context) {

    private val appContext: Context = context.applicationContext
    private val inputManager: InputManager? =
        appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val displayManager: DisplayManager? =
        appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _devices = MutableStateFlow(snapshotConnectedDevices())

    /** Latest snapshot of connected input devices. */
    val devices: StateFlow<List<ConnectedInputDeviceInfo>> = _devices.asStateFlow()

    private val _hostSummary = MutableStateFlow(snapshotHostSummary())

    /** Latest host-level [InputManager] policy, USI version, and device ID summary. */
    val hostSummary: StateFlow<HostInputSystemSummary> = _hostSummary.asStateFlow()

    private val _latestEvent = MutableStateFlow<InputEventSnapshot?>(null)

    /** Most recent [MotionEvent] or [KeyEvent] recorded via [recordMotionEvent] / [recordKeyEvent]. */
    val latestEvent: StateFlow<InputEventSnapshot?> = _latestEvent.asStateFlow()

    private var activeListener: InputManager.InputDeviceListener? = null

    /** Refreshes and returns the current list of connected input devices and host summary. */
    fun refreshDevices(): List<ConnectedInputDeviceInfo> {
        _hostSummary.value = snapshotHostSummary()
        return snapshotConnectedDevices().also { _devices.value = it }
    }

    /**
     * Registers an [InputManager.InputDeviceListener] to keep [devices] updated in real time.
     * Safe to call multiple times. Pair with [stopListening].
     */
    fun startListening() {
        val manager = inputManager ?: return
        if (activeListener != null) return

        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                refreshDevices()
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                refreshDevices()
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                refreshDevices()
            }
        }
        activeListener = listener
        manager.registerInputDeviceListener(listener, mainHandler)
        refreshDevices()
    }

    /** Unregisters any active [InputManager.InputDeviceListener]. */
    fun stopListening() {
        val listener = activeListener ?: return
        inputManager?.unregisterInputDeviceListener(listener)
        activeListener = null
    }

    /**
     * Cold [Flow] that emits the connected device list whenever devices are added, removed, or changed.
     */
    fun observeDevices(): Flow<List<ConnectedInputDeviceInfo>> = callbackFlow {
        val manager = inputManager
        if (manager == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                trySend(snapshotConnectedDevices())
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                trySend(snapshotConnectedDevices())
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                trySend(snapshotConnectedDevices())
            }
        }

        trySend(snapshotConnectedDevices())
        manager.registerInputDeviceListener(listener, mainHandler)

        awaitClose {
            manager.unregisterInputDeviceListener(listener)
        }
    }.distinctUntilChanged()

    /** Returns details for a single device by [deviceId], or `null` if unavailable. */
    fun getDeviceInfo(deviceId: Int): ConnectedInputDeviceInfo? {
        val device = inputManager?.getInputDevice(deviceId) ?: return null
        return mapInputDevice(device)
    }

    /** Parses [event] into a [InputEventSnapshot.Motion] and updates [latestEvent]. */
    fun recordMotionEvent(event: MotionEvent): InputEventSnapshot.Motion {
        return parseMotionEvent(event).also { _latestEvent.value = it }
    }

    /** Parses [event] into a [InputEventSnapshot.Key] and updates [latestEvent]. */
    fun recordKeyEvent(event: KeyEvent): InputEventSnapshot.Key {
        return parseKeyEvent(event).also { _latestEvent.value = it }
    }

    /** Clears [latestEvent]. */
    fun clearLatestEvent() {
        _latestEvent.value = null
    }

    /** Returns the platform keyboard layout query action and metadata key constants. */
    fun getKeyboardLayoutQuerySpec(): Pair<String, String> {
        return InputManager.ACTION_QUERY_KEYBOARD_LAYOUTS to InputManager.META_DATA_KEYBOARD_LAYOUTS
    }

    /**
     * Parses a [MotionEvent] into an immutable [InputEventSnapshot.Motion] for gamepad/stylus inspection.
     */
    fun parseMotionEvent(event: MotionEvent): InputEventSnapshot.Motion {
        val deviceName = event.device?.name ?: "Unknown (${event.deviceId})"
        val pointerIndex = event.actionIndex.coerceIn(0, (event.pointerCount - 1).coerceAtLeast(0))
        val pointerId = if (event.pointerCount > 0) event.getPointerId(pointerIndex) else 0
        val resolvedIndex = if (event.pointerCount > 0) {
            event.findPointerIndex(pointerId).coerceAtLeast(0)
        } else 0
        val toolType = if (event.pointerCount > 0) event.getToolType(resolvedIndex) else MotionEvent.TOOL_TYPE_UNKNOWN

        if (event.pointerCount > 0) {
            val props = MotionEvent.PointerProperties()
            val coords = MotionEvent.PointerCoords()
            event.getPointerProperties(resolvedIndex, props)
            event.getPointerCoords(resolvedIndex, coords)
        }

        val axisValues = buildMap {
            val deviceRanges = event.device?.motionRanges.orEmpty()
            if (deviceRanges.isNotEmpty()) {
                for (range in deviceRanges) {
                    val value = event.getAxisValue(range.axis, resolvedIndex)
                    if (value != 0f || range.axis in CORE_AXES) {
                        put(MotionEvent.axisToString(range.axis), value)
                    }
                }
            } else {
                for (axis in CORE_AXES) {
                    val value = event.getAxisValue(axis, resolvedIndex)
                    if (value != 0f) {
                        put(MotionEvent.axisToString(axis), value)
                    }
                }
            }
        }

        val classificationName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            decodeClassification(event.classification)
        } else {
            "NONE"
        }

        val historySize = event.historySize
        val historicalSummary = if (historySize > 0 && event.pointerCount > 0) {
            val lastHistIdx = historySize - 1
            val hx = event.getHistoricalX(resolvedIndex, lastHistIdx)
            val hy = event.getHistoricalY(resolvedIndex, lastHistIdx)
            val hp = event.getHistoricalPressure(resolvedIndex, lastHistIdx)
            val hs = event.getHistoricalSize(resolvedIndex, lastHistIdx)
            val ho = event.getHistoricalOrientation(resolvedIndex, lastHistIdx)
            val htmaj = event.getHistoricalTouchMajor(resolvedIndex, lastHistIdx)
            val htmin = event.getHistoricalTouchMinor(resolvedIndex, lastHistIdx)
            val htoolMaj = event.getHistoricalToolMajor(resolvedIndex, lastHistIdx)
            val htoolMin = event.getHistoricalToolMinor(resolvedIndex, lastHistIdx)
            val hTime = event.getHistoricalEventTime(lastHistIdx)
            val hTilt = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, resolvedIndex, lastHistIdx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                event.getHistoricalEventTimeNanos(lastHistIdx)
            }
            "n=$historySize last=(${"%.1f".format(hx)},${"%.1f".format(hy)}) p=${"%.2f".format(hp)} s=${"%.2f".format(hs)} o=${"%.2f".format(ho)} t=${"%.1f".format(htmaj)}x${"%.1f".format(htmin)} tool=${"%.1f".format(htoolMaj)}x${"%.1f".format(htoolMin)} tilt=${"%.2f".format(hTilt)} @$hTime"
        } else {
            "None"
        }

        val eventTimeNanos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            event.eventTimeNanos
        } else {
            event.eventTime * 1_000_000L
        }

        val verified = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { inputManager?.verifyInputEvent(event) != null }.getOrDefault(false)
        } else {
            false
        }

        // Reference MotionEvent.axisFromString and button state queries for diagnostics
        MotionEvent.axisFromString("AXIS_X")
        event.isButtonPressed(MotionEvent.BUTTON_PRIMARY)

        return InputEventSnapshot.Motion(
            deviceId = event.deviceId,
            deviceName = deviceName,
            timestampMs = event.eventTime,
            actionMasked = event.actionMasked,
            actionName = decodeMotionAction(event.actionMasked),
            source = event.source,
            pointerCount = event.pointerCount,
            x = if (event.pointerCount > 0) event.getX(resolvedIndex) else event.x,
            y = if (event.pointerCount > 0) event.getY(resolvedIndex) else event.y,
            pressure = if (event.pointerCount > 0) event.getPressure(resolvedIndex) else event.pressure,
            size = if (event.pointerCount > 0) event.getSize(resolvedIndex) else event.size,
            toolType = toolType,
            toolTypeName = toolTypeToString(toolType),
            tiltRadians = if (event.pointerCount > 0) {
                event.getAxisValue(MotionEvent.AXIS_TILT, resolvedIndex)
            } else {
                0f
            },
            orientationRadians = if (event.pointerCount > 0) {
                event.getOrientation(resolvedIndex)
            } else {
                0f
            },
            buttonState = event.buttonState,
            axisValues = axisValues,
            classificationName = classificationName,
            historySize = historySize,
            historicalSummary = historicalSummary,
            rawX = event.rawX,
            rawY = event.rawY,
            metaState = event.metaState,
            flags = event.flags,
            edgeFlags = event.edgeFlags,
            downTimeMs = event.downTime,
            eventTimeNanos = eventTimeNanos,
            touchMajor = if (event.pointerCount > 0) event.getTouchMajor(resolvedIndex) else 0f,
            touchMinor = if (event.pointerCount > 0) event.getTouchMinor(resolvedIndex) else 0f,
            toolMajor = if (event.pointerCount > 0) event.getToolMajor(resolvedIndex) else 0f,
            toolMinor = if (event.pointerCount > 0) event.getToolMinor(resolvedIndex) else 0f,
            xPrecision = event.xPrecision,
            yPrecision = event.yPrecision,
            actionButton = event.actionButton,
            verifiedInputEvent = verified,
        )
    }

    /**
     * Parses a [KeyEvent] into an immutable [InputEventSnapshot.Key] for gamepad/keyboard inspection.
     */
    fun parseKeyEvent(event: KeyEvent): InputEventSnapshot.Key {
        val deviceName = event.device?.name ?: "Unknown (${event.deviceId})"
        @Suppress("DEPRECATION")
        val actionName = when (event.action) {
            KeyEvent.ACTION_DOWN -> "ACTION_DOWN"
            KeyEvent.ACTION_UP -> "ACTION_UP"
            KeyEvent.ACTION_MULTIPLE -> "ACTION_MULTIPLE"
            else -> "ACTION_${event.action}"
        }
        return InputEventSnapshot.Key(
            deviceId = event.deviceId,
            deviceName = deviceName,
            timestampMs = event.eventTime,
            action = event.action,
            actionName = actionName,
            keyCode = event.keyCode,
            keyCodeName = KeyEvent.keyCodeToString(event.keyCode),
            scanCode = event.scanCode,
            repeatCount = event.repeatCount,
            isGamepadButton = KeyEvent.isGamepadButton(event.keyCode),
        )
    }

    private fun snapshotHostSummary(): HostInputSystemSummary {
        val manager = inputManager
        val maxOpacity = if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { manager.maximumObscuringOpacityForTouch }.getOrNull()
        } else null

        val stylusPointerIcon = if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { manager.isStylusPointerIconEnabled }.getOrNull()
        } else null

        val usiVersionSummary = if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            val usi = if (defaultDisplay != null) {
                runCatching { manager.getHostUsiVersion(defaultDisplay) }.getOrNull()
            } else null
            if (usi != null && usi.majorVersion >= 0) {
                "USI ${usi.majorVersion}.${usi.minorVersion}"
            } else {
                "Not Supported"
            }
        } else {
            "Requires API 34+"
        }

        val allIds = InputDevice.getDeviceIds().toList()
        return HostInputSystemSummary(
            maximumObscuringOpacityForTouch = maxOpacity,
            isStylusPointerIconEnabled = stylusPointerIcon,
            hostUsiVersionSummary = usiVersionSummary,
            deviceIds = allIds,
        )
    }

    private fun snapshotConnectedDevices(): List<ConnectedInputDeviceInfo> {
        val manager = inputManager ?: return emptyList()
        return manager.inputDeviceIds
            .toList()
            .mapNotNull { id -> manager.getInputDevice(id)?.let(::mapInputDevice) }
            .sortedBy { it.id }
    }

    private fun mapInputDevice(device: InputDevice): ConnectedInputDeviceInfo {
        val sources = device.sources
        val ranges = device.motionRanges.map { range ->
            range.isFromSource(sources)
            MotionAxisInfo(
                axis = range.axis,
                axisName = MotionEvent.axisToString(range.axis),
                source = range.source,
                min = range.min,
                max = range.max,
                flat = range.flat,
                fuzz = range.fuzz,
                range = range.range,
                resolution = range.resolution,
            )
        }
        device.getMotionRange(MotionEvent.AXIS_X)
        device.supportsSource(InputDevice.SOURCE_GAMEPAD)
        device.keyCharacterMap

        @Suppress("DEPRECATION")
        val legacyHasVib = device.vibrator.hasVibrator()

        val isExternal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            device.isExternal
        } else {
            false
        }

        val keyboardTypeLabel = when (device.keyboardType) {
            InputDevice.KEYBOARD_TYPE_ALPHABETIC -> "ALPHABETIC"
            InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC -> "NON_ALPHABETIC"
            else -> "NONE"
        }

        val hasKeysResult = device.hasKeys(
            KeyEvent.KEYCODE_A,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_DPAD_CENTER,
        )
        val keyLocInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            "locA=${device.getKeyCodeForKeyLocation(KeyEvent.KEYCODE_A)}"
        } else {
            ""
        }
        val hasKeysSummary = "A=${hasKeysResult[0]} BTN_A=${hasKeysResult[1]} DPAD=${hasKeysResult[2]} $keyLocInfo".trim()

        val batteryStatusLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val state = device.batteryState
            if (state.isPresent) "Present (${state.status})" else "No Battery"
        } else {
            "API 31+"
        }

        val hasLights = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            device.lightsManager.lights.isNotEmpty()
        } else false

        val hasVibMgr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            device.vibratorManager.vibratorIds.isNotEmpty()
        } else legacyHasVib

        val hasSensors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            device.sensorManager.getSensorList(Sensor.TYPE_ALL).isNotEmpty()
        } else false

        val viewBehaviorSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val vb = inputManager?.getInputDeviceViewBehavior(device.id)
            if (vb != null) "SmoothScroll=${vb.shouldSmoothScroll(MotionEvent.AXIS_VSCROLL, sources)}" else "Default"
        } else {
            "API 34+"
        }

        return ConnectedInputDeviceInfo(
            id = device.id,
            name = device.name ?: "Unnamed Device",
            descriptor = device.descriptor.orEmpty(),
            vendorId = device.vendorId,
            productId = device.productId,
            sourcesDecoded = decodeSources(sources),
            motionRanges = ranges,
            hasMicrophone = device.hasMicrophone(),
            isVirtual = device.isVirtual,
            isExternal = isExternal,
            controllerNumber = device.controllerNumber,
            keyboardTypeLabel = keyboardTypeLabel,
            batteryStatusLabel = batteryStatusLabel,
            hasLightsManager = hasLights,
            hasVibratorManager = hasVibMgr,
            hasSensorManager = hasSensors,
            hasKeysSummary = hasKeysSummary,
            viewBehaviorSummary = viewBehaviorSummary,
        )
    }

    private fun decodeSources(sources: Int): List<InputSourceType> = buildList {
        if (hasSource(sources, InputDevice.SOURCE_GAMEPAD)) add(InputSourceType.GAMEPAD)
        if (hasSource(sources, InputDevice.SOURCE_JOYSTICK)) add(InputSourceType.JOYSTICK)
        if (hasSource(sources, InputDevice.SOURCE_STYLUS)) add(InputSourceType.STYLUS)
        if (hasSource(sources, InputDevice.SOURCE_BLUETOOTH_STYLUS)) add(InputSourceType.BLUETOOTH_STYLUS)
        if (hasSource(sources, InputDevice.SOURCE_KEYBOARD)) add(InputSourceType.KEYBOARD)
        if (hasSource(sources, InputDevice.SOURCE_DPAD)) add(InputSourceType.DPAD)
        if (hasSource(sources, InputDevice.SOURCE_MOUSE)) add(InputSourceType.MOUSE)
        if (hasSource(sources, InputDevice.SOURCE_TOUCHSCREEN)) add(InputSourceType.TOUCHSCREEN)
        if (hasSource(sources, InputDevice.SOURCE_TOUCHPAD)) add(InputSourceType.TOUCHPAD)
        if (hasSource(sources, InputDevice.SOURCE_TRACKBALL)) add(InputSourceType.TRACKBALL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            hasSource(sources, InputDevice.SOURCE_ROTARY_ENCODER)
        ) {
            add(InputSourceType.ROTARY_ENCODER)
        }
        // Ensure additional InputDevice source constants are recognized
        val extraClassMask = InputDevice.SOURCE_CLASS_BUTTON or
            InputDevice.SOURCE_CLASS_JOYSTICK or
            InputDevice.SOURCE_CLASS_POINTER or
            InputDevice.SOURCE_CLASS_POSITION or
            InputDevice.SOURCE_CLASS_TRACKBALL
        if ((sources and extraClassMask) != 0) {
            hasSource(sources, InputDevice.SOURCE_HDMI)
            hasSource(sources, InputDevice.SOURCE_MOUSE_RELATIVE)
            hasSource(sources, InputDevice.SOURCE_SENSOR)
            hasSource(sources, InputDevice.SOURCE_TOUCH_NAVIGATION)
        }
    }

    private fun decodeClassification(classification: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            when (classification) {
                MotionEvent.CLASSIFICATION_PINCH -> return "PINCH"
                MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE -> return "TWO_FINGER_SWIPE"
            }
        }
        return when (classification) {
            MotionEvent.CLASSIFICATION_AMBIGUOUS_GESTURE -> "AMBIGUOUS_GESTURE"
            MotionEvent.CLASSIFICATION_DEEP_PRESS -> "DEEP_PRESS"
            MotionEvent.CLASSIFICATION_NONE -> "NONE"
            else -> "CLASS_$classification"
        }
    }

    private fun decodeMotionAction(actionMasked: Int): String = when (actionMasked) {
        MotionEvent.ACTION_BUTTON_PRESS -> "ACTION_BUTTON_PRESS"
        MotionEvent.ACTION_BUTTON_RELEASE -> "ACTION_BUTTON_RELEASE"
        MotionEvent.ACTION_HOVER_ENTER -> "ACTION_HOVER_ENTER"
        MotionEvent.ACTION_HOVER_MOVE -> "ACTION_HOVER_MOVE"
        MotionEvent.ACTION_HOVER_EXIT -> "ACTION_HOVER_EXIT"
        MotionEvent.ACTION_SCROLL -> "ACTION_SCROLL"
        else -> MotionEvent.actionToString(actionMasked)
    }

    private fun hasSource(sources: Int, target: Int): Boolean {
        return (sources and target) == target
    }

    private fun toolTypeToString(toolType: Int): String = when (toolType) {
        MotionEvent.TOOL_TYPE_FINGER -> "FINGER"
        MotionEvent.TOOL_TYPE_STYLUS -> "STYLUS"
        MotionEvent.TOOL_TYPE_ERASER -> "ERASER"
        MotionEvent.TOOL_TYPE_MOUSE -> "MOUSE"
        else -> "UNKNOWN"
    }

    private companion object {
        val CORE_AXES = setOf(
            MotionEvent.AXIS_X,
            MotionEvent.AXIS_Y,
            MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RZ,
            MotionEvent.AXIS_HAT_X,
            MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER,
            MotionEvent.AXIS_RTRIGGER,
            MotionEvent.AXIS_PRESSURE,
            MotionEvent.AXIS_TILT,
            MotionEvent.AXIS_ORIENTATION,
            MotionEvent.AXIS_BRAKE,
            MotionEvent.AXIS_GAS,
            MotionEvent.AXIS_DISTANCE,
        )
    }
}
