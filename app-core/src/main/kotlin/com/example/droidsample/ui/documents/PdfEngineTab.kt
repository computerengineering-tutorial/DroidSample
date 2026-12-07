package com.example.droidsample.ui.documents

import android.graphics.pdf.models.FormEditRecord
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.documents.PdfAdvancedInspection
import com.example.droidsample.documents.PdfDocumentMetadata
import com.example.droidsample.documents.PdfEngine
import com.example.droidsample.documents.PdfGenerationResult
import com.example.droidsample.documents.PdfRenderResult
import com.example.droidsample.documents.PdfSection
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val RENDER_WIDTH_OPTIONS = listOf(600, 900, 1200)

/** Returns the default sample [PdfSection] entries used to populate generated PDF documents. */
internal fun defaultPdfSections(): List<PdfSection> = listOf(
    PdfSection(
        heading = "1. Executive Summary",
        body = "DroidSample uses Android's native android.graphics.pdf.PdfDocument to lay out " +
            "multi-page reports with StaticLayout text wrapping, pagination, and custom footers " +
            "without requiring third-party PDF dependencies.",
    ),
    PdfSection(
        heading = "2. Rendering Pipeline",
        body = "Generated PDF files are inspected via PdfRenderer to extract page counts and " +
            "dimensions, then rasterized page-by-page into ARGB_8888 Bitmaps scaled to the " +
            "requested target width on a background IO dispatcher.",
    ),
    PdfSection(
        heading = "3. Print Integration",
        body = "Any generated PDF file can be streamed directly into PrintManager using a " +
            "custom PrintDocumentAdapter on the Print Pipeline tab, supporting cancellation " +
            "signals and page range streaming.",
    ),
    PdfSection(
        heading = "4. Device & Runtime Notes",
        body = "This report is stored in the application cache directory and rendered safely " +
            "using ParcelFileDescriptor in read-only mode. Add additional sections below to " +
            "test automatic multi-page overflow.",
    ),
    PdfSection(
        heading = "5. Extended Pagination Check",
        body = "When content approaches the bottom margin, PdfEngine automatically finishes the " +
            "current page, draws the footer divider and page number, and starts a fresh A4 " +
            "page (595 x 842 pt) so headings and body paragraphs remain legible.",
    ),
)

/**
 * Interactive tab for generating multi-page PDFs with [PdfEngine] and previewing pages
 * via [android.graphics.pdf.PdfRenderer].
 */
@Composable
internal fun PdfEngineTab(
    pdfEngine: PdfEngine,
    generatedPdfFile: File?,
    lastGenerationResult: PdfGenerationResult?,
    onPdfGenerated: (PdfGenerationResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pdfTitle by remember { mutableStateOf("DroidSample Diagnostic Report") }
    val sections = remember { mutableStateListOf<PdfSection>().apply { addAll(defaultPdfSections()) } }
    var newHeading by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var targetWidthPx by remember { mutableIntStateOf(900) }
    var metadata by remember { mutableStateOf<PdfDocumentMetadata?>(null) }
    var renderResult by remember { mutableStateOf<PdfRenderResult?>(null) }
    var searchQuery by remember { mutableStateOf("DroidSample") }
    var advancedInspection by remember { mutableStateOf<PdfAdvancedInspection?>(null) }
    var advancedStatus by remember { mutableStateOf<String?>(null) }

    suspend fun loadPage(file: File, pageIndex: Int, widthPx: Int) {
        isBusy = true
        errorMessage = null
        try {
            val (metaResult, pageResult) = withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val meta = pdfEngine.inspectPdfMetadata(parcelFileDescriptor = pfd, fileName = file.name, currentPageIndex = pageIndex)
                    val total = meta.getOrNull()?.pageCount ?: 0
                    val rendered = if (total > 0) {
                        pdfEngine.renderPdfPage(parcelFileDescriptor = pfd, pageIndex = pageIndex.coerceIn(0, total - 1), targetWidthPx = widthPx)
                    } else {
                        null
                    }
                    meta to rendered
                }
            }
            metaResult.onSuccess { metadata = it }.onFailure { errorMessage = it.message ?: "Failed to inspect PDF metadata." }
            pageResult?.onSuccess { renderResult = it; currentPageIndex = it.pageIndex }
                ?.onFailure { errorMessage = it.message ?: "Failed to render PDF page." }
        } catch (t: Throwable) {
            errorMessage = t.message ?: "Unable to open PDF file."
        } finally {
            isBusy = false
        }
    }

    LaunchedEffect(generatedPdfFile, targetWidthPx) {
        val file = generatedPdfFile
        if (file != null && file.exists()) loadPage(file, currentPageIndex, targetWidthPx)
    }

    LabTabPage(modifier = modifier) {
        if (lastGenerationResult != null || metadata != null) {
            item {
                val metrics = buildList {
                    lastGenerationResult?.let { gen ->
                        add(LabMetric("Pages", "${gen.pageCount}", Icons.Filled.Description, LabTone.PRIMARY))
                        add(LabMetric("File Size", LabFormatters.formatBytes(gen.fileSizeBytes), tone = LabTone.INFO))
                    }
                    metadata?.let { meta ->
                        add(LabMetric("Page Box", "${meta.pageWidth}×${meta.pageHeight} pt", tone = LabTone.NEUTRAL))
                    }
                    renderResult?.let { rendered ->
                        add(LabMetric("Render Time", LabFormatters.formatDurationMs(rendered.renderTimeMs), tone = LabTone.SUCCESS))
                    }
                }
                LabMetricCard(title = "Document Telemetry", metrics = metrics, columns = 2)
                val metaPairs = buildList {
                    lastGenerationResult?.let { gen -> add("Generated File" to gen.file.name) }
                    metadata?.let { meta ->
                        add("Metadata File" to meta.fileName)
                        add("Current Page Index" to "${meta.currentPageIndex} (of ${meta.pageCount})")
                    }
                }
                if (metaPairs.isNotEmpty()) {
                    LabKeyValueList(items = metaPairs, monospace = true, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        item {
            LabSectionCard(
                title = "PDF Generator",
                subtitle = "Sections (${sections.size})",
                icon = Icons.Filled.PictureAsPdf,
                badge = { LabStatusBadge("${sections.size} sections", tone = LabTone.PRIMARY) },
            ) {
                LabTextField(value = pdfTitle, onValueChange = { pdfTitle = it }, label = "Report Title")
                LabTextField(value = newHeading, onValueChange = { newHeading = it }, label = "New Section Heading")
                LabTextField(value = newBody, onValueChange = { newBody = it }, label = "New Section Body", singleLine = false)
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Add",
                            icon = Icons.Filled.Add,
                            style = LabActionStyle.TONAL,
                            enabled = newHeading.isNotBlank() && newBody.isNotBlank(),
                            onClick = {
                                if (newHeading.isNotBlank() && newBody.isNotBlank()) {
                                    sections.add(PdfSection(newHeading.trim(), newBody.trim()))
                                    newHeading = ""
                                    newBody = ""
                                }
                            },
                        ),
                        LabAction(
                            label = "Generate Sample PDF",
                            icon = Icons.Filled.Description,
                            style = LabActionStyle.FILLED,
                            enabled = !isBusy && pdfTitle.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    errorMessage = null
                                    val outputFile = File(File(context.cacheDir, "documents"), "droidsample_report.pdf")
                                    pdfEngine.generateSamplePdf(outputFile = outputFile, title = pdfTitle, sections = sections.toList())
                                        .onSuccess { genResult ->
                                            currentPageIndex = 0
                                            onPdfGenerated(genResult)
                                            loadPage(genResult.file, 0, targetWidthPx)
                                        }.onFailure { err ->
                                            errorMessage = err.message ?: "PDF generation failed."
                                            isBusy = false
                                        }
                                }
                            },
                        ),
                        LabAction(
                            label = "Reset",
                            icon = Icons.Filled.Refresh,
                            style = LabActionStyle.OUTLINED,
                            enabled = !isBusy,
                            onClick = { sections.clear(); sections.addAll(defaultPdfSections()) },
                        ),
                    ),
                )
            }
        }

        if (errorMessage != null) {
            item { LabBanner(message = errorMessage.orEmpty(), title = "PDF Error", tone = LabTone.ERROR) }
        }

        if (generatedPdfFile != null) {
            item {
                val totalPages = metadata?.pageCount ?: renderResult?.totalPages ?: 0
                LabSectionCard(
                    title = "PdfRenderer Preview",
                    subtitle = if (totalPages > 0) "Page ${currentPageIndex + 1} / $totalPages" else "No pages",
                    badge = { LabStatusBadge("${targetWidthPx}px", tone = LabTone.INFO) },
                ) {
                    LabChipSelector(
                        options = RENDER_WIDTH_OPTIONS,
                        selected = targetWidthPx,
                        onSelect = { targetWidthPx = it },
                        labelProvider = { "${it}px" },
                    )
                    LabActionRow(
                        listOf(
                            LabAction("Prev", { val prev = (currentPageIndex - 1).coerceAtLeast(0); scope.launch { loadPage(generatedPdfFile, prev, targetWidthPx) } }, Icons.AutoMirrored.Filled.NavigateBefore, LabActionStyle.OUTLINED, !isBusy && currentPageIndex > 0),
                            LabAction("Next", { val next = (currentPageIndex + 1).coerceAtMost((totalPages - 1).coerceAtLeast(0)); scope.launch { loadPage(generatedPdfFile, next, targetWidthPx) } }, Icons.AutoMirrored.Filled.NavigateNext, LabActionStyle.OUTLINED, !isBusy && currentPageIndex < totalPages - 1),
                        ),
                    )
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val rendered = renderResult
                            if (rendered != null) {
                                Image(bitmap = rendered.bitmap.asImageBitmap(), contentDescription = "PDF Page ${rendered.pageIndex + 1}", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
                            } else if (!isBusy) {
                                Text("Tap Generate Sample PDF to render preview", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                            }
                            if (isBusy) CircularProgressIndicator(modifier = Modifier.padding(24.dp).size(36.dp))
                        }
                    }
                }
            }

            item {
                LabSectionCard(
                    title = "PDF Content, Search & Forms (API 35+)",
                    subtitle = "PdfRenderer.Page text, links, search, selection & FormWidgetInfo",
                    badge = {
                        LabStatusBadge(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) "API 35+ Active" else "Compat Mode",
                            tone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) LabTone.SUCCESS else LabTone.WARNING,
                        )
                    },
                ) {
                    LabTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "Search Query",
                    )
                    LabActionRow(
                        listOf(
                            LabAction(
                                label = "Inspect Page",
                                style = LabActionStyle.FILLED,
                                enabled = !isBusy,
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        advancedStatus = null
                                        val res = withContext(Dispatchers.IO) {
                                            ParcelFileDescriptor.open(generatedPdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                                pdfEngine.inspectAdvancedPdfFeatures(pfd, currentPageIndex, searchQuery)
                                            }
                                        }
                                        res.onSuccess { advancedInspection = it }
                                            .onFailure { advancedStatus = it.message ?: "Inspection failed." }
                                        isBusy = false
                                    }
                                },
                            ),
                            LabAction(
                                label = "Write Copy",
                                style = LabActionStyle.TONAL,
                                enabled = !isBusy,
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        val copyFile = File(File(context.cacheDir, "documents"), "droidsample_copy.pdf")
                                        val res = withContext(Dispatchers.IO) {
                                            ParcelFileDescriptor.open(generatedPdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                                pdfEngine.writePdfCopy(pfd, copyFile)
                                            }
                                        }
                                        advancedStatus = res.fold(
                                            onSuccess = { bytes -> "Wrote copy (${LabFormatters.formatBytes(bytes)}) to ${copyFile.name}" },
                                            onFailure = { err -> err.message ?: "Write copy failed." },
                                        )
                                        isBusy = false
                                    }
                                },
                            ),
                            LabAction(
                                label = "Apply Form Edit",
                                style = LabActionStyle.OUTLINED,
                                enabled = !isBusy,
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        val editType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                            FormEditRecord.EDIT_TYPE_CLICK
                                        } else {
                                            0
                                        }
                                        val res = withContext(Dispatchers.IO) {
                                            ParcelFileDescriptor.open(generatedPdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                                pdfEngine.applyFormEdit(pfd, currentPageIndex, 0, editType)
                                            }
                                        }
                                        advancedStatus = res.fold(
                                            onSuccess = { rects -> "applyEdit invalidated $rects rect(s)" },
                                            onFailure = { err -> err.message ?: "Form edit unavailable." },
                                        )
                                        isBusy = false
                                    }
                                },
                            ),
                        ),
                    )
                    if (advancedStatus != null) {
                        LabBanner(message = advancedStatus.orEmpty(), tone = LabTone.INFO)
                    }
                    advancedInspection?.let { info ->
                        LabBooleanRow(
                            label = "Scale For Printing",
                            enabled = info.shouldScaleForPrinting,
                            trueLabel = "Yes",
                            falseLabel = "No",
                        )
                        LabKeyValueList(
                            "Linearization" to info.linearizationTypeLabel,
                            "Form Type" to info.formTypeLabel,
                            "Text Blocks" to "${info.textContentCount}",
                            "Links / Goto" to "${info.linkCount} / ${info.gotoLinkCount}",
                            "Images" to "${info.imageCount}",
                            "Search Matches" to "${info.searchMatchCount}",
                            "Selection" to info.selectionSummary,
                            "Form Widgets" to "${info.formWidgetCount} (${info.formWidgetSummary})",
                            "PdfRendererPreV Pages" to "${info.preVPageCount}",
                            monospace = true,
                        )
                        LabCodeBlock(
                            text = info.extractedTextPreview,
                            title = "Extracted Page Content",
                            maxHeight = 140.dp,
                        )
                    }
                }
            }
        }
    }
}
