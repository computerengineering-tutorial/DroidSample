package com.example.droidsample.speech

import android.app.Person
import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.service.voice.VoiceInteractionService
import android.view.textclassifier.ConversationActions
import android.view.textclassifier.TextClassification
import android.view.textclassifier.TextClassificationContext
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextClassifier
import android.view.textclassifier.TextLanguage
import android.view.textclassifier.TextLinks
import android.view.textclassifier.TextSelection
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Aggregated result from [TextClassifier] classification, selection, link generation,
 * language detection, and conversation action suggestions.
 */
data class TextClassificationSummary(
    val inputText: String,
    val detectedEntities: List<String>,
    val suggestedActions: List<String>,
    val selectionRange: String,
    val generatedLinks: List<String>,
    val detectedLanguages: List<String>,
    val conversationReplies: List<String>
)

/**
 * Snapshot of an [AssistContent] payload built and inspected via [android.app.assist.AssistContent].
 */
data class AssistContentSnapshot(
    val intentUri: String,
    val webUri: String,
    val structuredData: String,
    val isAppProvidedIntent: Boolean,
    val isAppProvidedWebUri: Boolean,
    val sessionTransferSupported: Boolean,
    val appFunctionExtraKey: String
)

/**
 * Summary of an [AssistStructure] instance.
 */
data class AssistStructureSummary(
    val activityComponent: String,
    val windowNodeCount: Int,
    val isHomeActivity: Boolean,
    val acquisitionDurationMs: Long
)

/**
 * Capability probe for [VoiceInteractionService] and API 33+ [android.service.voice.VisibleActivityInfo].
 */
data class VoiceInteractionProbe(
    val serviceInterface: String,
    val serviceMetaData: String,
    val isSelfActiveVoiceService: Boolean,
    val supportsVisibleActivityInfo: Boolean
)

/**
 * Immutable UI state for [TextClassifierAndAssistLab].
 */
data class TextClassifierAndAssistState(
    val statusMessage: String = "Ready",
    val classificationSummary: TextClassificationSummary? = null,
    val assistContentSnapshot: AssistContentSnapshot? = null,
    val assistStructureSummary: AssistStructureSummary? = null,
    val voiceInteractionProbe: VoiceInteractionProbe? = null
)

/**
 * Wraps [TextClassificationManager] / [TextClassifier], [AssistContent], [AssistStructure],
 * and [VoiceInteractionService] capability probes.
 */
class TextClassifierAndAssistLab(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(TextClassifierAndAssistState())
    val state: StateFlow<TextClassifierAndAssistState> = _state.asStateFlow()

    /**
     * Runs [TextClassifier.classifyText], [TextClassifier.suggestSelection],
     * [TextClassifier.generateLinks], [TextClassifier.detectLanguage], and
     * [TextClassifier.suggestConversationActions] on [inputText].
     */
    fun analyzeText(inputText: String) {
        val text = inputText.trim()
        if (text.isEmpty()) {
            _state.update { it.copy(statusMessage = "Enter sample text to classify") }
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _state.update { it.copy(statusMessage = "TextClassificationManager requires API 26+") }
            return
        }

        _state.update { it.copy(statusMessage = "Analyzing text...") }
        scope.launch {
            try {
                val summary = runTextClassification(text)
                _state.update {
                    it.copy(
                        statusMessage = "Classification complete (${summary.detectedEntities.size} entities)",
                        classificationSummary = summary
                    )
                }
            } catch (ex: Exception) {
                _state.update { it.copy(statusMessage = "Classification error: ${ex.message}") }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun runTextClassification(text: String): TextClassificationSummary {
        val manager = appContext.getSystemService(TextClassificationManager::class.java)
        val classifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ctx = TextClassificationContext.Builder(
                appContext.packageName,
                TextClassifier.WIDGET_TYPE_EDITTEXT
            ).build()
            manager?.createTextClassificationSession(ctx) ?: manager?.textClassifier
        } else {
            manager?.textClassifier
        } ?: TextClassifier.NO_OP

        val endIdx = text.length.coerceAtMost(200)
        val localeList = LocaleList.getDefault()

        val classification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            classifier.classifyText(
                TextClassification.Request.Builder(text, 0, endIdx)
                    .setDefaultLocales(localeList)
                    .build()
            )
        } else {
            classifier.classifyText(text, 0, endIdx, localeList)
        }

        val entities = (0 until classification.entityCount).map { idx ->
            val entity = classification.getEntity(idx)
            val conf = classification.getConfidenceScore(entity)
            "$entity (${String.format(Locale.US, "%.0f%%", conf * 100f)})"
        }

        val actions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            classification.actions.map { it.title.toString() }
        } else {
            listOfNotNull(classification.label?.toString())
        }

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            classifier.suggestSelection(
                TextSelection.Request.Builder(text, 0, (endIdx / 2).coerceAtLeast(1))
                    .setDefaultLocales(localeList)
                    .setIncludeTextClassification(true)
                    .build()
            )
        } else {
            classifier.suggestSelection(text, 0, (endIdx / 2).coerceAtLeast(1), localeList)
        }
        val selectionRange = "${selection.selectionStartIndex}..${selection.selectionEndIndex}"

        val links = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val textLinks = classifier.generateLinks(
                TextLinks.Request.Builder(text)
                    .setDefaultLocales(localeList)
                    .build()
            )
            textLinks.links.map { link ->
                val spanText = text.substring(
                    link.start.coerceIn(0, text.length),
                    link.end.coerceIn(0, text.length)
                )
                val primaryType = if (link.entityCount > 0) link.getEntity(0) else "unknown"
                "$spanText -> $primaryType"
            }
        } else {
            emptyList()
        }

        val languages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val langResult = classifier.detectLanguage(TextLanguage.Request.Builder(text).build())
            (0 until langResult.localeHypothesisCount).map { idx ->
                val uLocale = langResult.getLocale(idx)
                val conf = langResult.getConfidenceScore(uLocale)
                "${uLocale.toLanguageTag()} (${String.format(Locale.US, "%.0f%%", conf * 100f)})"
            }
        } else {
            emptyList()
        }

        val replies = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val sender = Person.Builder().setName("User").build()
            val message = ConversationActions.Message.Builder(sender)
                .setText(text)
                .build()
            val convActions = classifier.suggestConversationActions(
                ConversationActions.Request.Builder(listOf(message))
                    .setMaxSuggestions(3)
                    .build()
            )
            convActions.conversationActions.map { action ->
                val reply = action.textReply?.toString()
                val title = action.action?.title?.toString()
                val label = reply ?: title ?: action.type
                "${action.type}: $label (${String.format(Locale.US, "%.0f%%", action.confidenceScore * 100f)})"
            }
        } else {
            emptyList()
        }

        return TextClassificationSummary(
            inputText = text,
            detectedEntities = entities,
            suggestedActions = actions,
            selectionRange = selectionRange,
            generatedLinks = links,
            detectedLanguages = languages,
            conversationReplies = replies
        )
    }

    /**
     * Builds an [AssistContent] and inspects an [AssistStructure] instance.
     */
    fun buildAndInspectAssistContent(webUrl: String, jsonLd: String) {
        val cleanUrl = webUrl.trim().ifEmpty { "https://developer.android.com/reference/android/app/assist/AssistContent" }
        val cleanJsonLd = jsonLd.trim().ifEmpty {
            """{"@context":"https://schema.org","@type":"Article","name":"DroidSample"}"""
        }

        val content = AssistContent().apply {
            intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
            webUri = Uri.parse(cleanUrl)
            structuredData = cleanJsonLd
            clipData = ClipData.newPlainText("AssistSample", cleanUrl)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                setSessionTransferUri(Uri.parse(cleanUrl))
            }
        }

        val appFunctionKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            AssistContent.EXTRA_APP_FUNCTION_DATA
        } else {
            "Requires API 36+ (EXTRA_APP_FUNCTION_DATA)"
        }

        val snapshot = AssistContentSnapshot(
            intentUri = content.intent?.toUri(0) ?: "None",
            webUri = content.webUri?.toString() ?: "None",
            structuredData = content.structuredData ?: "None",
            isAppProvidedIntent = content.isAppProvidedIntent,
            isAppProvidedWebUri = content.isAppProvidedWebUri,
            sessionTransferSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            appFunctionExtraKey = appFunctionKey
        )

        val structure = AssistStructure()
        val duration = (structure.acquisitionEndTime - structure.acquisitionStartTime).coerceAtLeast(0L)
        val structureSummary = AssistStructureSummary(
            activityComponent = structure.activityComponent?.flattenToShortString() ?: "None (synthetic)",
            windowNodeCount = structure.windowNodeCount,
            isHomeActivity = structure.isHomeActivity,
            acquisitionDurationMs = duration
        )

        _state.update {
            it.copy(
                statusMessage = "AssistContent & AssistStructure inspected",
                assistContentSnapshot = snapshot,
                assistStructureSummary = structureSummary
            )
        }
    }

    /**
     * Probes [VoiceInteractionService] constants, active service status, and API 33+ capabilities.
     */
    fun probeVoiceInteraction() {
        val probeComponent = ComponentName(appContext, "${appContext.packageName}.VoiceAssistantService")
        val isActive = VoiceInteractionService.isActiveService(appContext, probeComponent)
        val probe = VoiceInteractionProbe(
            serviceInterface = VoiceInteractionService.SERVICE_INTERFACE,
            serviceMetaData = VoiceInteractionService.SERVICE_META_DATA,
            isSelfActiveVoiceService = isActive,
            supportsVisibleActivityInfo = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
        _state.update {
            it.copy(
                statusMessage = "VoiceInteractionService probed (active=$isActive)",
                voiceInteractionProbe = probe
            )
        }
    }

    /**
     * Cancels pending background classification jobs.
     */
    fun release() {
        scope.cancel()
    }
}
