package com.example.droidsample.ui.documents

import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.documents.PdfDocumentMetadata
import com.example.droidsample.documents.PdfEngine
import com.example.droidsample.documents.PdfGenerationResult
import com.example.droidsample.documents.PdfRenderResult
import com.example.droidsample.documents.PdfSection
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
@OptIn(ExperimentalLayoutApi::class)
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

    suspend fun loadPage(file: File, pageIndex: Int, widthPx: Int) {
        isBusy = true
        errorMessage = null
        try {
            val (metaResult, pageResult) = withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val meta = pdfEngine.inspectPdfMetadata(
                        parcelFileDescriptor = pfd,
                        fileName = file.name,
                        currentPageIndex = pageIndex,
                    )
                    val rendered = if (meta.getOrNull()?.pageCount ?: 0 > 0) {
                        val safeIdx = pageIndex.coerceIn(0, (meta.getOrNull()?.pageCount ?: 1) - 1)
                        pdfEngine.renderPdfPage(
                            parcelFileDescriptor = pfd,
                            pageIndex = safeIdx,
                            targetWidthPx = widthPx,
                        )
                    } else {
                        null
                    }
                    meta to rendered
                }
            }
            metaResult.onSuccess { metadata = it }
                .onFailure { errorMessage = it.message ?: "Failed to inspect PDF metadata." }
            pageResult?.onSuccess {
                renderResult = it
                currentPageIndex = it.pageIndex
            }?.onFailure {
                errorMessage = it.message ?: "Failed to render PDF page."
            }
        } catch (t: Throwable) {
            errorMessage = t.message ?: "Unable to open PDF file."
        } finally {
            isBusy = false
        }
    }

    LaunchedEffect(generatedPdfFile, targetWidthPx) {
        val file = generatedPdfFile ?: return@LaunchedEffect
        if (file.exists()) {
            loadPage(file, currentPageIndex, targetWidthPx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "PDF Generator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                OutlinedTextField(
                    value = pdfTitle,
                    onValueChange = { pdfTitle = it },
                    label = { Text("Report Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Sections (${sections.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newHeading,
                        onValueChange = { newHeading = it },
                        label = { Text("New Section Heading") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = {
                            if (newHeading.isNotBlank() && newBody.isNotBlank()) {
                                sections.add(PdfSection(newHeading.trim(), newBody.trim()))
                                newHeading = ""
                                newBody = ""
                            }
                        },
                        enabled = newHeading.isNotBlank() && newBody.isNotBlank(),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Add")
                    }
                }

                OutlinedTextField(
                    value = newBody,
                    onValueChange = { newBody = it },
                    label = { Text("New Section Body") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                errorMessage = null
                                val outputFile = File(
                                    File(context.cacheDir, "documents"),
                                    "droidsample_report.pdf",
                                )
                                val result = pdfEngine.generateSamplePdf(
                                    outputFile = outputFile,
                                    title = pdfTitle,
                                    sections = sections.toList(),
                                )
                                result.onSuccess { genResult ->
                                    currentPageIndex = 0
                                    onPdfGenerated(genResult)
                                    loadPage(genResult.file, 0, targetWidthPx)
                                }.onFailure { err ->
                                    errorMessage = err.message ?: "PDF generation failed."
                                    isBusy = false
                                }
                            }
                        },
                        enabled = !isBusy && pdfTitle.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Generate Sample PDF")
                    }

                    OutlinedButton(
                        onClick = {
                            sections.clear()
                            sections.addAll(defaultPdfSections())
                        },
                        enabled = !isBusy,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Reset")
                    }
                }
            }
        }

        if (errorMessage != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (lastGenerationResult != null || metadata != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Document Telemetry",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    lastGenerationResult?.let { gen ->
                        Text(
                            text = "File: ${gen.file.name} • ${gen.fileSizeBytes} bytes • ${gen.pageCount} page(s)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    metadata?.let { meta ->
                        val renderMs = renderResult?.renderTimeMs?.let { " • Rendered in ${it}ms" } ?: ""
                        Text(
                            text = "Page ${meta.currentPageIndex + 1} of ${meta.pageCount} " +
                                "(${meta.pageWidth}×${meta.pageHeight} pt)$renderMs",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        if (generatedPdfFile != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "PdfRenderer Preview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Render Width:",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        RENDER_WIDTH_OPTIONS.forEach { widthOption ->
                            FilterChip(
                                selected = targetWidthPx == widthOption,
                                onClick = { targetWidthPx = widthOption },
                                label = { Text("${widthOption}px") },
                            )
                        }
                    }

                    val totalPages = metadata?.pageCount ?: renderResult?.totalPages ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = {
                                val prev = (currentPageIndex - 1).coerceAtLeast(0)
                                scope.launch { loadPage(generatedPdfFile, prev, targetWidthPx) }
                            },
                            enabled = !isBusy && currentPageIndex > 0,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous page")
                            Text("Prev")
                        }

                        Text(
                            text = if (totalPages > 0) {
                                "Page ${currentPageIndex + 1} / $totalPages"
                            } else {
                                "No pages"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )

                        OutlinedButton(
                            onClick = {
                                val next = (currentPageIndex + 1).coerceAtMost((totalPages - 1).coerceAtLeast(0))
                                scope.launch { loadPage(generatedPdfFile, next, targetWidthPx) }
                            },
                            enabled = !isBusy && currentPageIndex < totalPages - 1,
                        ) {
                            Text("Next")
                            Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next page")
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val rendered = renderResult
                            if (rendered != null) {
                                Image(
                                    bitmap = rendered.bitmap.asImageBitmap(),
                                    contentDescription = "PDF Page ${rendered.pageIndex + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (!isBusy) {
                                Text(
                                    text = "Tap Generate Sample PDF to render preview",
                                    color = Color.DarkGray,
                                    modifier = Modifier.padding(24.dp),
                                )
                            }

                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(24.dp)
                                        .size(36.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
