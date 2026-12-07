package com.example.droidsample.ui.documents

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.documents.PdfEngine
import com.example.droidsample.documents.PdfGenerationResult
import com.example.droidsample.documents.PrintPipelineAdapter
import com.example.droidsample.documents.RichTextAndSpellCheckLab
import com.example.droidsample.documents.WebViewBridgeEngine
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import java.io.File

/** Tab destinations for the Documents & Web screen. */
private enum class DocumentsTab(val label: String, val icon: ImageVector) {
    PDF("PDF Engine", Icons.Filled.PictureAsPdf),
    PRINT("Print Pipeline", Icons.Filled.Print),
    WEBVIEW("WebView Bridge", Icons.Filled.Javascript),
    RICH_TEXT_SPELLCHECK("Rich Text & Spell", Icons.Filled.Spellcheck),
}

/**
 * Interactive showcase screen for PDF generation/rendering, Android Print Pipeline,
 * and instrumented WebView JavaScript bridge.
 */
@Composable
fun DocumentsWebScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pdfEngine = remember { PdfEngine() }
    val printAdapter = remember { PrintPipelineAdapter() }
    val bridgeEngine = remember(context) { WebViewBridgeEngine(context) }
    val richTextLab = remember { RichTextAndSpellCheckLab() }
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(printAdapter) {
        onDispose { printAdapter.release() }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var generatedPdfFile by remember { mutableStateOf<File?>(null) }
    var lastGenerationResult by remember { mutableStateOf<PdfGenerationResult?>(null) }
    val tabs = remember { DocumentsTab.entries.map { LabTab(it.label, it.icon) } }

    DroidLabScaffold(
        title = "Documents & Web",
        subtitle = "PDF Engine · Print Pipeline · WebView Bridge",
        onBack = onBack,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) {
        when (DocumentsTab.entries[selectedTabIndex]) {
            DocumentsTab.PDF -> PdfEngineTab(
                pdfEngine = pdfEngine,
                generatedPdfFile = generatedPdfFile,
                lastGenerationResult = lastGenerationResult,
                onPdfGenerated = { result ->
                    generatedPdfFile = result.file
                    lastGenerationResult = result
                },
            )
            DocumentsTab.PRINT -> PrintPipelineTab(
                printAdapter = printAdapter,
                pdfEngine = pdfEngine,
                generatedPdfFile = generatedPdfFile,
                onPdfGenerated = { result ->
                    generatedPdfFile = result.file
                    lastGenerationResult = result
                },
            )
            DocumentsTab.WEBVIEW -> WebViewBridgeTab(bridgeEngine = bridgeEngine)
            DocumentsTab.RICH_TEXT_SPELLCHECK -> RichTextSpellCheckTab(lab = richTextLab)
        }
    }
}

/** Walks the [Context] hierarchy to find the hosting [Activity], or null if none exists. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
