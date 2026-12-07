package com.example.droidsample.surfaces

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.controls.Control
import android.service.controls.ControlsProviderService
import android.service.controls.DeviceTypes
import android.service.controls.actions.BooleanAction
import android.service.controls.actions.CommandAction
import android.service.controls.actions.ControlAction
import android.service.controls.actions.FloatAction
import android.service.controls.actions.ModeAction
import android.service.controls.templates.ControlButton
import android.service.controls.templates.RangeTemplate
import android.service.controls.templates.StatelessTemplate
import android.service.controls.templates.TemperatureControlTemplate
import android.service.controls.templates.ToggleRangeTemplate
import android.service.controls.templates.ToggleTemplate
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Flow
import java.util.function.Consumer

/**
 * Android 11+ (API 30+) [ControlsProviderService] publishing sample smart-home controls
 * across [StatelessTemplate], [ToggleTemplate], [RangeTemplate], [ToggleRangeTemplate],
 * and [TemperatureControlTemplate], plus handling [ControlAction]s and providing an
 * in-app simulator via [DeviceControlsLabRepository].
 */
@RequiresApi(Build.VERSION_CODES.R)
class AppControlsProviderService : ControlsProviderService() {

    override fun createPublisherForAllAvailable(): Flow.Publisher<Control> {
        return Flow.Publisher { subscriber ->
            subscriber.onSubscribe(object : Flow.Subscription {
                override fun request(n: Long) {
                    val items = DeviceControlsLabRepository.state.value.controls
                    items.forEach { item ->
                        subscriber.onNext(buildStatelessControl(this@AppControlsProviderService, item))
                    }
                    subscriber.onComplete()
                }

                override fun cancel() = Unit
            })
        }
    }

    override fun createPublisherFor(controlIds: MutableList<String>): Flow.Publisher<Control> {
        return Flow.Publisher { subscriber ->
            subscriber.onSubscribe(object : Flow.Subscription {
                override fun request(n: Long) {
                    val items = DeviceControlsLabRepository.state.value.controls
                        .filter { it.controlId in controlIds }
                    items.forEach { item ->
                        subscriber.onNext(buildStatefulControl(this@AppControlsProviderService, item))
                    }
                    subscriber.onComplete()
                }

                override fun cancel() = Unit
            })
        }
    }

    override fun createPublisherForSuggested(): Flow.Publisher<Control> {
        return Flow.Publisher { subscriber ->
            subscriber.onSubscribe(object : Flow.Subscription {
                override fun request(n: Long) {
                    val suggested = DeviceControlsLabRepository.state.value.controls.take(2)
                    suggested.forEach { item ->
                        subscriber.onNext(buildStatelessControl(this@AppControlsProviderService, item))
                    }
                    subscriber.onComplete()
                }

                override fun cancel() = Unit
            })
        }
    }

    override fun performControlAction(
        controlId: String,
        action: ControlAction,
        consumer: Consumer<Int>,
    ) {
        val responseCode = DeviceControlsLabRepository.handlePlatformAction(controlId, action)
        consumer.accept(responseCode)
    }

    companion object {
        /**
         * Builds a stateless [Control] for discovery / picker lists.
         */
        fun buildStatelessControl(context: Context, item: DeviceControlItem): Control {
            return Control.StatelessBuilder(item.controlId, buildAppPendingIntent(context))
                .setTitle(item.title)
                .setSubtitle(item.subtitle)
                .setStructure(item.structure)
                .setZone(item.zone)
                .setDeviceType(mapDeviceType(item.templateType))
                .build()
        }

        /**
         * Builds a stateful [Control] with the appropriate [android.service.controls.templates.ControlTemplate].
         */
        fun buildStatefulControl(context: Context, item: DeviceControlItem): Control {
            val template = when (item.templateType) {
                DeviceControlTemplateType.STATELESS -> StatelessTemplate("tmpl_${item.controlId}")
                DeviceControlTemplateType.TOGGLE -> ToggleTemplate(
                    "tmpl_${item.controlId}",
                    ControlButton(item.isChecked, "Toggle ${item.title}"),
                )
                DeviceControlTemplateType.RANGE -> RangeTemplate(
                    "tmpl_${item.controlId}",
                    item.minValue,
                    item.maxValue,
                    item.currentValue,
                    item.stepValue,
                    "%.0f%%",
                )
                DeviceControlTemplateType.TOGGLE_RANGE -> ToggleRangeTemplate(
                    "tmpl_${item.controlId}",
                    ControlButton(item.isChecked, "Toggle ${item.title}"),
                    RangeTemplate(
                        "tmpl_range_${item.controlId}",
                        item.minValue,
                        item.maxValue,
                        item.currentValue,
                        item.stepValue,
                        "%.0f%%",
                    ),
                )
                DeviceControlTemplateType.TEMPERATURE -> TemperatureControlTemplate(
                    "tmpl_${item.controlId}",
                    RangeTemplate(
                        "tmpl_temp_${item.controlId}",
                        item.minValue,
                        item.maxValue,
                        item.currentValue,
                        item.stepValue,
                        "%.1f°C",
                    ),
                    item.currentMode,
                    item.currentMode,
                    TemperatureControlTemplate.FLAG_MODE_OFF or
                        TemperatureControlTemplate.FLAG_MODE_HEAT or
                        TemperatureControlTemplate.FLAG_MODE_COOL or
                        TemperatureControlTemplate.FLAG_MODE_ECO,
                )
            }

            return Control.StatefulBuilder(item.controlId, buildAppPendingIntent(context))
                .setTitle(item.title)
                .setSubtitle(item.subtitle)
                .setStructure(item.structure)
                .setZone(item.zone)
                .setDeviceType(mapDeviceType(item.templateType))
                .setStatus(Control.STATUS_OK)
                .setStatusText(item.statusText)
                .setControlTemplate(template)
                .setAuthRequired(item.authRequired)
                .build()
        }

        private fun mapDeviceType(type: DeviceControlTemplateType): Int = when (type) {
            DeviceControlTemplateType.STATELESS -> DeviceTypes.TYPE_ROUTINE
            DeviceControlTemplateType.TOGGLE -> DeviceTypes.TYPE_OUTLET
            DeviceControlTemplateType.RANGE -> DeviceTypes.TYPE_BLINDS
            DeviceControlTemplateType.TOGGLE_RANGE -> DeviceTypes.TYPE_LIGHT
            DeviceControlTemplateType.TEMPERATURE -> DeviceTypes.TYPE_THERMOSTAT
        }

        private fun buildAppPendingIntent(context: Context): PendingIntent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("droidsample://route/surfaces"))
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context,
                2048,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}

/**
 * Shared in-app repository & simulator for [AppControlsProviderService] so users can
 * test all [android.service.controls.templates.ControlTemplate] types and [ControlAction]
 * responses directly inside the Device Controls tab.
 */
object DeviceControlsLabRepository {

    private val defaultControls = listOf(
        DeviceControlItem(
            controlId = "ctrl_scene_night",
            title = "Goodnight Routine",
            subtitle = "Stateless command trigger",
            structure = "Home Lab",
            zone = "Living Room",
            deviceTypeLabel = "Routine",
            templateType = DeviceControlTemplateType.STATELESS,
            statusText = "Ready",
        ),
        DeviceControlItem(
            controlId = "ctrl_desk_outlet",
            title = "Workbench Outlet",
            subtitle = "Smart power switch",
            structure = "Home Lab",
            zone = "Office",
            deviceTypeLabel = "Outlet",
            templateType = DeviceControlTemplateType.TOGGLE,
            statusText = "Off",
            isChecked = false,
        ),
        DeviceControlItem(
            controlId = "ctrl_office_blinds",
            title = "Office Blinds",
            subtitle = "Position percentage",
            structure = "Home Lab",
            zone = "Office",
            deviceTypeLabel = "Blinds",
            templateType = DeviceControlTemplateType.RANGE,
            statusText = "50% open",
            currentValue = 50f,
            minValue = 0f,
            maxValue = 100f,
            stepValue = 5f,
        ),
        DeviceControlItem(
            controlId = "ctrl_studio_light",
            title = "Studio Dimmer Light",
            subtitle = "Power + brightness",
            structure = "Home Lab",
            zone = "Studio",
            deviceTypeLabel = "Light",
            templateType = DeviceControlTemplateType.TOGGLE_RANGE,
            statusText = "On • 75%",
            isChecked = true,
            currentValue = 75f,
            minValue = 0f,
            maxValue = 100f,
            stepValue = 5f,
        ),
        DeviceControlItem(
            controlId = "ctrl_thermostat",
            title = "Lab Thermostat",
            subtitle = "Heat / Cool / Eco",
            structure = "Home Lab",
            zone = "Hallway",
            deviceTypeLabel = "Thermostat",
            templateType = DeviceControlTemplateType.TEMPERATURE,
            statusText = "Heat • 21.5°C",
            currentValue = 21.5f,
            minValue = 15f,
            maxValue = 30f,
            stepValue = 0.5f,
            currentMode = 2,
            authRequired = true,
        ),
    )

    private val _state = MutableStateFlow(
        DeviceControlsLabState(
            isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            controls = defaultControls,
        ),
    )

    /**
     * Observable state of simulated and platform-backed Device Controls.
     */
    val state: StateFlow<DeviceControlsLabState> = _state.asStateFlow()

    /**
     * Refreshes API 30+ support status in [state].
     */
    fun refresh() {
        _state.value = _state.value.copy(
            isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
        )
    }

    /**
     * Handles an incoming [ControlAction] from SystemUI's Device Controls surface on API 30+.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun handlePlatformAction(controlId: String, action: ControlAction): Int {
        return when (action) {
            is BooleanAction -> {
                simulateToggleAction(controlId, action.newState)
                ControlAction.RESPONSE_OK
            }
            is FloatAction -> {
                simulateFloatAction(controlId, action.newValue)
                ControlAction.RESPONSE_OK
            }
            is CommandAction -> {
                simulateCommandAction(controlId)
                ControlAction.RESPONSE_OK
            }
            is ModeAction -> {
                simulateModeAction(controlId, action.newMode)
                ControlAction.RESPONSE_OK
            }
            else -> {
                appendLog("Unknown action for $controlId -> RESPONSE_FAIL")
                ControlAction.RESPONSE_FAIL
            }
        }
    }

    /**
     * Simulates a [BooleanAction] toggle on [controlId].
     */
    fun simulateToggleAction(controlId: String, newState: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val action = BooleanAction("tmpl_$controlId", newState)
            updateControl(controlId) { item ->
                val updatedStatus = if (item.templateType == DeviceControlTemplateType.TOGGLE_RANGE) {
                    "${if (action.newState) "On" else "Off"} • ${item.currentValue.toInt()}%"
                } else {
                    if (action.newState) "On" else "Off"
                }
                item.copy(isChecked = action.newState, statusText = updatedStatus)
            }
            appendLog("BooleanAction($controlId, ${action.newState}) -> RESPONSE_OK")
        } else {
            updateControl(controlId) { it.copy(isChecked = newState, statusText = if (newState) "On" else "Off") }
            appendLog("Simulated Toggle($controlId, $newState)")
        }
    }

    /**
     * Simulates a [FloatAction] range update on [controlId].
     */
    fun simulateFloatAction(controlId: String, newValue: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val action = FloatAction("tmpl_$controlId", newValue)
            updateControl(controlId) { item ->
                val updatedStatus = when (item.templateType) {
                    DeviceControlTemplateType.TEMPERATURE -> "${modeLabel(item.currentMode)} • ${String.format(java.util.Locale.US, "%.1f", action.newValue)}°C"
                    DeviceControlTemplateType.TOGGLE_RANGE -> "${if (item.isChecked) "On" else "Off"} • ${action.newValue.toInt()}%"
                    else -> "${action.newValue.toInt()}% open"
                }
                item.copy(currentValue = action.newValue, statusText = updatedStatus)
            }
            appendLog("FloatAction($controlId, ${action.newValue}) -> RESPONSE_OK")
        } else {
            updateControl(controlId) { it.copy(currentValue = newValue, statusText = "${newValue.toInt()}%") }
            appendLog("Simulated Float($controlId, $newValue)")
        }
    }

    /**
     * Simulates a [CommandAction] trigger on [controlId].
     */
    fun simulateCommandAction(controlId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val action = CommandAction("tmpl_$controlId")
            updateControl(controlId) { it.copy(statusText = "Executed (${action.templateId})") }
            appendLog("CommandAction($controlId) -> RESPONSE_OK")
        } else {
            updateControl(controlId) { it.copy(statusText = "Executed") }
            appendLog("Simulated Command($controlId)")
        }
    }

    /**
     * Simulates a [ModeAction] HVAC mode change on [controlId].
     */
    fun simulateModeAction(controlId: String, newMode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val action = ModeAction("tmpl_$controlId", newMode)
            updateControl(controlId) { item ->
                item.copy(
                    currentMode = action.newMode,
                    statusText = "${modeLabel(action.newMode)} • ${String.format(java.util.Locale.US, "%.1f", item.currentValue)}°C",
                )
            }
            appendLog("ModeAction($controlId, ${modeLabel(action.newMode)}) -> RESPONSE_OK")
        } else {
            updateControl(controlId) { it.copy(currentMode = newMode, statusText = modeLabel(newMode)) }
            appendLog("Simulated Mode($controlId, ${modeLabel(newMode)})")
        }
    }

    /**
     * Calls [ControlsProviderService.requestAddControl] on Android 11+ (API 30+) to suggest
     * adding [controlId] to the system Device Controls surface.
     */
    fun requestAddSampleControl(context: Context, controlId: String): Result<Boolean> = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            appendLog("requestAddControl requires Android 11+ (API 30+)")
            return@runCatching false
        }
        val item = _state.value.controls.firstOrNull { it.controlId == controlId }
            ?: return@runCatching false
        val control = AppControlsProviderService.buildStatelessControl(context, item)
        ControlsProviderService.requestAddControl(
            context,
            ComponentName(context, AppControlsProviderService::class.java),
            control,
        )
        appendLog("requestAddControl(${item.title}) dispatched")
        true
    }

    /**
     * Resets all simulated controls and clears the action log.
     */
    fun resetDefaults() {
        _state.value = DeviceControlsLabState(
            isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            controls = defaultControls,
            lastActionResult = "Reset to defaults",
            actionLogs = emptyList(),
        )
    }

    private fun updateControl(controlId: String, transform: (DeviceControlItem) -> DeviceControlItem) {
        _state.value = _state.value.copy(
            controls = _state.value.controls.map { item ->
                if (item.controlId == controlId) transform(item) else item
            },
        )
    }

    private fun appendLog(entry: String) {
        _state.value = _state.value.copy(
            lastActionResult = entry,
            actionLogs = (listOf(entry) + _state.value.actionLogs).take(30),
        )
    }

    private fun modeLabel(mode: Int): String = when (mode) {
        1 -> "Off"
        2 -> "Heat"
        3 -> "Cool"
        5 -> "Eco"
        else -> "Mode $mode"
    }
}
