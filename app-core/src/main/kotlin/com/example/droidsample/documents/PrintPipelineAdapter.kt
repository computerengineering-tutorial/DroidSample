package com.example.droidsample.documents

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintJob
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/**
 * Adapter around [PrintManager] for printing local PDF files and HTML documents.
 */
class PrintPipelineAdapter {

    private val _printState = MutableStateFlow<PrintJobState>(PrintJobState.Idle)
    val printState: StateFlow<PrintJobState> = _printState.asStateFlow()

    // Retains offscreen WebViews until HTML rendering completes and printing begins.
    private var activePrintWebView: WebView? = null

    /**
     * Builds a [PrintAttributes] instance from [config].
     */
    fun buildPrintAttributes(config: PrintAttributeConfig): PrintAttributes {
        val mediaSize = when (config.mediaSizeId) {
            "NA_LETTER" -> PrintAttributes.MediaSize.NA_LETTER
            "ISO_A5" -> PrintAttributes.MediaSize.ISO_A5
            else -> PrintAttributes.MediaSize.ISO_A4
        }
        val resolution = PrintAttributes.Resolution(
            "droidsample_dpi",
            "${config.horizontalDpi}x${config.verticalDpi} DPI",
            config.horizontalDpi,
            config.verticalDpi,
        )
        val margins = PrintAttributes.Margins(
            config.marginMils,
            config.marginMils,
            config.marginMils,
            config.marginMils,
        )
        return PrintAttributes.Builder()
            .setColorMode(config.colorMode)
            .setDuplexMode(config.duplexMode)
            .setMediaSize(mediaSize)
            .setResolution(resolution)
            .setMinMargins(margins)
            .build()
    }

    /**
     * Formats [attributes] into a human-readable diagnostic summary.
     */
    fun describePrintAttributes(attributes: PrintAttributes): String {
        val color = when (attributes.colorMode) {
            PrintAttributes.COLOR_MODE_MONOCHROME -> "Monochrome"
            PrintAttributes.COLOR_MODE_COLOR -> "Color"
            else -> "Default(${attributes.colorMode})"
        }
        val duplex = when (attributes.duplexMode) {
            PrintAttributes.DUPLEX_MODE_LONG_EDGE -> "Long Edge"
            PrintAttributes.DUPLEX_MODE_SHORT_EDGE -> "Short Edge"
            PrintAttributes.DUPLEX_MODE_NONE -> "None"
            else -> "Default(${attributes.duplexMode})"
        }
        val media = attributes.mediaSize?.id ?: "Unspecified"
        val res = attributes.resolution?.let { "${it.horizontalDpi}x${it.verticalDpi}dpi" } ?: "Unspecified"
        val margins = attributes.minMargins?.let { "${it.leftMils}/${it.topMils}/${it.rightMils}/${it.bottomMils}mil" } ?: "None"
        return "$media • $color • Duplex=$duplex • $res • Margins=$margins"
    }

    /**
     * Generates a PDF file at [outputFile] using [PrintedPdfDocument] configured with [config].
     */
    fun exportPrintedPdf(
        context: Context,
        outputFile: File,
        title: String,
        body: String,
        config: PrintAttributeConfig,
    ): Result<PdfGenerationResult> = runCatching {
        outputFile.parentFile?.mkdirs()
        val attributes = buildPrintAttributes(config)
        val doc = PrintedPdfDocument(context, attributes)
        try {
            val page = doc.startPage(0)
            val contentRect = doc.pageContentRect
            val pageW = doc.pageWidth
            val pageH = doc.pageHeight
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B57D0")
                textSize = 18f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1F2937")
                textSize = 12f
            }
            val x = contentRect.left.toFloat().coerceAtLeast(24f)
            var y = contentRect.top.toFloat().coerceAtLeast(36f)
            canvas.drawText(title, x, y, titlePaint)
            y += 28f
            canvas.drawText("PrintedPdfDocument: ${pageW}x${pageH}pt | ${describePrintAttributes(attributes)}", x, y, bodyPaint)
            y += 24f
            body.lines().take(20).forEach { line ->
                canvas.drawText(line, x, y, bodyPaint)
                y += 18f
            }
            doc.finishPage(page)

            FileOutputStream(outputFile).use { out ->
                doc.writeTo(out)
            }
            PdfGenerationResult(
                file = outputFile,
                pageCount = doc.pages.size,
                fileSizeBytes = outputFile.length(),
            )
        } finally {
            doc.close()
        }
    }

    /**
     * Returns snapshots of all [PrintJob] entries currently tracked by [PrintManager].
     */
    fun inspectPrintJobs(context: Context): List<PrintJobSummary> {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return emptyList()
        return printManager.printJobs.map { job ->
            val info = job.info
            val stateLabel = when {
                job.isCompleted -> "Completed"
                job.isFailed -> "Failed"
                job.isCancelled -> "Cancelled"
                job.isBlocked -> "Blocked"
                job.isStarted -> "Started"
                job.isQueued -> "Queued"
                else -> "Unknown(${info.state})"
            }
            PrintJobSummary(
                id = job.id?.toString() ?: info.id?.toString() ?: "unknown",
                label = info.label ?: "Print Job",
                stateLabel = stateLabel,
                isBlocked = job.isBlocked,
                isCancelled = job.isCancelled,
                isCompleted = job.isCompleted,
                isFailed = job.isFailed,
                isQueued = job.isQueued,
                isStarted = job.isStarted,
            )
        }
    }

    /**
     * Checks whether a print service [componentName] is enabled via [PrintManager.isPrintServiceEnabled].
     */
    fun isPrintServiceEnabled(context: Context, componentName: ComponentName): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        return runCatching { printManager.isPrintServiceEnabled(componentName) }.getOrDefault(false)
    }

    /**
     * Cancels the [PrintJob] matching [jobId] via [PrintJob.cancel].
     */
    fun cancelPrintJob(context: Context, jobId: String): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val job = printManager.printJobs.firstOrNull { (it.id?.toString() ?: it.info.id?.toString()) == jobId }
            ?: return false
        job.cancel()
        return true
    }

    /**
     * Restarts a failed or blocked [PrintJob] matching [jobId] via [PrintJob.restart].
     */
    fun restartPrintJob(context: Context, jobId: String): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val job = printManager.printJobs.firstOrNull { (it.id?.toString() ?: it.info.id?.toString()) == jobId }
            ?: return false
        job.restart()
        return true
    }

    /**
     * Launches the system print dialog for [pdfFile] using a custom [PrintDocumentAdapter].
     */
    fun printPdfFile(
        activity: Activity,
        jobName: String,
        pdfFile: File,
        printAttributes: PrintAttributes = PrintAttributes.Builder().build(),
    ): Result<PrintJob> = runCatching {
        require(jobName.isNotBlank()) { "jobName must not be blank." }
        require(pdfFile.exists() && pdfFile.canRead()) {
            "PDF file does not exist or is unreadable: ${pdfFile.absolutePath}"
        }

        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("PrintManager system service is unavailable on this device.")

        val adapter = PdfFilePrintDocumentAdapter(
            pdfFile = pdfFile,
            jobName = jobName,
            onStateChanged = { state -> _printState.value = state },
        )

        val printJob = printManager.print(
            jobName,
            adapter,
            printAttributes,
        )
        _printState.value = PrintJobState.Started(
            jobName = jobName,
            printJobId = printJob.info.id?.toString(),
        )
        printJob
    }.onFailure { error ->
        _printState.value = PrintJobState.Failed(
            jobName = jobName,
            reason = error.message ?: "Unable to start PDF print job.",
        )
    }

    /**
     * Renders [htmlContent] in an offscreen [WebView] and sends it to [PrintManager] via
     * [WebView.createPrintDocumentAdapter].
     */
    fun printHtmlDocument(
        activity: Activity,
        jobName: String,
        htmlContent: String,
        baseUrl: String? = "https://appassets.androidplatform.net/",
        printAttributes: PrintAttributes = PrintAttributes.Builder().build(),
    ): Result<Unit> = runCatching {
        require(jobName.isNotBlank()) { "jobName must not be blank." }
        require(htmlContent.isNotBlank()) { "htmlContent must not be blank." }

        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("PrintManager system service is unavailable on this device.")

        activePrintWebView?.destroy()

        val webView = WebView(activity).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }
        activePrintWebView = webView

        webView.webViewClient = object : WebViewClient() {
            private var printDispatched = false

            override fun onPageFinished(view: WebView, url: String?) {
                if (printDispatched) return
                printDispatched = true

                val adapter = view.createPrintDocumentAdapter(jobName)
                val printJob = printManager.print(
                    jobName,
                    adapter,
                    printAttributes,
                )
                _printState.value = PrintJobState.Started(
                    jobName = jobName,
                    printJobId = printJob.info.id?.toString(),
                )
                activePrintWebView = null
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    _printState.value = PrintJobState.Failed(
                        jobName = jobName,
                        reason = "HTML print load error (${error.errorCode}): ${error.description}",
                    )
                    activePrintWebView = null
                }
            }
        }

        webView.loadDataWithBaseURL(baseUrl, htmlContent, "text/html", "UTF-8", null)
        Unit
    }.onFailure { error ->
        _printState.value = PrintJobState.Failed(
            jobName = jobName,
            reason = error.message ?: "Unable to start HTML print job.",
        )
    }

    /**
     * Releases any pending offscreen [WebView] used for HTML printing.
     */
    fun release() {
        activePrintWebView?.destroy()
        activePrintWebView = null
    }

    private class PdfFilePrintDocumentAdapter(
        private val pdfFile: File,
        private val jobName: String,
        private val onStateChanged: (PrintJobState) -> Unit,
    ) : PrintDocumentAdapter() {

        private var writeSucceeded = false

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                onStateChanged(PrintJobState.Cancelled(jobName))
                return
            }

            val info = PrintDocumentInfo.Builder(pdfFile.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()

            if (info.contentType == PrintDocumentInfo.CONTENT_TYPE_DOCUMENT && info.pageCount == PrintDocumentInfo.PAGE_COUNT_UNKNOWN) {
                val _dataSize = info.dataSize
                if (_dataSize >= 0L) {
                    callback.onLayoutFinished(info, true)
                    return
                }
            }
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val firstRange = pages.firstOrNull()
            val _rangeValid = firstRange == null || (firstRange.start >= 0 && firstRange.end >= firstRange.start)
            var input: FileInputStream? = null
            var output: FileOutputStream? = null
            try {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    onStateChanged(PrintJobState.Cancelled(jobName))
                    return
                }

                input = FileInputStream(pdfFile)
                output = FileOutputStream(destination.fileDescriptor)

                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        onStateChanged(PrintJobState.Cancelled(jobName))
                        return
                    }
                    val bytesRead = input.read(buffer)
                    if (bytesRead < 0) break
                    output.write(buffer, 0, bytesRead)
                }
                output.flush()
                writeSucceeded = true
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (io: IOException) {
                val message = io.message ?: "Failed to stream PDF bytes."
                callback.onWriteFailed(message)
                onStateChanged(PrintJobState.Failed(jobName, message))
            } finally {
                try {
                    input?.close()
                } catch (_: IOException) {
                }
                try {
                    output?.close()
                } catch (_: IOException) {
                }
            }
        }

        override fun onFinish() {
            super.onFinish()
            if (writeSucceeded) {
                onStateChanged(PrintJobState.Completed(jobName))
            }
        }
    }
}
