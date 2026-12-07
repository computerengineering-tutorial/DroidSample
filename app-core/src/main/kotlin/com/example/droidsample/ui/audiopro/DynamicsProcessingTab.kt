package com.example.droidsample.ui.audiopro

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.audiopro.DynamicsEngineState
import com.example.droidsample.audiopro.DynamicsPreset
import com.example.droidsample.audiopro.DynamicsProcessingEngine
import com.example.droidsample.audiopro.DynamicsStageConfig
import com.example.droidsample.audiopro.EqBandConfig
import com.example.droidsample.audiopro.LimiterConfig
import com.example.droidsample.audiopro.MbcBandConfig
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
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
    LabScrollPage(modifier = modifier) {
        LabEmptyState(
            icon = Icons.Filled.Tune,
            title = "DynamicsProcessing Unavailable",
            subtitle = "android.media.audiofx.DynamicsProcessing requires Android 9 (API 28) or higher. Current API level: ${Build.VERSION.SDK_INT}.",
        )
    }
}

/** Tab for attaching, enabling, and tuning PreEQ, MBC, PostEQ, and Limiter DSP stages. */
@RequiresApi(Build.VERSION_CODES.P)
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

    val statusTitle = when (engineState) {
        DynamicsEngineState.Idle -> "DSP Idle (Not Attached)"
        is DynamicsEngineState.Active -> "Attached to Session ${engineState.audioSessionId}"
        is DynamicsEngineState.Unsupported -> "DSP Unsupported"
        is DynamicsEngineState.Error -> "DSP Error"
    }
    val statusBadge = when {
        engineState is DynamicsEngineState.Unsupported || engineState is DynamicsEngineState.Error -> "ERROR" to LabTone.ERROR
        isEnabled -> "ACTIVE" to LabTone.SUCCESS
        isActive -> "BYPASSED" to LabTone.WARNING
        else -> "IDLE" to LabTone.NEUTRAL
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = statusTitle,
                icon = Icons.Filled.Tune,
                tone = statusBadge.second,
                badge = {
                    LabStatusBadge(text = statusBadge.first, tone = statusBadge.second)
                },
            ) {
                LabBooleanRow(
                    label = "API 28+ Support",
                    enabled = isEngineSupported,
                )
                LabKeyValueRow(
                    label = "Synth Session ID",
                    value = if (synthSessionId > 0) synthSessionId.toString() else "Not prepared",
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Enable DSP (Bypass/On)",
                    checked = isEnabled,
                    enabled = isActive,
                    onCheckedChange = { checked ->
                        engine.setEnabled(checked).onFailure {
                            onActionFeedback(it.message ?: "Failed to toggle DSP")
                        }
                    },
                )

                when (engineState) {
                    is DynamicsEngineState.Unsupported -> LabBanner(
                        message = engineState.reason,
                        tone = LabTone.ERROR,
                    )
                    is DynamicsEngineState.Error -> LabBanner(
                        message = engineState.message,
                        tone = LabTone.ERROR,
                    )
                    else -> Unit
                }

                val attachLabel = if (isActive) "Re-attach to Synth" else "Attach to Synth Session"
                val actions = buildList {
                    add(
                        LabAction(
                            label = attachLabel,
                            style = LabActionStyle.FILLED,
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
                        ),
                    )
                    if (isActive) {
                        add(
                            LabAction(
                                label = "Release",
                                style = LabActionStyle.OUTLINED,
                                onClick = { engine.release() },
                            ),
                        )
                    }
                }
                LabActionRow(actions = actions)
            }
        }

        item {
            LabSectionCard(
                title = "Presets & Input Gain",
                icon = Icons.Filled.Equalizer,
            ) {
                LabChipSelector<DynamicsPreset?>(
                    options = DynamicsPreset.entries,
                    selected = activePreset,
                    onSelect = { preset ->
                        preset?.let { selectedPreset ->
                            engine.applyPreset(selectedPreset)
                                .onSuccess { onActionFeedback("Applied ${selectedPreset.label} preset") }
                                .onFailure { err -> onActionFeedback(err.message ?: "Preset failed") }
                        }
                    },
                    labelProvider = { it?.label.orEmpty() },
                )

                LabLabeledSlider(
                    label = "Input Gain",
                    value = stageConfig.inGainDb.coerceIn(-12f, 12f),
                    enabled = isActive,
                    onValueChange = { gain ->
                        engine.setInputGainDb(gain).onFailure {
                            onActionFeedback(it.message ?: "Failed to set input gain")
                        }
                    },
                    valueText = "${"%.1f".format(stageConfig.inGainDb)} dB",
                    valueRange = -12f..12f,
                )
            }
        }

        item {
            LabChipSelector(
                options = DspStageTab.entries,
                selected = selectedStage,
                onSelect = { selectedStage = it },
                labelProvider = { it.label },
            )
        }

        item {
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
}

/** Card displaying gain and enable controls for an equalizer stage's [bands]. */
@Composable
private fun EqStageSection(
    title: String,
    bands: List<EqBandConfig>,
    isActive: Boolean,
    onBandChanged: (index: Int, gainDb: Float, enabled: Boolean?) -> Unit,
) {
    LabSectionCard(title = title) {
        bands.forEachIndexed { idx, band ->
            if (idx > 0) HorizontalDivider()
            LabSwitchRow(
                title = "Band ${band.index + 1} (${band.cutoffFrequencyHz.roundToInt()} Hz)",
                checked = band.enabled,
                enabled = isActive,
                onCheckedChange = { enabled ->
                    onBandChanged(band.index, band.gainDb, enabled)
                },
            )
            LabLabeledSlider(
                label = "Gain",
                value = band.gainDb.coerceIn(-12f, 12f),
                enabled = isActive && band.enabled,
                onValueChange = { gain ->
                    onBandChanged(band.index, gain, null)
                },
                valueText = "${"%.1f".format(band.gainDb)} dB",
                valueRange = -12f..12f,
            )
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
    Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.md)) {
        bands.forEach { band ->
            LabCollapsibleSection(
                title = "MBC Band ${band.index + 1} (≤ ${band.cutoffFrequencyHz.roundToInt()} Hz)",
                initialExpanded = band.index == 0,
                badge = {
                    LabStatusBadge(
                        text = if (band.enabled) "ON" else "OFF",
                        tone = if (band.enabled) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabSwitchRow(
                    title = "Band Enabled",
                    checked = band.enabled,
                    enabled = isActive,
                    onCheckedChange = { enabled ->
                        onBandChanged(band.index, null, null, null, null, enabled)
                    },
                )
                LabLabeledSlider(
                    label = "Ratio",
                    value = band.ratio.coerceIn(1f, 10f),
                    enabled = isActive && band.enabled,
                    onValueChange = { ratio ->
                        onBandChanged(band.index, ratio, null, null, null, null)
                    },
                    valueText = "${"%.1f".format(band.ratio)}:1",
                    valueRange = 1f..10f,
                )
                LabLabeledSlider(
                    label = "Threshold",
                    value = band.thresholdDb.coerceIn(-60f, 0f),
                    enabled = isActive && band.enabled,
                    onValueChange = { threshold ->
                        onBandChanged(band.index, null, threshold, null, null, null)
                    },
                    valueText = "${"%.1f".format(band.thresholdDb)} dB",
                    valueRange = -60f..0f,
                )
                LabLabeledSlider(
                    label = "Pre-Gain",
                    value = band.preGainDb.coerceIn(-12f, 12f),
                    enabled = isActive && band.enabled,
                    onValueChange = { preGain ->
                        onBandChanged(band.index, null, null, preGain, null, null)
                    },
                    valueText = "${"%.1f".format(band.preGainDb)} dB",
                    valueRange = -12f..12f,
                )
                LabLabeledSlider(
                    label = "Post-Gain",
                    value = band.postGainDb.coerceIn(-12f, 12f),
                    enabled = isActive && band.enabled,
                    onValueChange = { postGain ->
                        onBandChanged(band.index, null, null, null, postGain, null)
                    },
                    valueText = "${"%.1f".format(band.postGainDb)} dB",
                    valueRange = -12f..12f,
                )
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
    LabSectionCard(
        title = "Output Limiter",
        badge = {
            LabStatusBadge(
                text = if (limiter.enabled) "ON" else "OFF",
                tone = if (limiter.enabled) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabSwitchRow(
            title = "Limiter Enabled",
            checked = limiter.enabled,
            enabled = isActive,
            onCheckedChange = { enabled ->
                onLimiterChanged(null, null, null, enabled)
            },
        )
        LabLabeledSlider(
            label = "Threshold",
            value = limiter.thresholdDb.coerceIn(-24f, 0f),
            enabled = isActive && limiter.enabled,
            onValueChange = { threshold ->
                onLimiterChanged(threshold, null, null, null)
            },
            valueText = "${"%.1f".format(limiter.thresholdDb)} dB",
            valueRange = -24f..0f,
        )
        LabLabeledSlider(
            label = "Ratio",
            value = limiter.ratio.coerceIn(1f, 20f),
            enabled = isActive && limiter.enabled,
            onValueChange = { ratio ->
                onLimiterChanged(null, ratio, null, null)
            },
            valueText = "${"%.1f".format(limiter.ratio)}:1",
            valueRange = 1f..20f,
        )
        LabLabeledSlider(
            label = "Post-Gain",
            value = limiter.postGainDb.coerceIn(-12f, 12f),
            enabled = isActive && limiter.enabled,
            onValueChange = { postGain ->
                onLimiterChanged(null, null, postGain, null)
            },
            valueText = "${"%.1f".format(limiter.postGainDb)} dB",
            valueRange = -12f..12f,
        )
    }
}
