package com.example.droidsample.ui.documents

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.unit.dp
import com.example.droidsample.documents.PdfEngine
import com.example.droidsample.documents.PdfGenerationResult
import com.example.droidsample.documents.PrintPipelineAdapter
import com.example.droidsample.documents.WebViewBridgeEngine
import java.io.File

/** Tab destinations for the Documents & Web screen. */
private enum class DocumentsTab(
    val label: String,
    val icon: ImageVector,
) {
    PDF("PDF Engine", Icons.Filled.PictureAsPdf),
    PRINT("Print Pipeline", Icons.Filled.Print),
    WEBVIEW("WebView Bridge", Icons.Filled.Javascript),
}

/**
 * Interactive showcase screen for PDF generation/rendering, Android Print Pipeline,
 * and instrumented WebView JavaScript bridge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsWebScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pdfEngine = remember { PdfEngine() }
    val printAdapter = remember { PrintPipelineAdapter() }
    val bridgeEngine = remember(context) { WebViewBridgeEngine(context) }

    DisposableEffect(printAdapter) {
        onDispose {
            printAdapter.release()
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var generatedPdfFile by remember { mutableStateOf<File?>(null) }
    var lastGenerationResult by remember { mutableStateOf<PdfGenerationResult?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Documents & Web") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
            ) {
                DocumentsTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.label) },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                            )
                        },
                    )
                }
            }

            when (DocumentsTab.entries[selectedTabIndex]) {
                DocumentsTab.PDF -> PdfEngineTab(
                    pdfEngine = pdfEngine,
                    generatedPdfFile = generatedPdfFile,
                    lastGenerationResult = lastGenerationResult,
                    onPdfGenerated = { result ->
                        generatedPdfFile = result.file
                        lastGenerationResult = result
                    },
                    modifier = Modifier.weight(1f),
                )

                DocumentsTab.PRINT -> PrintPipelineTab(
                    printAdapter = printAdapter,
                    pdfEngine = pdfEngine,
                    generatedPdfFile = generatedPdfFile,
                    onPdfGenerated = { result ->
                        generatedPdfFile = result.file
                        lastGenerationResult = result
                    },
                    modifier = Modifier.weight(1f),
                )

                DocumentsTab.WEBVIEW -> WebViewBridgeTab(
                    bridgeEngine = bridgeEngine,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Walks the [Context] hierarchy to find the hosting [Activity], or null if none exists. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
