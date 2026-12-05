package com.example.droidsample.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
    val languageModel: SpeechLanguageModel = SpeechLanguageModel.FREE_FORM,
    val maxResults: Int = 5,
    val isListening: Boolean = false,
    val rmsDb: Float = 0f,
    val speechStatus: String = "Idle",
    val partialText: String = "",
    val recognizedResults: List<RecognizedHypothesis> = emptyList(),
    val detectedLanguage: String? = null,
    val alternativesCount: Int = 0,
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
    val languageStatusLabel: String = "Not checked"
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
        languageModel: SpeechLanguageModel = _state.value.languageModel
    ) {
        _state.update { current ->
            current.copy(
                useOnDevice = useOnDevice && current.isOnDeviceAvailable,
                preferOffline = preferOffline,
                partialResults = partialResults,
                enableFormatting = enableFormatting,
                languageModel = languageModel
            )
        }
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
                }

                override fun onError(error: Int) {
                    _state.update {
                        it.copy(recognitionSupportSummary = "Support check error: ${mapSpeechError(error)}")
                    }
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
        _state.update {
            it.copy(recognitionSupportSummary = "Model download triggered for ${Locale.getDefault().toLanguageTag()}")
        }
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
                lastSpeechError = null
            )
        }
        recognizer.startListening(buildRecognizerIntent())
    }

    /**
     * Stops listening and waits for final recognition results.
     */
    fun stopListening() {
        speechRecognizer?.stopListening()
        _state.update { it.copy(isListening = false, speechStatus = "Processing...") }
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
                }
            } else {
                _state.update {
                    it.copy(
                        ttsInitialized = false,
                        ttsStatus = "Initialization failed (code $status)"
                    )
                }
            }
        }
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
            _state.update { it.copy(ttsStatus = "Speak failed (TextToSpeech.ERROR)") }
        } else {
            _state.update { it.copy(isSpeaking = tts.isSpeaking || true, ttsStatus = "Queued utterance") }
        }
    }

    /**
     * Stops active [TextToSpeech] playback.
     */
    fun stopSpeaking() {
        textToSpeech?.stop()
        _state.update { it.copy(isSpeaking = false, ttsStatus = "Stopped") }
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
            }
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.update { it.copy(speechStatus = "Listening...", isListening = true) }
            }

            override fun onBeginningOfSpeech() {
                _state.update { it.copy(speechStatus = "Speech detected") }
            }

            override fun onRmsChanged(rmsdB: Float) {
                _state.update { it.copy(rmsDb = rmsdB) }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.update { it.copy(speechStatus = "Processing results...", isListening = false) }
            }

            override fun onError(error: Int) {
                _state.update {
                    it.copy(
                        isListening = false,
                        rmsDb = 0f,
                        speechStatus = "Error",
                        lastSpeechError = mapSpeechError(error)
                    )
                }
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
                val alternatives = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    results?.getParcelableArrayList(
                        SpeechRecognizer.RESULTS_ALTERNATIVES,
                        AlternativeSpans::class.java
                    )?.size ?: 0
                } else {
                    0
                }

                _state.update {
                    it.copy(
                        isListening = false,
                        rmsDb = 0f,
                        speechStatus = "Completed (${hypotheses.size} results)",
                        recognizedResults = hypotheses,
                        detectedLanguage = detectedLang,
                        alternativesCount = alternatives,
                        lastSpeechError = null
                    )
                }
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

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private fun configureTtsListener(tts: TextToSpeech) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = true, ttsStatus = "Speaking...") }
            }

            override fun onDone(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = false, ttsStatus = "Finished") }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = false, ttsStatus = "TTS error") }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _state.update { it.copy(isSpeaking = false, ttsStatus = "TTS error (code $errorCode)") }
            }
        })
    }

    private fun mapSpeechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO ($error)"
        SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT ($error)"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS ($error)"
        SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK ($error)"
        SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH ($error)"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY ($error)"
        SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER ($error)"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT ($error)"
        else -> "ERROR_UNKNOWN ($error)"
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
