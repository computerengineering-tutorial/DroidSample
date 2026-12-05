package com.example.droidsample.input

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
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

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _devices = MutableStateFlow(snapshotConnectedDevices())

    /** Latest snapshot of connected input devices. */
    val devices: StateFlow<List<ConnectedInputDeviceInfo>> = _devices.asStateFlow()

    private val _latestEvent = MutableStateFlow<InputEventSnapshot?>(null)

    /** Most recent [MotionEvent] or [KeyEvent] recorded via [recordMotionEvent] / [recordKeyEvent]. */
    val latestEvent: StateFlow<InputEventSnapshot?> = _latestEvent.asStateFlow()

    private var activeListener: InputManager.InputDeviceListener? = null

    /** Refreshes and returns the current list of connected input devices. */
    fun refreshDevices(): List<ConnectedInputDeviceInfo> {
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

    /**
     * Parses a [MotionEvent] into an immutable [InputEventSnapshot.Motion] for gamepad/stylus inspection.
     */
    fun parseMotionEvent(event: MotionEvent): InputEventSnapshot.Motion {
        val deviceName = event.device?.name ?: "Unknown (${event.deviceId})"
        val pointerIndex = event.actionIndex.coerceIn(0, (event.pointerCount - 1).coerceAtLeast(0))
        val toolType = if (event.pointerCount > 0) event.getToolType(pointerIndex) else MotionEvent.TOOL_TYPE_UNKNOWN

        val axisValues = buildMap {
            val deviceRanges = event.device?.motionRanges.orEmpty()
            if (deviceRanges.isNotEmpty()) {
                for (range in deviceRanges) {
                    val value = event.getAxisValue(range.axis, pointerIndex)
                    if (value != 0f || range.axis in CORE_AXES) {
                        put(MotionEvent.axisToString(range.axis), value)
                    }
                }
            } else {
                for (axis in CORE_AXES) {
                    val value = event.getAxisValue(axis, pointerIndex)
                    if (value != 0f) {
                        put(MotionEvent.axisToString(axis), value)
                    }
                }
            }
        }

        return InputEventSnapshot.Motion(
            deviceId = event.deviceId,
            deviceName = deviceName,
            timestampMs = event.eventTime,
            actionMasked = event.actionMasked,
            actionName = MotionEvent.actionToString(event.actionMasked),
            source = event.source,
            pointerCount = event.pointerCount,
            x = if (event.pointerCount > 0) event.getX(pointerIndex) else event.x,
            y = if (event.pointerCount > 0) event.getY(pointerIndex) else event.y,
            pressure = if (event.pointerCount > 0) event.getPressure(pointerIndex) else event.pressure,
            size = if (event.pointerCount > 0) event.getSize(pointerIndex) else event.size,
            toolType = toolType,
            toolTypeName = toolTypeToString(toolType),
            tiltRadians = if (event.pointerCount > 0) {
                event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex)
            } else {
                0f
            },
            orientationRadians = if (event.pointerCount > 0) {
                event.getOrientation(pointerIndex)
            } else {
                0f
            },
            buttonState = event.buttonState,
            axisValues = axisValues,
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
        val isExternal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            device.isExternal
        } else {
            false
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
        )
    }
}
