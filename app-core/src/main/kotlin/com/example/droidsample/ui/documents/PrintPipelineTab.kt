package com.example.droidsample.ui.documents

import android.content.ComponentName
import android.print.PrintAttributes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.documents.PdfEngine
import com.example.droidsample.documents.PdfGenerationResult
import com.example.droidsample.documents.PrintAttributeConfig
import com.example.droidsample.documents.PrintJobState
import com.example.droidsample.documents.PrintJobSummary
import com.example.droidsample.documents.PrintPipelineAdapter
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.io.File

private const val DEFAULT_PRINT_HTML = """<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <style>
    body { font-family: sans-serif; margin: 24px; color: #1f2937; }
    h1 { color: #0b57d0; border-bottom: 2px solid #e5e7eb; padding-bottom: 8px; }
    table { width: 100%; border-collapse: collapse; margin-top: 16px; }
    th, td { border: 1px solid #d1d5db; padding: 8px 12px; text-align: left; }
    th { background-color: #f3f4f6; }
  </style>
</head>
<body>
  <h1>DroidSample Print Summary</h1>
  <p>Generated via offscreen WebView.createPrintDocumentAdapter().</p>
  <table>
    <tr><th>Component</th><th>Pipeline</th><th>Status</th></tr>
    <tr><td>PDF Report</td><td>PrintDocumentAdapter</td><td>Ready</td></tr>
    <tr><td>HTML Document</td><td>WebView Print Adapter</td><td>Ready</td></tr>
  </table>
</body>
</html>"""

/**
 * Interactive tab for dispatching local PDF and HTML print jobs via [PrintPipelineAdapter]
 * and observing live [PrintJobState].
 */
@Composable
internal fun PrintPipelineTab(
    printAdapter: PrintPipelineAdapter,
    pdfEngine: PdfEngine,
    generatedPdfFile: File?,
    onPdfGenerated: (PdfGenerationResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val printState by printAdapter.printState.collectAsStateWithLifecycle()

    var pdfJobName by remember { mutableStateOf("DroidSample PDF Report") }
    var htmlJobName by remember { mutableStateOf("DroidSample HTML Summary") }
    var htmlContent by remember { mutableStateOf(DEFAULT_PRINT_HTML) }
    var localError by remember { mutableStateOf<String?>(null) }
    var isGeneratingPdf by remember { mutableStateOf(false) }
    var attrConfig by remember { mutableStateOf(PrintAttributeConfig()) }
    var printedPdfStatus by remember { mutableStateOf<String?>(null) }
    var activePrintJobs by remember { mutableStateOf<List<PrintJobSummary>>(emptyList()) }
    var printServiceCheck by remember { mutableStateOf<String?>(null) }

    val builtAttributes = remember(attrConfig) { printAdapter.buildPrintAttributes(attrConfig) }
    val attributesSummary = remember(builtAttributes) { printAdapter.describePrintAttributes(builtAttributes) }

    val pdfFile = generatedPdfFile?.takeIf { it.exists() }

    LabTabPage(modifier = modifier) {
        item { PrintJobStateBanner(printState = printState) }

        if (activity == null) {
            item {
                LabBanner(
                    message = "An Activity context is required to launch the system PrintManager dialog.",
                    title = "Activity Unavailable",
                    tone = LabTone.ERROR,
                )
            }
        }

        if (localError != null) {
            item { LabBanner(message = localError.orEmpty(), title = "Print Error", tone = LabTone.ERROR) }
        }

        item {
            LabSectionCard(
                title = "Print Local PDF",
                subtitle = if (pdfFile != null) {
                    "Ready: ${pdfFile.name} (${LabFormatters.formatBytes(pdfFile.length())})"
                } else {
                    "No PDF generated yet. Generate one here or on the PDF Engine tab."
                },
                icon = Icons.Filled.PictureAsPdf,
            ) {
                LabTextField(value = pdfJobName, onValueChange = { pdfJobName = it }, label = "PDF Print Job Name")
                val actions = buildList {
                    add(
                        LabAction(
                            label = "Print PDF",
                            icon = Icons.Filled.Print,
                            style = LabActionStyle.FILLED,
                            enabled = activity != null && pdfFile != null && pdfJobName.isNotBlank(),
                            onClick = {
                                localError = null
                                if (activity == null) {
                                    localError = "No Activity available to launch print dialog."
                                } else if (pdfFile == null) {
                                    localError = "Generate a sample PDF first."
                                } else {
                                    printAdapter.printPdfFile(
                                        activity = activity,
                                        jobName = pdfJobName,
                                        pdfFile = pdfFile,
                                        printAttributes = builtAttributes,
                                    ).onFailure { localError = it.message ?: "Unable to print PDF." }
                                }
                            },
                        ),
                    )
                    if (pdfFile == null) {
                        add(
                            LabAction(
                                label = if (isGeneratingPdf) "Generating..." else "Generate PDF",
                                style = LabActionStyle.TONAL,
                                enabled = !isGeneratingPdf,
                                onClick = {
                                    scope.launch {
                                        isGeneratingPdf = true
                                        localError = null
                                        val outputFile = File(File(context.cacheDir, "documents"), "droidsample_report.pdf")
                                        pdfEngine.generateSamplePdf(outputFile = outputFile, title = "DroidSample Print Report", sections = defaultPdfSections())
                                            .onSuccess { onPdfGenerated(it) }
                                            .onFailure { localError = it.message ?: "Failed to generate PDF." }
                                        isGeneratingPdf = false
                                    }
                                },
                            ),
                        )
                    }
                }
                LabActionRow(actions)
            }
        }

        item {
            LabSectionCard(title = "Print HTML Document", icon = Icons.Filled.Code) {
                LabTextField(value = htmlJobName, onValueChange = { htmlJobName = it }, label = "HTML Print Job Name")
                LabTextField(value = htmlContent, onValueChange = { htmlContent = it }, label = "HTML Content", singleLine = false, monospace = true)
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Print HTML",
                            icon = Icons.Filled.Print,
                            style = LabActionStyle.FILLED,
                            enabled = activity != null && htmlJobName.isNotBlank() && htmlContent.isNotBlank(),
                            onClick = {
                                localError = null
                                if (activity != null) {
                                    printAdapter.printHtmlDocument(
                                        activity = activity,
                                        jobName = htmlJobName,
                                        htmlContent = htmlContent,
                                        printAttributes = builtAttributes,
                                    ).onFailure { localError = it.message ?: "Unable to print HTML." }
                                }
                            },
                        ),
                        LabAction("Release WebView", { printAdapter.release() }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "PrintAttributes & PrintedPdfDocument",
                subtitle = attributesSummary,
                icon = Icons.Filled.Print,
            ) {
                LabChipSelector(
                    options = listOf(PrintAttributes.COLOR_MODE_COLOR, PrintAttributes.COLOR_MODE_MONOCHROME),
                    selected = attrConfig.colorMode,
                    onSelect = { attrConfig = attrConfig.copy(colorMode = it) },
                    labelProvider = { if (it == PrintAttributes.COLOR_MODE_COLOR) "Color" else "Monochrome" },
                )
                LabChipSelector(
                    options = listOf(
                        PrintAttributes.DUPLEX_MODE_NONE,
                        PrintAttributes.DUPLEX_MODE_LONG_EDGE,
                        PrintAttributes.DUPLEX_MODE_SHORT_EDGE,
                    ),
                    selected = attrConfig.duplexMode,
                    onSelect = { attrConfig = attrConfig.copy(duplexMode = it) },
                    labelProvider = {
                        when (it) {
                            PrintAttributes.DUPLEX_MODE_LONG_EDGE -> "Duplex Long"
                            PrintAttributes.DUPLEX_MODE_SHORT_EDGE -> "Duplex Short"
                            else -> "Simplex"
                        }
                    },
                )
                LabChipSelector(
                    options = listOf("ISO_A4", "NA_LETTER", "ISO_A5"),
                    selected = attrConfig.mediaSizeId,
                    onSelect = { attrConfig = attrConfig.copy(mediaSizeId = it) },
                    labelProvider = { it },
                )
                LabKeyValueList(
                    "Color Mode" to "${attrConfig.colorMode}",
                    "Duplex Mode" to "${attrConfig.duplexMode}",
                    "Media Size" to attrConfig.mediaSizeId,
                    "Resolution" to "${attrConfig.horizontalDpi}x${attrConfig.verticalDpi} dpi",
                    "Min Margins" to "${attrConfig.marginMils} mils",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Export PrintedPdfDocument",
                            style = LabActionStyle.FILLED,
                            onClick = {
                                val outFile = File(File(context.cacheDir, "documents"), "printed_pdf_doc.pdf")
                                printAdapter.exportPrintedPdf(
                                    context = context,
                                    outputFile = outFile,
                                    title = "DroidSample PrintedPdfDocument",
                                    body = "Exported with $attributesSummary",
                                    config = attrConfig,
                                ).onSuccess { res ->
                                    printedPdfStatus = "Exported ${res.file.name} (${LabFormatters.formatBytes(res.fileSizeBytes)}, ${res.pageCount} page)"
                                    onPdfGenerated(res)
                                }.onFailure { err ->
                                    localError = err.message ?: "PrintedPdfDocument export failed."
                                }
                            },
                        ),
                        LabAction(
                            label = "Inspect PrintJobs",
                            style = LabActionStyle.TONAL,
                            onClick = {
                                activePrintJobs = printAdapter.inspectPrintJobs(context)
                                val enabled = printAdapter.isPrintServiceEnabled(
                                    context,
                                    ComponentName("com.android.bips", "com.android.bips.BuiltInPrintService"),
                                )
                                printServiceCheck = "BuiltInPrintService enabled=$enabled (${activePrintJobs.size} jobs)"
                            },
                        ),
                    ),
                )
                if (printedPdfStatus != null) {
                    LabBanner(message = printedPdfStatus.orEmpty(), tone = LabTone.SUCCESS)
                }
                if (printServiceCheck != null) {
                    LabBanner(message = printServiceCheck.orEmpty(), tone = LabTone.INFO)
                }
            }
        }

        if (activePrintJobs.isNotEmpty()) {
            item {
                LabSectionCard(
                    title = "Active PrintManager Jobs",
                    badge = { LabStatusBadge("${activePrintJobs.size}", tone = LabTone.INFO) },
                ) {
                    activePrintJobs.forEach { job ->
                        LabKeyValueList(
                            "Job ID" to job.id,
                            "Label" to job.label,
                            "State" to job.stateLabel,
                            monospace = true,
                        )
                        LabBooleanList(
                            "Started" to job.isStarted,
                            "Queued" to job.isQueued,
                            "Blocked" to job.isBlocked,
                            "Completed" to job.isCompleted,
                            "Cancelled" to job.isCancelled,
                            "Failed" to job.isFailed,
                            trueLabel = "Yes",
                            falseLabel = "No",
                        )
                        LabActionRow(
                            listOf(
                                LabAction(
                                    label = "Cancel",
                                    style = LabActionStyle.OUTLINED,
                                    onClick = {
                                        printAdapter.cancelPrintJob(context, job.id)
                                        activePrintJobs = printAdapter.inspectPrintJobs(context)
                                    },
                                ),
                                LabAction(
                                    label = "Restart",
                                    style = LabActionStyle.TONAL,
                                    onClick = {
                                        printAdapter.restartPrintJob(context, job.id)
                                        activePrintJobs = printAdapter.inspectPrintJobs(context)
                                    },
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** Displays a semantic [LabBanner] summarizing the current [PrintJobState]. */
@Composable
private fun PrintJobStateBanner(printState: PrintJobState) {
    when (printState) {
        PrintJobState.Idle -> LabBanner("No active print job dispatched.", title = "Print Job State: Idle", tone = LabTone.NEUTRAL, icon = Icons.Filled.Print)
        is PrintJobState.Started -> LabBanner("Job ID: ${printState.printJobId ?: "pending"}", title = "Print Job Started: ${printState.jobName}", tone = LabTone.PRIMARY, icon = Icons.Filled.HourglassTop)
        is PrintJobState.Completed -> LabBanner("Job \"${printState.jobName}\" finished streaming.", title = "Print Job Completed", tone = LabTone.SUCCESS, icon = Icons.Filled.CheckCircle)
        is PrintJobState.Cancelled -> LabBanner("Job \"${printState.jobName}\" was cancelled.", title = "Print Job Cancelled", tone = LabTone.WARNING, icon = Icons.Filled.Cancel)
        is PrintJobState.Failed -> LabBanner(printState.reason, title = "Print Job Failed: ${printState.jobName}", tone = LabTone.ERROR, icon = Icons.Filled.Error)
    }
}
