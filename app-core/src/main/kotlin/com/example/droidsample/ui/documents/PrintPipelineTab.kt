package com.example.droidsample.ui.documents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.documents.PdfEngine
import com.example.droidsample.documents.PdfGenerationResult
import com.example.droidsample.documents.PrintJobState
import com.example.droidsample.documents.PrintPipelineAdapter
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PrintJobStateCard(printState = printState)

        if (activity == null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "An Activity context is required to launch the system PrintManager dialog.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (localError != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = localError.orEmpty(),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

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
                        text = "Print Local PDF",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                OutlinedTextField(
                    value = pdfJobName,
                    onValueChange = { pdfJobName = it },
                    label = { Text("PDF Print Job Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = if (generatedPdfFile != null && generatedPdfFile.exists()) {
                        "Ready: ${generatedPdfFile.name} (${generatedPdfFile.length()} bytes)"
                    } else {
                        "No PDF generated yet. Generate one here or on the PDF Engine tab."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            localError = null
                            val hostActivity = activity
                            val file = generatedPdfFile
                            if (hostActivity == null) {
                                localError = "No Activity available to launch print dialog."
                                return@Button
                            }
                            if (file == null || !file.exists()) {
                                localError = "Generate a sample PDF first."
                                return@Button
                            }
                            printAdapter.printPdfFile(
                                activity = hostActivity,
                                jobName = pdfJobName,
                                pdfFile = file,
                            ).onFailure { err ->
                                localError = err.message ?: "Unable to print PDF."
                            }
                        },
                        enabled = activity != null &&
                            generatedPdfFile != null &&
                            generatedPdfFile.exists() &&
                            pdfJobName.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Print PDF")
                    }

                    if (generatedPdfFile == null || !generatedPdfFile.exists()) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    isGeneratingPdf = true
                                    localError = null
                                    val outputFile = File(
                                        File(context.cacheDir, "documents"),
                                        "droidsample_report.pdf",
                                    )
                                    pdfEngine.generateSamplePdf(
                                        outputFile = outputFile,
                                        title = "DroidSample Print Report",
                                        sections = defaultPdfSections(),
                                    ).onSuccess { result ->
                                        onPdfGenerated(result)
                                    }.onFailure { err ->
                                        localError = err.message ?: "Failed to generate PDF."
                                    }
                                    isGeneratingPdf = false
                                }
                            },
                            enabled = !isGeneratingPdf,
                        ) {
                            Text(if (isGeneratingPdf) "Generating..." else "Generate PDF")
                        }
                    }
                }
            }
        }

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
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Print HTML Document",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                OutlinedTextField(
                    value = htmlJobName,
                    onValueChange = { htmlJobName = it },
                    label = { Text("HTML Print Job Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = htmlContent,
                    onValueChange = { htmlContent = it },
                    label = { Text("HTML Content") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            localError = null
                            val hostActivity = activity ?: return@Button
                            printAdapter.printHtmlDocument(
                                activity = hostActivity,
                                jobName = htmlJobName,
                                htmlContent = htmlContent,
                            ).onFailure { err ->
                                localError = err.message ?: "Unable to print HTML."
                            }
                        },
                        enabled = activity != null &&
                            htmlJobName.isNotBlank() &&
                            htmlContent.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Print HTML")
                    }

                    OutlinedButton(
                        onClick = { printAdapter.release() },
                    ) {
                        Text("Release WebView")
                    }
                }
            }
        }
    }
}

/** Displays a status card summarizing the current [PrintJobState]. */
@Composable
private fun PrintJobStateCard(printState: PrintJobState) {
    val (containerColor, contentColor, icon, title, subtitle) = when (printState) {
        PrintJobState.Idle -> PrintStateUi(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            icon = Icons.Filled.Print,
            title = "Print Job State: Idle",
            subtitle = "No active print job dispatched.",
        )

        is PrintJobState.Started -> PrintStateUi(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = Icons.Filled.HourglassTop,
            title = "Print Job Started: ${printState.jobName}",
            subtitle = "Job ID: ${printState.printJobId ?: "pending"}",
        )

        is PrintJobState.Completed -> PrintStateUi(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            icon = Icons.Filled.CheckCircle,
            title = "Print Job Completed",
            subtitle = "Job \"${printState.jobName}\" finished streaming.",
        )

        is PrintJobState.Cancelled -> PrintStateUi(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            icon = Icons.Filled.Cancel,
            title = "Print Job Cancelled",
            subtitle = "Job \"${printState.jobName}\" was cancelled.",
        )

        is PrintJobState.Failed -> PrintStateUi(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            icon = Icons.Filled.Error,
            title = "Print Job Failed: ${printState.jobName}",
            subtitle = printState.reason,
        )
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** UI styling and text attributes mapped from a [PrintJobState] for display in [PrintJobStateCard]. */
private data class PrintStateUi(
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
)
