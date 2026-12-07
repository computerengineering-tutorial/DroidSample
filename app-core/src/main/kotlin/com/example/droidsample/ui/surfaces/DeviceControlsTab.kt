package com.example.droidsample.ui.surfaces

import android.os.Build
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.surfaces.DeviceControlItem
import com.example.droidsample.surfaces.DeviceControlTemplateType
import com.example.droidsample.surfaces.DeviceControlsLabRepository
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

private val HVAC_MODES = listOf(1 to "Off", 2 to "Heat", 3 to "Cool", 5 to "Eco")

/**
 * Interactive tab for testing Android 11+ (API 30+) [android.service.controls.ControlsProviderService]
 * templates (`Stateless`, `Toggle`, `Range`, `ToggleRange`, `Temperature`) and dispatching
 * simulated [android.service.controls.actions.ControlAction]s or `requestAddControl`.
 */
@Composable
internal fun DeviceControlsTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by DeviceControlsLabRepository.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        DeviceControlsLabRepository.refresh()
    }

    LabTabPage(modifier = modifier) {
        if (!state.isSupported || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            item {
                LabBanner(
                    title = "Android 11+ (API 30+) Required",
                    message = "ControlsProviderService requires API 30+. Simulated controls below remain interactive for template inspection.",
                    tone = LabTone.WARNING,
                )
            }
        }

        item {
            LabMetricCard(
                title = "Device Controls Service",
                columns = 3,
                metrics = listOf(
                    LabMetric("API 30+", if (state.isSupported) "Supported" else "Legacy", Icons.Default.DevicesOther, if (state.isSupported) LabTone.SUCCESS else LabTone.WARNING),
                    LabMetric("Controls", "${state.controls.size}", Icons.Default.Bolt, LabTone.PRIMARY),
                    LabMetric("Log Entries", "${state.actionLogs.size}", Icons.Default.Refresh, LabTone.INFO),
                ),
            )
        }

        item {
            LabSectionCard(title = "Service Controls & Actions", icon = Icons.Default.DevicesOther) {
                LabKeyValueList(
                    "Last Action Result" to state.lastActionResult,
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Reset Controls", {
                            DeviceControlsLabRepository.resetDefaults()
                            onShowMessage("Reset simulated Device Controls to defaults.")
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        items(state.controls, key = { it.controlId }) { control ->
            DeviceControlCard(
                control = control,
                onSuggestAdd = {
                    DeviceControlsLabRepository.requestAddSampleControl(context, control.controlId)
                        .onSuccess { ok ->
                            onShowMessage(
                                if (ok) "Requested system add for '${control.title}'."
                                else "requestAddControl requires Android 11+ (API 30+).",
                            )
                        }
                        .onFailure { onShowMessage("requestAddControl failed: ${it.message}") }
                },
            )
        }

        item {
            LabLogConsole(
                title = "ControlAction Dispatch Log",
                logs = state.actionLogs,
                onClear = { DeviceControlsLabRepository.resetDefaults() },
                emptyMessage = "Interact with any control above to dispatch ControlAction events.",
            )
        }
    }
}

/**
 * Interactive card rendering a single [DeviceControlItem] and its template-specific controls.
 */
@Composable
private fun DeviceControlCard(
    control: DeviceControlItem,
    onSuggestAdd: () -> Unit,
) {
    LabSectionCard(
        title = control.title,
        subtitle = "${control.subtitle} • ${control.structure} / ${control.zone}",
        icon = Icons.Default.DevicesOther,
        badge = { LabStatusBadge(control.templateType.label, tone = LabTone.INFO) },
    ) {
        LabKeyValueList(
            "Control ID" to control.controlId,
            "Device Type" to control.deviceTypeLabel,
            "Status Text" to control.statusText,
            "Range / Step" to "${control.minValue}..${control.maxValue} (step ${control.stepValue})",
            monospace = true,
        )
        LabBooleanRow(
            label = "Auth Required (PIN Challenge)",
            enabled = control.authRequired,
            trueLabel = "Required",
            falseLabel = "None",
        )

        when (control.templateType) {
            DeviceControlTemplateType.STATELESS -> {
                LabActionRow(
                    listOf(
                        LabAction("Run CommandAction", {
                            DeviceControlsLabRepository.simulateCommandAction(control.controlId)
                        }, Icons.Default.PlayArrow),
                    ),
                )
            }
            DeviceControlTemplateType.TOGGLE -> {
                LabSwitchRow(
                    title = "Toggle State",
                    checked = control.isChecked,
                    onCheckedChange = { checked ->
                        DeviceControlsLabRepository.simulateToggleAction(control.controlId, checked)
                    },
                )
            }
            DeviceControlTemplateType.RANGE -> {
                LabLabeledSlider(
                    label = "Level",
                    value = control.currentValue,
                    onValueChange = { value ->
                        DeviceControlsLabRepository.simulateFloatAction(control.controlId, value)
                    },
                    valueText = "${control.currentValue.toInt()}%",
                    valueRange = control.minValue..control.maxValue,
                )
            }
            DeviceControlTemplateType.TOGGLE_RANGE -> {
                LabSwitchRow(
                    title = "Power",
                    checked = control.isChecked,
                    onCheckedChange = { checked ->
                        DeviceControlsLabRepository.simulateToggleAction(control.controlId, checked)
                    },
                )
                LabLabeledSlider(
                    label = "Brightness",
                    value = control.currentValue,
                    onValueChange = { value ->
                        DeviceControlsLabRepository.simulateFloatAction(control.controlId, value)
                    },
                    valueText = "${control.currentValue.toInt()}%",
                    valueRange = control.minValue..control.maxValue,
                )
            }
            DeviceControlTemplateType.TEMPERATURE -> {
                LabChipSelector(
                    options = HVAC_MODES,
                    selected = HVAC_MODES.firstOrNull { it.first == control.currentMode } ?: HVAC_MODES[1],
                    onSelect = { modePair ->
                        DeviceControlsLabRepository.simulateModeAction(control.controlId, modePair.first)
                    },
                    labelProvider = { it.second },
                    scrollable = true,
                )
                LabLabeledSlider(
                    label = "Target Temp",
                    value = control.currentValue,
                    onValueChange = { value ->
                        DeviceControlsLabRepository.simulateFloatAction(control.controlId, value)
                    },
                    valueText = "${String.format(Locale.US, "%.1f", control.currentValue)}°C",
                    valueRange = control.minValue..control.maxValue,
                )
            }
        }

        LabActionRow(
            listOf(
                LabAction("Suggest Add (requestAddControl)", onSuggestAdd, Icons.Default.Add, LabActionStyle.OUTLINED),
            ),
        )
    }
}
