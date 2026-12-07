package com.example.droidsample.ui.appsearch

import android.app.appfunctions.AppFunctionManager
import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.appsearch.AppFunctionStateSnapshot
import com.example.droidsample.appsearch.AppSearchAiManager
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

private val SAMPLE_FUNCTION_IDS = listOf(
    "com.example.droidsample.searchNotes",
    "com.example.droidsample.createNote",
    "com.example.droidsample.summarizePage",
)

/**
 * Interactive tab for inspecting and toggling `AppFunctionManager` (API 36)
 * and `ContentCaptureManager` (API 29+).
 */
@Composable
fun AppFunctionsAndCaptureTab(
    manager: AppSearchAiManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appFunctionsSupported = remember { manager.isAppFunctionsSupported() }
    var functionId by remember { mutableStateOf(SAMPLE_FUNCTION_IDS.first()) }
    var targetPackage by remember { mutableStateOf(context.packageName) }
    var executionQuery by remember { mutableStateOf("AppSearch") }
    var functionSnapshot by remember { mutableStateOf<AppFunctionStateSnapshot?>(null) }
    var executionOutput by remember { mutableStateOf<String?>(null) }
    var captureSnapshot by remember { mutableStateOf(manager.inspectContentCapture()) }
    val captureSupported = remember { manager.isContentCaptureSupported() }
    var locusIdInput by remember { mutableStateOf("locus-notes-1") }
    var usePrefixFlag by remember { mutableStateOf(false) }
    var shareOutput by remember { mutableStateOf<String?>(null) }
    val exceptionCatalog = remember { manager.getAppFunctionExceptionCatalog() }

    fun updateAppFunctionState(label: String, stateProvider: () -> Int) {
        if (Build.VERSION.SDK_INT >= 36) {
            scope.launch {
                manager.setAppFunctionState(functionId.trim(), stateProvider())
                    .onSuccess { functionSnapshot = it; onShowMessage("Set $label") }
                    .onFailure { onShowMessage(it.message ?: "Set failed") }
            }
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(title = "AppFunctionManager (API 36)", icon = Icons.Default.Functions) {
                LabBanner(
                    message = if (appFunctionsSupported) "Supported on Android 16 (API ${Build.VERSION.SDK_INT})" else "Requires Android 16 (API 36). Current API: ${Build.VERSION.SDK_INT}",
                    tone = if (appFunctionsSupported) LabTone.SUCCESS else LabTone.WARNING,
                )
                LabChipSelector(SAMPLE_FUNCTION_IDS, functionId, { functionId = it }, { it.substringAfterLast('.') })
                LabTextField(functionId, { functionId = it }, "Function Identifier", monospace = true)
                val controlsEnabled = appFunctionsSupported && functionId.isNotBlank()
                LabActionRow(
                    listOf(
                        LabAction("Query Enabled", {
                            scope.launch {
                                manager.queryAppFunctionState(functionId.trim())
                                    .onSuccess { functionSnapshot = it; onShowMessage("Queried $functionId") }
                                    .onFailure { onShowMessage(it.message ?: "Query failed") }
                            }
                        }, enabled = controlsEnabled),
                        LabAction("DEFAULT", { updateAppFunctionState("DEFAULT") { if (Build.VERSION.SDK_INT >= 36) AppFunctionManager.APP_FUNCTION_STATE_DEFAULT else 0 } }, style = LabActionStyle.OUTLINED, enabled = controlsEnabled),
                        LabAction("ENABLED", { updateAppFunctionState("ENABLED") { if (Build.VERSION.SDK_INT >= 36) AppFunctionManager.APP_FUNCTION_STATE_ENABLED else 1 } }, style = LabActionStyle.OUTLINED, enabled = controlsEnabled),
                        LabAction("DISABLED", { updateAppFunctionState("DISABLED") { if (Build.VERSION.SDK_INT >= 36) AppFunctionManager.APP_FUNCTION_STATE_DISABLED else 2 } }, style = LabActionStyle.OUTLINED, enabled = controlsEnabled),
                    ),
                )
                functionSnapshot?.let { snap ->
                    LabInfoSection(
                        "Function State Snapshot",
                        "State" to snap.stateLabel,
                        "State Code" to snap.stateCode.toString(),
                        "Function" to snap.functionId,
                        "Enabled" to snap.enabled.toString(),
                        monospace = true,
                    )
                    snap.lastExecutionResult?.let { LabCodeBlock(text = it, title = "Last Execution Result") }
                    snap.errorMessage?.let { LabBanner(message = it, title = "Note", tone = LabTone.ERROR) }
                }
                HorizontalDivider()
                LabTextField(targetPackage, { targetPackage = it }, "Target Package", monospace = true)
                LabTextField(executionQuery, { executionQuery = it }, "ExecuteAppFunctionRequest param 'query'")
                Button(
                    enabled = controlsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            manager.executeSampleAppFunction(targetPackage = targetPackage.trim(), functionId = functionId.trim(), paramQuery = executionQuery.trim())
                                .onSuccess {
                                    executionOutput = it
                                    functionSnapshot = (functionSnapshot ?: AppFunctionStateSnapshot(
                                        functionId = functionId.trim(),
                                        enabled = null,
                                        stateCode = 0,
                                        stateLabel = "EXECUTED",
                                    )).copy(lastExecutionResult = it)
                                    onShowMessage("Executed $functionId")
                                }
                                .onFailure {
                                    val errText = "Error: ${it.message}"
                                    executionOutput = errText
                                    functionSnapshot = (functionSnapshot ?: AppFunctionStateSnapshot(
                                        functionId = functionId.trim(),
                                        enabled = null,
                                        stateCode = 0,
                                        stateLabel = "ERROR",
                                    )).copy(lastExecutionResult = errText)
                                    onShowMessage(it.message ?: "Execution failed")
                                }
                        }
                    },
                ) { Text("Execute AppFunction") }
                executionOutput?.let { LabCodeBlock(text = it, title = "Execution Output") }
                if (exceptionCatalog.isNotEmpty()) {
                    LabCollapsibleSection(title = "AppFunctionException Constants (${exceptionCatalog.size})") {
                        LabCodeBlock(text = exceptionCatalog.joinToString("\n") { (name, code) -> "$name = $code" })
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "ContentCaptureManager (API 29+)",
                subtitle = if (captureSnapshot.isSupported) "Service Available" else "Unavailable",
                icon = Icons.Default.Visibility,
            ) {
                LabSwitchRow("Enable ContentCapture", captureSnapshot.isEnabled, { enabled ->
                    manager.setContentCaptureEnabled(enabled)
                        .onSuccess { captureSnapshot = manager.inspectContentCapture(); onShowMessage("ContentCapture enabled=$it") }
                        .onFailure { onShowMessage(it.message ?: "Toggle failed") }
                }, enabled = captureSnapshot.isSupported)
                LabKeyValueList("SDK Support" to if (captureSupported) "API 29+ Supported" else "Unsupported", "Component" to (captureSnapshot.serviceComponentName ?: "none"), "Conditions" to captureSnapshot.conditionsCount.toString(), monospace = true)
                LabQuickActions("Inspect" to { captureSnapshot = manager.inspectContentCapture(); onShowMessage("Refreshed ContentCapture state") }, style = LabActionStyle.OUTLINED)
                if (captureSnapshot.conditionDescriptions.isNotEmpty() || captureSnapshot.dataShareErrorCodes.isNotEmpty()) {
                    LabCollapsibleSection(title = "Conditions & DataShare Error Constants") {
                        val lines = captureSnapshot.conditionDescriptions.map { "• $it" } + captureSnapshot.dataShareErrorCodes.map { (name, code) -> "$name = $code" }
                        LabCodeBlock(text = lines.joinToString("\n"))
                    }
                }
                HorizontalDivider()
                LabTextField(locusIdInput, { locusIdInput = it }, "LocusId for DataRemovalRequest", monospace = true)
                LabSwitchRow(
                    title = "Use FLAG_IS_PREFIX",
                    checked = usePrefixFlag,
                    onCheckedChange = { usePrefixFlag = it },
                    subtitle = "Matches all LocusIds starting with prefix",
                    enabled = captureSnapshot.isSupported,
                )
                LabActionRow(
                    listOf(
                        LabAction("Remove LocusId Data", {
                            manager.removeContentCaptureData(
                                everything = false,
                                locusIdValue = locusIdInput.trim(),
                                usePrefixFlag = usePrefixFlag,
                            )
                                .onSuccess { onShowMessage(it) }
                                .onFailure { onShowMessage(it.message ?: "Remove failed") }
                        }, enabled = captureSnapshot.isSupported),
                        LabAction("Remove Everything", {
                            manager.removeContentCaptureData(everything = true)
                                .onSuccess { onShowMessage(it) }
                                .onFailure { onShowMessage(it.message ?: "Remove failed") }
                        }, style = LabActionStyle.DESTRUCTIVE, enabled = captureSnapshot.isSupported),
                        LabAction("Share Data (API 30+)", {
                            scope.launch {
                                manager.shareContentCaptureData(
                                    locusIdValue = locusIdInput.trim(),
                                    mimeType = "text/plain",
                                    payload = "DroidSample ContentCapture payload for ${locusIdInput.trim()}",
                                )
                                    .onSuccess { shareOutput = it; onShowMessage(it) }
                                    .onFailure { shareOutput = "Error: ${it.message}"; onShowMessage(it.message ?: "Share failed") }
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = captureSnapshot.isSupported),
                    ),
                )
                shareOutput?.let { LabCodeBlock(text = it, title = "ContentCapture shareData Output") }
            }
        }
    }
}
