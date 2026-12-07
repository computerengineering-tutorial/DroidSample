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
import com.example.droidsample.audiopro.DynamicsConfigSnapshot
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
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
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

/** Slider configuration descriptor for compact DSP parameter rendering. */
private data class DspSliderSpec(
    val label: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val valueText: String,
    val onChange: (Float) -> Unit,
)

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
    var favorTimeResolution by remember { mutableStateOf(engine.isTimeResolutionVariant()) }
    var configSnapshot by remember { mutableStateOf<DynamicsConfigSnapshot?>(null) }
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
                badge = { LabStatusBadge(statusBadge.first, statusBadge.second) },
            ) {
                LabBooleanRow("API 28+ Support", isEngineSupported)
                LabKeyValueRow("Synth Session ID", if (synthSessionId > 0) synthSessionId.toString() else "Not prepared", monospace = true)
                (engineState as? DynamicsEngineState.Active)?.config?.let { activeCfg ->
                    LabKeyValueRow(
                        label = "Active Stage Config",
                        value = "in=${"%.1f".format(activeCfg.inGainDb)}dB • Pre=${activeCfg.preEqBands.size} • MBC=${activeCfg.mbcBands.size} • Post=${activeCfg.postEqBands.size} • Lim=${activeCfg.limiterConfig.enabled}",
                        monospace = true,
                    )
                }
                LabSwitchRow(
                    title = "Favor Time Resolution Variant",
                    subtitle = if (favorTimeResolution) "VARIANT_FAVOR_TIME_RESOLUTION" else "VARIANT_FAVOR_FREQUENCY_RESOLUTION",
                    checked = favorTimeResolution,
                    enabled = isEngineSupported,
                    onCheckedChange = { checked ->
                        favorTimeResolution = checked
                        engine.setVariant(checked).onFailure { onActionFeedback(it.message ?: "Variant switch failed") }
                    },
                )
                LabSwitchRow(
                    title = "Enable DSP (Bypass/On)",
                    checked = isEnabled,
                    enabled = isActive,
                    onCheckedChange = { checked ->
                        engine.setEnabled(checked).onFailure { onActionFeedback(it.message ?: "Failed to toggle DSP") }
                    },
                )
                when (engineState) {
                    is DynamicsEngineState.Unsupported -> LabBanner(message = engineState.reason, tone = LabTone.ERROR)
                    is DynamicsEngineState.Error -> LabBanner(message = engineState.message, tone = LabTone.ERROR)
                    else -> Unit
                }
                val actions = buildList {
                    add(
                        LabAction(
                            label = if (isActive) "Re-attach to Synth" else "Attach to Synth Session",
                            style = LabActionStyle.FILLED,
                            enabled = isEngineSupported,
                            onClick = {
                                val targetSession = if (synthSessionId > 0) synthSessionId else (onPrepareSynthSession() ?: 0)
                                if (targetSession > 0) {
                                    engine.attachToSession(targetSession)
                                        .onSuccess { onActionFeedback("DynamicsProcessing attached to session $targetSession") }
                                        .onFailure { onActionFeedback(it.message ?: "Failed to attach DSP") }
                                } else {
                                    onActionFeedback("Could not obtain a valid AudioTrack session ID")
                                }
                            },
                        ),
                    )
                    if (isActive) add(LabAction("Release", { engine.release() }, style = LabActionStyle.OUTLINED))
                    if (isActive) {
                        add(
                            LabAction(
                                label = "Inspect Config",
                                style = LabActionStyle.TONAL,
                                onClick = {
                                    engine.inspectChannelConfig(0)
                                        .onSuccess { configSnapshot = it }
                                        .onFailure { onActionFeedback(it.message ?: "Inspect failed") }
                                },
                            ),
                        )
                        add(
                            LabAction(
                                label = "Sync Ch0",
                                style = LabActionStyle.OUTLINED,
                                onClick = {
                                    engine.syncChannelZeroExplicitly()
                                        .onSuccess { onActionFeedback(it) }
                                        .onFailure { onActionFeedback(it.message ?: "Sync failed") }
                                },
                            ),
                        )
                    }
                }
                LabActionRow(actions)
                configSnapshot?.let { snap ->
                    LabKeyValueList(
                        "Variant / Frame Dur" to "${snap.variant} / ${snap.preferredFrameDurationMs} ms",
                        "Ch0 Input Gain" to "${"%.1f".format(snap.channelInputGainDb)} dB",
                        "Band Counts (Pre/MBC/Post)" to "${snap.preEqBandCount} / ${snap.mbcBandCount} / ${snap.postEqBandCount}",
                        monospace = true,
                    )
                    LabBooleanList(
                        "PreEQ In Use (Ch0 Enabled)" to (snap.isPreEqInUse && snap.channelPreEqEnabled),
                        "MBC In Use (Ch0 Enabled)" to (snap.isMbcInUse && snap.channelMbcEnabled),
                        "PostEQ In Use (Ch0 Enabled)" to (snap.isPostEqInUse && snap.channelPostEqEnabled),
                        "Limiter In Use (Ch0 Enabled)" to (snap.isLimiterInUse && snap.channelLimiterEnabled),
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                }
            }
        }

        item {
            LabSectionCard("Presets & Input Gain", icon = Icons.Filled.Equalizer) {
                LabChipSelector<DynamicsPreset?>(
                    options = DynamicsPreset.entries,
                    selected = activePreset,
                    onSelect = { preset ->
                        preset?.let { sel ->
                            engine.applyPreset(sel)
                                .onSuccess { onActionFeedback("Applied ${sel.label} preset") }
                                .onFailure { onActionFeedback(it.message ?: "Preset failed") }
                        }
                    },
                    labelProvider = { it?.label.orEmpty() },
                )
                LabLabeledSlider(
                    label = "Input Gain",
                    value = stageConfig.inGainDb.coerceIn(-12f, 12f),
                    enabled = isActive,
                    onValueChange = { gain -> engine.setInputGainDb(gain).onFailure { onActionFeedback(it.message ?: "Failed to set input gain") } },
                    valueText = "${"%.1f".format(stageConfig.inGainDb)} dB",
                    valueRange = -12f..12f,
                )
            }
        }

        item {
            LabChipSelector(DspStageTab.entries, selectedStage, { selectedStage = it }, { it.label })
        }

        item {
            when (selectedStage) {
                DspStageTab.PRE_EQ -> EqStageSection("PreEQ (5-Band Parametric)", stageConfig.preEqBands, isActive) { i, g, en ->
                    engine.setPreEqBand(bandIndex = i, gainDb = g, enabled = en).onFailure { onActionFeedback(it.message ?: "PreEQ update failed") }
                }
                DspStageTab.MBC -> MbcStageSection(stageConfig.mbcBands, isActive) { i, r, t, pre, post, atk, rel, knee, gate, exp, en ->
                    engine.setMbcBand(
                        bandIndex = i,
                        ratio = r,
                        thresholdDb = t,
                        preGainDb = pre,
                        postGainDb = post,
                        enabled = en,
                        attackTimeMs = atk,
                        releaseTimeMs = rel,
                        kneeWidthDb = knee,
                        noiseGateThresholdDb = gate,
                        expanderRatio = exp,
                    ).onFailure { onActionFeedback(it.message ?: "MBC update failed") }
                }
                DspStageTab.POST_EQ -> EqStageSection("PostEQ (5-Band Parametric)", stageConfig.postEqBands, isActive) { i, g, en ->
                    engine.setPostEqBand(bandIndex = i, gainDb = g, enabled = en).onFailure { onActionFeedback(it.message ?: "PostEQ update failed") }
                }
                DspStageTab.LIMITER -> LimiterStageSection(stageConfig.limiterConfig, isActive) { t, r, post, link, atk, rel, en ->
                    engine.setLimiter(
                        thresholdDb = t,
                        ratio = r,
                        postGainDb = post,
                        enabled = en,
                        linkGroup = link,
                        attackTimeMs = atk,
                        releaseTimeMs = rel,
                    ).onFailure { onActionFeedback(it.message ?: "Limiter update failed") }
                }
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
                onCheckedChange = { onBandChanged(band.index, band.gainDb, it) },
            )
            LabLabeledSlider(
                label = "Gain",
                value = band.gainDb.coerceIn(-12f, 12f),
                enabled = isActive && band.enabled,
                onValueChange = { onBandChanged(band.index, it, null) },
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
    onBandChanged: (Int, Float?, Float?, Float?, Float?, Float?, Float?, Float?, Float?, Float?, Boolean?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.md)) {
        bands.forEach { band ->
            val specs = listOf(
                DspSliderSpec("Ratio", band.ratio, 1f..10f, "${"%.1f".format(band.ratio)}:1") { onBandChanged(band.index, it, null, null, null, null, null, null, null, null, null) },
                DspSliderSpec("Threshold", band.thresholdDb, -60f..0f, "${"%.1f".format(band.thresholdDb)} dB") { onBandChanged(band.index, null, it, null, null, null, null, null, null, null, null) },
                DspSliderSpec("Pre-Gain", band.preGainDb, -12f..12f, "${"%.1f".format(band.preGainDb)} dB") { onBandChanged(band.index, null, null, it, null, null, null, null, null, null, null) },
                DspSliderSpec("Post-Gain", band.postGainDb, -12f..12f, "${"%.1f".format(band.postGainDb)} dB") { onBandChanged(band.index, null, null, null, it, null, null, null, null, null, null) },
                DspSliderSpec("Attack", band.attackTimeMs, 1f..200f, "${"%.1f".format(band.attackTimeMs)} ms") { onBandChanged(band.index, null, null, null, null, it, null, null, null, null, null) },
                DspSliderSpec("Release", band.releaseTimeMs, 10f..1000f, "${"%.0f".format(band.releaseTimeMs)} ms") { onBandChanged(band.index, null, null, null, null, null, it, null, null, null, null) },
                DspSliderSpec("Knee Width", band.kneeWidthDb, 0f..24f, "${"%.1f".format(band.kneeWidthDb)} dB") { onBandChanged(band.index, null, null, null, null, null, null, it, null, null, null) },
                DspSliderSpec("Noise Gate", band.noiseGateThresholdDb, -90f..-20f, "${"%.0f".format(band.noiseGateThresholdDb)} dB") { onBandChanged(band.index, null, null, null, null, null, null, null, it, null, null) },
                DspSliderSpec("Expander Ratio", band.expanderRatio, 1f..10f, "${"%.1f".format(band.expanderRatio)}:1") { onBandChanged(band.index, null, null, null, null, null, null, null, null, it, null) },
            )
            LabCollapsibleSection(
                title = "MBC Band ${band.index + 1} (≤ ${band.cutoffFrequencyHz.roundToInt()} Hz)",
                initialExpanded = band.index == 0,
                badge = { LabStatusBadge(if (band.enabled) "ON" else "OFF", if (band.enabled) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabSwitchRow("Band Enabled", band.enabled, { onBandChanged(band.index, null, null, null, null, null, null, null, null, null, it) }, enabled = isActive)
                specs.forEach { s ->
                    LabLabeledSlider(s.label, s.value.coerceIn(s.range), s.onChange, s.valueText, valueRange = s.range, enabled = isActive && band.enabled)
                }
            }
        }
    }
}

/** Card displaying threshold, ratio, post-gain, link group, attack, release, and enable controls for the limiter stage. */
@Composable
private fun LimiterStageSection(
    limiter: LimiterConfig,
    isActive: Boolean,
    onLimiterChanged: (Float?, Float?, Float?, Int?, Float?, Float?, Boolean?) -> Unit,
) {
    val specs = listOf(
        DspSliderSpec("Threshold", limiter.thresholdDb, -24f..0f, "${"%.1f".format(limiter.thresholdDb)} dB") { onLimiterChanged(it, null, null, null, null, null, null) },
        DspSliderSpec("Ratio", limiter.ratio, 1f..20f, "${"%.1f".format(limiter.ratio)}:1") { onLimiterChanged(null, it, null, null, null, null, null) },
        DspSliderSpec("Post-Gain", limiter.postGainDb, -12f..12f, "${"%.1f".format(limiter.postGainDb)} dB") { onLimiterChanged(null, null, it, null, null, null, null) },
        DspSliderSpec("Attack", limiter.attackTimeMs, 0.5f..50f, "${"%.1f".format(limiter.attackTimeMs)} ms") { onLimiterChanged(null, null, null, null, it, null, null) },
        DspSliderSpec("Release", limiter.releaseTimeMs, 5f..500f, "${"%.0f".format(limiter.releaseTimeMs)} ms") { onLimiterChanged(null, null, null, null, null, it, null) },
    )
    LabSectionCard(
        title = "Output Limiter",
        badge = { LabStatusBadge(if (limiter.enabled) "ON" else "OFF", if (limiter.enabled) LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        LabSwitchRow("Limiter Enabled", limiter.enabled, { onLimiterChanged(null, null, null, null, null, null, it) }, enabled = isActive)
        LabKeyValueRow("Link Group", limiter.linkGroup.toString(), monospace = true)
        LabChipSelector(
            options = listOf(0, 1, 2),
            selected = limiter.linkGroup,
            onSelect = { onLimiterChanged(null, null, null, it, null, null, null) },
            labelProvider = { "Group $it" },
        )
        specs.forEach { s ->
            LabLabeledSlider(s.label, s.value.coerceIn(s.range), s.onChange, s.valueText, valueRange = s.range, enabled = isActive && limiter.enabled)
        }
    }
}
