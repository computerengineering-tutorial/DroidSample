package com.example.droidsample.ui.display

import android.app.Activity
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.example.droidsample.display.PipAndMultiWindowController
import com.example.droidsample.display.PipConfigState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Named aspect ratio preset for Picture-in-Picture configuration.
 */
private data class AspectRatioPreset(val label: String, val numerator: Int, val denominator: Int)

private val ASPECT_RATIO_PRESETS = listOf(
    AspectRatioPreset("16:9", 16, 9),
    AspectRatioPreset("4:3", 4, 3),
    AspectRatioPreset("1:1", 1, 1),
    AspectRatioPreset("21:9", 21, 9),
    AspectRatioPreset("9:16", 9, 16),
)

/**
 * Interactive tab for configuring Picture-in-Picture parameters, [RemoteAction]s,
 * [Rational] parsing, and inspecting Multi-Window state via [PipAndMultiWindowController].
 */
@Composable
internal fun PipMultiWindowTab(
    controller: PipAndMultiWindowController,
    activity: Activity?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pipState by controller.state.collectAsState()

    var numeratorText by remember { mutableStateOf(pipState.aspectRatioNumerator.toString()) }
    var denominatorText by remember { mutableStateOf(pipState.aspectRatioDenominator.toString()) }
    var titleText by remember { mutableStateOf(pipState.title) }
    var subtitleText by remember { mutableStateOf(pipState.subtitle) }
    var autoEnterEnabled by remember { mutableStateOf(pipState.autoEnterEnabled) }
    var seamlessResizeEnabled by remember { mutableStateOf(pipState.seamlessResizeEnabled) }
    var includeRemoteAction by remember { mutableStateOf(false) }
    var includeCloseAction by remember { mutableStateOf(false) }
    var useSourceRectHint by remember { mutableStateOf(false) }
    var rationalInput by remember { mutableStateOf("16/9") }
    var rationalOutput by remember { mutableStateOf(controller.inspectRational("16/9")) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(controller, activity) {
        if (activity != null) controller.refreshWindowModeState(activity)
    }

    val parsedNumerator = numeratorText.toIntOrNull() ?: 0
    val parsedDenominator = denominatorText.toIntOrNull() ?: 0
    val isPipSupportedDirect = controller.isPipSupported()

    fun runPip(enter: Boolean) {
        if (activity == null) {
            actionFeedback = "Activity unavailable"
            return
        }
        val result = executePipAction(
            controller = controller,
            context = context,
            activity = activity,
            enterMode = enter,
            numerator = parsedNumerator,
            denominator = parsedDenominator,
            autoEnter = autoEnterEnabled,
            seamlessResize = seamlessResizeEnabled,
            includeAction = includeRemoteAction,
            includeCloseAction = includeCloseAction,
            useSourceRectHint = useSourceRectHint,
            title = titleText,
            subtitle = subtitleText,
        )
        actionFeedback = result.fold(
            onSuccess = {
                if (enter) "Entered Picture-in-Picture mode"
                else "Updated PiP params (${it.aspectRatioNumerator}:${it.aspectRatioDenominator}, actions=${it.actionsCount})"
            },
            onFailure = { it.message ?: if (enter) "Could not enter Picture-in-Picture mode" else "Failed to update PiP params" },
        )
    }

    LabTabPage(modifier = modifier) {
        if (activity == null || !pipState.isPipSupported) {
            item {
                val msg = if (activity == null) {
                    "No host Activity found in Context. PiP and Multi-Window actions require an Activity."
                } else {
                    "Picture-in-Picture is not supported on this device or Android version (requires API 26+ with FEATURE_PICTURE_IN_PICTURE)."
                }
                LabBanner(message = msg, tone = LabTone.WARNING)
            }
        }

        item {
            LabMetricCard(
                title = "Window Mode Status",
                columns = 2,
                metrics = listOf(
                    LabMetric("PiP Support", if (isPipSupportedDirect) "Supported" else "Unsupported", Icons.Default.PictureInPictureAlt, if (isPipSupportedDirect) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("In PiP", if (pipState.isInPipMode) "Active" else "No", Icons.Default.PictureInPictureAlt, if (pipState.isInPipMode) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Multi-Window", if (pipState.isInMultiWindowMode) "Active" else "No", Icons.Default.Splitscreen, if (pipState.isInMultiWindowMode) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Aspect Ratio", "${pipState.aspectRatioNumerator}:${pipState.aspectRatioDenominator}", Icons.Default.AspectRatio, LabTone.PRIMARY),
                ),
            )
        }

        item {
            LabSectionCard(title = "PiP Parameters", icon = Icons.Default.Tune) {
                LabChipSelector(
                    options = ASPECT_RATIO_PRESETS.map<AspectRatioPreset, AspectRatioPreset?> { it },
                    selected = ASPECT_RATIO_PRESETS.find { it.numerator == parsedNumerator && it.denominator == parsedDenominator },
                    onSelect = { preset ->
                        if (preset != null) {
                            numeratorText = preset.numerator.toString()
                            denominatorText = preset.denominator.toString()
                        }
                    },
                    labelProvider = { it?.label.orEmpty() },
                    scrollable = true,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(numeratorText, { numeratorText = it.filter(Char::isDigit) }, "Numerator", keyboardType = KeyboardType.Number, monospace = true, modifier = Modifier.weight(1f))
                    LabTextField(denominatorText, { denominatorText = it.filter(Char::isDigit) }, "Denominator", keyboardType = KeyboardType.Number, monospace = true, modifier = Modifier.weight(1f))
                }
                LabTextField(titleText, { titleText = it }, "PiP Title (API 33+)")
                LabTextField(subtitleText, { subtitleText = it }, "PiP Subtitle (API 33+)")
                LabSwitchRow(
                    "Auto-Enter PiP",
                    autoEnterEnabled,
                    { autoEnterEnabled = it },
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Automatically enter PiP when navigating home (API 31+)" else "Stored in params; system auto-enter requires Android 12 (API 31+)",
                )
                LabSwitchRow(
                    "Seamless Resize",
                    seamlessResizeEnabled,
                    { seamlessResizeEnabled = it },
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Smoothly resize content during PiP transitions (API 31+)" else "Stored in params; seamless resize requires Android 12 (API 31+)",
                )
                LabSwitchRow(
                    "Include Sample RemoteAction",
                    includeRemoteAction,
                    { includeRemoteAction = it },
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "Attach a Play RemoteAction control to PiP overlay (API 26+)" else "RemoteAction requires Android 8.0 (API 26+)",
                )
                LabSwitchRow(
                    "Include Custom Close Action (API 33+)",
                    includeCloseAction,
                    { includeCloseAction = it },
                    subtitle = "Attach setCloseAction(RemoteAction) + setExpandedAspectRatio(16:9)",
                )
                LabSwitchRow(
                    "Attach SourceRectHint",
                    useSourceRectHint,
                    { useSourceRectHint = it },
                    subtitle = "Sets Rect(0, 0, 640, 360) via setSourceRectHint",
                )
                LabActionRow(
                    listOf(
                        LabAction("Apply Params", { runPip(enter = false) }, style = LabActionStyle.OUTLINED),
                        LabAction("Enter PiP", { runPip(enter = true) }, Icons.Default.PlayArrow),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Rational Parser & Inspector", icon = Icons.Default.AspectRatio) {
                LabTextField(
                    value = rationalInput,
                    onValueChange = { rationalInput = it },
                    label = "Rational Expression (e.g. 16/9, 4/3, NaN)",
                    monospace = true,
                )
                LabKeyValueList("Parsed Rational" to rationalOutput, monospace = true)
                LabQuickActions(
                    "Parse Rational" to { rationalOutput = controller.inspectRational(rationalInput) },
                    "16/9" to {
                        rationalInput = "16/9"
                        rationalOutput = controller.inspectRational("16/9")
                    },
                    "NaN" to {
                        rationalInput = "NaN"
                        rationalOutput = controller.inspectRational("NaN")
                    },
                    style = LabActionStyle.TONAL,
                )
            }
        }

        item {
            LabCollapsibleSection(title = "Window Mode Diagnostics", icon = Icons.Default.Refresh, initialExpanded = false) {
                LabBooleanList(
                    "Auto-Enter Enabled" to pipState.autoEnterEnabled,
                    "Seamless Resize" to pipState.seamlessResizeEnabled,
                    "Has Close Action" to pipState.hasCloseAction,
                    "Has SourceRectHint" to pipState.hasSourceRectHint,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "PiP Title" to pipState.title,
                    "PiP Subtitle" to pipState.subtitle,
                    "Expanded Aspect Ratio" to pipState.expandedAspectRatioLabel,
                    "Rational Summary" to pipState.rationalSummary,
                    "RemoteActions Count" to pipState.actionsCount.toString(),
                    monospace = true,
                )
                LabQuickActions(
                    "Refresh Window Mode" to {
                        if (activity != null) {
                            controller.refreshWindowModeState(activity)
                            actionFeedback = "Window mode state refreshed"
                        } else {
                            actionFeedback = "Activity unavailable"
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        if (pipState.lastError != null || actionFeedback != null) {
            item {
                val isError = pipState.lastError != null
                LabBanner(
                    message = pipState.lastError ?: actionFeedback.orEmpty(),
                    tone = if (isError) LabTone.ERROR else LabTone.INFO,
                )
            }
        }
    }
}

/**
 * Updates PiP params or enters Picture-in-Picture mode using the configured aspect ratio, flags, and optional actions.
 */
private fun executePipAction(
    controller: PipAndMultiWindowController,
    context: Context,
    activity: Activity,
    enterMode: Boolean,
    numerator: Int,
    denominator: Int,
    autoEnter: Boolean,
    seamlessResize: Boolean,
    includeAction: Boolean,
    includeCloseAction: Boolean,
    useSourceRectHint: Boolean,
    title: String,
    subtitle: String,
): Result<PipConfigState> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && controller.isPipSupported()) {
        val actions = if (includeAction) listOf(createSampleRemoteAction(controller, context, "Play")) else emptyList()
        val closeAction = if (includeCloseAction) createSampleRemoteAction(controller, context, "Close") else null
        val expanded = if (includeCloseAction) Rational(16, 9) else null
        val rectHint = if (useSourceRectHint) Rect(0, 0, 640, 360) else null
        return if (enterMode) {
            controller.enterPipModeApi26(
                activity = activity,
                aspectRatioNumerator = numerator,
                aspectRatioDenominator = denominator,
                autoEnterEnabled = autoEnter,
                seamlessResizeEnabled = seamlessResize,
                actions = actions,
                title = title,
                subtitle = subtitle,
                expandedAspectRatio = expanded,
                closeAction = closeAction,
                sourceRectHint = rectHint,
            )
        } else {
            controller.updatePipParamsApi26(
                activity = activity,
                aspectRatioNumerator = numerator,
                aspectRatioDenominator = denominator,
                autoEnterEnabled = autoEnter,
                seamlessResizeEnabled = seamlessResize,
                actions = actions,
                title = title,
                subtitle = subtitle,
                expandedAspectRatio = expanded,
                closeAction = closeAction,
                sourceRectHint = rectHint,
            )
        }
    }
    return if (enterMode) {
        controller.enterPipMode(activity, numerator, denominator, autoEnter, seamlessResize)
    } else {
        controller.updatePipParams(activity, numerator, denominator, autoEnter, seamlessResize)
    }
}

/**
 * Builds a sample [RemoteAction] backed by a broadcast [PendingIntent] for PiP controls.
 */
@RequiresApi(Build.VERSION_CODES.O)
private fun createSampleRemoteAction(
    controller: PipAndMultiWindowController,
    context: Context,
    label: String,
): RemoteAction {
    val intent = Intent("com.example.droidsample.ACTION_PIP_SAMPLE").setPackage(context.packageName)
    val pendingIntent = PendingIntent.getBroadcast(context, label.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val icon = Icon.createWithResource(context, android.R.drawable.ic_media_play)
    return controller.buildRemoteAction(icon = icon, title = label, contentDescription = "Sample PiP $label Action", pendingIntent = pendingIntent)
}
