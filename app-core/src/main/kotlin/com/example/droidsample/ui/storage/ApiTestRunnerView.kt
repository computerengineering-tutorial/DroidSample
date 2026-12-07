package com.example.droidsample.ui.storage

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.storage.AppFileProviderHelper
import com.example.droidsample.storage.FeatureTestResult
import com.example.droidsample.storage.TestStatus
import com.example.droidsample.storage.TestSuiteReport
import com.example.droidsample.storage.TestSuiteRunner
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays the API diagnostic test runner view, allowing users to run, filter by category,
 * inspect, and export or share [TestSuiteReport] results.
 */
@Composable
fun ApiTestRunnerView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val runner = remember { TestSuiteRunner(context) }
    val fileProviderHelper = remember { AppFileProviderHelper(context) }

    var report by remember { mutableStateOf<TestSuiteReport?>(null) }
    var isRunning by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    var exportDialogContent by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun runTests() {
        isRunning = true
        report = runner.runAllDiagnostics()
        isRunning = false
    }

    LaunchedEffect(Unit) { if (report == null) runTests() }

    val categories = remember(report) {
        listOf("All") + report?.results.orEmpty().map { it.category }.distinct()
    }
    val filteredResults = remember(report, selectedCategory) {
        val list = report?.results.orEmpty()
        if (selectedCategory == "All") list else list.filter { it.category == selectedCategory }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Master API Diagnostic Suite",
                subtitle = report?.deviceModel ?: "Android Diagnostics",
                icon = Icons.Default.CheckCircle,
                headerAction = {
                    Button(onClick = ::runTests, enabled = !isRunning) {
                        if (isRunning) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Run All")
                    }
                },
            ) {
                report?.let { rep ->
                    LabMetricGrid(
                        metrics = listOf(
                            LabMetric("Pass", rep.passCount.toString(), tone = LabTone.SUCCESS),
                            LabMetric("Fail", rep.failCount.toString(), tone = LabTone.ERROR),
                            LabMetric("Blocked", rep.blockedCount.toString(), tone = LabTone.WARNING),
                            LabMetric("N/A", rep.unsupportedCount.toString(), tone = LabTone.NEUTRAL),
                        ),
                        columns = 4,
                    )
                    LinearProgressIndicator(
                        progress = { (rep.passRatePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Pass Rate: ${String.format(Locale.US, "%.1f", rep.passRatePercent)}% (${rep.passCount}/${rep.totalTests})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LabQuickActions(
                        "Export MD" to { exportDialogContent = "Markdown Capability Report" to TestSuiteRunner.exportToMarkdown(rep) },
                        "Export JSON" to { exportDialogContent = "JSON Diagnostic Report" to TestSuiteRunner.exportToJson(rep) },
                        style = LabActionStyle.OUTLINED,
                    )
                }
            }
        }

        item {
            LabChipSelector(
                options = categories,
                selected = selectedCategory,
                onSelect = { selectedCategory = it },
                labelProvider = { it },
                scrollable = true,
            )
        }

        items(filteredResults, key = { "${it.featureId}_${it.apiName}" }) { test ->
            TestResultCard(test = test)
        }
    }

    exportDialogContent?.let { (title, content) ->
        AlertDialog(
            onDismissRequest = { exportDialogContent = null },
            title = { Text(title) },
            text = { LabCodeBlock(text = content, maxHeight = 320.dp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("DroidSample Report", content))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("Copy") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        try {
                            val fileName = if (title.contains("JSON")) "diagnostic_report.json" else "diagnostic_report.md"
                            val (_, uri) = fileProviderHelper.createShareableSampleFile(fileName = fileName, content = content)
                            val shareIntent = fileProviderHelper.createShareIntent(uri = uri, mimeType = "text/plain", subject = title)
                            context.startActivity(Intent.createChooser(shareIntent, "Share Report"))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Share error: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("Share") }
            },
        )
    }
}

/**
 * Displays an expandable card for a single [FeatureTestResult] showing its status badge
 * and detailed output when expanded.
 */
@Composable
private fun TestResultCard(test: FeatureTestResult) {
    val tone = when (test.status) {
        TestStatus.PASS -> LabTone.SUCCESS
        TestStatus.FAIL -> LabTone.ERROR
        TestStatus.BLOCKED -> LabTone.WARNING
        TestStatus.UNSUPPORTED -> LabTone.NEUTRAL
    }
    LabCollapsibleSection(
        title = "[${test.featureId}] ${test.apiName}",
        subtitle = "${test.category} • Min SDK ${test.minSdk}",
        badge = { LabStatusBadge(text = test.status.name, tone = tone) },
    ) {
        LabCodeBlock(text = test.outputData, title = "Output Data")
        val extras = buildList {
            test.permissionRequired?.let { add("Permission" to it) }
            test.roleRequired?.let { add("Role" to it) }
            test.errorMessage?.let { add("Error" to it) }
        }
        if (extras.isNotEmpty()) {
            LabKeyValueList(items = extras, monospace = true)
        }
    }
}
