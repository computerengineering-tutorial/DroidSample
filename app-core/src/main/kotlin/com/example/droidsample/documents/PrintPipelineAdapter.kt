package com.example.droidsample.documents

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintJob
import android.print.PrintManager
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
     * Launches the system print dialog for [pdfFile] using a custom [PrintDocumentAdapter].
     */
    fun printPdfFile(
        activity: Activity,
        jobName: String,
        pdfFile: File,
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
            PrintAttributes.Builder().build(),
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
                    PrintAttributes.Builder().build(),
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

            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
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
