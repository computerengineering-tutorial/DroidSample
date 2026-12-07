package com.example.droidsample.documents

import android.graphics.Bitmap
import android.print.PrintAttributes
import androidx.compose.runtime.Immutable
import java.io.File

/**
 * Metadata describing a PDF document and the currently viewed page.
 */
@Immutable
data class PdfDocumentMetadata(
    val fileName: String,
    val pageCount: Int,
    val currentPageIndex: Int = 0,
    val pageWidth: Int = 0,
    val pageHeight: Int = 0,
)

/**
 * Result of rendering a single PDF page into a [Bitmap].
 */
@Immutable
data class PdfRenderResult(
    val bitmap: Bitmap,
    val pageIndex: Int,
    val totalPages: Int,
    val renderTimeMs: Long,
)

/**
 * A single section of structured text used when generating a sample PDF report.
 */
@Immutable
data class PdfSection(
    val heading: String,
    val body: String,
)

/**
 * Result of generating a PDF file on disk.
 */
@Immutable
data class PdfGenerationResult(
    val file: File,
    val pageCount: Int,
    val fileSizeBytes: Long,
)

/**
 * Advanced PDF inspection snapshot covering API 35+ content, search, selection, and form widgets.
 */
@Immutable
data class PdfAdvancedInspection(
    val linearizationTypeLabel: String,
    val formTypeLabel: String,
    val shouldScaleForPrinting: Boolean,
    val textContentCount: Int,
    val extractedTextPreview: String,
    val linkCount: Int,
    val gotoLinkCount: Int,
    val imageCount: Int,
    val searchMatchCount: Int,
    val selectionSummary: String,
    val formWidgetCount: Int,
    val formWidgetSummary: String,
    val preVPageCount: Int,
)

/**
 * Configuration parameters for building [PrintAttributes] and exporting [android.print.pdf.PrintedPdfDocument].
 */
@Immutable
data class PrintAttributeConfig(
    val colorMode: Int = PrintAttributes.COLOR_MODE_COLOR,
    val duplexMode: Int = PrintAttributes.DUPLEX_MODE_NONE,
    val mediaSizeId: String = "ISO_A4",
    val horizontalDpi: Int = 300,
    val verticalDpi: Int = 300,
    val marginMils: Int = 500,
)

/**
 * Snapshot of an active or historical [android.print.PrintJob] from [android.print.PrintManager].
 */
@Immutable
data class PrintJobSummary(
    val id: String,
    val label: String,
    val stateLabel: String,
    val isBlocked: Boolean,
    val isCancelled: Boolean,
    val isCompleted: Boolean,
    val isFailed: Boolean,
    val isQueued: Boolean,
    val isStarted: Boolean,
)

/**
 * Result of building a [android.text.SpannableStringBuilder] with [android.text.style] spans and [android.text.util.Linkify].
 */
@Immutable
data class RichTextPreviewResult(
    val spannedText: CharSequence,
    val spanCount: Int,
    val linkCount: Int,
    val spanBreakdown: String,
)

/**
 * Diagnostic report produced by [android.view.textservice.TextServicesManager] and [android.view.textservice.SpellCheckerSession].
 */
@Immutable
data class SpellCheckReport(
    val isEnabled: Boolean,
    val activeCheckerLabel: String,
    val enabledCheckerCount: Int,
    val checkedWordCount: Int,
    val typoCount: Int,
    val suggestionsSummary: String,
)

/**
 * Snapshot of [android.webkit.CookieManager] policy and stored cookies.
 */
@Immutable
data class CookieSnapshot(
    val acceptCookie: Boolean,
    val acceptThirdPartyCookies: Boolean,
    val hasCookies: Boolean,
    val cookieHeader: String,
)

/**
 * Direction or source category for events emitted by [WebViewBridgeEngine].
 */
enum class BridgeDirection {
    JS_TO_NATIVE,
    NATIVE_TO_JS,
    CONSOLE,
    LIFECYCLE,
    ERROR,
}

/**
 * Event emitted across the WebView JavaScript bridge or WebView instrumentation callbacks.
 */
@Immutable
data class WebViewBridgeEvent(
    val timestampMs: Long,
    val direction: BridgeDirection,
    val payload: String,
)

/**
 * Observable telemetry snapshot for an instrumented [android.webkit.WebView].
 */
@Immutable
data class WebViewTelemetryState(
    val currentUrl: String? = null,
    val pageTitle: String? = null,
    val loadProgress: Int = 0,
    val isLoading: Boolean = false,
    val safeBrowsingEnabled: Boolean = false,
    val sslErrorCount: Int = 0,
    val lastError: String? = null,
)

/**
 * Lifecycle states for a print job initiated via [PrintPipelineAdapter].
 */
sealed interface PrintJobState {
    /** No print job has been dispatched yet. */
    data object Idle : PrintJobState

    /** A print job has been submitted to [android.print.PrintManager]. */
    data class Started(val jobName: String, val printJobId: String?) : PrintJobState

    /** The print job finished streaming all pages. */
    data class Completed(val jobName: String) : PrintJobState

    /** The print job failed with [reason]. */
    data class Failed(val jobName: String, val reason: String) : PrintJobState

    /** The print job was cancelled by the user or system. */
    data class Cancelled(val jobName: String) : PrintJobState
}

/**
 * Snapshot of [android.view.translation.TranslationManager] capabilities, on-device translation
 * output, and [android.view.translation.ViewTranslationRequest]/[android.view.translation.ViewTranslationResponse]
 * builder diagnostics (API 31+).
 */
@Immutable
data class TranslationReport(
    val isApiSupported: Boolean,
    val sourceLanguage: String,
    val targetLanguage: String,
    val capabilityStateLabel: String,
    val capabilitiesSummary: String,
    val translatedText: String,
    val viewTranslationRoundTripSummary: String,
)

/**
 * Result of inspecting bidirectional text directionality via [android.text.BidiFormatter].
 */
@Immutable
data class BidiAnalysisReport(
    val inputText: String,
    val isRtlContext: Boolean,
    val isInputRtl: Boolean,
    val unicodeWrappedText: String,
)

/**
 * Capability and metadata constants for [android.printservice.PrintService],
 * [android.service.textservice.SpellCheckerService], and [android.view.inspector.InspectionCompanion].
 */
@Immutable
data class DocumentsServiceMetadataSummary(
    val printServiceInterface: String,
    val printServiceMetaData: String,
    val spellCheckerServiceInterface: String,
    val inspectionCompanionType: String,
)
