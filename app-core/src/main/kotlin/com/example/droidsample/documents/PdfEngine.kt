package com.example.droidsample.documents

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Native Android PDF generator and renderer backed by [PdfDocument] and [PdfRenderer].
 */
class PdfEngine(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Generates a multi-page structured PDF report at [outputFile] containing [title] and [sections].
     */
    suspend fun generateSamplePdf(
        outputFile: File,
        title: String,
        sections: List<PdfSection>,
    ): Result<PdfGenerationResult> = withContext(ioDispatcher) {
        runCatching {
            require(title.isNotBlank()) { "PDF title must not be blank." }
            outputFile.parentFile?.mkdirs()

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1A1C1E")
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B57D0")
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2B2D30")
                textSize = 10.5f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B7280")
                textSize = 9f
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D1D5DB")
                strokeWidth = 1f
            }

            val contentWidth = PAGE_WIDTH_PT - (MARGIN_PT * 2)
            val maxContentBottom = PAGE_HEIGHT_PT - MARGIN_PT - FOOTER_RESERVED_PT

            val pdfDocument = PdfDocument()
            var pageNumber = 1
            var currentPage: PdfDocument.Page? = null
            var cursorY = MARGIN_PT.toFloat()

            fun startNewPage(): PdfDocument.Page {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH_PT,
                    PAGE_HEIGHT_PT,
                    pageNumber,
                ).create()
                val page = pdfDocument.startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                cursorY = MARGIN_PT.toFloat()
                return page
            }

            fun finishCurrentPage(page: PdfDocument.Page) {
                val footerY = (PAGE_HEIGHT_PT - (MARGIN_PT / 2f))
                page.canvas.drawLine(
                    MARGIN_PT.toFloat(),
                    footerY - 14f,
                    (PAGE_WIDTH_PT - MARGIN_PT).toFloat(),
                    footerY - 14f,
                    dividerPaint,
                )
                page.canvas.drawText(
                    "DroidSample Report • Page $pageNumber",
                    MARGIN_PT.toFloat(),
                    footerY,
                    footerPaint,
                )
                pdfDocument.finishPage(page)
                pageNumber++
            }

            fun drawWrappedText(
                page: PdfDocument.Page,
                layout: StaticLayout,
                y: Float,
            ) {
                val canvas = page.canvas
                canvas.save()
                canvas.translate(MARGIN_PT.toFloat(), y)
                layout.draw(canvas)
                canvas.restore()
            }

            try {
                var page = startNewPage()
                currentPage = page

                val titleLayout = buildStaticLayout(title, titlePaint, contentWidth)
                drawWrappedText(page, titleLayout, cursorY)
                cursorY += titleLayout.height + 10f

                page.canvas.drawLine(
                    MARGIN_PT.toFloat(),
                    cursorY,
                    (PAGE_WIDTH_PT - MARGIN_PT).toFloat(),
                    cursorY,
                    dividerPaint,
                )
                cursorY += 16f

                for (section in sections) {
                    val headingLayout = buildStaticLayout(section.heading, headingPaint, contentWidth)
                    val bodyLayout = buildStaticLayout(section.body, bodyPaint, contentWidth)
                    val requiredHeight = headingLayout.height + 6f + bodyLayout.height + 16f

                    if (cursorY + headingLayout.height + 24f > maxContentBottom) {
                        finishCurrentPage(page)
                        page = startNewPage()
                        currentPage = page
                    }

                    drawWrappedText(page, headingLayout, cursorY)
                    cursorY += headingLayout.height + 6f

                    if (cursorY + bodyLayout.height > maxContentBottom && bodyLayout.height < (maxContentBottom - MARGIN_PT)) {
                        finishCurrentPage(page)
                        page = startNewPage()
                        currentPage = page
                    }

                    drawWrappedText(page, bodyLayout, cursorY)
                    cursorY += max(requiredHeight - headingLayout.height - 6f, bodyLayout.height + 16f)
                }

                finishCurrentPage(page)
                currentPage = null

                FileOutputStream(outputFile).use { out ->
                    pdfDocument.writeTo(out)
                }

                PdfGenerationResult(
                    file = outputFile,
                    pageCount = pageNumber - 1,
                    fileSizeBytes = outputFile.length(),
                )
            } finally {
                currentPage?.let { pdfDocument.finishPage(it) }
                pdfDocument.close()
            }
        }
    }

    /**
     * Reads [PdfDocumentMetadata] from [parcelFileDescriptor] without closing the descriptor.
     */
    suspend fun inspectPdfMetadata(
        parcelFileDescriptor: ParcelFileDescriptor,
        fileName: String,
        currentPageIndex: Int = 0,
    ): Result<PdfDocumentMetadata> = withContext(ioDispatcher) {
        runCatching {
            PdfRenderer(parcelFileDescriptor).use { renderer ->
                val totalPages = renderer.pageCount
                if (totalPages == 0) {
                    return@runCatching PdfDocumentMetadata(
                        fileName = fileName,
                        pageCount = 0,
                        currentPageIndex = 0,
                    )
                }

                val safeIndex = currentPageIndex.coerceIn(0, totalPages - 1)
                renderer.openPage(safeIndex).use { page ->
                    PdfDocumentMetadata(
                        fileName = fileName,
                        pageCount = totalPages,
                        currentPageIndex = safeIndex,
                        pageWidth = page.width,
                        pageHeight = page.height,
                    )
                }
            }
        }
    }

    /**
     * Renders [pageIndex] from [parcelFileDescriptor] into an ARGB_8888 [Bitmap] scaled to [targetWidthPx].
     *
     * The caller retains ownership of [parcelFileDescriptor] and is responsible for closing it when done.
     */
    suspend fun renderPdfPage(
        parcelFileDescriptor: ParcelFileDescriptor,
        pageIndex: Int,
        targetWidthPx: Int,
    ): Result<PdfRenderResult> = withContext(ioDispatcher) {
        runCatching {
            require(targetWidthPx > 0) { "targetWidthPx must be > 0, got $targetWidthPx." }

            val startMs = SystemClock.elapsedRealtime()
            PdfRenderer(parcelFileDescriptor).use { renderer ->
                val totalPages = renderer.pageCount
                require(pageIndex in 0 until totalPages) {
                    "Requested pageIndex=$pageIndex is out of bounds (pageCount=$totalPages)."
                }

                renderer.openPage(pageIndex).use { page ->
                    val safePageWidth = max(page.width, 1)
                    val aspectRatio = page.height.toFloat() / safePageWidth.toFloat()
                    val targetHeightPx = max((targetWidthPx * aspectRatio).roundToInt(), 1)

                    val bitmap = Bitmap.createBitmap(
                        targetWidthPx,
                        targetHeightPx,
                        Bitmap.Config.ARGB_8888,
                    )
                    bitmap.eraseColor(Color.WHITE)

                    page.render(
                        bitmap,
                        null,
                        null,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                    )

                    PdfRenderResult(
                        bitmap = bitmap,
                        pageIndex = pageIndex,
                        totalPages = totalPages,
                        renderTimeMs = max(SystemClock.elapsedRealtime() - startMs, 0L),
                    )
                }
            }
        }
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        width: Int,
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.15f)
        .setIncludePad(false)
        .build()

    private companion object {
        const val PAGE_WIDTH_PT = 595
        const val PAGE_HEIGHT_PT = 842
        const val MARGIN_PT = 40
        const val FOOTER_RESERVED_PT = 28
    }
}
