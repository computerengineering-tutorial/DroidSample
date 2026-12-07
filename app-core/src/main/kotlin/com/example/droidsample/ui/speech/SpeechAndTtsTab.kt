package com.example.droidsample.ui.speech

import android.Manifest
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.speech.SpeechAndTtsManager
import com.example.droidsample.speech.SpeechAndTtsState
import com.example.droidsample.speech.SpeechLanguageModel
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import java.util.Locale

/**
 * Tab showcasing [android.speech.SpeechRecognizer] and [android.speech.tts.TextToSpeech].
 */
@Composable
fun SpeechAndTtsTab(
    manager: SpeechAndTtsManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by manager.state.collectAsState()
    var hasMicPermission by remember { mutableStateOf(manager.hasRecordAudioPermission()) }
    var ttsInputText by rememberSaveable {
        mutableStateOf("Hello from DroidSample! Testing Android TextToSpeech synthesis.")
    }

    val micPermissionState = rememberLabPermissionState(
        permissions = listOf(Manifest.permission.RECORD_AUDIO),
    ) { results ->
        val granted = results[Manifest.permission.RECORD_AUDIO] == true
        hasMicPermission = granted
        if (granted) {
            onShowMessage("Microphone permission granted")
            manager.startListening()
        } else {
            onShowMessage("RECORD_AUDIO permission denied")
        }
    }

    LabTabPage(modifier = modifier) {
        if (!hasMicPermission && !micPermissionState.allGranted) {
            item(key = "mic_permission_banner") {
                LabPermissionBanner(
                    state = micPermissionState,
                    title = "RECORD_AUDIO Permission Needed",
                    description = "Grant microphone access to stream speech into SpeechRecognizer.",
                    actionLabel = "Grant",
                )
            }
        }

        item(key = "speech_recognition") {
            SpeechRecognitionSection(
                state = state,
                hasMicPermission = hasMicPermission || micPermissionState.allGranted,
                onRequestPermission = { micPermissionState.launchRequest() },
                onStartListening = {
                    if (manager.hasRecordAudioPermission()) {
                        hasMicPermission = true
                        manager.startListening()
                    } else {
                        micPermissionState.launchRequest()
                    }
                },
                onStopListening = manager::stopListening,
                onCancelListening = manager::cancelListening,
                onToggleUseOnDevice = { manager.updateRecognitionConfig(useOnDevice = it) },
                onTogglePreferOffline = { manager.updateRecognitionConfig(preferOffline = it) },
                onTogglePartialResults = { manager.updateRecognitionConfig(partialResults = it) },
                onToggleFormatting = { manager.updateRecognitionConfig(enableFormatting = it) },
                onToggleLanguageDetection = { manager.updateRecognitionConfig(enableLanguageDetection = it) },
                onToggleLanguageSwitch = { manager.updateRecognitionConfig(enableLanguageSwitch = it) },
                onToggleSegmentedSession = { manager.updateRecognitionConfig(segmentedSession = it) },
                onToggleMaskOffensive = { manager.updateRecognitionConfig(maskOffensiveWords = it) },
                onSelectLanguageModel = { manager.updateRecognitionConfig(languageModel = it) },
                onCheckSupport = manager::checkOnDeviceSupport,
                onTriggerDownload = manager::triggerOnDeviceModelDownload,
                onInspectVoiceDetails = manager::inspectVoiceDetailsIntent,
            )
        }

        item(key = "tts") {
            TextToSpeechSection(
                state = state,
                inputText = ttsInputText,
                onInputTextChange = { ttsInputText = it },
                onSpeak = { manager.speak(ttsInputText) },
                onStopSpeaking = manager::stopSpeaking,
                onPitchChange = manager::updatePitch,
                onRateChange = manager::updateSpeechRate,
                onQueueModeChange = manager::updateQueueMode,
                onSelectLocale = manager::setTtsLocale,
                onInspectCapabilities = manager::inspectTtsCapabilities,
                onCycleVoice = manager::cycleTtsVoice,
                onApplyAudioAttributes = manager::applyTtsAudioAttributes,
                onPlaySilent = { manager.playSilentUtterance() },
                onPlayEarcon = manager::playEarconSample,
                onSynthesizeToFile = { manager.synthesizeToWavFile(ttsInputText) },
                onSelectEngine = manager::selectTtsEngine,
            )
        }

        item(key = "speech_event_log") {
            LabCollapsibleSection(
                title = "Speech & TTS Event Log",
                subtitle = "${state.eventLog.size} events",
                initialExpanded = false,
            ) {
                LabLogConsole(
                    title = "Events",
                    logs = state.eventLog,
                    onClear = manager::clearEventLog,
                )
            }
        }
    }
}

/** Interactive card for configuring and running `SpeechRecognizer` recognition sessions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeechRecognitionSection(
    state: SpeechAndTtsState,
    hasMicPermission: Boolean,
    onRequestPermission: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onCancelListening: () -> Unit,
    onToggleUseOnDevice: (Boolean) -> Unit,
    onTogglePreferOffline: (Boolean) -> Unit,
    onTogglePartialResults: (Boolean) -> Unit,
    onToggleFormatting: (Boolean) -> Unit,
    onToggleLanguageDetection: (Boolean) -> Unit,
    onToggleLanguageSwitch: (Boolean) -> Unit,
    onToggleSegmentedSession: (Boolean) -> Unit,
    onToggleMaskOffensive: (Boolean) -> Unit,
    onSelectLanguageModel: (SpeechLanguageModel) -> Unit,
    onCheckSupport: () -> Unit,
    onTriggerDownload: () -> Unit,
    onInspectVoiceDetails: () -> Unit,
) {
    LabSectionCard(
        title = "Speech Recognition",
        subtitle = "SpeechRecognizer",
        icon = Icons.Default.Mic,
        badge = {
            LabStatusBadge(
                text = if (state.isListening) "Listening" else state.speechStatus,
                tone = if (state.isListening) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            LabStatusBadge(
                text = "Standard: ${if (state.isRecognitionAvailable) "Available" else "Unavailable"}",
                tone = if (state.isRecognitionAvailable) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
            LabStatusBadge(
                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "On-Device: ${if (state.isOnDeviceAvailable) "Available" else "Unavailable"}"
                } else {
                    "On-Device: API 31+"
                },
                tone = if (state.isOnDeviceAvailable) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
            LabStatusBadge(
                text = "Mic: ${if (hasMicPermission) "Granted" else "Needed"}",
                tone = if (hasMicPermission) LabTone.SUCCESS else LabTone.WARNING,
            )
        }

        if (!hasMicPermission) {
            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Grant RECORD_AUDIO Permission",
                        onClick = onRequestPermission,
                        style = LabActionStyle.OUTLINED,
                    ),
                ),
            )
        }

        HorizontalDivider()

        LabSwitchRow(
            title = "Use On-Device Recognizer (API 31+)",
            checked = state.useOnDevice,
            enabled = state.isOnDeviceAvailable,
            onCheckedChange = onToggleUseOnDevice,
        )
        LabSwitchRow(
            title = "Prefer Offline (EXTRA_PREFER_OFFLINE)",
            checked = state.preferOffline,
            onCheckedChange = onTogglePreferOffline,
        )
        LabSwitchRow(
            title = "Partial Results (EXTRA_PARTIAL_RESULTS)",
            checked = state.partialResults,
            onCheckedChange = onTogglePartialResults,
        )
        LabSwitchRow(
            title = "Enable Formatting (API 33+)",
            checked = state.enableFormatting,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            onCheckedChange = onToggleFormatting,
        )
        LabSwitchRow(
            title = "Segmented Session (API 33+)",
            checked = state.segmentedSession,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            onCheckedChange = onToggleSegmentedSession,
        )
        LabSwitchRow(
            title = "Mask Offensive Words (API 33+)",
            checked = state.maskOffensiveWords,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            onCheckedChange = onToggleMaskOffensive,
        )
        LabSwitchRow(
            title = "Language Detection (API 34+)",
            checked = state.enableLanguageDetection,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            onCheckedChange = onToggleLanguageDetection,
        )
        LabSwitchRow(
            title = "Language Switch (API 34+)",
            checked = state.enableLanguageSwitch,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            onCheckedChange = onToggleLanguageSwitch,
        )

        Text(
            text = "Language Model",
            style = MaterialTheme.typography.labelLarge,
        )
        LabChipSelector(
            options = SpeechLanguageModel.entries,
            selected = state.languageModel,
            onSelect = onSelectLanguageModel,
            labelProvider = { it.label },
        )

        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Start Listening",
                    onClick = onStartListening,
                    icon = Icons.Default.Mic,
                    style = LabActionStyle.FILLED,
                    enabled = !state.isListening,
                ),
                LabAction(
                    label = "Stop",
                    onClick = onStopListening,
                    icon = Icons.Default.Stop,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.isListening,
                ),
                LabAction(
                    label = "Cancel",
                    onClick = onCancelListening,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.isListening,
                ),
            ),
        )

        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Check Support (API 33+)",
                    onClick = onCheckSupport,
                    style = LabActionStyle.TONAL,
                ),
                LabAction(
                    label = "Download Model",
                    onClick = onTriggerDownload,
                    icon = Icons.Default.Download,
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "Voice Details Intent",
                    onClick = onInspectVoiceDetails,
                    style = LabActionStyle.OUTLINED,
                ),
            ),
        )

        state.recognitionSupportSummary?.let { summary ->
            LabBanner(
                message = summary,
                tone = LabTone.INFO,
            )
        }
        state.voiceDetailsSummary?.let { details ->
            LabKeyValueRow(
                label = "Voice Details Intent",
                value = details,
                maxLines = 3,
            )
        }

        HorizontalDivider()

        LabKeyValueRow(
            label = "Status (max=${state.maxResults})",
            value = state.speechStatus,
            tone = if (state.isListening) LabTone.SUCCESS else null,
        )
        LabKeyValueRow(
            label = "Segmented Results",
            value = state.segmentResultsCount.toString(),
            monospace = true,
        )

        if (state.isListening) {
            val normalizedRms = ((state.rmsDb + 2f) / 12f).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { normalizedRms },
                modifier = Modifier.fillMaxWidth(),
            )
            LabKeyValueRow(
                label = "Input Level",
                value = "${String.format(Locale.US, "%.1f", state.rmsDb)} dB",
                monospace = true,
            )
        }

        if (state.partialText.isNotEmpty()) {
            LabBanner(
                title = "Partial Hypothesis",
                message = state.partialText,
                tone = LabTone.PRIMARY,
            )
        }

        state.lastSpeechError?.let { error ->
            LabBanner(
                title = "Recognition Error",
                message = error,
                tone = LabTone.ERROR,
            )
        }

        state.detectedLanguage?.let { lang ->
            LabKeyValueRow(label = "Detected Language", value = lang)
        }
        state.languageSwitchResult?.let { sw ->
            LabKeyValueRow(label = "Language Switch", value = sw, maxLines = 2)
        }
        if (state.alternativesCount > 0) {
            LabKeyValueRow(
                label = "Alternatives",
                value = "${state.alternativesCount} (${state.alternativeSpansSummary ?: "—"})",
                monospace = true,
            )
        }

        if (state.recognizedResults.isNotEmpty()) {
            Text(
                text = "Recognized Hypotheses",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            state.recognizedResults.forEachIndexed { index, hypothesis ->
                val confText = hypothesis.confidence?.let {
                    String.format(Locale.US, "%.0f%%", it * 100f)
                } ?: "—"
                LabKeyValueRow(
                    label = "#${index + 1} ($confText)",
                    value = hypothesis.text,
                    copyable = true,
                    maxLines = 4,
                )
            }
        }
    }
}

/** Interactive card for configuring and synthesizing speech with `TextToSpeech`. */
@Composable
private fun TextToSpeechSection(
    state: SpeechAndTtsState,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onPitchChange: (Float) -> Unit,
    onRateChange: (Float) -> Unit,
    onQueueModeChange: (Int) -> Unit,
    onSelectLocale: (Locale) -> Unit,
    onInspectCapabilities: () -> Unit,
    onCycleVoice: () -> Unit,
    onApplyAudioAttributes: (Boolean) -> Unit,
    onPlaySilent: () -> Unit,
    onPlayEarcon: () -> Unit,
    onSynthesizeToFile: () -> Unit,
    onSelectEngine: (String) -> Unit,
) {
    val sampleLocales = remember {
        listOf(
            Locale.US,
            Locale.UK,
            Locale.GERMANY,
            Locale.FRANCE,
            Locale.JAPAN,
        )
    }
    val queueModes = remember {
        listOf(
            TextToSpeech.QUEUE_FLUSH to "QUEUE_FLUSH",
            TextToSpeech.QUEUE_ADD to "QUEUE_ADD",
        )
    }

    LabSectionCard(
        title = "Text-to-Speech",
        subtitle = "TextToSpeech",
        icon = Icons.Default.RecordVoiceOver,
        badge = {
            LabStatusBadge(
                text = state.ttsStatus,
                tone = if (state.ttsInitialized) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabBooleanRow(
            label = "Speaking",
            enabled = state.isSpeaking,
            trueLabel = "Active",
            falseLabel = "Idle",
        )
        LabKeyValueRow(
            label = "Default Engine",
            value = state.defaultEngine ?: "Unknown",
            monospace = true,
        )
        LabKeyValueRow(
            label = "Active Locale",
            value = "${state.selectedLocaleTag} (${state.languageStatusLabel})",
        )
        LabMetricGrid(
            metrics = listOf(
                LabMetric("Engines", state.engines.size.toString(), tone = LabTone.PRIMARY),
                LabMetric("Voices", state.voicesCount.toString(), tone = LabTone.INFO),
                LabMetric("Locales", state.availableLocalesCount.toString(), tone = LabTone.NEUTRAL),
            ),
            columns = 3,
        )

        state.ttsCapabilitiesSummary?.let { caps ->
            LabKeyValueRow(
                label = "Capabilities",
                value = caps,
                maxLines = 4,
            )
        }
        state.ttsSynthesisInfo?.let { synth ->
            LabKeyValueRow(
                label = "Synthesis Telemetry",
                value = synth,
                monospace = true,
            )
        }
        state.ttsLastFilePath?.let { path ->
            LabKeyValueRow(
                label = "Last WAV Output",
                value = path,
                monospace = true,
                copyable = true,
                maxLines = 2,
            )
        }
        if (state.engines.isNotEmpty()) {
            state.engines.forEach { eng ->
                LabKeyValueRow(
                    label = eng.label,
                    value = eng.name,
                    monospace = true,
                )
            }
        }

        LabTextField(
            value = inputText,
            onValueChange = onInputTextChange,
            label = "Text to speak",
            singleLine = false,
        )

        LabLabeledSlider(
            label = "Pitch",
            value = state.pitch,
            onValueChange = onPitchChange,
            valueText = String.format(Locale.US, "%.2f", state.pitch),
            valueRange = 0.5f..2.0f,
        )
        LabLabeledSlider(
            label = "Speech Rate",
            value = state.speechRate,
            onValueChange = onRateChange,
            valueText = String.format(Locale.US, "%.2f", state.speechRate),
            valueRange = 0.5f..2.0f,
        )

        Text(
            text = "Queue Mode",
            style = MaterialTheme.typography.labelLarge,
        )
        LabChipSelector(
            options = queueModes.map { it.first },
            selected = state.queueMode,
            onSelect = onQueueModeChange,
            labelProvider = { mode -> queueModes.firstOrNull { it.first == mode }?.second ?: "$mode" },
        )

        Text(
            text = "Locale",
            style = MaterialTheme.typography.labelLarge,
        )
        LabChipSelector<Locale?>(
            options = sampleLocales,
            selected = sampleLocales.firstOrNull { it.toLanguageTag() == state.selectedLocaleTag },
            onSelect = { it?.let(onSelectLocale) },
            labelProvider = { it?.toLanguageTag().orEmpty() },
        )

        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Speak",
                    onClick = onSpeak,
                    icon = Icons.Default.PlayArrow,
                    style = LabActionStyle.FILLED,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "Stop",
                    onClick = onStopSpeaking,
                    icon = Icons.Default.Stop,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "To WAV File",
                    onClick = onSynthesizeToFile,
                    style = LabActionStyle.TONAL,
                    enabled = state.ttsInitialized,
                ),
            ),
        )

        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Cycle Voice",
                    onClick = onCycleVoice,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "Inspect Caps",
                    onClick = onInspectCapabilities,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "Silent 500ms",
                    onClick = onPlaySilent,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "Earcon Probe",
                    onClick = onPlayEarcon,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "Speech Attrs",
                    onClick = { onApplyAudioAttributes(true) },
                    style = LabActionStyle.TONAL,
                    enabled = state.ttsInitialized,
                ),
                LabAction(
                    label = "Probe Engine API",
                    onClick = { onSelectEngine(state.defaultEngine ?: "com.google.android.tts") },
                    style = LabActionStyle.OUTLINED,
                    enabled = state.ttsInitialized,
                ),
            ),
        )
    }
}
