package com.example.droidsample.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.speech.AlternativeSpans
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Language model options for [RecognizerIntent.EXTRA_LANGUAGE_MODEL].
 */
enum class SpeechLanguageModel(val label: String, val extraValue: String) {
    FREE_FORM("Free Form", RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
    WEB_SEARCH("Web Search", RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
}

/**
 * Single speech recognition hypothesis paired with an optional confidence score.
 */
data class RecognizedHypothesis(
    val text: String,
    val confidence: Float?
)

/**
 * Summary of an installed [TextToSpeech.EngineInfo].
 */
data class TtsEngineSummary(
    val name: String,
    val label: String
)

/**
 * Immutable UI state for [SpeechAndTtsManager].
 */
data class SpeechAndTtsState(
    val isRecognitionAvailable: Boolean = false,
    val isOnDeviceAvailable: Boolean = false,
    val useOnDevice: Boolean = false,
    val preferOffline: Boolean = false,
    val partialResults: Boolean = true,
    val enableFormatting: Boolean = true,
    val enableLanguageDetection: Boolean = false,
    val enableLanguageSwitch: Boolean = false,
    val segmentedSession: Boolean = false,
    val maskOffensiveWords: Boolean = true,
    val languageModel: SpeechLanguageModel = SpeechLanguageModel.FREE_FORM,
    val maxResults: Int = 5,
    val isListening: Boolean = false,
    val rmsDb: Float = 0f,
    val speechStatus: String = "Idle",
    val partialText: String = "",
    val recognizedResults: List<RecognizedHypothesis> = emptyList(),
    val detectedLanguage: String? = null,
    val languageSwitchResult: String? = null,
    val alternativesCount: Int = 0,
    val alternativeSpansSummary: String? = null,
    val segmentResultsCount: Int = 0,
    val voiceDetailsSummary: String? = null,
    val lastSpeechError: String? = null,
    val recognitionSupportSummary: String? = null,
    val ttsInitialized: Boolean = false,
    val ttsStatus: String = "Initializing TTS...",
    val isSpeaking: Boolean = false,
    val pitch: Float = 1.0f,
    val speechRate: Float = 1.0f,
    val queueMode: Int = TextToSpeech.QUEUE_FLUSH,
    val selectedLocaleTag: String = Locale.getDefault().toLanguageTag(),
    val defaultEngine: String? = null,
    val engines: List<TtsEngineSummary> = emptyList(),
    val availableLocalesCount: Int = 0,
    val voicesCount: Int = 0,
    val languageStatusLabel: String = "Not checked",
    val ttsSynthesisInfo: String? = null,
    val ttsCapabilitiesSummary: String? = null,
    val ttsLastFilePath: String? = null,
    val eventLog: List<String> = emptyList()
)

/**
 * Manages [SpeechRecognizer] (standard and on-device) and [TextToSpeech] lifecycle and state.
 */
class SpeechAndTtsManager(context: Context) {

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(SpeechAndTtsState())
    val state: StateFlow<SpeechAndTtsState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var voiceIndex: Int = 0

    init {
        refreshAvailability()
        initTts()
    }

    /**
     * Refreshes standard and on-device speech recognition availability.
     */
    fun refreshAvailability() {
        val standardAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)
        val onDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        } else {
            false
        }
        _state.update { current ->
            current.copy(
                isRecognitionAvailable = standardAvailable,
                isOnDeviceAvailable = onDeviceAvailable,
                useOnDevice = current.useOnDevice && onDeviceAvailable
            )
        }
    }

    /**
     * Returns true if [Manifest.permission.RECORD_AUDIO] is granted.
     */
    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Updates recognition configuration options.
     */
    fun updateRecognitionConfig(
        useOnDevice: Boolean = _state.value.useOnDevice,
        preferOffline: Boolean = _state.value.preferOffline,
        partialResults: Boolean = _state.value.partialResults,
        enableFormatting: Boolean = _state.value.enableFormatting,
        enableLanguageDetection: Boolean = _state.value.enableLanguageDetection,
        enableLanguageSwitch: Boolean = _state.value.enableLanguageSwitch,
        segmentedSession: Boolean = _state.value.segmentedSession,
        maskOffensiveWords: Boolean = _state.value.maskOffensiveWords,
        languageModel: SpeechLanguageModel = _state.value.languageModel
    ) {
        _state.update { current ->
            current.copy(
                useOnDevice = useOnDevice && current.isOnDeviceAvailable,
                preferOffline = preferOffline,
                partialResults = partialResults,
                enableFormatting = enableFormatting,
                enableLanguageDetection = enableLanguageDetection,
                enableLanguageSwitch = enableLanguageSwitch,
                segmentedSession = segmentedSession,
                maskOffensiveWords = maskOffensiveWords,
                languageModel = languageModel
            )
        }
    }

    /**
     * Probes [RecognizerIntent.getVoiceDetailsIntent] and summarizes the resolved intent.
     */
    fun inspectVoiceDetailsIntent() {
        val detailsIntent = RecognizerIntent.getVoiceDetailsIntent(appContext)
        val summary = if (detailsIntent == null) {
            "No voice details broadcast intent found on this device"
        } else {
            "Action=${detailsIntent.action}, Component=${detailsIntent.component?.flattenToShortString() ?: "implicit"}"
        }
        _state.update { it.copy(voiceDetailsSummary = summary) }
        appendLog("RecognizerIntent.getVoiceDetailsIntent -> $summary")
    }

    /**
     * Queries on-device recognition language support on Android 13 (API 33) and higher.
     */
    fun checkOnDeviceSupport() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _state.update {
                it.copy(recognitionSupportSummary = "checkRecognitionSupport requires API 33+")
            }
            return
        }
        val recognizer = ensureRecognizer(preferOnDevice = true)
        if (recognizer == null) {
            _state.update {
                it.copy(recognitionSupportSummary = "SpeechRecognizer unavailable on this device")
            }
            return
        }
        val intent = buildRecognizerIntent()
        recognizer.checkRecognitionSupport(
            intent,
            ContextCompat.getMainExecutor(appContext),
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    val summary = buildString {
                        append("Installed: ")
                        append(support.installedOnDeviceLanguages.ifEmpty { listOf("none") }.joinToString())
                        append(" | Pending: ")
                        append(support.pendingOnDeviceLanguages.ifEmpty { listOf("none") }.joinToString())
                        append(" | Supported: ")
                        append(support.supportedOnDeviceLanguages.take(5).ifEmpty { listOf("none") }.joinToString())
                        append(" | Online: ")
                        append(support.onlineLanguages.take(5).ifEmpty { listOf("none") }.joinToString())
                    }
                    _state.update { it.copy(recognitionSupportSummary = summary) }
                    appendLog("RecognitionSupport: $summary")
                }

                override fun onError(error: Int) {
                    val mapped = mapSpeechError(error)
                    _state.update {
                        it.copy(recognitionSupportSummary = "Support check error: $mapped")
                    }
                    appendLog("RecognitionSupport error: $mapped")
                }
            }
        )
    }

    /**
     * Triggers on-device recognition model download on Android 13 (API 33) and higher.
     */
    fun triggerOnDeviceModelDownload() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _state.update {
                it.copy(recognitionSupportSummary = "triggerModelDownload requires API 33+")
            }
            return
        }
        val recognizer = ensureRecognizer(preferOnDevice = true) ?: return
        recognizer.triggerModelDownload(buildRecognizerIntent())
        val tag = Locale.getDefault().toLanguageTag()
        _state.update {
            it.copy(recognitionSupportSummary = "Model download triggered for $tag")
        }
        appendLog("Triggered on-device model download for $tag")
    }

    /**
     * Starts listening for speech input using [SpeechRecognizer].
     */
    fun startListening() {
        if (!hasRecordAudioPermission()) {
            _state.update {
                it.copy(
                    lastSpeechError = "RECORD_AUDIO permission not granted",
                    speechStatus = "Permission required"
                )
            }
            return
        }

        val current = _state.value
        if (!current.isRecognitionAvailable && !current.isOnDeviceAvailable) {
            _state.update {
                it.copy(
                    lastSpeechError = "Speech recognition is not available on this device",
                    speechStatus = "Unavailable"
                )
            }
            return
        }

        val recognizer = ensureRecognizer(preferOnDevice = current.useOnDevice)
        if (recognizer == null) {
            _state.update {
                it.copy(
                    lastSpeechError = "Failed to create SpeechRecognizer",
                    speechStatus = "Error"
                )
            }
            return
        }

        _state.update {
            it.copy(
                isListening = true,
                speechStatus = "Starting...",
                partialText = "",
                segmentResultsCount = 0,
                lastSpeechError = null
            )
        }
        recognizer.startListening(buildRecognizerIntent())
        appendLog("SpeechRecognizer.startListening (onDevice=${current.useOnDevice})")
    }

    /**
     * Stops listening and waits for final recognition results.
     */
    fun stopListening() {
        speechRecognizer?.stopListening()
        _state.update { it.copy(isListening = false, speechStatus = "Processing...") }
        appendLog("SpeechRecognizer.stopListening")
    }

    /**
     * Cancels the active speech recognition session.
     */
    fun cancelListening() {
        speechRecognizer?.cancel()
        _state.update {
            it.copy(
                isListening = false,
                rmsDb = 0f,
                speechStatus = "Cancelled"
            )
        }
        appendLog("SpeechRecognizer.cancel")
    }

    /**
     * Initializes [TextToSpeech] and populates engine, voice, and language metadata.
     */
    fun initTts() {
        textToSpeech?.shutdown()
        textToSpeech = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val tts = textToSpeech
                if (tts != null) {
                    configureTtsListener(tts)
                    val defaultLocale = Locale.getDefault()
                    val langResult = tts.setLanguage(defaultLocale)
                    tts.setPitch(_state.value.pitch)
                    tts.setSpeechRate(_state.value.speechRate)

                    val engineList = tts.engines.orEmpty().map {
                        TtsEngineSummary(name = it.name, label = it.label)
                    }
                    val voicesSize = tts.voices?.size ?: 0
                    val localesSize = tts.availableLanguages?.size ?: 0

                    _state.update {
                        it.copy(
                            ttsInitialized = true,
                            ttsStatus = "Ready",
                            defaultEngine = tts.defaultEngine,
                            engines = engineList,
                            voicesCount = voicesSize,
                            availableLocalesCount = localesSize,
                            selectedLocaleTag = defaultLocale.toLanguageTag(),
                            languageStatusLabel = mapLanguageAvailability(langResult)
                        )
                    }
                    inspectTtsCapabilities()
                    appendLog("TTS initialized (engine=${tts.defaultEngine}, voices=$voicesSize)")
                }
            } else {
                _state.update {
                    it.copy(
                        ttsInitialized = false,
                        ttsStatus = "Initialization failed (code $status)"
                    )
                }
                appendLog("TTS init failed (code $status)")
            }
        }
    }

    /**
     * Inspects [TextToSpeech] voice, language, feature, and limit capabilities.
     */
    @Suppress("DEPRECATION")
    fun inspectTtsCapabilities() {
        val tts = textToSpeech ?: return
        val defaultVoiceName = tts.defaultVoice?.name ?: "none"
        val currentVoiceName = tts.voice?.name ?: "none"
        val defaultLang = tts.defaultLanguage?.toLanguageTag() ?: "none"
        val currentLang = tts.language?.toLanguageTag() ?: "none"
        val availCode = tts.isLanguageAvailable(Locale.getDefault())
        val features = tts.getFeatures(Locale.getDefault())?.joinToString().orEmpty().ifBlank { "none" }
        val maxInput = TextToSpeech.getMaxSpeechInputLength()
        val defaultsEnforced = tts.areDefaultsEnforced()

        val summary = "Voice=$currentVoiceName (Default=$defaultVoiceName) | " +
            "Lang=$currentLang (Default=$defaultLang, ${mapLanguageAvailability(availCode)}) | " +
            "MaxInput=$maxInput | DefaultsEnforced=$defaultsEnforced | Features=$features"
        _state.update { it.copy(ttsCapabilitiesSummary = summary) }
        appendLog("TTS Capabilities: $summary")
    }

    /**
     * Cycles through available [TextToSpeech.getVoices] and applies the next voice via [TextToSpeech.setVoice].
     */
    fun cycleTtsVoice() {
        val tts = textToSpeech ?: return
        val voices = tts.voices?.toList().orEmpty()
        if (voices.isEmpty()) {
            _state.update { it.copy(ttsStatus = "No TTS voices available") }
            return
        }
        voiceIndex = (voiceIndex + 1) % voices.size
        val nextVoice = voices[voiceIndex]
        val result = tts.setVoice(nextVoice)
        val label = if (result == TextToSpeech.SUCCESS) {
            "Voice set: ${nextVoice.name} (${nextVoice.locale.toLanguageTag()})"
        } else {
            "setVoice failed (${mapTtsError(result)})"
        }
        _state.update { it.copy(ttsStatus = label) }
        inspectTtsCapabilities()
    }

    /**
     * Applies [AudioAttributes] to the active [TextToSpeech] instance.
     */
    fun applyTtsAudioAttributes(speechContent: Boolean) {
        val tts = textToSpeech ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(
                if (speechContent) AudioAttributes.USAGE_ASSISTANT
                else AudioAttributes.USAGE_MEDIA
            )
            .setContentType(
                if (speechContent) AudioAttributes.CONTENT_TYPE_SPEECH
                else AudioAttributes.CONTENT_TYPE_MUSIC
            )
            .build()
        val result = tts.setAudioAttributes(attrs)
        val msg = if (result == TextToSpeech.SUCCESS) {
            "AudioAttributes applied (${if (speechContent) "ASSISTANT/SPEECH" else "MEDIA/MUSIC"})"
        } else {
            "setAudioAttributes failed (${mapTtsError(result)})"
        }
        _state.update { it.copy(ttsStatus = msg) }
        appendLog(msg)
    }

    /**
     * Speaks [text] using the configured pitch, speech rate, and queue mode.
     */
    fun speak(text: String) {
        val tts = textToSpeech
        if (tts == null || !_state.value.ttsInitialized) {
            _state.update { it.copy(ttsStatus = "TTS not ready") }
            return
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(ttsStatus = "Enter text to speak") }
            return
        }

        val utteranceId = UUID.randomUUID().toString()
        val result = tts.speak(trimmed, _state.value.queueMode, Bundle(), utteranceId)
        if (result == TextToSpeech.ERROR) {
            _state.update { it.copy(ttsStatus = "Speak failed (${mapTtsError(result)})") }
        } else {
            _state.update { it.copy(isSpeaking = tts.isSpeaking || true, ttsStatus = "Queued utterance") }
            appendLog("TTS speak queued ($utteranceId)")
        }
    }

    /**
     * Plays a 500ms silent utterance via [TextToSpeech.playSilentUtterance].
     */
    fun playSilentUtterance(durationMs: Long = 500L) {
        val tts = textToSpeech ?: return
        val utteranceId = "silent_${UUID.randomUUID()}"
        val res = tts.playSilentUtterance(durationMs, _state.value.queueMode, utteranceId)
        val msg = if (res == TextToSpeech.SUCCESS) {
            "Silent utterance queued (${durationMs}ms)"
        } else {
            "playSilentUtterance failed (${mapTtsError(res)})"
        }
        _state.update { it.copy(ttsStatus = msg) }
        appendLog(msg)
    }

    /**
     * Registers a sample earcon and speech mapping via [TextToSpeech.addEarcon] / [TextToSpeech.addSpeech]
     * and plays the earcon via [TextToSpeech.playEarcon].
     */
    fun playEarconSample() {
        val tts = textToSpeech ?: return
        val sampleFile = File(appContext.cacheDir, "tts_earcon_sample.wav")
        val earconTag = "[droidsample_earcon]"
        val addEarconRes = tts.addEarcon(earconTag, sampleFile)
        val addSpeechRes = tts.addSpeech("DroidSample", sampleFile)
        val playRes = tts.playEarcon(earconTag, _state.value.queueMode, Bundle(), "earcon_${UUID.randomUUID()}")
        val msg = "addEarcon=$addEarconRes, addSpeech=$addSpeechRes, playEarcon=$playRes"
        _state.update { it.copy(ttsStatus = msg) }
        appendLog("Earcon probe: $msg")
    }

    /**
     * Synthesizes [text] to a WAV file in the app cache directory using [TextToSpeech.synthesizeToFile].
     */
    fun synthesizeToWavFile(text: String) {
        val tts = textToSpeech
        if (tts == null || !_state.value.ttsInitialized) {
            _state.update { it.copy(ttsStatus = "TTS not ready") }
            return
        }
        val trimmed = text.trim().ifEmpty { "DroidSample file synthesis test." }
        val outFile = File(appContext.cacheDir, "tts_sample_${System.currentTimeMillis()}.wav")
        val utteranceId = "file_${UUID.randomUUID()}"
        val res = tts.synthesizeToFile(trimmed, Bundle(), outFile, utteranceId)
        if (res == TextToSpeech.SUCCESS) {
            _state.update {
                it.copy(
                    ttsLastFilePath = outFile.absolutePath,
                    ttsStatus = "Synthesizing to ${outFile.name}"
                )
            }
            appendLog("synthesizeToFile queued -> ${outFile.absolutePath}")
        } else {
            _state.update { it.copy(ttsStatus = "synthesizeToFile failed (${mapTtsError(res)})") }
        }
    }

    /**
     * Attempts to switch the active engine via [TextToSpeech.setEngineByPackageName] and probes
     * legacy [TextToSpeech.setOnUtteranceCompletedListener] before restoring [UtteranceProgressListener].
     */
    @Suppress("DEPRECATION")
    fun selectTtsEngine(packageName: String) {
        val tts = textToSpeech ?: return
        tts.setOnUtteranceCompletedListener { id ->
            appendLog("Legacy OnUtteranceCompletedListener: $id")
        }
        configureTtsListener(tts)
        val res = tts.setEngineByPackageName(packageName)
        val msg = "setEngineByPackageName($packageName) -> $res"
        _state.update { it.copy(ttsStatus = msg) }
        appendLog(msg)
    }

    /**
     * Stops active [TextToSpeech] playback.
     */
    fun stopSpeaking() {
        textToSpeech?.stop()
        _state.update { it.copy(isSpeaking = false, ttsStatus = "Stopped") }
        appendLog("TTS stopped")
    }

    /**
     * Updates TTS pitch in `[0.5f, 2.0f]`.
     */
    fun updatePitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        textToSpeech?.setPitch(clamped)
        _state.update { it.copy(pitch = clamped) }
    }

    /**
     * Updates TTS speech rate in `[0.5f, 2.0f]`.
     */
    fun updateSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        textToSpeech?.setSpeechRate(clamped)
        _state.update { it.copy(speechRate = clamped) }
    }

    /**
     * Updates TTS queue mode ([TextToSpeech.QUEUE_FLUSH] or [TextToSpeech.QUEUE_ADD]).
     */
    fun updateQueueMode(queueMode: Int) {
        _state.update { it.copy(queueMode = queueMode) }
    }

    /**
     * Sets the active [TextToSpeech] locale and updates availability status.
     */
    fun setTtsLocale(locale: Locale) {
        val tts = textToSpeech ?: return
        val result = tts.setLanguage(locale)
        _state.update {
            it.copy(
                selectedLocaleTag = locale.toLanguageTag(),
                languageStatusLabel = mapLanguageAvailability(result)
            )
        }
        inspectTtsCapabilities()
    }

    /**
     * Clears the recognition and TTS event log.
     */
    fun clearEventLog() {
        _state.update { it.copy(eventLog = emptyList()) }
    }

    /**
     * Releases [SpeechRecognizer] and [TextToSpeech] resources.
     */
    fun release() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }

    private fun ensureRecognizer(preferOnDevice: Boolean): SpeechRecognizer? {
        speechRecognizer?.destroy()
        val recognizer = if (preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        } else if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } else {
            null
        }
        recognizer?.setRecognitionListener(createRecognitionListener())
        speechRecognizer = recognizer
        return recognizer
    }

    private fun buildRecognizerIntent(): Intent {
        val current = _state.value
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, current.languageModel.extraValue)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, current.partialResults)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, current.preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, current.maxResults)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, current.enableFormatting)
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, current.segmentedSession)
                putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, current.maskOffensiveWords)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, current.enableLanguageDetection)
                if (current.enableLanguageSwitch) {
                    putExtra(
                        RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                        RecognizerIntent.LANGUAGE_SWITCH_BALANCED
                    )
                }
            }
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.update { it.copy(speechStatus = "Listening...", isListening = true) }
                appendLog("RecognitionListener.onReadyForSpeech")
            }

            override fun onBeginningOfSpeech() {
                _state.update { it.copy(speechStatus = "Speech detected") }
                appendLog("RecognitionListener.onBeginningOfSpeech")
            }

            override fun onRmsChanged(rmsdB: Float) {
                _state.update { it.copy(rmsDb = rmsdB) }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.update { it.copy(speechStatus = "Processing results...", isListening = false) }
                appendLog("RecognitionListener.onEndOfSpeech")
            }

            override fun onError(error: Int) {
                val mapped = mapSpeechError(error)
                _state.update {
                    it.copy(
                        isListening = false,
                        rmsDb = 0f,
                        speechStatus = "Error",
                        lastSpeechError = mapped
                    )
                }
                appendLog("RecognitionListener.onError: $mapped")
            }

            override fun onResults(results: Bundle?) {
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val hypotheses = texts.mapIndexed { index, text ->
                    val score = scores?.getOrNull(index)?.takeIf { it >= 0f }
                    RecognizedHypothesis(text = text, confidence = score)
                }
                val detectedLang = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    results?.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                } else {
                    null
                }
                val altSpans = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    results?.getParcelableArrayList(
                        SpeechRecognizer.RESULTS_ALTERNATIVES,
                        AlternativeSpans::class.java
                    ).orEmpty()
                } else {
                    emptyList()
                }
                val spansSummary = if (altSpans.isNotEmpty()) {
                    altSpans.joinToString("; ") { "spans=${it.spans.size}" }
                } else {
                    null
                }

                _state.update {
                    it.copy(
                        isListening = false,
                        rmsDb = 0f,
                        speechStatus = "Completed (${hypotheses.size} results)",
                        recognizedResults = hypotheses,
                        detectedLanguage = detectedLang,
                        alternativesCount = altSpans.size,
                        alternativeSpansSummary = spansSummary,
                        lastSpeechError = null
                    )
                }
                appendLog("RecognitionListener.onResults (${hypotheses.size} items, altSpans=${altSpans.size})")
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    _state.update { it.copy(partialText = partial) }
                }
            }

            override fun onSegmentResults(segmentResults: Bundle) {
                val segText = segmentResults
                    .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                val hasParts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    segmentResults.containsKey(SpeechRecognizer.RECOGNITION_PARTS)
                } else {
                    false
                }
                _state.update { it.copy(segmentResultsCount = it.segmentResultsCount + 1) }
                appendLog("RecognitionListener.onSegmentResults: '$segText' (parts=$hasParts)")
            }

            override fun onEndOfSegmentedSession() {
                _state.update { it.copy(speechStatus = "Segmented session ended", isListening = false) }
                appendLog("RecognitionListener.onEndOfSegmentedSession")
            }

            override fun onLanguageDetection(results: Bundle) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val lang = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                    val confidence = results.getInt(
                        SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL,
                        SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_UNKNOWN
                    )
                    val switchResult = results.getInt(
                        SpeechRecognizer.LANGUAGE_SWITCH_RESULT,
                        SpeechRecognizer.LANGUAGE_SWITCH_RESULT_NOT_ATTEMPTED
                    )
                    val topAlts = results.getStringArrayList(SpeechRecognizer.TOP_LOCALE_ALTERNATIVES)
                        ?.joinToString()
                        .orEmpty()
                    val summary = "conf=$confidence, switch=$switchResult, alts=[$topAlts]"
                    _state.update {
                        it.copy(
                            detectedLanguage = lang ?: it.detectedLanguage,
                            languageSwitchResult = summary
                        )
                    }
                    appendLog("RecognitionListener.onLanguageDetection: lang=$lang ($summary)")
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private fun configureTtsListener(tts: TextToSpeech) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = true, ttsStatus = "Speaking...") }
                appendLog("TTS.onStart($utteranceId)")
            }

            override fun onDone(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = false, ttsStatus = "Finished") }
                appendLog("TTS.onDone($utteranceId)")
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = false, ttsStatus = "TTS error") }
                appendLog("TTS.onError($utteranceId)")
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val mapped = mapTtsError(errorCode)
                _state.update { it.copy(isSpeaking = false, ttsStatus = "TTS error ($mapped)") }
                appendLog("TTS.onError($utteranceId, $mapped)")
            }

            override fun onBeginSynthesis(
                utteranceId: String?,
                sampleRateInHz: Int,
                audioFormat: Int,
                channelCount: Int
            ) {
                val info = "rate=${sampleRateInHz}Hz, fmt=$audioFormat, ch=$channelCount"
                _state.update { it.copy(ttsSynthesisInfo = info) }
                appendLog("TTS.onBeginSynthesis($utteranceId: $info)")
            }

            override fun onAudioAvailable(utteranceId: String?, audio: ByteArray?) {
                appendLog("TTS.onAudioAvailable($utteranceId: ${audio?.size ?: 0} bytes)")
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                _state.update {
                    it.copy(ttsSynthesisInfo = "range=[$start..$end], frame=$frame")
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                _state.update {
                    it.copy(
                        isSpeaking = false,
                        ttsStatus = if (interrupted) "Interrupted" else "Stopped"
                    )
                }
                appendLog("TTS.onStop($utteranceId, interrupted=$interrupted)")
            }
        })
    }

    private fun appendLog(entry: String) {
        _state.update { current ->
            current.copy(eventLog = (current.eventLog + entry).takeLast(60))
        }
    }

    private fun mapSpeechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO ($error)"
        SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT ($error)"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS ($error)"
        SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK ($error)"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT ($error)"
        SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH ($error)"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY ($error)"
        SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER ($error)"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT ($error)"
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "ERROR_SERVER_DISCONNECTED ($error)"
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "ERROR_TOO_MANY_REQUESTS ($error)"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "ERROR_LANGUAGE_NOT_SUPPORTED ($error)"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "ERROR_LANGUAGE_UNAVAILABLE ($error)"
        SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "ERROR_CANNOT_CHECK_SUPPORT ($error)"
        SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> "ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS ($error)"
        else -> "ERROR_UNKNOWN ($error)"
    }

    private fun mapTtsError(code: Int): String = when (code) {
        TextToSpeech.ERROR_INVALID_REQUEST -> "ERROR_INVALID_REQUEST ($code)"
        TextToSpeech.ERROR_NETWORK -> "ERROR_NETWORK ($code)"
        TextToSpeech.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT ($code)"
        TextToSpeech.ERROR_NOT_INSTALLED_YET -> "ERROR_NOT_INSTALLED_YET ($code)"
        TextToSpeech.ERROR_OUTPUT -> "ERROR_OUTPUT ($code)"
        TextToSpeech.ERROR_SERVICE -> "ERROR_SERVICE ($code)"
        TextToSpeech.ERROR_SYNTHESIS -> "ERROR_SYNTHESIS ($code)"
        TextToSpeech.STOPPED -> "STOPPED ($code)"
        else -> "Code ($code)"
    }

    private fun mapLanguageAvailability(code: Int): String = when (code) {
        TextToSpeech.LANG_AVAILABLE -> "LANG_AVAILABLE"
        TextToSpeech.LANG_COUNTRY_AVAILABLE -> "LANG_COUNTRY_AVAILABLE"
        TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE -> "LANG_COUNTRY_VAR_AVAILABLE"
        TextToSpeech.LANG_MISSING_DATA -> "LANG_MISSING_DATA"
        TextToSpeech.LANG_NOT_SUPPORTED -> "LANG_NOT_SUPPORTED"
        else -> "Status ($code)"
    }
}
