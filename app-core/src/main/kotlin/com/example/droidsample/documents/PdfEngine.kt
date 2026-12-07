package com.example.droidsample.documents

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfRendererPreV
import android.graphics.pdf.RenderParams
import android.graphics.pdf.models.FormEditRecord
import android.graphics.pdf.models.FormWidgetInfo
import android.graphics.pdf.models.selection.SelectionBoundary
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.RequiresApi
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

                val recordedPages = pdfDocument.pages
                FileOutputStream(outputFile).use { out ->
                    pdfDocument.writeTo(out)
                }

                PdfGenerationResult(
                    file = outputFile,
                    pageCount = recordedPages.size.coerceAtLeast(pageNumber - 1),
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
     * Inspects advanced PDF properties, text/link/goto/image content, search matches, selection,
     * and form widgets for [pageIndex] using API 35+ [PdfRenderer] and [PdfRendererPreV] APIs.
     */
    suspend fun inspectAdvancedPdfFeatures(
        parcelFileDescriptor: ParcelFileDescriptor,
        pageIndex: Int,
        searchQuery: String,
        password: String? = null,
    ): Result<PdfAdvancedInspection> = withContext(ioDispatcher) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                inspectAdvancedApi35(parcelFileDescriptor, pageIndex, searchQuery, password)
            } else {
                PdfRenderer(parcelFileDescriptor).use { renderer ->
                    PdfAdvancedInspection(
                        linearizationTypeLabel = "Requires API 35+",
                        formTypeLabel = "Requires API 35+",
                        shouldScaleForPrinting = renderer.shouldScaleForPrinting(),
                        textContentCount = 0,
                        extractedTextPreview = "Text/link/form inspection requires Android 15 (API 35+).",
                        linkCount = 0,
                        gotoLinkCount = 0,
                        imageCount = 0,
                        searchMatchCount = 0,
                        selectionSummary = "Requires API 35+",
                        formWidgetCount = 0,
                        formWidgetSummary = "Requires API 35+",
                        preVPageCount = renderer.pageCount,
                    )
                }
            }
        }
    }

    /**
     * Applies a form widget edit on [pageIndex] at [widgetIndex] via [PdfRenderer.Page.applyEdit] (API 35+).
     * Returns the number of invalidated rectangles reported by the PDF engine.
     */
    suspend fun applyFormEdit(
        parcelFileDescriptor: ParcelFileDescriptor,
        pageIndex: Int,
        widgetIndex: Int,
        editType: Int,
        text: String? = null,
        selectedIndices: IntArray? = null,
    ): Result<Int> = withContext(ioDispatcher) {
        runCatching {
            require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                "Form editing requires Android 15 (API 35+)."
            }
            applyFormEditApi35(
                parcelFileDescriptor = parcelFileDescriptor,
                pageIndex = pageIndex,
                widgetIndex = widgetIndex,
                editType = editType,
                text = text,
                selectedIndices = selectedIndices,
            )
        }
    }

    /**
     * Writes a copy of the PDF from [sourcePfd] to [destFile] using [PdfRenderer.write] (API 35+)
     * or returns an error on older API levels.
     */
    suspend fun writePdfCopy(
        sourcePfd: ParcelFileDescriptor,
        destFile: File,
        removePassword: Boolean = false,
    ): Result<Long> = withContext(ioDispatcher) {
        runCatching {
            require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                "PdfRenderer.write() requires Android 15 (API 35+)."
            }
            writePdfCopyApi35(sourcePfd, destFile, removePassword)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun openRenderer(
        pfd: ParcelFileDescriptor,
        password: String?,
    ): PdfRenderer {
        return if (!password.isNullOrEmpty()) {
            val loadParams = LoadParams.Builder().setPassword(password).build()
            PdfRenderer(pfd, loadParams)
        } else {
            PdfRenderer(pfd)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun inspectAdvancedApi35(
        pfd: ParcelFileDescriptor,
        pageIndex: Int,
        searchQuery: String,
        password: String?,
    ): PdfAdvancedInspection {
        val preVCount = runCatching {
            PdfRendererPreV(pfd).use { preV ->
                val count = preV.pageCount
                val lin = preV.documentLinearizationType
                val form = preV.pdfFormType
                if (count > 0) {
                    preV.openPage(0).close()
                }
                if (lin >= 0 && form >= 0) count else count
            }
        }.getOrDefault(0)

        return openRenderer(pfd, password).use { renderer ->
            val totalPages = renderer.pageCount
            val linLabel = when (renderer.documentLinearizationType) {
                PdfRenderer.DOCUMENT_LINEARIZED_TYPE_LINEARIZED -> "Linearized"
                PdfRenderer.DOCUMENT_LINEARIZED_TYPE_NON_LINEARIZED -> "Non-Linearized"
                else -> "Unknown (${renderer.documentLinearizationType})"
            }
            val formLabel = when (renderer.pdfFormType) {
                PdfRenderer.PDF_FORM_TYPE_ACRO_FORM -> "AcroForm"
                PdfRenderer.PDF_FORM_TYPE_XFA_FULL -> "XFA Full"
                PdfRenderer.PDF_FORM_TYPE_XFA_FOREGROUND -> "XFA Foreground"
                PdfRenderer.PDF_FORM_TYPE_NONE -> "None"
                else -> "Unknown (${renderer.pdfFormType})"
            }
            val scaleForPrint = renderer.shouldScaleForPrinting()

            if (totalPages == 0) {
                return@use PdfAdvancedInspection(
                    linearizationTypeLabel = linLabel,
                    formTypeLabel = formLabel,
                    shouldScaleForPrinting = scaleForPrint,
                    textContentCount = 0,
                    extractedTextPreview = "(Empty PDF)",
                    linkCount = 0,
                    gotoLinkCount = 0,
                    imageCount = 0,
                    searchMatchCount = 0,
                    selectionSummary = "No pages",
                    formWidgetCount = 0,
                    formWidgetSummary = "No pages",
                    preVPageCount = preVCount,
                )
            }

            val safeIndex = pageIndex.coerceIn(0, totalPages - 1)
            renderer.openPage(safeIndex).use { page ->
                val texts = page.textContents
                val links = page.linkContents
                val gotos = page.gotoLinks
                val images = page.imageContents
                val matches = if (searchQuery.isNotBlank()) page.searchText(searchQuery) else emptyList()
                val selection = page.selectContent(
                    SelectionBoundary(0),
                    SelectionBoundary(Point(page.width, page.height)),
                )
                val widgets = page.formWidgetInfos
                val firstWidgetByIndex = if (widgets.isNotEmpty()) {
                    page.getFormWidgetInfoAtIndex(widgets.first().widgetIndex)
                } else {
                    null
                }
                val widgetAtOrigin = runCatching { page.getFormWidgetInfoAtPosition(0, 0) }.getOrNull()

                val textPreview = buildString {
                    texts.take(3).forEachIndexed { idx, item ->
                        if (idx > 0) append('\n')
                        append(item.text.trim().take(120))
                        if (item.bounds.isNotEmpty()) {
                            append(" [bounds=${item.bounds.size}]")
                        }
                    }
                    if (links.isNotEmpty()) {
                        append("\nLinks: ").append(links.joinToString { it.uri.toString() })
                    }
                    if (gotos.isNotEmpty()) {
                        append("\nGoto: ").append(gotos.joinToString { "p.${it.destination.pageNumber}" })
                    }
                    if (images.isNotEmpty()) {
                        append("\nImages alt: ").append(images.joinToString { it.altText.ifBlank { "none" } })
                    }
                }.ifBlank { "(No extractable text on page ${safeIndex + 1})" }

                val selectionText = selection?.let { sel ->
                    "page=${sel.page}, blocks=${sel.selectedTextContents.size}, start=${sel.start.index}..stop=${sel.stop.index}"
                } ?: "None"

                val widgetSummary = if (widgets.isEmpty()) {
                    "No form widgets (origin=${widgetAtOrigin != null})"
                } else {
                    widgets.take(4).joinToString("; ") { w ->
                        "${formWidgetTypeName(w.widgetType)}#${w.widgetIndex}('${w.textValue.orEmpty()}', ro=${w.isReadOnly}, ed=${w.isEditableText}, items=${w.listItems.size}, label=${w.accessibilityLabel.orEmpty()})"
                    } + (firstWidgetByIndex?.let { " [idx0=${it.widgetRect.toShortString()}]" } ?: "")
                }

                PdfAdvancedInspection(
                    linearizationTypeLabel = linLabel,
                    formTypeLabel = formLabel,
                    shouldScaleForPrinting = scaleForPrint,
                    textContentCount = texts.size,
                    extractedTextPreview = textPreview,
                    linkCount = links.size,
                    gotoLinkCount = gotos.size,
                    imageCount = images.size,
                    searchMatchCount = matches.size,
                    selectionSummary = selectionText,
                    formWidgetCount = widgets.size,
                    formWidgetSummary = widgetSummary,
                    preVPageCount = preVCount,
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun applyFormEditApi35(
        parcelFileDescriptor: ParcelFileDescriptor,
        pageIndex: Int,
        widgetIndex: Int,
        editType: Int,
        text: String?,
        selectedIndices: IntArray?,
    ): Int {
        return PdfRenderer(parcelFileDescriptor).use { renderer ->
            val safePage = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            renderer.openPage(safePage).use { page ->
                val builder = FormEditRecord.Builder(safePage, widgetIndex, editType)
                when (editType) {
                    FormEditRecord.EDIT_TYPE_CLICK -> builder.setClickPoint(Point(0, 0))
                    FormEditRecord.EDIT_TYPE_SET_TEXT -> builder.setText(text.orEmpty())
                    FormEditRecord.EDIT_TYPE_SET_INDICES -> builder.setSelectedIndices(selectedIndices ?: intArrayOf(0))
                }
                val record = builder.build()
                page.applyEdit(record).size
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun writePdfCopyApi35(
        sourcePfd: ParcelFileDescriptor,
        destFile: File,
        removePassword: Boolean,
    ): Long {
        destFile.parentFile?.mkdirs()
        ParcelFileDescriptor.open(
            destFile,
            ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
        ).use { destPfd ->
            PdfRenderer(sourcePfd).use { renderer ->
                renderer.write(destPfd, removePassword)
            }
        }
        return destFile.length()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun formWidgetTypeName(type: Int): String = when (type) {
        FormWidgetInfo.WIDGET_TYPE_CHECKBOX -> "Checkbox"
        FormWidgetInfo.WIDGET_TYPE_COMBOBOX -> "ComboBox"
        FormWidgetInfo.WIDGET_TYPE_LISTBOX -> "ListBox"
        FormWidgetInfo.WIDGET_TYPE_PUSHBUTTON -> "PushButton"
        FormWidgetInfo.WIDGET_TYPE_RADIOBUTTON -> "RadioButton"
        FormWidgetInfo.WIDGET_TYPE_SIGNATURE -> "Signature"
        FormWidgetInfo.WIDGET_TYPE_TEXTFIELD -> "TextField"
        FormWidgetInfo.WIDGET_TYPE_UNKNOWN -> "Unknown"
        else -> "Type($type)"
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

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        val renderParams = RenderParams.Builder(RenderParams.RENDER_MODE_FOR_DISPLAY)
                            .setRenderFlags(
                                RenderParams.FLAG_RENDER_HIGHLIGHT_ANNOTATIONS or
                                    RenderParams.FLAG_RENDER_TEXT_ANNOTATIONS,
                            )
                            .build()
                        page.render(bitmap, null, null, renderParams)
                    } else {
                        page.render(
                            bitmap,
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                        )
                    }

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
