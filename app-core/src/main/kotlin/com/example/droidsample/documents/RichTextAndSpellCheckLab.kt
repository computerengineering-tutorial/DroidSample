package com.example.droidsample.documents

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.icu.util.ULocale
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.printservice.PrintService
import android.service.textservice.SpellCheckerService
import android.text.BidiFormatter
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.QuoteSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import android.text.util.Linkify
import android.view.View
import android.view.inspector.InspectionCompanion
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.view.translation.TranslationCapability
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationResponse
import android.view.translation.TranslationResponseValue
import android.view.translation.TranslationSpec
import android.view.translation.ViewTranslationRequest
import android.view.translation.ViewTranslationResponse
import androidx.annotation.RequiresApi
import java.util.Locale
import java.util.concurrent.Executors
import java.util.regex.Pattern

/**
 * Interactive engine for Android rich-text [SpannableStringBuilder] styling, [Linkify]
 * auto-linking, and [TextServicesManager] / [SpellCheckerSession] diagnostics.
 */
class RichTextAndSpellCheckLab {

    /**
     * Linkify mask presets exposed to the UI.
     */
    enum class LinkifyPreset(val label: String, val mask: Int) {
        ALL("All Links", Linkify.ALL),
        WEB_URLS("Web URLs", Linkify.WEB_URLS),
        EMAIL("Email", Linkify.EMAIL_ADDRESSES),
        PHONE("Phone", Linkify.PHONE_NUMBERS),
        MAP("Map", Linkify.MAP_ADDRESSES),
    }

    /**
     * Builds a styled [SpannableStringBuilder] applying [android.text.style] spans and [Linkify]
     * rules to [rawText], returning a [RichTextPreviewResult].
     */
    fun buildRichSpannablePreview(
        rawText: String,
        preset: LinkifyPreset = LinkifyPreset.ALL,
        customPattern: String? = null,
    ): RichTextPreviewResult {
        val builder = SpannableStringBuilder()

        val header = "DroidSample Rich Text Showcase\n"
        builder.append(header)
        builder.setSpan(StyleSpan(Typeface.BOLD), 0, header.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(RelativeSizeSpan(1.18f), 0, header.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(ForegroundColorSpan(Color.parseColor("#0B57D0")), 0, header.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        val quoteLine = "Quote: Native SpannableStringBuilder + Linkify pipeline\n"
        val quoteStart = builder.length
        builder.append(quoteLine)
        builder.setSpan(QuoteSpan(Color.parseColor("#0B57D0")), quoteStart, builder.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(StyleSpan(Typeface.ITALIC), quoteStart, builder.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        val bullet1 = "Highlighted & Underlined Span\n"
        val b1Start = builder.length
        builder.append(bullet1)
        builder.setSpan(BulletSpan(16), b1Start, builder.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(BackgroundColorSpan(Color.parseColor("#FEF08A")), b1Start, b1Start + 11, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(UnderlineSpan(), b1Start + 14, builder.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        val bullet2 = "Deprecated Legacy Strike\n"
        val b2Start = builder.length
        builder.append(bullet2)
        builder.setSpan(BulletSpan(16), b2Start, builder.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(StrikethroughSpan(), b2Start, builder.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        val bodyStart = builder.length
        builder.append(rawText.ifBlank { "Visit https://developer.android.com or email dev@example.com or call +1-650-555-0199." })
        Linkify.addLinks(builder, preset.mask)

        if (!customPattern.isNullOrBlank()) {
            runCatching {
                val pattern = Pattern.compile(customPattern)
                Linkify.addLinks(builder, pattern, "https://example.com/tag/")
            }
        }

        val allSpans = builder.getSpans(0, builder.length, Any::class.java)
        val urlSpans = builder.getSpans(0, builder.length, URLSpan::class.java)
        val breakdown = allSpans
            .groupBy { it::class.java.simpleName }
            .entries
            .joinToString(", ") { (name, list) -> "$name(${list.size})" }

        return RichTextPreviewResult(
            spannedText = builder,
            spanCount = allSpans.size,
            linkCount = urlSpans.size,
            spanBreakdown = breakdown.ifBlank { "None (bodyOffset=$bodyStart)" },
        )
    }

    /**
     * Queries [TextServicesManager] and opens a [SpellCheckerSession] to evaluate [text],
     * invoking [onResult] on the main thread.
     */
    fun runSpellCheck(
        context: Context,
        text: String,
        onResult: (SpellCheckReport) -> Unit,
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val tsm = context.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        if (tsm == null) {
            onResult(
                SpellCheckReport(
                    isEnabled = false,
                    activeCheckerLabel = "TextServicesManager unavailable",
                    enabledCheckerCount = 0,
                    checkedWordCount = 0,
                    typoCount = 0,
                    suggestionsSummary = "System service not available.",
                ),
            )
            return
        }

        val isEnabled = tsm.isSpellCheckerEnabled
        val currentInfo = tsm.currentSpellCheckerInfo
        val enabledList = tsm.enabledSpellCheckerInfos.orEmpty()
        val checkerLabel = currentInfo?.loadLabel(context.packageManager)?.toString()
            ?: currentInfo?.id
            ?: "None"

        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (!isEnabled || words.isEmpty()) {
            onResult(
                SpellCheckReport(
                    isEnabled = isEnabled,
                    activeCheckerLabel = checkerLabel,
                    enabledCheckerCount = enabledList.size,
                    checkedWordCount = words.size,
                    typoCount = 0,
                    suggestionsSummary = if (!isEnabled) "System spell checker is disabled." else "Enter text to check.",
                ),
            )
            return
        }

        var sessionRef: SpellCheckerSession? = null
        val listener = object : SpellCheckerSession.SpellCheckerSessionListener {
            override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
                val list = results?.toList().orEmpty()
                val report = summarizeSuggestions(
                    isEnabled = isEnabled,
                    checkerLabel = checkerLabel,
                    enabledCount = enabledList.size,
                    wordCount = words.size,
                    infos = list,
                    session = sessionRef,
                )
                runCatching {
                    sessionRef?.cancel()
                    sessionRef?.close()
                }
                mainHandler.post { onResult(report) }
            }

            override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
                val infos = results?.flatMap { sentence ->
                    (0 until sentence.suggestionsCount).mapNotNull { idx ->
                        sentence.getSuggestionsInfoAt(idx)
                    }
                }.orEmpty()
                val report = summarizeSuggestions(
                    isEnabled = isEnabled,
                    checkerLabel = checkerLabel,
                    enabledCount = enabledList.size,
                    wordCount = words.size,
                    infos = infos,
                    session = sessionRef,
                )
                runCatching {
                    sessionRef?.cancel()
                    sessionRef?.close()
                }
                mainHandler.post { onResult(report) }
            }
        }

        val session = runCatching {
            tsm.newSpellCheckerSession(null, Locale.getDefault(), listener, true)
        }.getOrNull()
        sessionRef = session

        if (session == null || session.isSessionDisconnected) {
            onResult(
                SpellCheckReport(
                    isEnabled = isEnabled,
                    activeCheckerLabel = checkerLabel,
                    enabledCheckerCount = enabledList.size,
                    checkedWordCount = words.size,
                    typoCount = 0,
                    suggestionsSummary = "Could not bind SpellCheckerSession (disconnected=${session?.isSessionDisconnected ?: true}).",
                ),
            )
            return
        }

        val textInfos = words.map { TextInfo(it) }.toTypedArray()
        session.getSentenceSuggestions(textInfos, 5)
        if (words.size == 1) {
            session.getSuggestions(textInfos.first(), 5)
        }
    }

    private fun summarizeSuggestions(
        isEnabled: Boolean,
        checkerLabel: String,
        enabledCount: Int,
        wordCount: Int,
        infos: List<SuggestionsInfo>,
        session: SpellCheckerSession?,
    ): SpellCheckReport {
        var typos = 0
        val details = mutableListOf<String>()
        infos.forEachIndexed { idx, info ->
            val attrs = info.suggestionsAttributes
            val inDict = (attrs and SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY) != 0
            val looksLikeTypo = (attrs and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0
            val hasRec = (attrs and SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS) != 0
            if (looksLikeTypo && !inDict) {
                typos++
                val suggestions = (0 until info.suggestionsCount.coerceAtMost(3))
                    .mapNotNull { info.getSuggestionAt(it) }
                details.add("token#$idx(rec=$hasRec): ${suggestions.joinToString(", ")}")
            }
        }
        val sessionId = session?.spellChecker?.id ?: checkerLabel
        val summary = if (details.isEmpty()) {
            "All $wordCount tokens look valid via $sessionId."
        } else {
            details.joinToString(" | ")
        }
        return SpellCheckReport(
            isEnabled = isEnabled,
            activeCheckerLabel = checkerLabel,
            enabledCheckerCount = enabledCount,
            checkedWordCount = wordCount,
            typoCount = typos,
            suggestionsSummary = summary,
        )
    }

    /**
     * Inspects directional properties of [text] using [BidiFormatter.getInstance].
     */
    fun inspectBidiText(text: String): BidiAnalysisReport {
        val formatter = BidiFormatter.getInstance()
        val safeText = text.ifBlank { "Hello \u0645\u0631\u062d\u0628\u0627" }
        return BidiAnalysisReport(
            inputText = safeText,
            isRtlContext = formatter.isRtlContext,
            isInputRtl = formatter.isRtl(safeText),
            unicodeWrappedText = formatter.unicodeWrap(safeText),
        )
    }

    /**
     * Returns platform capability and metadata constants for [PrintService],
     * [SpellCheckerService], and [InspectionCompanion].
     */
    fun inspectServiceAndInspectorMetadata(): DocumentsServiceMetadataSummary {
        val inspectorName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            InspectionCompanion::class.java.name
        } else {
            "Requires API 29+"
        }
        return DocumentsServiceMetadataSummary(
            printServiceInterface = PrintService.SERVICE_INTERFACE,
            printServiceMetaData = PrintService.SERVICE_META_DATA,
            spellCheckerServiceInterface = SpellCheckerService.SERVICE_INTERFACE,
            inspectionCompanionType = inspectorName,
        )
    }

    /**
     * Queries [TranslationManager] on-device capabilities (API 31+), exercises
     * [ViewTranslationRequest.Builder] / [ViewTranslationResponse.Builder], and runs
     * `createOnDeviceTranslator` + `Translator.translate` for [text] from [sourceLang] to [targetLang].
     */
    fun runOnDeviceTranslation(
        context: Context,
        text: String,
        sourceLang: String = "en",
        targetLang: String = "es",
        onResult: (TranslationReport) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult(
                TranslationReport(
                    isApiSupported = false,
                    sourceLanguage = sourceLang,
                    targetLanguage = targetLang,
                    capabilityStateLabel = "API < 31",
                    capabilitiesSummary = "TranslationManager requires Android 12 (API 31+).",
                    translatedText = "Unavailable on API ${Build.VERSION.SDK_INT}",
                    viewTranslationRoundTripSummary = "Requires API 31+",
                ),
            )
            return
        }
        executeOnDeviceTranslation(context, text, sourceLang, targetLang, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun executeOnDeviceTranslation(
        context: Context,
        text: String,
        sourceLang: String,
        targetLang: String,
        onResult: (TranslationReport) -> Unit,
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val manager = context.getSystemService(TranslationManager::class.java)
        if (manager == null) {
            onResult(
                TranslationReport(
                    isApiSupported = true,
                    sourceLanguage = sourceLang,
                    targetLanguage = targetLang,
                    capabilityStateLabel = "NO_SERVICE",
                    capabilitiesSummary = "TranslationManager system service unavailable.",
                    translatedText = "Unavailable",
                    viewTranslationRoundTripSummary = "Skipped (no TranslationManager)",
                ),
            )
            return
        }

        val safeText = text.ifBlank { "Hello from DroidSample" }
        val capabilities = runCatching {
            manager.getOnDeviceTranslationCapabilities(
                TranslationSpec.DATA_FORMAT_TEXT,
                TranslationSpec.DATA_FORMAT_TEXT,
            )
        }.getOrDefault(emptySet())

        val matchingCap = capabilities.firstOrNull {
            it.sourceSpec.locale.language == sourceLang && it.targetSpec.locale.language == targetLang
        }
        val stateLabel = matchingCap?.let { capabilityStateLabel(it.state) } ?: "NOT_LISTED"
        val capSummary = if (capabilities.isEmpty()) {
            "0 on-device language pairs reported"
        } else {
            val preview = capabilities.take(6).joinToString(", ") {
                "${it.sourceSpec.locale.language}->${it.targetSpec.locale.language}(${capabilityStateLabel(it.state)})"
            }
            "${capabilities.size} pair(s): $preview"
        }

        val viewRoundTrip = buildViewTranslationRoundTrip(context, safeText)
        val translationContext = TranslationContext.Builder(
            TranslationSpec(ULocale(sourceLang), TranslationSpec.DATA_FORMAT_TEXT),
            TranslationSpec(ULocale(targetLang), TranslationSpec.DATA_FORMAT_TEXT),
        )
            .setTranslationFlags(TranslationContext.FLAG_LOW_LATENCY)
            .build()

        val executor = Executors.newSingleThreadExecutor()
        runCatching {
            manager.createOnDeviceTranslator(translationContext, executor) { translator ->
                if (translator == null) {
                    mainHandler.post {
                        onResult(
                            TranslationReport(
                                isApiSupported = true,
                                sourceLanguage = sourceLang,
                                targetLanguage = targetLang,
                                capabilityStateLabel = stateLabel,
                                capabilitiesSummary = capSummary,
                                translatedText = "Translator null (pair $sourceLang->$targetLang state=$stateLabel)",
                                viewTranslationRoundTripSummary = viewRoundTrip,
                            ),
                        )
                    }
                    executor.shutdown()
                    return@createOnDeviceTranslator
                }

                val request = TranslationRequest.Builder()
                    .setFlags(TranslationRequest.FLAG_TRANSLATION_RESULT)
                    .setTranslationRequestValues(listOf(TranslationRequestValue.forText(safeText)))
                    .build()

                translator.translate(request, CancellationSignal(), executor) { response ->
                    val status = response.translationStatus
                    val output = if (status == TranslationResponse.TRANSLATION_STATUS_SUCCESS) {
                        response.translationResponseValues.get(0)?.text?.toString()
                            ?: "(empty translation)"
                    } else {
                        "Translation status=$status"
                    }
                    runCatching { translator.destroy() }
                    mainHandler.post {
                        onResult(
                            TranslationReport(
                                isApiSupported = true,
                                sourceLanguage = sourceLang,
                                targetLanguage = targetLang,
                                capabilityStateLabel = stateLabel,
                                capabilitiesSummary = capSummary,
                                translatedText = output,
                                viewTranslationRoundTripSummary = viewRoundTrip,
                            ),
                        )
                    }
                    executor.shutdown()
                }
            }
        }.onFailure { err ->
            executor.shutdown()
            mainHandler.post {
                onResult(
                    TranslationReport(
                        isApiSupported = true,
                        sourceLanguage = sourceLang,
                        targetLanguage = targetLang,
                        capabilityStateLabel = stateLabel,
                        capabilitiesSummary = capSummary,
                        translatedText = "Error: ${err.javaClass.simpleName}: ${err.message}",
                        viewTranslationRoundTripSummary = viewRoundTrip,
                    ),
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildViewTranslationRoundTrip(context: Context, text: String): String =
        runCatching {
            val autofillId = View(context).autofillId
            val req = ViewTranslationRequest.Builder(autofillId)
                .setValue(ViewTranslationRequest.ID_TEXT, TranslationRequestValue.forText(text))
                .build()
            val respVal = TranslationResponseValue.Builder(TranslationResponseValue.STATUS_SUCCESS)
                .setText(req.getValue(ViewTranslationRequest.ID_TEXT)?.text ?: text)
                .build()
            val resp = ViewTranslationResponse.Builder(autofillId)
                .setValue(ViewTranslationRequest.ID_TEXT, respVal)
                .build()
            "Req keys=${req.keys}, Resp keys=${resp.keys}, text='${resp.getValue(ViewTranslationRequest.ID_TEXT)?.text}'"
        }.getOrElse { "ViewTranslation error: ${it.message}" }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun capabilityStateLabel(state: Int): String = when (state) {
        TranslationCapability.STATE_ON_DEVICE -> "ON_DEVICE"
        TranslationCapability.STATE_AVAILABLE_TO_DOWNLOAD -> "AVAILABLE_TO_DOWNLOAD"
        TranslationCapability.STATE_DOWNLOADING -> "DOWNLOADING"
        TranslationCapability.STATE_NOT_AVAILABLE -> "NOT_AVAILABLE"
        else -> "STATE($state)"
    }
}
