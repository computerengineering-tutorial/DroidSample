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
import android.os.Bundle
import android.os.LocaleList
import android.service.voice.VoiceInteractionService
import android.view.textclassifier.ConversationActions
import android.view.textclassifier.SelectionEvent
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
import java.time.ZonedDateTime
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
 *
 * @property serviceInterface Standard [VoiceInteractionService.SERVICE_INTERFACE] action string.
 * @property serviceMetaData Standard [VoiceInteractionService.SERVICE_META_DATA] key.
 * @property isSelfActiveVoiceService Whether the sample component is currently the active voice service.
 * @property supportsVisibleActivityInfo Whether API 33+ `VisibleActivityInfo` is supported.
 * @property supportedVoiceActions Actions returned by [VoiceInteractionService.onGetSupportedVoiceActions].
 * @property prepareSessionSummary Summary of [VoiceInteractionService.onPrepareToShowSession] callback.
 * @property uiHintsSummary Summary of [VoiceInteractionService.setUiHints] capability probe.
 */
data class VoiceInteractionProbe(
    val serviceInterface: String,
    val serviceMetaData: String,
    val isSelfActiveVoiceService: Boolean,
    val supportsVisibleActivityInfo: Boolean,
    val supportedVoiceActions: List<String> = emptyList(),
    val prepareSessionSummary: String = "Not probed",
    val uiHintsSummary: String = "Not probed",
)

/**
 * Snapshot of an interactive [TextClassifier] classification session lifecycle.
 *
 * @property isActive Whether a [TextClassifier] session is currently held open.
 * @property isDestroyed Whether [TextClassifier.isDestroyed] reports `true`.
 * @property widgetType Widget type passed to [TextClassificationContext.Builder].
 * @property eventsLogged Number of [SelectionEvent] instances sent via [TextClassifier.onSelectionEvent].
 * @property lastEventSummary Description of the most recent lifecycle or selection event.
 */
data class TextClassificationSessionSnapshot(
    val isActive: Boolean,
    val isDestroyed: Boolean,
    val widgetType: String,
    val eventsLogged: Int,
    val lastEventSummary: String,
)

/**
 * Immutable UI state for [TextClassifierAndAssistLab].
 *
 * @property statusMessage Current status message for display.
 * @property classificationSummary Latest [TextClassificationSummary] result.
 * @property sessionSnapshot Latest [TextClassificationSessionSnapshot] lifecycle state.
 * @property assistContentSnapshot Latest [AssistContentSnapshot] result.
 * @property assistStructureSummary Latest [AssistStructureSummary] result.
 * @property voiceInteractionProbe Latest [VoiceInteractionProbe] result.
 */
data class TextClassifierAndAssistState(
    val statusMessage: String = "Ready",
    val classificationSummary: TextClassificationSummary? = null,
    val sessionSnapshot: TextClassificationSessionSnapshot? = null,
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

    private var activeSession: TextClassifier? = null
    private var sessionEventsCount: Int = 0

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
            )
                .setWidgetVersion("1.0")
                .build()
            manager?.createTextClassificationSession(ctx) ?: manager?.textClassifier
        } else {
            manager?.textClassifier
        } ?: TextClassifier.NO_OP

        try {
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
                @Suppress("DEPRECATION")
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
                val linksBuilder = TextLinks.Request.Builder(text)
                    .setDefaultLocales(localeList)
                    .setExtras(Bundle().apply { putString("source", "DroidSample") })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    linksBuilder
                        .setEntityConfig(
                            TextClassifier.EntityConfig.Builder()
                                .setIncludedTypes(
                                    listOf(
                                        TextClassifier.TYPE_URL,
                                        TextClassifier.TYPE_EMAIL,
                                        TextClassifier.TYPE_PHONE,
                                        TextClassifier.TYPE_ADDRESS,
                                    )
                                )
                                .includeTypesFromTextClassifier(true)
                                .build()
                        )
                        .setReferenceTime(ZonedDateTime.now())
                }
                val textLinks = classifier.generateLinks(linksBuilder.build())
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
                    .setReferenceTime(ZonedDateTime.now())
                    .setExtras(Bundle().apply { putString("origin", "TextClassifierLab") })
                    .build()
                val convActions = classifier.suggestConversationActions(
                    ConversationActions.Request.Builder(listOf(message))
                        .setMaxSuggestions(3)
                        .setHints(listOf(ConversationActions.Request.HINT_FOR_NOTIFICATION))
                        .setExtras(Bundle().apply { putString("channel", "lab") })
                        .setTypeConfig(
                            TextClassifier.EntityConfig.Builder()
                                .setHints(listOf("reply"))
                                .build()
                        )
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
        } finally {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                classifier.destroy()
            }
        }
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
     * Creates a persistent [TextClassifier] session via [TextClassificationManager.createTextClassificationSession]
     * (API 28+) and emits an initial [SelectionEvent.createSelectionStartedEvent].
     */
    fun startClassificationSession() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.update { it.copy(statusMessage = "TextClassificationSession requires API 28+") }
            return
        }
        val manager = appContext.getSystemService(TextClassificationManager::class.java)
        val ctx = TextClassificationContext.Builder(
            appContext.packageName,
            TextClassifier.WIDGET_TYPE_EDITTEXT,
        )
            .setWidgetVersion("1.0")
            .build()
        activeSession?.destroy()
        val session = manager?.createTextClassificationSession(ctx) ?: TextClassifier.NO_OP
        activeSession = session
        session.onSelectionEvent(
            SelectionEvent.createSelectionStartedEvent(SelectionEvent.INVOCATION_MANUAL, 0)
        )
        sessionEventsCount = 1
        _state.update {
            it.copy(
                statusMessage = "TextClassificationSession started",
                sessionSnapshot = TextClassificationSessionSnapshot(
                    isActive = true,
                    isDestroyed = session.isDestroyed,
                    widgetType = ctx.widgetType,
                    eventsLogged = sessionEventsCount,
                    lastEventSummary = "EVENT_SELECTION_STARTED (index 0)",
                ),
            )
        }
    }

    /**
     * Logs a [SelectionEvent.createSelectionModifiedEvent] and [SelectionEvent.createSelectionActionEvent]
     * on the active [TextClassifier] session (API 28+).
     */
    fun recordSelectionEvent() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.update { it.copy(statusMessage = "SelectionEvent requires API 28+") }
            return
        }
        val session = activeSession
        if (session == null || session.isDestroyed) {
            _state.update { it.copy(statusMessage = "Start a TextClassificationSession first") }
            return
        }
        session.onSelectionEvent(SelectionEvent.createSelectionModifiedEvent(0, 12))
        session.onSelectionEvent(
            SelectionEvent.createSelectionActionEvent(0, 12, SelectionEvent.ACTION_COPY)
        )
        sessionEventsCount += 2
        _state.update {
            it.copy(
                statusMessage = "Recorded selection modified & ACTION_COPY events",
                sessionSnapshot = TextClassificationSessionSnapshot(
                    isActive = !session.isDestroyed,
                    isDestroyed = session.isDestroyed,
                    widgetType = TextClassifier.WIDGET_TYPE_EDITTEXT,
                    eventsLogged = sessionEventsCount,
                    lastEventSummary = "EVENT_SELECTION_MODIFIED + ACTION_COPY",
                ),
            )
        }
    }

    /**
     * Destroys the active [TextClassifier] session via [TextClassifier.destroy] (API 28+).
     */
    fun destroyClassificationSession() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.update { it.copy(statusMessage = "TextClassificationSession requires API 28+") }
            return
        }
        val session = activeSession
        if (session == null) {
            _state.update { it.copy(statusMessage = "No active TextClassificationSession") }
            return
        }
        session.destroy()
        val destroyed = session.isDestroyed
        activeSession = null
        _state.update {
            it.copy(
                statusMessage = "TextClassificationSession destroyed (isDestroyed=$destroyed)",
                sessionSnapshot = TextClassificationSessionSnapshot(
                    isActive = false,
                    isDestroyed = destroyed,
                    widgetType = TextClassifier.WIDGET_TYPE_EDITTEXT,
                    eventsLogged = sessionEventsCount,
                    lastEventSummary = "Session destroyed",
                ),
            )
        }
    }

    /**
     * Probes [VoiceInteractionService] constants, active service status,
     * [VoiceInteractionService.onGetSupportedVoiceActions], [VoiceInteractionService.onPrepareToShowSession],
     * [VoiceInteractionService.setUiHints], and API 33+ capabilities.
     */
    fun probeVoiceInteraction() {
        val probeComponent = ComponentName(appContext, "${appContext.packageName}.VoiceAssistantService")
        val isActive = VoiceInteractionService.isActiveService(appContext, probeComponent)
        val serviceProbe = SampleVoiceInteractionService()

        val supportedActions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            serviceProbe.onGetSupportedVoiceActions(
                setOf(
                    "actions.intent.OPEN_APP_FEATURE",
                    "actions.intent.CREATE_MESSAGE",
                    "actions.intent.UNSUPPORTED_DEMO",
                )
            ).sorted()
        } else {
            listOf("Requires API 29+")
        }

        val prepareSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val args = Bundle().apply {
                putString("query", "Summarize recent notifications")
                putInt("source", 1)
            }
            serviceProbe.onPrepareToShowSession(args, 0)
            serviceProbe.lastPrepareSummary
        } else {
            "Requires API 29+"
        }

        val uiHintsSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val hints = Bundle().apply {
                putBoolean("android.service.voice.SHOW_SESSION_UI", true)
                putString("theme", "material3")
            }
            val result = runCatching { serviceProbe.setUiHints(hints) }
            if (result.isSuccess) {
                "setUiHints(Bundle[2]) applied"
            } else {
                "setUiHints(Bundle[2]) requires bound system service (${result.exceptionOrNull()?.javaClass?.simpleName})"
            }
        } else {
            "Requires API 30+"
        }

        val probe = VoiceInteractionProbe(
            serviceInterface = VoiceInteractionService.SERVICE_INTERFACE,
            serviceMetaData = VoiceInteractionService.SERVICE_META_DATA,
            isSelfActiveVoiceService = isActive,
            supportsVisibleActivityInfo = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            supportedVoiceActions = supportedActions,
            prepareSessionSummary = prepareSummary,
            uiHintsSummary = uiHintsSummary,
        )
        _state.update {
            it.copy(
                statusMessage = "VoiceInteractionService probed (active=$isActive)",
                voiceInteractionProbe = probe
            )
        }
    }

    /**
     * Cancels pending background classification jobs and destroys any active session.
     */
    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activeSession?.destroy()
            activeSession = null
        }
        scope.cancel()
    }

    private class SampleVoiceInteractionService : VoiceInteractionService() {
        var lastPrepareSummary: String = "Not invoked"
            private set

        @RequiresApi(Build.VERSION_CODES.Q)
        override fun onGetSupportedVoiceActions(voiceActions: Set<String>): Set<String> {
            val supported = setOf(
                "actions.intent.OPEN_APP_FEATURE",
                "actions.intent.CREATE_MESSAGE",
            )
            return voiceActions.intersect(supported)
        }

        @RequiresApi(Build.VERSION_CODES.Q)
        override fun onPrepareToShowSession(args: Bundle, flags: Int) {
            super.onPrepareToShowSession(args, flags)
            lastPrepareSummary = "Prepared flags=$flags, keys=${args.keySet().sorted()}"
        }
    }
}
