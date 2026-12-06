package com.example.droidsample.ui.speech

import android.Manifest
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.speech.SpeechAndTtsManager
import com.example.droidsample.speech.SpeechAndTtsState
import com.example.droidsample.speech.SpeechLanguageModel
import java.util.Locale

/**
 * Tab showcasing [android.speech.SpeechRecognizer] and [android.speech.tts.TextToSpeech].
 */
@Composable
fun SpeechAndTtsTab(
    manager: SpeechAndTtsManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by manager.state.collectAsState()
    var hasMicPermission by remember { mutableStateOf(manager.hasRecordAudioPermission()) }
    var ttsInputText by rememberSaveable {
        mutableStateOf("Hello from DroidSample! Testing Android TextToSpeech synthesis.")
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            onShowMessage("Microphone permission granted")
            manager.startListening()
        } else {
            onShowMessage("RECORD_AUDIO permission denied")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SpeechRecognitionSection(
            state = state,
            hasMicPermission = hasMicPermission,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onStartListening = {
                if (manager.hasRecordAudioPermission()) {
                    hasMicPermission = true
                    manager.startListening()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onStopListening = manager::stopListening,
            onCancelListening = manager::cancelListening,
            onToggleUseOnDevice = { manager.updateRecognitionConfig(useOnDevice = it) },
            onTogglePreferOffline = { manager.updateRecognitionConfig(preferOffline = it) },
            onTogglePartialResults = { manager.updateRecognitionConfig(partialResults = it) },
            onToggleFormatting = { manager.updateRecognitionConfig(enableFormatting = it) },
            onSelectLanguageModel = { manager.updateRecognitionConfig(languageModel = it) },
            onCheckSupport = manager::checkOnDeviceSupport,
            onTriggerDownload = manager::triggerOnDeviceModelDownload
        )

        TextToSpeechSection(
            state = state,
            inputText = ttsInputText,
            onInputTextChange = { ttsInputText = it },
            onSpeak = { manager.speak(ttsInputText) },
            onStopSpeaking = manager::stopSpeaking,
            onPitchChange = manager::updatePitch,
            onRateChange = manager::updateSpeechRate,
            onQueueModeChange = manager::updateQueueMode,
            onSelectLocale = manager::setTtsLocale
        )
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
    onSelectLanguageModel: (SpeechLanguageModel) -> Unit,
    onCheckSupport: () -> Unit,
    onTriggerDownload: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Speech Recognition (SpeechRecognizer)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusBadge(
                    label = "Standard: ${if (state.isRecognitionAvailable) "Available" else "Unavailable"}",
                    active = state.isRecognitionAvailable
                )
                StatusBadge(
                    label = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "On-Device: ${if (state.isOnDeviceAvailable) "Available" else "Unavailable"}"
                    } else {
                        "On-Device: API 31+"
                    },
                    active = state.isOnDeviceAvailable
                )
                StatusBadge(
                    label = "Mic: ${if (hasMicPermission) "Granted" else "Needed"}",
                    active = hasMicPermission
                )
            }

            if (!hasMicPermission) {
                OutlinedButton(onClick = onRequestPermission) {
                    Text("Grant RECORD_AUDIO Permission")
                }
            }

            HorizontalDivider()

            SwitchRow(
                title = "Use On-Device Recognizer (API 31+)",
                checked = state.useOnDevice,
                enabled = state.isOnDeviceAvailable,
                onCheckedChange = onToggleUseOnDevice
            )
            SwitchRow(
                title = "Prefer Offline (EXTRA_PREFER_OFFLINE)",
                checked = state.preferOffline,
                onCheckedChange = onTogglePreferOffline
            )
            SwitchRow(
                title = "Partial Results (EXTRA_PARTIAL_RESULTS)",
                checked = state.partialResults,
                onCheckedChange = onTogglePartialResults
            )
            SwitchRow(
                title = "Enable Formatting (API 33+)",
                checked = state.enableFormatting,
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                onCheckedChange = onToggleFormatting
            )

            Text(
                text = "Language Model",
                style = MaterialTheme.typography.labelLarge
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeechLanguageModel.entries.forEach { model ->
                    FilterChip(
                        selected = state.languageModel == model,
                        onClick = { onSelectLanguageModel(model) },
                        label = { Text(model.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStartListening,
                    enabled = !state.isListening,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Start Listening")
                }
                OutlinedButton(
                    onClick = onStopListening,
                    enabled = state.isListening
                ) {
                    Text("Stop")
                }
                OutlinedButton(
                    onClick = onCancelListening,
                    enabled = state.isListening
                ) {
                    Text("Cancel")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = onCheckSupport,
                    label = { Text("Check Support (API 33+)") }
                )
                AssistChip(
                    onClick = onTriggerDownload,
                    label = { Text("Download Model") }
                )
            }

            state.recognitionSupportSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            Text(
                text = "Status: ${state.speechStatus}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )

            if (state.isListening) {
                val normalizedRms = ((state.rmsDb + 2f) / 12f).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { normalizedRms },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Input level: ${String.format(Locale.US, "%.1f", state.rmsDb)} dB",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            if (state.partialText.isNotEmpty()) {
                Text(
                    text = "Partial: ${state.partialText}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            state.lastSpeechError?.let { error ->
                Text(
                    text = "Error: $error",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (state.detectedLanguage != null || state.alternativesCount > 0) {
                Text(
                    text = buildString {
                        state.detectedLanguage?.let { append("Detected Language: $it  ") }
                        if (state.alternativesCount > 0) {
                            append("Alternatives: ${state.alternativesCount}")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.recognizedResults.isNotEmpty()) {
                Text(
                    text = "Recognized Hypotheses",
                    style = MaterialTheme.typography.labelLarge
                )
                state.recognizedResults.forEachIndexed { index, hypothesis ->
                    val confText = hypothesis.confidence?.let {
                        " (${String.format(Locale.US, "%.0f%%", it * 100f)})"
                    }.orEmpty()
                    Text(
                        text = "${index + 1}. ${hypothesis.text}$confText",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

/** Interactive card for configuring and synthesizing speech with `TextToSpeech`. */
@OptIn(ExperimentalLayoutApi::class)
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
    onSelectLocale: (Locale) -> Unit
) {
    val sampleLocales = remember {
        listOf(
            Locale.US,
            Locale.UK,
            Locale.GERMANY,
            Locale.FRANCE,
            Locale.JAPAN
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Text-to-Speech (TextToSpeech)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Status: ${state.ttsStatus} | Speaking: ${state.isSpeaking}",
                style = MaterialTheme.typography.bodyMedium
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Engine & Voice Info",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "Default Engine: ${state.defaultEngine ?: "Unknown"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Installed Engines: ${state.engines.size} | Voices: ${state.voicesCount} | Locales: ${state.availableLocalesCount}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Active Locale: ${state.selectedLocaleTag} (${state.languageStatusLabel})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputTextChange,
                label = { Text("Text to speak") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4
            )

            Column {
                Text(
                    text = "Pitch: ${String.format(Locale.US, "%.2f", state.pitch)}",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = state.pitch,
                    onValueChange = onPitchChange,
                    valueRange = 0.5f..2.0f
                )
                Text(
                    text = "Speech Rate: ${String.format(Locale.US, "%.2f", state.speechRate)}",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = state.speechRate,
                    onValueChange = onRateChange,
                    valueRange = 0.5f..2.0f
                )
            }

            Text(
                text = "Queue Mode",
                style = MaterialTheme.typography.labelLarge
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.queueMode == TextToSpeech.QUEUE_FLUSH,
                    onClick = { onQueueModeChange(TextToSpeech.QUEUE_FLUSH) },
                    label = { Text("QUEUE_FLUSH") }
                )
                FilterChip(
                    selected = state.queueMode == TextToSpeech.QUEUE_ADD,
                    onClick = { onQueueModeChange(TextToSpeech.QUEUE_ADD) },
                    label = { Text("QUEUE_ADD") }
                )
            }

            Text(
                text = "Locale",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                sampleLocales.forEach { locale ->
                    FilterChip(
                        selected = state.selectedLocaleTag == locale.toLanguageTag(),
                        onClick = { onSelectLocale(locale) },
                        label = { Text(locale.toLanguageTag()) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSpeak,
                    enabled = state.ttsInitialized,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Speak")
                }
                OutlinedButton(
                    onClick = onStopSpeaking,
                    enabled = state.ttsInitialized
                ) {
                    Text("Stop")
                }
            }
        }
    }
}

/** Pill badge indicating an active or inactive speech/TTS status. */
@Composable
private fun StatusBadge(label: String, active: Boolean) {
    Surface(
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

/** Labeled toggle switch row for speech recognition options. */
@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}
