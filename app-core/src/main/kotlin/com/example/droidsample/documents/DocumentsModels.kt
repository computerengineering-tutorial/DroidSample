package com.example.droidsample.documents

import android.graphics.Bitmap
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
    data object Idle : PrintJobState
    data class Started(val jobName: String, val printJobId: String?) : PrintJobState
    data class Completed(val jobName: String) : PrintJobState
    data class Failed(val jobName: String, val reason: String) : PrintJobState
    data class Cancelled(val jobName: String) : PrintJobState
}
