package com.example.droidsample.ui.audiopro

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audiopro.DynamicsEngineState
import com.example.droidsample.audiopro.DynamicsPreset
import com.example.droidsample.audiopro.DynamicsProcessingEngine
import com.example.droidsample.audiopro.DynamicsStageConfig
import com.example.droidsample.audiopro.EqBandConfig
import com.example.droidsample.audiopro.LimiterConfig
import com.example.droidsample.audiopro.MbcBandConfig
import kotlin.math.roundToInt

/** Sub-tabs representing the configurable stages of the dynamics processing pipeline. */
private enum class DspStageTab(val label: String) {
    PRE_EQ("PreEQ"),
    MBC("MBC"),
    POST_EQ("PostEQ"),
    LIMITER("Limiter"),
}

/** Fallback tab displayed on devices below Android 9 where DynamicsProcessing is unsupported. */
@Composable
internal fun DynamicsUnsupportedTab(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "DynamicsProcessing Unavailable",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = "android.media.audiofx.DynamicsProcessing requires Android 9 (API 28) or higher. Current API level: ${Build.VERSION.SDK_INT}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** Tab for attaching, enabling, and tuning PreEQ, MBC, PostEQ, and Limiter DSP stages. */
@RequiresApi(Build.VERSION_CODES.P)
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DynamicsProcessingTab(
    engine: DynamicsProcessingEngine,
    engineState: DynamicsEngineState,
    stageConfig: DynamicsStageConfig,
    synthSessionId: Int,
    onPrepareSynthSession: () -> Int?,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedStage by remember { mutableStateOf(DspStageTab.PRE_EQ) }
    val isEngineSupported = remember { DynamicsProcessingEngine.isSupported() }
    val isActive = engineState is DynamicsEngineState.Active
    val isEnabled = (engineState as? DynamicsEngineState.Active)?.enabled ?: false
    val activePreset = (engineState as? DynamicsEngineState.Active)?.activePreset

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Status & Session Attachment Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (engineState) {
                                DynamicsEngineState.Idle -> "DSP Idle (Not Attached)"
                                is DynamicsEngineState.Active -> "Attached to Session ${engineState.audioSessionId}"
                                is DynamicsEngineState.Unsupported -> "DSP Unsupported"
                                is DynamicsEngineState.Error -> "DSP Error"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "API 28+ Support: ${if (isEngineSupported) "Supported" else "Unsupported"} | Synth Session ID: ${if (synthSessionId > 0) synthSessionId else "Not prepared"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Bypass/On", style = MaterialTheme.typography.labelMedium)
                        Switch(
                            checked = isEnabled,
                            enabled = isActive,
                            onCheckedChange = { checked ->
                                engine.setEnabled(checked).onFailure {
                                    onActionFeedback(it.message ?: "Failed to toggle DSP")
                                }
                            },
                        )
                    }
                }

                when (engineState) {
                    is DynamicsEngineState.Unsupported -> {
                        Text(
                            text = engineState.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    is DynamicsEngineState.Error -> {
                        Text(
                            text = engineState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    else -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        enabled = isEngineSupported,
                        onClick = {
                            val targetSession = if (synthSessionId > 0) {
                                synthSessionId
                            } else {
                                onPrepareSynthSession() ?: 0
                            }
                            if (targetSession > 0) {
                                engine.attachToSession(targetSession)
                                    .onSuccess {
                                        onActionFeedback("DynamicsProcessing attached to session $targetSession")
                                    }
                                    .onFailure {
                                        onActionFeedback(it.message ?: "Failed to attach DSP")
                                    }
                            } else {
                                onActionFeedback("Could not obtain a valid AudioTrack session ID")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isActive) "Re-attach to Synth" else "Attach to Synth Session")
                    }

                    if (isActive) {
                        OutlinedButton(onClick = { engine.release() }) {
                            Text("Release")
                        }
                    }
                }
            }
        }

        // Presets & Input Gain
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Presets & Input Gain",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DynamicsPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = activePreset == preset,
                            onClick = {
                                engine.applyPreset(preset)
                                    .onSuccess { onActionFeedback("Applied ${preset.label} preset") }
                                    .onFailure { onActionFeedback(it.message ?: "Preset failed") }
                            },
                            label = { Text(preset.label) },
                        )
                    }
                }

                Text(
                    text = "Input Gain: ${"%.1f".format(stageConfig.inGainDb)} dB",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = stageConfig.inGainDb.coerceIn(-12f, 12f),
                    enabled = isActive,
                    onValueChange = { gain ->
                        engine.setInputGainDb(gain).onFailure {
                            onActionFeedback(it.message ?: "Failed to set input gain")
                        }
                    },
                    valueRange = -12f..12f,
                )
            }
        }

        // Stage Selector
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DspStageTab.entries.forEachIndexed { index, stage ->
                SegmentedButton(
                    selected = selectedStage == stage,
                    onClick = { selectedStage = stage },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = DspStageTab.entries.size,
                    ),
                    label = { Text(stage.label) },
                )
            }
        }

        when (selectedStage) {
            DspStageTab.PRE_EQ -> EqStageSection(
                title = "PreEQ (5-Band Parametric)",
                bands = stageConfig.preEqBands,
                isActive = isActive,
                onBandChanged = { index, gain, enabled ->
                    engine.setPreEqBand(bandIndex = index, gainDb = gain, enabled = enabled)
                        .onFailure { onActionFeedback(it.message ?: "PreEQ update failed") }
                },
            )
            DspStageTab.MBC -> MbcStageSection(
                bands = stageConfig.mbcBands,
                isActive = isActive,
                onBandChanged = { index, ratio, threshold, preGain, postGain, enabled ->
                    engine.setMbcBand(
                        bandIndex = index,
                        ratio = ratio,
                        thresholdDb = threshold,
                        preGainDb = preGain,
                        postGainDb = postGain,
                        enabled = enabled,
                    ).onFailure { onActionFeedback(it.message ?: "MBC update failed") }
                },
            )
            DspStageTab.POST_EQ -> EqStageSection(
                title = "PostEQ (5-Band Parametric)",
                bands = stageConfig.postEqBands,
                isActive = isActive,
                onBandChanged = { index, gain, enabled ->
                    engine.setPostEqBand(bandIndex = index, gainDb = gain, enabled = enabled)
                        .onFailure { onActionFeedback(it.message ?: "PostEQ update failed") }
                },
            )
            DspStageTab.LIMITER -> LimiterStageSection(
                limiter = stageConfig.limiterConfig,
                isActive = isActive,
                onLimiterChanged = { threshold, ratio, postGain, enabled ->
                    engine.setLimiter(
                        thresholdDb = threshold,
                        ratio = ratio,
                        postGainDb = postGain,
                        enabled = enabled,
                    ).onFailure { onActionFeedback(it.message ?: "Limiter update failed") }
                },
            )
        }
    }
}

/** Card displaying gain and enable controls for an equalizer stage's [bands]. */
@Composable
private fun EqStageSection(
    title: String,
    bands: List<EqBandConfig>,
    isActive: Boolean,
    onBandChanged: (index: Int, gainDb: Float, enabled: Boolean?) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            bands.forEach { band ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Band ${band.index + 1} (${band.cutoffFrequencyHz.roundToInt()} Hz): ${"%.1f".format(band.gainDb)} dB",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = band.enabled,
                            enabled = isActive,
                            onCheckedChange = { enabled ->
                                onBandChanged(band.index, band.gainDb, enabled)
                            },
                        )
                    }
                    Slider(
                        value = band.gainDb.coerceIn(-12f, 12f),
                        enabled = isActive && band.enabled,
                        onValueChange = { gain ->
                            onBandChanged(band.index, gain, null)
                        },
                        valueRange = -12f..12f,
                    )
                }
            }
        }
    }
}

/** Section rendering per-band controls for the multi-band compressor stage. */
@Composable
private fun MbcStageSection(
    bands: List<MbcBandConfig>,
    isActive: Boolean,
    onBandChanged: (
        index: Int,
        ratio: Float?,
        thresholdDb: Float?,
        preGainDb: Float?,
        postGainDb: Float?,
        enabled: Boolean?,
    ) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        bands.forEach { band ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "MBC Band ${band.index + 1} (≤ ${band.cutoffFrequencyHz.roundToInt()} Hz)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Switch(
                            checked = band.enabled,
                            enabled = isActive,
                            onCheckedChange = { enabled ->
                                onBandChanged(band.index, null, null, null, null, enabled)
                            },
                        )
                    }

                    Text("Ratio: ${"%.1f".format(band.ratio)}:1", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = band.ratio.coerceIn(1f, 10f),
                        enabled = isActive && band.enabled,
                        onValueChange = { ratio ->
                            onBandChanged(band.index, ratio, null, null, null, null)
                        },
                        valueRange = 1f..10f,
                    )

                    Text("Threshold: ${"%.1f".format(band.thresholdDb)} dB", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = band.thresholdDb.coerceIn(-60f, 0f),
                        enabled = isActive && band.enabled,
                        onValueChange = { threshold ->
                            onBandChanged(band.index, null, threshold, null, null, null)
                        },
                        valueRange = -60f..0f,
                    )

                    Text("Pre-Gain: ${"%.1f".format(band.preGainDb)} dB", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = band.preGainDb.coerceIn(-12f, 12f),
                        enabled = isActive && band.enabled,
                        onValueChange = { preGain ->
                            onBandChanged(band.index, null, null, preGain, null, null)
                        },
                        valueRange = -12f..12f,
                    )

                    Text("Post-Gain: ${"%.1f".format(band.postGainDb)} dB", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = band.postGainDb.coerceIn(-12f, 12f),
                        enabled = isActive && band.enabled,
                        onValueChange = { postGain ->
                            onBandChanged(band.index, null, null, null, postGain, null)
                        },
                        valueRange = -12f..12f,
                    )
                }
            }
        }
    }
}

/** Card displaying threshold, ratio, post-gain, and enable controls for the limiter stage. */
@Composable
private fun LimiterStageSection(
    limiter: LimiterConfig,
    isActive: Boolean,
    onLimiterChanged: (
        thresholdDb: Float?,
        ratio: Float?,
        postGainDb: Float?,
        enabled: Boolean?,
    ) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Output Limiter",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Switch(
                    checked = limiter.enabled,
                    enabled = isActive,
                    onCheckedChange = { enabled ->
                        onLimiterChanged(null, null, null, enabled)
                    },
                )
            }

            Text("Threshold: ${"%.1f".format(limiter.thresholdDb)} dB", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = limiter.thresholdDb.coerceIn(-24f, 0f),
                enabled = isActive && limiter.enabled,
                onValueChange = { threshold ->
                    onLimiterChanged(threshold, null, null, null)
                },
                valueRange = -24f..0f,
            )

            Text("Ratio: ${"%.1f".format(limiter.ratio)}:1", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = limiter.ratio.coerceIn(1f, 20f),
                enabled = isActive && limiter.enabled,
                onValueChange = { ratio ->
                    onLimiterChanged(null, ratio, null, null)
                },
                valueRange = 1f..20f,
            )

            Text("Post-Gain: ${"%.1f".format(limiter.postGainDb)} dB", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = limiter.postGainDb.coerceIn(-12f, 12f),
                enabled = isActive && limiter.enabled,
                onValueChange = { postGain ->
                    onLimiterChanged(null, null, postGain, null)
                },
                valueRange = -12f..12f,
            )
        }
    }
}
