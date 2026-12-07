package com.example.droidsample.ui.audio

import android.media.audiofx.AudioEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.audio.AudioEffectsManager
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabDropdownSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays controls for attaching to an audio session and configuring hardware preprocessing
 * effects (AEC, NS, AGC), equalizer presets and bands, acoustic enhancements, and inspecting
 * available system DSP effects.
 */
@Composable
fun AudioEffectsView(
    effectsManager: AudioEffectsManager,
    activeAudioSessionId: Int = 0,
    modifier: Modifier = Modifier,
) {
    val state by effectsManager.effectsState.collectAsState()
    val sessionStatusCode = when {
        state.lastErrorMessage != null -> AudioEffect.ERROR
        state.attachedEffectsInfo.isNotEmpty() -> AudioEffect.SUCCESS
        else -> AudioEffect.ERROR_NO_INIT
    }
    val dynamicsStatus = if (state.isDynamicsProcessingAvailable) {
        if (state.isDynamicsProcessingEnabled) "Enabled" else "Ready"
    } else {
        "Unsupported"
    }

    LabTabPage(modifier = modifier) {
        item(key = "session_attachment") {
            LabSectionCard(
                title = "Audio Session Attachment",
                icon = Icons.Default.Tune,
                tone = if (state.lastErrorMessage != null) LabTone.ERROR else LabTone.PRIMARY,
                badge = {
                    LabStatusBadge(
                        text = AudioEffectsManager.formatEffectStatus(sessionStatusCode),
                        tone = when {
                            state.lastErrorMessage != null -> LabTone.ERROR
                            state.attachedEffectsInfo.isNotEmpty() -> LabTone.SUCCESS
                            else -> LabTone.NEUTRAL
                        },
                    )
                },
            ) {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Session", if (activeAudioSessionId > 0) "#$activeAudioSessionId" else "0 (Mix)", tone = LabTone.PRIMARY),
                        LabMetric("Attached", "${state.attachedEffectsInfo.size}", tone = if (state.attachedEffectsInfo.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                        LabMetric("EQ Control", if (state.hasEqualizerControl) "Granted" else "Inactive", tone = if (state.hasEqualizerControl) LabTone.SUCCESS else LabTone.NEUTRAL),
                        LabMetric("Dynamics", dynamicsStatus, tone = if (state.isDynamicsProcessingEnabled) LabTone.INFO else LabTone.NEUTRAL),
                    ),
                    columns = 2,
                )
                LabKeyValueList(
                    "Active Session" to if (activeAudioSessionId > 0) "#$activeAudioSessionId (PCM Recorder)" else "0 (Global Mix)",
                    "Dynamics Processing" to dynamicsStatus,
                    monospace = true,
                )
                state.lastErrorMessage?.let { LabBanner(title = "Last Effect Error", message = it, tone = LabTone.ERROR) }
                LabQuickActions(
                    "Attach Effects to Active Session ($activeAudioSessionId)" to { effectsManager.attachToSession(activeAudioSessionId) },
                    style = LabActionStyle.FILLED,
                )
            }
        }

        item(key = "preprocessing") {
            val toggles = listOf(
                Triple("Acoustic Echo Canceler (AEC)", state.isAecAvailable to state.isAecEnabled) { v: Boolean -> effectsManager.setAecEnabled(v) },
                Triple("Noise Suppressor (NS)", state.isNsAvailable to state.isNsEnabled) { v: Boolean -> effectsManager.setNsEnabled(v) },
                Triple("Automatic Gain Control (AGC)", state.isAgcAvailable to state.isAgcEnabled) { v: Boolean -> effectsManager.setAgcEnabled(v) },
            )
            LabSectionCard(title = "Hardware Capture Preprocessing", icon = Icons.Default.Mic) {
                toggles.forEach { (title, flags, onChange) ->
                    val (available, enabled) = flags
                    LabSwitchRow(
                        title = title,
                        subtitle = if (available) "Supported by hardware DSP" else "Not supported on device",
                        checked = enabled,
                        onCheckedChange = onChange,
                        enabled = available,
                    )
                }
            }
        }

        item(key = "equalizer") {
            LabSectionCard(title = "Equalizer Console", icon = Icons.Default.Equalizer) {
                LabBooleanList(
                    "Equalizer Available" to state.isEqualizerAvailable,
                    "Equalizer Enabled" to state.isEqualizerEnabled,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                if (state.equalizerPresets.isNotEmpty()) {
                    LabDropdownSelector(
                        label = "EQ Preset",
                        options = state.equalizerPresets.indices.toList(),
                        selected = state.currentPresetIndex.toInt(),
                        onSelect = { effectsManager.setEqualizerPreset(it.toShort()) },
                        labelProvider = { idx -> state.equalizerPresets.getOrNull(idx) ?: "Custom" },
                    )
                }
                val eqBands: List<AudioEffectsManager.EqualizerBandInfo> = state.equalizerBands
                eqBands.forEach { band: AudioEffectsManager.EqualizerBandInfo ->
                    val db = band.currentLevelMb / 100.0f
                    val dbText = "${if (db > 0) "+" else ""}${String.format(Locale.US, "%.1f", db)} dB"
                    LabLabeledSlider(
                        label = "${band.centerFreqHz} Hz (${band.minLevelMb}..${band.maxLevelMb} mB)",
                        value = band.currentLevelMb.toFloat(),
                        onValueChange = { effectsManager.setEqualizerBandLevel(band.bandIndex, it.toInt().toShort()) },
                        valueText = dbText,
                        valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                    )
                }
            }
        }

        item(key = "enhancements") {
            LabSectionCard(title = "Acoustic Enhancements", icon = Icons.Default.GraphicEq) {
                LabBooleanList(
                    "Bass Boost Enabled" to state.isBassBoostEnabled,
                    "Virtualizer Enabled" to state.isVirtualizerEnabled,
                    "Loudness Enhancer Enabled" to state.isLoudnessEnhancerEnabled,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabLabeledSlider("Bass Boost", state.bassBoostStrength.toFloat(), { effectsManager.setBassBoostStrength(it.toInt().toShort()) }, "${state.bassBoostStrength / 10}%", valueRange = 0f..1000f, enabled = state.isBassBoostAvailable)
                LabLabeledSlider("Virtualizer (Spatializer)", state.virtualizerStrength.toFloat(), { effectsManager.setVirtualizerStrength(it.toInt().toShort()) }, "${state.virtualizerStrength / 10}%", valueRange = 0f..1000f, enabled = state.isVirtualizerAvailable)
                LabLabeledSlider("Loudness Enhancer", state.loudnessGainMb.toFloat(), { effectsManager.setLoudnessGainMb(it.toInt()) }, "+${state.loudnessGainMb / 100} dB", valueRange = 0f..2000f, enabled = state.isLoudnessEnhancerAvailable)
                LabActionRow(
                    listOf(
                        LabAction("Run Effect Diagnostics", { effectsManager.runEffectsDiagnostics(false); Unit }, style = LabActionStyle.OUTLINED),
                        LabAction("Force Binaural", { effectsManager.runEffectsDiagnostics(true); Unit }, style = LabActionStyle.TONAL),
                    ),
                )
                if (state.diagnosticSummary.isNotBlank()) {
                    LabKeyValueRow("Diagnostics", state.diagnosticSummary, monospace = true, maxLines = 4)
                }
            }
        }

        item(key = "attached_runtime") {
            LabSectionCard(
                title = "Attached Runtime Info",
                badge = { LabStatusBadge(text = "${state.attachedEffectsInfo.size}", tone = if (state.attachedEffectsInfo.isNotEmpty()) LabTone.PRIMARY else LabTone.NEUTRAL) },
                headerAction = {
                    IconButton(onClick = { effectsManager.refreshAttachedEffectMetadata() }) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh attached effects")
                    }
                },
            ) {
                if (state.attachedEffectsInfo.isEmpty()) {
                    LabBanner(message = "No effects currently attached. Tap Attach Effects above.", tone = LabTone.INFO)
                } else {
                    state.attachedEffectsInfo.forEach { info ->
                        val runtimeStatusCode = if (info.hasControl) AudioEffect.SUCCESS else AudioEffect.ERROR_INVALID_OPERATION
                        Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Column(modifier = Modifier.padding(DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                                Text(text = "${info.descriptor.name} (ID: ${info.effectId})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                LabKeyValueRow("Status", AudioEffectsManager.formatEffectStatus(runtimeStatusCode), tone = if (info.hasControl) LabTone.SUCCESS else LabTone.WARNING)
                                LabBooleanList("Enabled" to info.enabled, "Has Control" to info.hasControl, trueLabel = "Yes", falseLabel = "No")
                                LabKeyValueList(
                                    "Category" to AudioEffectsManager.classifyEffectType(info.descriptor.type),
                                    "Mode" to AudioEffectsManager.classifyConnectMode(info.descriptor.connectMode),
                                    "Implementor" to info.descriptor.implementor,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "system_effects") {
            LabCollapsibleSection(
                title = "Discovered System Effects",
                badge = { LabStatusBadge(text = "${state.availableSystemEffects.size}", tone = LabTone.NEUTRAL) },
            ) {
                LabActionRow(listOf(LabAction("Rescan", { effectsManager.scanSystemEffects() }, Icons.Default.Refresh, LabActionStyle.OUTLINED)))
                state.availableSystemEffects.forEach { effect ->
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(modifier = Modifier.padding(DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                            Text(text = effect.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            LabKeyValueList(
                                "Category" to AudioEffectsManager.classifyEffectType(effect.type),
                                "Implementor" to effect.implementor,
                                "Connect Mode" to AudioEffectsManager.classifyConnectMode(effect.connectMode),
                            )
                            LabKeyValueRow("UUID", effect.uuid, monospace = true, copyable = true)
                        }
                    }
                }
            }
        }
    }
}
