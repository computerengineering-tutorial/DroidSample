package com.example.droidsample.ui.display

import android.app.Activity
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.display.PipAndMultiWindowController
import com.example.droidsample.display.PipConfigState

/**
 * Named aspect ratio preset for Picture-in-Picture configuration.
 */
private data class AspectRatioPreset(
    val label: String,
    val numerator: Int,
    val denominator: Int
)

private val ASPECT_RATIO_PRESETS = listOf(
    AspectRatioPreset("16:9", 16, 9),
    AspectRatioPreset("4:3", 4, 3),
    AspectRatioPreset("1:1", 1, 1),
    AspectRatioPreset("21:9", 21, 9),
    AspectRatioPreset("9:16", 9, 16)
)

/**
 * Interactive tab for configuring Picture-in-Picture parameters, [RemoteAction]s,
 * and inspecting Multi-Window state via [PipAndMultiWindowController].
 */
@Composable
internal fun PipMultiWindowTab(
    controller: PipAndMultiWindowController,
    activity: Activity?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pipState by controller.state.collectAsState()

    var numeratorText by remember { mutableStateOf(pipState.aspectRatioNumerator.toString()) }
    var denominatorText by remember { mutableStateOf(pipState.aspectRatioDenominator.toString()) }
    var autoEnterEnabled by remember { mutableStateOf(pipState.autoEnterEnabled) }
    var seamlessResizeEnabled by remember { mutableStateOf(pipState.seamlessResizeEnabled) }
    var includeRemoteAction by remember { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(controller, activity) {
        if (activity != null) {
            controller.refreshWindowModeState(activity)
        }
    }

    val parsedNumerator = numeratorText.toIntOrNull() ?: 0
    val parsedDenominator = denominatorText.toIntOrNull() ?: 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activity == null) {
            InfoBanner(
                message = "No host Activity found in Context. PiP and Multi-Window actions " +
                    "require an Activity."
            )
        } else if (!pipState.isPipSupported) {
            InfoBanner(
                message = "Picture-in-Picture is not supported on this device or Android " +
                    "version (requires API 26+ with FEATURE_PICTURE_IN_PICTURE)."
            )
        }

        // Live PiP & Multi-Window Status Card
        PipStatusCard(
            pipState = pipState,
            isPipSupportedDirect = controller.isPipSupported(),
            onRefresh = {
                if (activity != null) {
                    controller.refreshWindowModeState(activity)
                    actionFeedback = "Window mode state refreshed"
                } else {
                    actionFeedback = "Activity unavailable"
                }
            }
        )

        // Aspect Ratio & Flags Configuration Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "PiP Parameters",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "Aspect Ratio Presets",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ASPECT_RATIO_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = parsedNumerator == preset.numerator &&
                                parsedDenominator == preset.denominator,
                            onClick = {
                                numeratorText = preset.numerator.toString()
                                denominatorText = preset.denominator.toString()
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = numeratorText,
                        onValueChange = { numeratorText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Numerator") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = denominatorText,
                        onValueChange = { denominatorText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Denominator") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()

                SwitchRow(
                    title = "Auto-Enter PiP",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Automatically enter PiP when navigating home (API 31+)"
                    } else {
                        "Stored in params; system auto-enter requires Android 12 (API 31+)"
                    },
                    checked = autoEnterEnabled,
                    onCheckedChange = { autoEnterEnabled = it }
                )

                SwitchRow(
                    title = "Seamless Resize",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Smoothly resize content during PiP transitions (API 31+)"
                    } else {
                        "Stored in params; seamless resize requires Android 12 (API 31+)"
                    },
                    checked = seamlessResizeEnabled,
                    onCheckedChange = { seamlessResizeEnabled = it }
                )

                SwitchRow(
                    title = "Include Sample RemoteAction",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        "Attach a Play RemoteAction control to PiP overlay (API 26+)"
                    } else {
                        "RemoteAction requires Android 8.0 (API 26+)"
                    },
                    checked = includeRemoteAction,
                    onCheckedChange = { includeRemoteAction = it }
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (activity == null) {
                                actionFeedback = "Activity unavailable"
                                return@OutlinedButton
                            }
                            val result = applyPipParams(
                                controller = controller,
                                context = context,
                                activity = activity,
                                numerator = parsedNumerator,
                                denominator = parsedDenominator,
                                autoEnter = autoEnterEnabled,
                                seamlessResize = seamlessResizeEnabled,
                                includeAction = includeRemoteAction
                            )
                            actionFeedback = result.fold(
                                onSuccess = {
                                    "Updated PiP params (${it.aspectRatioNumerator}:${it.aspectRatioDenominator}, " +
                                        "actions=${it.actionsCount})"
                                },
                                onFailure = { it.message ?: "Failed to update PiP params" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Params")
                    }

                    Button(
                        onClick = {
                            if (activity == null) {
                                actionFeedback = "Activity unavailable"
                                return@Button
                            }
                            val result = enterPip(
                                controller = controller,
                                context = context,
                                activity = activity,
                                numerator = parsedNumerator,
                                denominator = parsedDenominator,
                                autoEnter = autoEnterEnabled,
                                seamlessResize = seamlessResizeEnabled,
                                includeAction = includeRemoteAction
                            )
                            actionFeedback = result.fold(
                                onSuccess = { "Entered Picture-in-Picture mode" },
                                onFailure = { it.message ?: "Could not enter Picture-in-Picture mode" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("Enter PiP")
                    }
                }
            }
        }

        if (pipState.lastError != null || actionFeedback != null) {
            val isError = pipState.lastError != null
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isError) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = pipState.lastError ?: actionFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        }
                    )
                }
            }
        }
    }
}

/**
 * Card summarizing current Picture-in-Picture support and configuration state.
 */
@Composable
private fun PipStatusCard(
    pipState: PipConfigState,
    isPipSupportedDirect: Boolean,
    onRefresh: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Window Mode Status",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                StatusBadge(
                    text = if (isPipSupportedDirect) "PiP Supported" else "PiP Unsupported",
                    highlighted = isPipSupportedDirect
                )
            }
            HorizontalDivider()
            MetricRow("In Picture-in-Picture", if (pipState.isInPipMode) "Yes" else "No")
            MetricRow("In Multi-Window", if (pipState.isInMultiWindowMode) "Yes" else "No")
            MetricRow(
                "Configured Aspect Ratio",
                "${pipState.aspectRatioNumerator}:${pipState.aspectRatioDenominator}"
            )
            MetricRow("Auto-Enter Enabled", if (pipState.autoEnterEnabled) "Yes" else "No")
            MetricRow("Seamless Resize", if (pipState.seamlessResizeEnabled) "Yes" else "No")
            MetricRow("RemoteActions Count", pipState.actionsCount.toString())

            OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text("Refresh Window Mode")
            }
        }
    }
}

/**
 * Labeled row with a title, subtitle, and toggle [Switch].
 */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

/**
 * Applies the selected aspect ratio, behavior flags, and optional action to PiP params.
 */
private fun applyPipParams(
    controller: PipAndMultiWindowController,
    context: Context,
    activity: Activity,
    numerator: Int,
    denominator: Int,
    autoEnter: Boolean,
    seamlessResize: Boolean,
    includeAction: Boolean
): Result<PipConfigState> {
    return if (includeAction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && controller.isPipSupported()) {
        val actions = listOf(createSampleRemoteAction(controller, context))
        controller.updatePipParamsApi26(
            activity = activity,
            aspectRatioNumerator = numerator,
            aspectRatioDenominator = denominator,
            autoEnterEnabled = autoEnter,
            seamlessResizeEnabled = seamlessResize,
            actions = actions
        )
    } else {
        controller.updatePipParams(
            activity = activity,
            aspectRatioNumerator = numerator,
            aspectRatioDenominator = denominator,
            autoEnterEnabled = autoEnter,
            seamlessResizeEnabled = seamlessResize
        )
    }
}

/**
 * Enters Picture-in-Picture mode using the configured aspect ratio, flags, and optional action.
 */
private fun enterPip(
    controller: PipAndMultiWindowController,
    context: Context,
    activity: Activity,
    numerator: Int,
    denominator: Int,
    autoEnter: Boolean,
    seamlessResize: Boolean,
    includeAction: Boolean
): Result<PipConfigState> {
    return if (includeAction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && controller.isPipSupported()) {
        val actions = listOf(createSampleRemoteAction(controller, context))
        controller.enterPipModeApi26(
            activity = activity,
            aspectRatioNumerator = numerator,
            aspectRatioDenominator = denominator,
            autoEnterEnabled = autoEnter,
            seamlessResizeEnabled = seamlessResize,
            actions = actions
        )
    } else {
        controller.enterPipMode(
            activity = activity,
            aspectRatioNumerator = numerator,
            aspectRatioDenominator = denominator,
            autoEnterEnabled = autoEnter,
            seamlessResizeEnabled = seamlessResize
        )
    }
}

/**
 * Builds a sample play [RemoteAction] backed by a broadcast [PendingIntent] for PiP controls.
 */
@RequiresApi(Build.VERSION_CODES.O)
private fun createSampleRemoteAction(
    controller: PipAndMultiWindowController,
    context: Context
): RemoteAction {
    val intent = Intent("com.example.droidsample.ACTION_PIP_SAMPLE").setPackage(context.packageName)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val icon = Icon.createWithResource(context, android.R.drawable.ic_media_play)
    return controller.buildRemoteAction(
        icon = icon,
        title = "Play",
        contentDescription = "Sample PiP Play Action",
        pendingIntent = pendingIntent
    )
}
